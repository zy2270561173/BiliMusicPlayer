package com.bilimusic.player.player

import android.content.Context
import com.bilimusic.player.ServiceLocator
import com.bilimusic.player.model.AudioQuality
import com.bilimusic.player.model.DecodeMode
import com.bilimusic.player.model.PlayMode
import com.bilimusic.player.model.PlaybackSource
import com.bilimusic.player.model.Track
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

data class PlayerUiState(
    val hasMedia: Boolean = false,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val isLoadingQueue: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val title: String = "",
    val artist: String = "",
    val artwork: String = "",
    val bvid: String = "",
    val cid: Long = 0L,
    val index: Int = 0,
    val count: Int = 0,
    val isVideo: Boolean = false,
    val decoder: String = "",
    val error: String? = null,
    val queue: List<Track> = emptyList(),
)

/**
 * 全局播放控制：队列 + ijkplayer 引擎 + 前台服务。
 */
object PlayerController {

    private const val MAX_QUEUE = 40

    private val _state = MutableStateFlow(PlayerUiState())
    val state: StateFlow<PlayerUiState> = _state.asStateFlow()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var queue: List<Track> = emptyList()
    private var index: Int = 0
    private var started: Boolean = false
    private val sourceCache = mutableMapOf<String, PlaybackSource>()
    var stopAfterCurrent: Boolean = false
    private var lastProgressSaveAt: Long = 0L

    private fun sourceKey(track: Track, mode: PlayMode): String = "${track.cacheKey}#${mode.name}"

    fun currentTrack(): Track? = queue.getOrNull(index)

    fun setSpeed(value: Float) {
        ServiceLocator.settings.playSpeed = value
        IjkEngine.setSpeed(value)
    }

    fun connect(context: Context) {
        IjkEngine.init(context)
        if (started) return
        started = true
        IjkEngine.onCompletion = {
            queue.getOrNull(index)?.let { ServiceLocator.repo.saveProgress(it, 0L) }
            scope.launch {
                if (stopAfterCurrent) {
                    stopAfterCurrent = false
                    IjkEngine.pause()
                } else if (index + 1 < queue.size) {
                    moveTo(index + 1)
                } else {
                    IjkEngine.pause()
                }
            }
        }
        scope.launch {
            IjkEngine.state.collect { engine ->
                val now = System.currentTimeMillis()
                if (engine.prepared && engine.positionMs > 0 && now - lastProgressSaveAt > 5000) {
                    lastProgressSaveAt = now
                    queue.getOrNull(index)?.let {
                        ServiceLocator.repo.saveProgress(it, engine.positionMs)
                    }
                }
                _state.update {
                    it.copy(
                        isPlaying = engine.playing,
                        isBuffering = engine.buffering,
                        positionMs = engine.positionMs,
                        durationMs = if (engine.durationMs > 0) engine.durationMs else it.durationMs,
                        isVideo = engine.isVideo,
                        decoder = engine.decoderLabel,
                        error = engine.error ?: it.error
                    )
                }
            }
        }
    }

    // ------------------------------------------------------------ 播放

    suspend fun play(tracks: List<Track>, startIndex: Int, mode: PlayMode, quality: AudioQuality) {
        com.bilimusic.player.util.Diag.log(
            "PlayerController.play tracks=${tracks.size} start=$startIndex mode=$mode quality=$quality"
        )
        if (tracks.isEmpty()) return
        val start = startIndex.coerceIn(0, tracks.lastIndex)
        val window = if (tracks.size <= MAX_QUEUE) tracks
        else tracks.subList(start, minOf(tracks.size, start + MAX_QUEUE))
        val startAt = if (tracks.size <= MAX_QUEUE) start else 0

        _state.update { it.copy(isLoadingQueue = true, error = null) }
        val resolved = resolveAll(window, mode, quality)
        com.bilimusic.player.util.Diag.log(
            "PlayerController.play resolved=${resolved.size}/${window.size} first=${resolved.firstOrNull()?.second?.url?.take(100)}"
        )
        if (resolved.isEmpty()) {
            _state.update { it.copy(isLoadingQueue = false, error = "无法获取播放地址，请检查网络或 Cookie") }
            return
        }
        val target = window.getOrNull(startAt)
        val hit = resolved.firstOrNull { it.first.bvid == target?.bvid } ?: resolved.first()
        queue = resolved.map { it.first }
        index = resolved.indexOf(hit)
        _state.update {
            it.copy(
                isLoadingQueue = false,
                queue = queue,
                count = queue.size,
                index = index
            )
        }
        playResolved(hit.first, hit.second, 0L)
    }

    /** 当前曲目切换音质 / 音频↔MV，保留进度 */
    suspend fun reloadCurrent(mode: PlayMode, quality: AudioQuality) {
        val track = queue.getOrNull(index) ?: return
        val position = IjkEngine.state.value.positionMs
        val wasPlaying = IjkEngine.state.value.playing || _state.value.isPlaying
        _state.update { it.copy(isLoadingQueue = true, error = null) }
        val source = runCatching {
            ServiceLocator.repo.resolvePlayback(track, mode, quality)
        }.getOrElse { e ->
            _state.update { it.copy(isLoadingQueue = false, error = e.message ?: "切换失败") }
            return
        }
        // 音质 / 音频↔MV 切换保留原来的播放/暂停状态与进度
        playResolved(track, source, position, autoPlay = wasPlaying)
        _state.update { it.copy(isLoadingQueue = false) }
    }

