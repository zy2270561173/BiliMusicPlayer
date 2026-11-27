package com.bilimusic.player.player

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Build
import android.view.SurfaceHolder
import com.bilimusic.player.net.BiliClient
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import tv.danmaku.ijk.media.player.IjkLibLoader
import tv.danmaku.ijk.media.player.IjkMediaPlayer

data class EngineState(
    val prepared: Boolean = false,
    val playing: Boolean = false,
    val buffering: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val isVideo: Boolean = false,
    val usingHardware: Boolean = true,
    val decoderLabel: String = "硬解",
    val error: String? = null,
)

/**
 * ijkplayer 播放内核封装（哔哩哔哩开源播放器）。
 * 默认硬解；播放失败时自动回退软解。
 */
object IjkEngine {

    private const val MAX_RETRY_SOFT_DECODE = 1

    private var appContext: Context? = null
    private var player: IjkMediaPlayer? = null
    private var audioManager: AudioManager? = null
    private var focusRequest: AudioFocusRequest? = null

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val _state = MutableStateFlow(EngineState())
    val state: StateFlow<EngineState> = _state.asStateFlow()

    private var ticker: Job? = null
    private var currentUrl: String = ""
    private var startPosition: Long = 0L
    private var videoRequested: Boolean = false
    private var hwEnabled: Boolean = true
    private var softRetryCount: Int = 0
    private var surfaceHolder: SurfaceHolder? = null
    private var libsLoaded: Boolean = false
    private var libError: String? = null
    private var userPaused: Boolean = false
    private var resumeOnFocusGain: Boolean = false
    private var focusLossGuardUntil: Long = 0L
    private var playbackSpeed: Float = 1f

    var onCompletion: (() -> Unit)? = null

    fun init(context: Context) {
        appContext = context.applicationContext
        audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        if (!libsLoaded) {
            libsLoaded = runCatching {
                IjkMediaPlayer.loadLibrariesOnce(object : IjkLibLoader {
                    override fun loadLibrary(name: String) {
                        val clean = name.substringAfterLast('/')
                            .removePrefix("lib")
                            .removeSuffix(".so")
                        System.loadLibrary(clean)
                    }
                })
                true
            }.getOrElse { e ->
                libError = "ijkplayer 加载失败: ${e.message}"
                com.bilimusic.player.util.Diag.error("IjkEngine.loadLibraries", e)
                false
            }
            com.bilimusic.player.util.Diag.log("IjkEngine.init libsLoaded=$libsLoaded error=$libError")
        }
    }

