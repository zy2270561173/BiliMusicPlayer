package com.bilimusic.player.player

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.media.session.MediaButtonReceiver
import android.support.v4.media.MediaMetadataCompat
import android.support.v4.media.session.MediaSessionCompat
import android.support.v4.media.session.PlaybackStateCompat
import com.bilimusic.player.MainActivity
import com.bilimusic.player.R
import com.bilimusic.player.net.BiliClient
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

/**
 * 前台播放服务：ijkplayer 播放 + MediaSessionCompat + 通知栏 / 锁屏 / vivo 原子播放器。
 */
class PlaybackService : Service() {

    private lateinit var session: MediaSessionCompat
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val http = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .build()

    private var artworkUrl: String = ""
    private var artwork: Bitmap? = null
    private var lastNotifiedTitle: String = ""
    private var lastNotifiedPlaying: Boolean = false
    private var lastNotifiedPosition: Long = 0L
    private var foregroundStarted = false

    override fun onCreate() {
        super.onCreate()
        com.bilimusic.player.util.Diag.log("PlaybackService.onCreate begin")
        IjkEngine.init(this)
        com.bilimusic.player.util.Diag.log("PlaybackService IjkEngine.init done")
        createChannel()
        com.bilimusic.player.util.Diag.log("PlaybackService channel created")
        session = MediaSessionCompat(this, "BiliMusic").apply {
            setFlags(
                MediaSessionCompat.FLAG_HANDLES_MEDIA_BUTTONS or
                    MediaSessionCompat.FLAG_HANDLES_TRANSPORT_CONTROLS
            )
            setCallback(object : MediaSessionCompat.Callback() {
                override fun onPlay() = PlayerController.resume()
                override fun onPause() = PlayerController.pause()
                override fun onSkipToNext() = PlayerController.next()
                override fun onSkipToPrevious() = PlayerController.previous()
                override fun onSeekTo(pos: Long) = PlayerController.seekTo(pos)
                override fun onStop() = PlayerController.pause()
            })
            setActive(true)
            setMediaButtonReceiver(
                MediaButtonReceiver.buildMediaButtonPendingIntent(
                    this@PlaybackService,
                    PlaybackStateCompat.ACTION_PLAY_PAUSE
                )
            )
        }

        scope.launch {
            PlayerController.state.collect { state ->
                if (state.artwork != artworkUrl) {
                    artworkUrl = state.artwork
                    loadArtwork(state.artwork)
                }
                updateMetadata(state)
                updatePlaybackState(state)
                val shouldNotify = !foregroundStarted ||
                    state.title != lastNotifiedTitle ||
                    state.isPlaying != lastNotifiedPlaying ||
                    kotlin.math.abs(state.positionMs - lastNotifiedPosition) > 3000
                if (state.hasMedia && shouldNotify) {
                    lastNotifiedTitle = state.title
                    lastNotifiedPlaying = state.isPlaying
                    lastNotifiedPosition = state.positionMs
                    showNotification(state)
                }
            }
        }
        com.bilimusic.player.util.Diag.log("PlaybackService.onCreate end")
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        com.bilimusic.player.util.Diag.log("PlaybackService.onStartCommand action=${intent?.action}")
        startAsForeground()
        when (intent?.action) {
            ACTION_TOGGLE -> PlayerController.togglePlayPause()
            ACTION_NEXT -> PlayerController.next()
            ACTION_PREV -> PlayerController.previous()
            ACTION_STOP -> {
                PlayerController.pause()
                stopSelf()
            }
            ACTION_OPEN -> Unit
        }
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onTaskRemoved(rootIntent: Intent?) {
        if (!PlayerController.state.value.isPlaying) stopSelf()
    }

    override fun onDestroy() {
        com.bilimusic.player.util.Diag.log("PlaybackService.onDestroy")
        scope.cancel()
        session.release()
        IjkEngine.release()
        PlayerController.onServiceDestroyed()
        super.onDestroy()
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = getSystemService(NotificationManager::class.java)
            if (manager?.getNotificationChannel(CHANNEL_ID) == null) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    "播放控制",
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    description = "音乐播放状态与快捷控制"
                    setShowBadge(false)
                }
                manager?.createNotificationChannel(channel)
            }
        }
    }

    private fun updateMetadata(state: PlayerUiState) {
        val builder = MediaMetadataCompat.Builder()
            .putString(MediaMetadataCompat.METADATA_KEY_TITLE, state.title)
            .putString(MediaMetadataCompat.METADATA_KEY_ARTIST, state.artist)
            .putLong(MediaMetadataCompat.METADATA_KEY_DURATION, state.durationMs)
        artwork?.let { builder.putBitmap(MediaMetadataCompat.METADATA_KEY_ALBUM_ART, it) }
        session.setMetadata(builder.build())
    }

    private fun updatePlaybackState(state: PlayerUiState) {
        val playbackState = when {
            state.isBuffering -> PlaybackStateCompat.STATE_BUFFERING
            state.isPlaying -> PlaybackStateCompat.STATE_PLAYING
            state.hasMedia -> PlaybackStateCompat.STATE_PAUSED
            else -> PlaybackStateCompat.STATE_STOPPED
        }
        session.setPlaybackState(
            PlaybackStateCompat.Builder()
                .setActions(
                    PlaybackStateCompat.ACTION_PLAY or
                        PlaybackStateCompat.ACTION_PAUSE or
                        PlaybackStateCompat.ACTION_PLAY_PAUSE or
                        PlaybackStateCompat.ACTION_SEEK_TO or
                        PlaybackStateCompat.ACTION_SKIP_TO_NEXT or
                        PlaybackStateCompat.ACTION_SKIP_TO_PREVIOUS or
                        PlaybackStateCompat.ACTION_STOP
                )
                .setState(playbackState, state.positionMs, 1f)
                .build()
        )
    }

    private fun showNotification(state: PlayerUiState) {
        val notification = buildNotification(state)
        if (!foregroundStarted) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
                )
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
            foregroundStarted = true
        } else {
            val manager = getSystemService(NotificationManager::class.java)
            manager?.notify(NOTIFICATION_ID, notification)
        }
    }

    private fun startAsForeground() {
        if (foregroundStarted) return
        com.bilimusic.player.util.Diag.log("PlaybackService.startAsForeground begin")
        val state = PlayerController.state.value
        val notification = buildNotification(state)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
        foregroundStarted = true
        com.bilimusic.player.util.Diag.log("PlaybackService.startAsForeground ok")
    }

    private fun buildNotification(state: PlayerUiState): Notification {
        val openIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP
                putExtra(MainActivity.EXTRA_OPEN_PLAYER, true)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_music)
            .setContentTitle(state.title.ifBlank { "哔哩音乐" })
            .setContentText(state.artist.ifBlank { "准备播放" })
            .setContentIntent(openIntent)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOnlyAlertOnce(true)
            .setOngoing(state.isPlaying)
            .setShowWhen(false)
            .addAction(
                R.drawable.ic_media_prev,
                "上一首",
                serviceAction(ACTION_PREV, 1)
            )
            .addAction(
                if (state.isPlaying) R.drawable.ic_media_pause else R.drawable.ic_media_play,
                if (state.isPlaying) "暂停" else "播放",
                serviceAction(ACTION_TOGGLE, 2)
            )
            .addAction(
                R.drawable.ic_media_next,
                "下一首",
                serviceAction(ACTION_NEXT, 3)
            )

        artwork?.let { builder.setLargeIcon(it) }

        builder.setStyle(
            androidx.media.app.NotificationCompat.MediaStyle()
                .setMediaSession(session.sessionToken)
                .setShowActionsInCompactView(0, 1, 2)
        )
        return builder.build()
    }

    private fun serviceAction(action: String, requestCode: Int): PendingIntent {
        val intent = Intent(this, PlaybackService::class.java).setAction(action)
        return PendingIntent.getService(
            this,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun loadArtwork(url: String) {
        if (url.isBlank()) {
            artwork = null
            return
        }
        scope.launch {
            val bitmap = withContext(Dispatchers.IO) {
                runCatching {
                    val request = Request.Builder()
                        .url(url)
                        .header("User-Agent", BiliClient.UA)
                        .header("Referer", BiliClient.REFERER)
                        .build()
                    http.newCall(request).execute().use { response ->
                        val bytes = response.body?.bytes() ?: return@use null
                        BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                    }
                }.getOrNull()
            }
            if (bitmap != null) {
                artwork = bitmap
                val state = PlayerController.state.value
                updateMetadata(state)
                if (foregroundStarted) showNotification(state)
            }
        }
    }

    companion object {
        const val ACTION_TOGGLE = "com.bilimusic.player.action.TOGGLE"
        const val ACTION_NEXT = "com.bilimusic.player.action.NEXT"
        const val ACTION_PREV = "com.bilimusic.player.action.PREV"
        const val ACTION_STOP = "com.bilimusic.player.action.STOP"
        const val ACTION_OPEN = "com.bilimusic.player.action.OPEN"
        private const val CHANNEL_ID = "bilimusic_playback"
        private const val NOTIFICATION_ID = 1001

        fun start(context: Context) {
            val intent = Intent(context, PlaybackService::class.java)
            ContextCompat.startForegroundService(context, intent)
        }
    }
}