    private fun playResolved(
        track: Track,
        source: PlaybackSource,
        startAt: Long,
        autoPlay: Boolean = true
    ) {
        val effectiveStart = run {
            if (startAt != 0L) return@run startAt
            val saved = runCatching { ServiceLocator.repo.progress(track) }.getOrDefault(0L)
            val duration = track.durationSec * 1000L
            if (saved > 5000 && (duration <= 0 || saved < duration - 5000)) {
                saved
            } else if (ServiceLocator.settings.introSkipSec > 0) {
                ServiceLocator.settings.introSkipSec * 1000L
            } else {
                0L
            }
        }
        com.bilimusic.player.util.Diag.log(
            "PlayerController.playResolved bvid=${track.bvid} video=${source.isVideo} start=$effectiveStart label=${source.qualityLabel}"
        )
        _state.update {
            it.copy(
                hasMedia = true,
                title = track.title,
                artist = track.owner,
                artwork = resolveArtwork(track),
                bvid = track.bvid,
                cid = track.cid,
                isVideo = source.isVideo,
                positionMs = effectiveStart,
                durationMs = track.durationSec * 1000L,
                error = null,
                queue = queue,
                count = queue.size,
                index = index
            )
        }
        PlaybackService.start(ServiceLocator.context)
        IjkEngine.play(
            source.url,
            source.isVideo,
            effectiveStart,
            hardwareDecode(),
            autoPlay,
            ServiceLocator.settings.playSpeed
        )
    }

    /** 播放页优先使用已匹配封面（与列表的封面来源设置无关），没有再回退 B 站封面 */
    private fun resolveArtwork(track: Track): String {
        val cached = ServiceLocator.repo.cachedCover(track)
        if (!cached.isNullOrBlank()) return cached
        return track.cover
    }

    /** 列表补全封面后，若当前播放曲目命中则同步播放页/通知栏封面 */
    fun syncArtworkForCurrent(covers: Map<String, String>) {
        if (covers.isEmpty()) return
        val current = _state.value
        val key = if (current.cid != 0L) "${current.bvid}#${current.cid}" else current.bvid
        val url = covers[key]?.takeIf { it.isNotBlank() } ?: return
        if (url != current.artwork) {
            _state.update { it.copy(artwork = url) }
        }
    }

    private fun hardwareDecode(): Boolean {        return when (ServiceLocator.settings.decodeMode) {
            DecodeMode.SOFTWARE -> false
            DecodeMode.HARDWARE -> true
            DecodeMode.AUTO -> true
        }
    }

    private suspend fun moveTo(target: Int) {
        if (target !in queue.indices) return
        queue.getOrNull(index)?.let {
            ServiceLocator.repo.saveProgress(it, IjkEngine.state.value.positionMs)
        }
        val track = queue[target]
        index = target
        _state.update { it.copy(index = target, isLoadingQueue = true, error = null) }
        val mode = ServiceLocator.settings.playMode
        val quality = ServiceLocator.settings.quality
        // 预解析过的源直接复用，减少切歌空窗
        val cached = sourceCache[sourceKey(track, mode)]
        val source = cached ?: runCatching {
            ServiceLocator.repo.resolvePlayback(track, mode, quality)
        }.getOrElse { e ->
            _state.update { it.copy(isLoadingQueue = false, error = e.message ?: "无法播放该曲目") }
            return
        }
        playResolved(track, source, 0L, autoPlay = true)
        _state.update { it.copy(isLoadingQueue = false) }
    }

    private suspend fun resolveAll(
        tracks: List<Track>,
        mode: PlayMode,
        quality: AudioQuality
    ): List<Pair<Track, PlaybackSource>> = coroutineScope {
        val semaphore = Semaphore(4)
        tracks.map { track ->
            async(Dispatchers.IO) {
                semaphore.withPermit {
                    runCatching { ServiceLocator.repo.resolvePlayback(track, mode, quality) }
                    .onFailure { e ->
                        com.bilimusic.player.util.Diag.error("resolvePlayback ${track.bvid}", e)
                    }
                    .getOrNull()?.let { source ->
                        sourceCache[sourceKey(track, mode)] = source
                        track to source
                    }
                }
            }
        }.awaitAll().filterNotNull()
    }

    // ------------------------------------------------------------ 控制

    fun togglePlayPause() {
        IjkEngine.toggle()
    }

    fun pause() = IjkEngine.pause()

    fun resume() = IjkEngine.resume()

    fun next() {
        scope.launch { if (index + 1 < queue.size) moveTo(index + 1) }
    }

    fun previous() {
        scope.launch {
            if (index > 0) moveTo(index - 1) else IjkEngine.seekTo(0L)
        }
    }

    fun seekTo(positionMs: Long) = IjkEngine.seekTo(positionMs)

    fun playByIndex(target: Int) {
        scope.launch { moveTo(target) }
    }

    fun clearError() {
        _state.update { it.copy(error = null) }
    }

    fun onServiceDestroyed() {
        _state.update { it.copy(isPlaying = false) }
    }
}