    fun play(
        url: String,
        isVideo: Boolean,
        startAt: Long = 0L,
        hardwareDecode: Boolean = true,
        autoPlay: Boolean = true,
        speed: Float = 1f
    ) {
        playbackSpeed = speed
        com.bilimusic.player.util.Diag.log(
            "IjkEngine.play hw=$hardwareDecode video=$isVideo start=$startAt auto=$autoPlay url=${url.take(140)}"
        )
        init(appContext ?: return)
        if (!libsLoaded) {
            _state.update { it.copy(error = libError ?: "ijkplayer 未加载") }
            return
        }
        releasePlayerInternal()
        // 换曲时给 ijk 原生层一点时间完成上一个 player 的资源回收，避免新 prepare 卡死
        runCatching { Thread.sleep(150) }
        currentUrl = url
        startPosition = startAt
        videoRequested = isVideo
        hwEnabled = hardwareDecode
        if (startAt <= 0L) softRetryCount = 0
        userPaused = !autoPlay
        resumeOnFocusGain = false
        focusLossGuardUntil = System.currentTimeMillis() + 2500
        // 先乐观置为播放中，避免 UI 在 prepare 期间显示成暂停、用户再点一次反而暂停
        _state.update {
            it.copy(
                playing = autoPlay,
                buffering = true,
                prepared = false,
                positionMs = startAt,
                error = null,
                isVideo = isVideo
            )
        }

        val p = runCatching { buildPlayer() }.getOrElse { e ->
            _state.update { it.copy(error = "播放器初始化失败: ${e.message}") }
            return
        }
        player = p

        p.setOnPreparedListener { mp ->
            val duration = runCatching { mp.duration }.getOrDefault(0L)
            com.bilimusic.player.util.Diag.log("IjkEngine prepared duration=$duration")
            _state.update {
                it.copy(
                    prepared = true,
                    durationMs = if (duration > 0) duration else it.durationMs,
                    buffering = false
                )
            }
            if (startPosition > 0) runCatching { mp.seekTo(startPosition) }
            runCatching {
                val session = mp.javaClass.getMethod("getAudioSessionId").invoke(mp) as Int
                AudioEffects.attach(session)
            }
            if (autoPlay) {
                runCatching { mp.setVolume(0f, 0f) }
                runCatching { mp.start() }
                applySpeed(mp, playbackSpeed)
                _state.update { it.copy(playing = true) }
                requestAudioFocus()
                // 淡入 + 看门狗
                scope.launch {
                    for (step in 1..6) {
                        runCatching { mp.setVolume(step / 6f, step / 6f) }
                        delay(50)
                    }
                    delay(300)
                    if (player === mp && _state.value.prepared && !_state.value.playing && !userPaused) {
                        runCatching { mp.start() }
                        _state.update { it.copy(playing = true) }
                        com.bilimusic.player.util.Diag.log("IjkEngine watchdog re-start")
                    }
                }
            } else {
                runCatching { mp.pause() }
                _state.update { it.copy(playing = false) }
            }
            startTicker()
        }

        p.setOnCompletionListener {
            _state.update { it.copy(playing = false, positionMs = it.durationMs) }
            abandonAudioFocus()
            onCompletion?.invoke()
        }

        p.setOnBufferingUpdateListener { _, percent ->
            if (percent in 1..99) _state.update { it.copy(buffering = true) }
        }

        p.setOnInfoListener { _, what, _ ->
            when (what) {
                IjkMediaPlayer.MEDIA_INFO_BUFFERING_START -> _state.update { it.copy(buffering = true) }
                IjkMediaPlayer.MEDIA_INFO_BUFFERING_END -> _state.update { it.copy(buffering = false) }
            }
            false
        }

        p.setOnErrorListener { _, what, extra ->
            val position = runCatching { p.currentPosition }.getOrDefault(startPosition)
            com.bilimusic.player.util.Diag.log(
                "IjkEngine onError what=$what extra=$extra hw=$hwEnabled retry=$softRetryCount pos=$position"
            )
            if (hwEnabled && softRetryCount < MAX_RETRY_SOFT_DECODE) {
                softRetryCount++
                _state.update { it.copy(buffering = false, decoderLabel = "软解", usingHardware = false) }
                scope.launch {
                    delay(120)
                    play(currentUrl, videoRequested, position, hardwareDecode = false)
                }
            } else {
                _state.update {
                    it.copy(
                        playing = false,
                        buffering = false,
                        error = "播放失败 ($what/$extra)，可尝试在设置里切换解码方式"
                    )
                }
                abandonAudioFocus()
            }
            true
        }

        _state.update {
            it.copy(
                isVideo = isVideo,
                usingHardware = hardwareDecode,
                decoderLabel = if (hardwareDecode) "硬解" else "软解",
                positionMs = startAt,
                error = null,
                prepared = false
            )
        }

        runCatching { p.setDataSource(url) }
            .onFailure { e ->
                com.bilimusic.player.util.Diag.error("IjkEngine.setDataSource", e)
                _state.update { it.copy(error = "无法打开音频流: ${e.message}") }
                return
            }
        applySurface()
        runCatching { p.prepareAsync() }
            .onFailure { e ->
                com.bilimusic.player.util.Diag.error("IjkEngine.prepareAsync", e)
                _state.update { it.copy(error = "准备失败: ${e.message}") }
            }
    }

    private fun buildPlayer(): IjkMediaPlayer {
        val p = IjkMediaPlayer()
        p.setOption(IjkMediaPlayer.OPT_CATEGORY_PLAYER, "mediacodec", if (hwEnabled) 1L else 0L)
        p.setOption(IjkMediaPlayer.OPT_CATEGORY_PLAYER, "mediacodec-auto-rotate", 1L)
        p.setOption(IjkMediaPlayer.OPT_CATEGORY_PLAYER, "mediacodec-handle-resolution-change", 1L)
        p.setOption(IjkMediaPlayer.OPT_CATEGORY_PLAYER, "framedrop", 1L)
        p.setOption(IjkMediaPlayer.OPT_CATEGORY_PLAYER, "start-on-prepared", 0L)
        p.setOption(IjkMediaPlayer.OPT_CATEGORY_PLAYER, "packet-buffering", 1L)
        p.setOption(IjkMediaPlayer.OPT_CATEGORY_FORMAT, "reconnect", 1L)
        p.setOption(IjkMediaPlayer.OPT_CATEGORY_FORMAT, "user_agent", BiliClient.UA)
        p.setOption(
            IjkMediaPlayer.OPT_CATEGORY_FORMAT,
            "headers",
            "Referer: ${BiliClient.REFERER}\r\nUser-Agent: ${BiliClient.UA}\r\n"
        )
        p.setScreenOnWhilePlaying(true)
        runCatching { p.setOption(IjkMediaPlayer.OPT_CATEGORY_CODEC, "skip_loop_filter", 48L) }
        p.setVolume(1f, 1f)
        return p
    }

    fun setSurfaceHolder(holder: SurfaceHolder?) {
        surfaceHolder = holder
        applySurface()
    }

    /** 只在仍是当前 Surface 时才解绑，避免旧 surface 的销毁回调把新画面顶掉 */
    fun onSurfaceCreated(holder: SurfaceHolder) {
        surfaceHolder = holder
        applySurface()
    }

