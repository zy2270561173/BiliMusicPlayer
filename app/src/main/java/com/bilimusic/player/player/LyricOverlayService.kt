package com.bilimusic.player.player

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.text.SpannableString
import android.text.Spanned
import android.text.TextUtils
import android.text.style.ForegroundColorSpan
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import androidx.core.app.NotificationCompat
import androidx.compose.ui.graphics.toArgb
import com.bilimusic.player.MainActivity
import com.bilimusic.player.R
import kotlin.math.abs
import kotlin.math.min

/** 其他应用上的 QQ 音乐风格桌面歌词：当前行高亮 + 下一行 + 进度条 */
class LyricOverlayService : Service() {

    private lateinit var windowManager: WindowManager
    private var root: LinearLayout? = null
    private var currentView: TextView? = null
    private var nextView: TextView? = null
    private var progressBar: ProgressBar? = null
    private var accentColor: Int = 0xFFB388FF.toInt()
    private var smoothPositionMs: Long = 0L
    private var lastTickAt: Long = 0L
    private var params: WindowManager.LayoutParams? = null
    private val handler = Handler(Looper.getMainLooper())

    private val ticker = object : Runnable {
        override fun run() {
            refresh()
            handler.postDelayed(this, 50)
        }
    }

    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        createChannel()
        startForeground(NOTIFICATION_ID, buildNotification())
        showOverlay()
        handler.post(ticker)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }
        return START_STICKY
    }

    override fun onDestroy() {
        handler.removeCallbacks(ticker)
        root?.let { runCatching { windowManager.removeView(it) } }
        root = null
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    @Suppress("ClickableViewAccessibility")
    private fun showOverlay() {
        val accent = runCatching {
            com.bilimusic.player.ui.theme.ThemeController.state.value.accent.toArgb()
        }.getOrDefault(0xFFB388FF.toInt())
        accentColor = accent

        val current = TextView(this).apply {
            textSize = 16f
            setTextColor(accent)
            setTypeface(typeface, Typeface.BOLD)
            gravity = Gravity.CENTER
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }
        val next = TextView(this).apply {
            textSize = 12f
            setTextColor(0x99FFFFFF.toInt())
            gravity = Gravity.CENTER
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }
        val bar = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 1000
            progressTintList = ColorStateList.valueOf(accent)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(2)
            ).apply { topMargin = dp(8) }
        }
        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(18), dp(10), dp(18), dp(12))
            background = GradientDrawable().apply {
                cornerRadius = dp(18).toFloat()
                setColor(0xD90D1124.toInt())
                setStroke(dp(1), 0x33FFFFFF)
            }
            addView(current)
            addView(next)
            addView(bar)
            visibility = View.GONE
        }

        val prefs = getSharedPreferences("overlay", MODE_PRIVATE)
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        else @Suppress("DEPRECATION") WindowManager.LayoutParams.TYPE_PHONE
        val width = min(
            resources.displayMetrics.widthPixels - dp(24),
            dp(560)
        )
        val lp = WindowManager.LayoutParams(
            width,
            WindowManager.LayoutParams.WRAP_CONTENT,
            type,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            y = prefs.getInt("y", dp(96))
        }
        params = lp

        var downRawX = 0f
        var downRawY = 0f
        var startX = 0
        var startY = 0
        var moved = false
        container.setOnTouchListener { _, event ->
            val currentLp = params ?: return@setOnTouchListener false
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    downRawX = event.rawX
                    downRawY = event.rawY
                    startX = currentLp.x
                    startY = currentLp.y
                    moved = false
                    true
                }

                MotionEvent.ACTION_MOVE -> {
                    val dx = (event.rawX - downRawX).toInt()
                    val dy = (event.rawY - downRawY).toInt()
                    if (abs(dx) > dp(6) || abs(dy) > dp(6)) moved = true
                    currentLp.x = startX + dx
                    currentLp.y = (startY + dy).coerceAtLeast(0)
                    runCatching { windowManager.updateViewLayout(container, currentLp) }
                    true
                }

                MotionEvent.ACTION_UP -> {
                    prefs.edit().putInt("y", currentLp.y).apply()
                    if (!moved) openApp()
                    true
                }

                else -> false
            }
        }

        runCatching { windowManager.addView(container, lp) }
            .onFailure {
                com.bilimusic.player.util.Diag.error("LyricOverlay.addView", it)
                stopSelf()
                return
            }
        root = container
        currentView = current
        nextView = next
        progressBar = bar
    }

    private fun refresh() {
        val container = root ?: return
        // 回到 App 时隐藏桌面歌词，避免和播放页歌词重复
        if (com.bilimusic.player.AppVisibility.isForeground) {
            container.visibility = View.GONE
            return
        }
        val state = PlayerController.state.value
        val lines = LyricsStore.lines.value
        if (!state.hasMedia || lines.isEmpty()) {
            container.visibility = View.GONE
            return
        }
        container.visibility = View.VISIBLE
        val settings = com.bilimusic.player.ServiceLocator.settings
        val offset = settings.lyricOffsetMs
        val now = android.os.SystemClock.elapsedRealtime()
        if (lastTickAt == 0L) {
            smoothPositionMs = state.positionMs
        } else {
            val delta = now - lastTickAt
            if (state.isPlaying) {
                smoothPositionMs += (delta * settings.playSpeed).toLong()
            }
            if (abs(smoothPositionMs - state.positionMs) > 800) {
                smoothPositionMs = state.positionMs
            }
        }
        lastTickAt = now
        val position = (smoothPositionMs + offset).coerceAtLeast(0)
        var index = lines.indexOfLast { it.timeMs <= position }
        if (index < 0) index = 0
        val currentLine = lines.getOrNull(index)
        val current = currentLine?.text.orEmpty()
        val next = lines.getOrNull(index + 1)?.text.orEmpty()

        // 逐字染色：有内联时间戳按词推进，否则按行线性推进
        val lineStart = currentLine?.timeMs ?: 0L
        val lineEnd = lines.getOrNull(index + 1)?.timeMs ?: (lineStart + 6_000)
        val fraction = ((position - lineStart).toFloat() /
            (lineEnd - lineStart).coerceAtLeast(1)).coerceIn(0f, 1f)
        val karaokeChars = com.bilimusic.player.util.Karaoke.charCount(
            current, currentLine?.words.orEmpty(), position
        )
        val chars = if (karaokeChars >= 0) karaokeChars
        else (current.length * fraction).toInt().coerceIn(0, current.length)
        val dim = (accentColor and 0x00FFFFFF) or 0x66000000
        val spannable = SpannableString(current)
        if (chars > 0) {
            spannable.setSpan(
                ForegroundColorSpan(accentColor), 0, chars,
                Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
            )
        }
        if (chars < current.length) {
            spannable.setSpan(
                ForegroundColorSpan(dim), chars, current.length,
                Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
            )
        }
        currentView?.text = spannable

        val translated = if (settings.lyricTranslation) {
            LyricsStore.translations.value.getOrNull(index)?.text
        } else null
        val secondary = translated?.takeIf { it.isNotBlank() && it != current } ?: next
        nextView?.apply {
            text = secondary
            visibility = if (secondary.isBlank()) View.GONE else View.VISIBLE
        }
        progressBar?.progress = if (state.durationMs > 0) {
            (position * 1000 / state.durationMs).toInt().coerceIn(0, 1000)
        } else {
            0
        }
    }

    private fun openApp() {
        val intent = Intent(this, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        }
        runCatching { startActivity(intent) }
    }

    private fun buildNotification(): android.app.Notification {
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val stop = PendingIntent.getService(
            this, 1,
            Intent(this, LyricOverlayService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_music)
            .setContentTitle("悬浮歌词")
            .setContentText("QQ 音乐风格桌面歌词，可拖动")
            .setContentIntent(open)
            .setOngoing(true)
            .addAction(0, "关闭", stop)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = getSystemService(NotificationManager::class.java)
        val channel = NotificationChannel(
            CHANNEL_ID, "悬浮歌词", NotificationManager.IMPORTANCE_LOW
        )
        runCatching { manager.createNotificationChannel(channel) }
    }

    private fun dp(value: Int): Int =
        (value * resources.displayMetrics.density).toInt()

    companion object {
        private const val CHANNEL_ID = "lyric_overlay"
        private const val NOTIFICATION_ID = 0x4C59
        const val ACTION_STOP = "com.bilimusic.player.STOP_OVERLAY"
    }
}