    fun onSurfaceChanged(holder: SurfaceHolder) {
        if (surfaceHolder === holder || surfaceHolder == null) {
            surfaceHolder = holder
            applySurface()
        }
    }

    fun onSurfaceDestroyed(holder: SurfaceHolder) {
        if (surfaceHolder === holder) {
            surfaceHolder = null
            runCatching { player?.setDisplay(null) }
        }
    }

    private fun applySurface() {
        if (!videoRequested) return
        val p = player ?: return
        val holder = surfaceHolder ?: return
        val surface = holder.surface ?: return
        if (!surface.isValid) return
        runCatching { p.setDisplay(holder) }
        // 从后台回来 / Surface 重建后，用 seek 触发一次重绘，避免黑屏
        if (_state.value.prepared) {
            val position = runCatching { p.currentPosition }.getOrDefault(0L)
            runCatching { p.seekTo(position) }
        }
    }

    /** 切后台回来时 Surface 会重建，延迟重绑一次 */
    fun reattachSurface() {
        scope.launch {
            delay(120)
            applySurface()
        }
    }

    fun setSpeed(value: Float) {
        playbackSpeed = value.coerceIn(0.5f, 2f)
        player?.let { p -> applySpeed(p, playbackSpeed) }
    }

    /** 部分 ijk 版本没有公开 setSpeed，用反射兼容 */
    private fun applySpeed(p: Any, value: Float) {
        runCatching {
            p.javaClass.getMethod("setSpeed", Float::class.javaPrimitiveType).invoke(p, value)
        }.onFailure {
            runCatching {
                p.javaClass.getMethod("setPlaybackSpeed", Float::class.javaPrimitiveType)
                    .invoke(p, value)
            }
        }
    }

    fun pause() {
        userPaused = true
        pauseInternal(abandonFocus = true)
    }

    private fun pauseInternal(abandonFocus: Boolean) {
        val p = player ?: return
        runCatching { p.pause() }
        _state.update { it.copy(playing = false) }
        if (abandonFocus) abandonAudioFocus()
    }

    fun resume() {
        val p = player ?: return
        if (!_state.value.prepared) return
        userPaused = false
        resumeOnFocusGain = false
        runCatching { p.start() }
        _state.update { it.copy(playing = true) }
        requestAudioFocus()
    }

    fun toggle() {
        if (_state.value.playing) pause() else resume()
    }

    fun seekTo(positionMs: Long) {
        val p = player ?: return
        val target = positionMs.coerceAtLeast(0L)
        runCatching { p.seekTo(target) }
        _state.update { it.copy(positionMs = target) }
    }

    fun release() {
        releasePlayerInternal()
        abandonAudioFocus()
        _state.value = EngineState()
    }

    private fun releasePlayerInternal() {
        ticker?.cancel()
        ticker = null
        AudioEffects.release()
        player?.let { p ->
            runCatching { p.release() }
        }
        player = null
    }

    private fun startTicker() {
        ticker?.cancel()
        ticker = scope.launch {
            while (isActive) {
                val p = player
                if (p != null) {
                    val pos = runCatching { p.currentPosition }.getOrDefault(0L)
                    val dur = runCatching { p.duration }.getOrDefault(0L)
                    _state.update {
                        it.copy(
                            positionMs = pos.coerceAtLeast(0L),
                            durationMs = if (dur > 0) dur else it.durationMs
                        )
                    }
                }
                delay(250)
            }
        }
    }

    // ------------------------------------------------------------ 音频焦点

    private fun requestAudioFocus() {
        val am = audioManager ?: return
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val attrs = AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build()
                val request = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                    .setAudioAttributes(attrs)
                    .setOnAudioFocusChangeListener { change -> onFocusChange(change) }
                    .build()
                focusRequest = request
                am.requestAudioFocus(request)
            } else {
                @Suppress("DEPRECATION")
                am.requestAudioFocus(
                    { change -> onFocusChange(change) },
                    AudioManager.STREAM_MUSIC,
                    AudioManager.AUDIOFOCUS_GAIN
                )
            }
        }
    }

    private fun onFocusChange(change: Int) {
        com.bilimusic.player.util.Diag.log("IjkEngine focus change=$change")
        when (change) {
            AudioManager.AUDIOFOCUS_LOSS,
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> {
                if (System.currentTimeMillis() < focusLossGuardUntil) return
                resumeOnFocusGain = _state.value.playing
                pauseInternal(abandonFocus = false)
            }

            AudioManager.AUDIOFOCUS_GAIN -> {
                if (resumeOnFocusGain && !userPaused) resume()
            }
        }
    }

    private fun abandonAudioFocus() {
        val am = audioManager ?: return
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                focusRequest?.let { am.abandonAudioFocusRequest(it) }
                focusRequest = null
            } else {
                @Suppress("DEPRECATION")
                am.abandonAudioFocus(null)
            }
        }
    }
}
