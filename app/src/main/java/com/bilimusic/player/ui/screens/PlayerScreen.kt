package com.bilimusic.player.ui.screens

import android.app.Activity
import android.content.pm.ActivityInfo
import android.media.AudioManager
import android.view.SurfaceHolder
import android.view.SurfaceView
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.QueueMusic
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import coil.compose.AsyncImage
import com.bilimusic.player.model.AudioQuality
import com.bilimusic.player.model.LyricLine
import com.bilimusic.player.model.Track
import com.bilimusic.player.player.IjkEngine
import com.bilimusic.player.player.LyricsStore
import com.bilimusic.player.player.PlayerController
import com.bilimusic.player.player.PlayerUiState
import com.bilimusic.player.ui.AppViewModel
import com.bilimusic.player.ui.GlassFilterChip
import com.bilimusic.player.ui.theme.BiliPink

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlayerScreen(
    vm: AppViewModel,
    player: PlayerUiState,
    lyrics: List<LyricLine>,
    lyricsLoading: Boolean,
    favorites: Set<String>
) {
    var showQueue by remember { mutableStateOf(false) }
    var showLyricsDialog by remember { mutableStateOf(false) }
    var showSleepDialog by remember { mutableStateOf(false) }
    var lyricsExpanded by remember { mutableStateOf(false) }
    var showEqSheet by remember { mutableStateOf(false) }
    var lyricText by remember { mutableStateOf("") }
    var fullscreen by remember { mutableStateOf(false) }
    val settings = vm.currentSettings()
    val appUi by vm.ui.collectAsState()
    val translations by LyricsStore.translations.collectAsState()
    val smoothPosition = rememberSmoothPosition(player.positionMs, player.isPlaying, appUi.speed)
    val context = androidx.compose.ui.platform.LocalContext.current
    val view = LocalView.current

    DisposableEffect(fullscreen) {
        val activity = context as? Activity
        activity?.requestedOrientation = if (fullscreen) {
            ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        } else {
            ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        }
        onDispose {
            (context as? Activity)?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        }
    }

    LaunchedEffect(fullscreen) {
        val activity = context as? Activity ?: return@LaunchedEffect
        val controller = WindowCompat.getInsetsController(activity.window, view)
        if (fullscreen) {
            controller.hide(WindowInsetsCompat.Type.systemBars())
            controller.systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        } else {
            controller.show(WindowInsetsCompat.Type.systemBars())
        }
    }

    BackHandler(enabled = fullscreen) { fullscreen = false }

    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
                IjkEngine.reattachSurface()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(player.bvid, player.cid, player.title) {
        if (player.bvid.isNotBlank()) {
            vm.loadLyrics(player.bvid, player.cid, player.title, player.artist)
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        AsyncImage(
            model = player.artwork,
            contentDescription = null,
            modifier = Modifier
                .fillMaxSize()
                .blur(70.dp),
            contentScale = ContentScale.Crop
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(Color.Black.copy(alpha = 0.45f), Color(0xEE0D0A1C))
                    )
                )
        )

        Column(
            modifier = if (fullscreen) {
                Modifier.fillMaxSize().background(Color.Black)
            } else {
                Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp)
            }
        ) {
            if (!fullscreen) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { vm.back() }) {
                    Icon(Icons.Rounded.ArrowBack, contentDescription = "返回")
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "正在播放",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        player.artist.ifBlank { "哔哩音乐" },
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(onClick = { showQueue = true }) {
                    Icon(Icons.Rounded.QueueMusic, contentDescription = "播放列表")
                }
            }
            }

            Spacer(Modifier.height(6.dp))

            if (player.isVideo) {
                Box(
                    modifier = if (fullscreen) {
                        Modifier.fillMaxSize().background(Color.Black)
                    } else {
                        Modifier
                            .fillMaxWidth()
                            .aspectRatio(16f / 9f)
                            .clip(RoundedCornerShape(22.dp))
                            .background(Color.Black)
                    }
                ) {
                    AndroidView(
                        factory = { ctx ->
                            SurfaceView(ctx).apply {
                                holder.addCallback(object : SurfaceHolder.Callback {
                                    override fun surfaceCreated(h: SurfaceHolder) {
                                        IjkEngine.setSurfaceHolder(h)
                                    }

                                    override fun surfaceChanged(h: SurfaceHolder, format: Int, w: Int, hgt: Int) {
                                        IjkEngine.setSurfaceHolder(h)
                                    }

                                    override fun surfaceDestroyed(h: SurfaceHolder) {
                                        IjkEngine.setSurfaceHolder(null)
                                    }
                                })
                            }
                        },
                        modifier = Modifier.fillMaxSize()
                    )
                    IconButton(
                        onClick = { fullscreen = !fullscreen },
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(if (fullscreen) 16.dp else 4.dp)
                    ) {
                        Icon(
                            if (fullscreen) Icons.Rounded.FullscreenExit else Icons.Rounded.Fullscreen,
                            contentDescription = if (fullscreen) "退出全屏" else "全屏",
                            tint = Color.White
                        )
                    }
                }
            } else if (!player.isVideo) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 10.dp)
                        .pointerInput(player.bvid, player.cid) {
                            detectTapGestures(onDoubleTap = {
                                if (player.bvid.isNotBlank()) {
                                    vm.toggleFavorite(
                                        Track(
                                            bvid = player.bvid,
                                            cid = player.cid,
                                            title = player.title,
                                            cover = player.artwork,
                                            owner = player.artist
                                        )
                                    )
                                }
                            })
                        }
                        .pointerInput(player.bvid) {
                            var total = 0f
                            detectHorizontalDragGestures(
                                onDragStart = { total = 0f },
                                onHorizontalDrag = { _, delta -> total += delta },
                                onDragEnd = {
                                    val threshold = 56.dp.toPx()
                                    if (total < -threshold) PlayerController.next()
                                    else if (total > threshold) PlayerController.previous()
                                }
                            )
                        }
                        .pointerInput(player.bvid) {
                            var total = 0f
                            detectVerticalDragGestures(
                                onDragStart = { total = 0f },
                                onVerticalDrag = { _, delta -> total += delta },
                                onDragEnd = {
                                    val am = context.getSystemService(AudioManager::class.java)
                                    if (am != null) {
                                        val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
                                        val current = am.getStreamVolume(AudioManager.STREAM_MUSIC)
                                        val steps = (total / 48.dp.toPx()).toInt()
                                        am.setStreamVolume(
                                            AudioManager.STREAM_MUSIC,
                                            (current - steps).coerceIn(0, max),
                                            0
                                        )
                                    }
                                }
                            )
                        },
                    contentAlignment = Alignment.Center
                ) {
                    AsyncImage(
                        model = player.artwork,
                        contentDescription = null,
                        modifier = Modifier
                            .size(300.dp)
                            .shadow(20.dp, RoundedCornerShape(32.dp), clip = false)
                            .clip(RoundedCornerShape(32.dp))
                            .background(Color.White.copy(alpha = 0.06f)),
                        contentScale = ContentScale.Crop
                    )
                }
            }

            if (!fullscreen) {
            Spacer(Modifier.height(10.dp))
            Text(
                text = player.title.ifBlank { "未在播放" },
                style = MaterialTheme.typography.titleLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(2.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = player.artist,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    modifier = Modifier.weight(1f)
                )
                val currentTrack = Track(
                    bvid = player.bvid,
                    cid = player.cid,
                    title = player.title,
                    cover = player.artwork,
                    owner = player.artist
                )
                IconButton(onClick = { if (player.bvid.isNotBlank()) vm.toggleFavorite(currentTrack) }) {
                    Icon(
                        imageVector = if (player.bvid in favorites) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                        contentDescription = "喜欢",
                        tint = if (player.bvid in favorites) BiliPink else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            var dragging by remember { mutableStateOf(false) }
            var dragFraction by remember { mutableStateOf(0f) }
            val total = player.durationMs.coerceAtLeast(1L)
            val fraction = if (dragging) dragFraction
            else (player.positionMs.toFloat() / total).coerceIn(0f, 1f)
            Slider(
                value = fraction,
                onValueChange = {
                    dragging = true
                    dragFraction = it
                },
                onValueChangeFinished = {
                    dragging = false
                    PlayerController.seekTo((dragFraction * total).toLong())
                },
                colors = SliderDefaults.colors(
                    thumbColor = Color.White,
                    activeTrackColor = com.bilimusic.player.ui.theme.AccentPurple,
                    inactiveTrackColor = Color.White.copy(alpha = 0.22f)
                )
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    formatMs(if (dragging) (dragFraction * total).toLong() else player.positionMs),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    formatMs(player.durationMs),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(Modifier.height(4.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = { PlayerController.previous() }) {
                    Icon(Icons.Rounded.SkipPrevious, contentDescription = "上一首", modifier = Modifier.size(34.dp))
                }
                Box(
                    modifier = Modifier
                        .size(76.dp)
                        .clip(CircleShape)
                        .background(
                            Brush.linearGradient(listOf(Color(0xFF6FA8FF), Color(0xFFFF7AA2)))
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    IconButton(onClick = { PlayerController.togglePlayPause() }) {
                        Icon(
                            imageVector = if (player.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = if (player.isPlaying) "暂停" else "播放",
                            tint = Color.White,
                            modifier = Modifier.size(40.dp)
                        )
                    }
                }
                IconButton(onClick = { PlayerController.next() }) {
                    Icon(Icons.Rounded.SkipNext, contentDescription = "下一首", modifier = Modifier.size(34.dp))
                }
            }

            Spacer(Modifier.height(2.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                GlassFilterChip(
                    selected = false,
                    onClick = {
                        val speeds = listOf(0.75f, 1f, 1.25f, 1.5f, 2f)
                        val i = speeds.indexOfFirst { it == appUi.speed }.coerceAtLeast(0)
                        vm.setPlaySpeed(speeds[(i + 1) % speeds.size])
                    },
                    text = "${appUi.speed}x"
                )
                GlassFilterChip(
                    selected = appUi.sleepRemainingMs > 0 || appUi.sleepAfterTrack,
                    onClick = { showSleepDialog = true },
                    text = when {
                        appUi.sleepAfterTrack -> "播完停"
                        appUi.sleepRemainingMs > 0 ->
                            "${((appUi.sleepRemainingMs + 59_999) / 60_000)} 分"
                        else -> "定时"
                    }
                )
                GlassFilterChip(
                    selected = false,
                    onClick = { showEqSheet = true },
                    text = "音效"
                )
                GlassFilterChip(
                    selected = player.isVideo,
                    onClick = { vm.toggleMvMode() },
                    text = "MV"
                )
                AudioQuality.entries.forEach { quality ->
                    GlassFilterChip(
                        selected = settings.quality == quality && !player.isVideo,
                        onClick = { vm.setQuality(quality) },
                        text = quality.label
                    )
                }
            }

            Spacer(Modifier.height(8.dp))
            Text(
                text = "上滑查看歌词",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { lyricsExpanded = true }
                    .pointerInput(player.bvid) {
                        var total = 0f
                        detectVerticalDragGestures(
                            onDragStart = { total = 0f },
                            onVerticalDrag = { _, delta -> total += delta },
                            onDragEnd = {
                                if (total < -50.dp.toPx()) lyricsExpanded = true
                            }
                        )
                    }
                    .padding(vertical = 10.dp)
            )
            }
        }
    }

    AnimatedVisibility(
        visible = lyricsExpanded,
        enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
        exit = slideOutVertically(targetOffsetY = { it }) + fadeOut()
    ) {
        LyricsFullPage(
            player = player,
            lyrics = lyrics,
            translations = translations,
            positionMs = player.positionMs,
            smoothPosition = smoothPosition,
            offsetMs = appUi.lyricOffsetMs,
            lyricSource = appUi.lyricSource,
            onSource = { vm.setLyricSource(it) },
            onClose = { lyricsExpanded = false }
        )
    }

    if (showLyricsDialog) {
        AlertDialog(
            onDismissRequest = { showLyricsDialog = false },
            title = { Text("导入歌词") },
            text = {
                Column {
                    Text(
                        "粘贴 LRC 或纯文本歌词，按当前视频保存，下次自动加载。",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = lyricText,
                        onValueChange = { lyricText = it },
                        modifier = Modifier.fillMaxWidth(),
                        minLines = 8,
                        maxLines = 14,
                        placeholder = { Text("[00:12.34] 第一句歌词…", style = MaterialTheme.typography.bodyMedium) }
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    vm.saveLyrics(player.bvid, lyricText)
                    showLyricsDialog = false
                }) { Text("保存") }
            },
            dismissButton = {
                TextButton(onClick = { showLyricsDialog = false }) { Text("取消") }
            }
        )
    }

    if (showSleepDialog) {
        AlertDialog(
            onDismissRequest = { showSleepDialog = false },
            title = { Text("睡眠定时") },
            text = {
                Column {
                    Text(
                        if (appUi.sleepAfterTrack) "当前设置：播完当前歌曲暂停"
                        else if (appUi.sleepRemainingMs > 0)
                            "剩余 ${((appUi.sleepRemainingMs + 59_999) / 60_000)} 分钟"
                        else "到点自动暂停播放",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Spacer(Modifier.height(8.dp))
                    TextButton(onClick = {
                        vm.startSleep(30)
                        showSleepDialog = false
                    }) { Text("30 分钟后暂停") }
                    TextButton(onClick = {
                        vm.startSleep(60)
                        showSleepDialog = false
                    }) { Text("60 分钟后暂停") }
                    TextButton(onClick = {
                        vm.sleepAfterCurrentTrack()
                        showSleepDialog = false
                    }) { Text("播完当前歌曲暂停") }
                    TextButton(onClick = {
                        vm.cancelSleep()
                        showSleepDialog = false
                    }) { Text("取消定时") }
                }
            },
            confirmButton = {
                TextButton(onClick = { showSleepDialog = false }) { Text("关闭") }
            }
        )
    }

    if (showEqSheet) {
        ModalBottomSheet(onDismissRequest = { showEqSheet = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp)
            ) {
                Text("音效", style = MaterialTheme.typography.titleLarge)
                Spacer(Modifier.height(10.dp))
                com.bilimusic.player.player.EqPresets.all.chunked(4).forEach { rowPresets ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        rowPresets.forEach { preset ->
                            GlassFilterChip(
                                selected = appUi.eqPreset == preset.id,
                                onClick = { vm.setEqPreset(preset.id) },
                                text = preset.label
                            )
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                }
                Text(
                    "低音增强 ${appUi.bassBoost / 10}%",
                    style = MaterialTheme.typography.bodyMedium
                )
                Slider(
                    value = appUi.bassBoost.toFloat(),
                    onValueChange = { vm.setBassBoost(it.toInt()) },
                    valueRange = 0f..1000f
                )
                Text(
                    "响度均衡 %.1f dB".format(appUi.loudnessGain / 100f),
                    style = MaterialTheme.typography.bodyMedium
                )
                Slider(
                    value = appUi.loudnessGain.toFloat(),
                    onValueChange = { vm.setLoudnessGain(it.toInt()) },
                    valueRange = 0f..1500f
                )
                Text(
                    "与设置页的音效参数同步",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }

    if (showQueue) {
        ModalBottomSheet(onDismissRequest = { showQueue = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
            ) {
                Text(
                    "播放列表（${player.queue.size}）",
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(vertical = 12.dp)
                )
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 420.dp),
                    contentPadding = PaddingValues(bottom = 24.dp)
                ) {
                    itemsIndexed(player.queue) { index, track ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .padding(horizontal = 8.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "${index + 1}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.width(26.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    track.title,
                                    style = MaterialTheme.typography.bodyLarge,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    color = if (index == player.index) BiliPink else MaterialTheme.colorScheme.onBackground
                                )
                                Text(
                                    track.owner,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            IconButton(onClick = {
                                PlayerController.playByIndex(index)
                                showQueue = false
                            }) {
                                Icon(Icons.Rounded.PlayArrow, contentDescription = "播放")
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun rememberSmoothPosition(
    positionMs: Long,
    isPlaying: Boolean,
    speed: Float
): State<Long> {
    val state = remember { mutableLongStateOf(positionMs) }
    val target by rememberUpdatedState(positionMs)
    val playing by rememberUpdatedState(isPlaying)
    val rate by rememberUpdatedState(speed)
    LaunchedEffect(Unit) {
        var last = 0L
        while (true) {
            withFrameNanos { now ->
                if (last != 0L && playing) {
                    val dt = (now - last) / 1_000_000.0
                    state.longValue += (dt * rate).toLong()
                }
                last = now
                val diff = target - state.longValue
                if (kotlin.math.abs(diff) > 1500) {
                    state.longValue = target
                } else if (kotlin.math.abs(diff) > 120) {
                    state.longValue += (diff * 0.05).toLong()
                }
            }
        }
    }
    return state
}

@Composable
private fun KaraokeLine(
    text: String,
    words: List<com.bilimusic.player.model.LyricWord>,
    startMs: Long,
    endMs: Long,
    smoothPosition: State<Long>,
    offsetMs: Int,
    active: Boolean,
    primary: Color,
    dimColor: Color,
    style: androidx.compose.ui.text.TextStyle,
    translation: String?
) {
    val fraction = remember { mutableFloatStateOf(0f) }
    if (active) {
        LaunchedEffect(startMs, endMs) {
            while (true) {
                withFrameNanos {
                    val position = smoothPosition.value + offsetMs
                    val chars = com.bilimusic.player.util.Karaoke.charCount(text, words, position)
                    fraction.floatValue = if (chars >= 0 && text.isNotEmpty()) {
                        chars.toFloat() / text.length
                    } else {
                        ((position - startMs).toFloat() /
                            (endMs - startMs).coerceAtLeast(1)).coerceIn(0f, 1f)
                    }
                }
            }
        }
    } else {
        LaunchedEffect(active) {
            if (!active) fraction.floatValue = 0f
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = if (active) 7.dp else 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box {
            Text(
                text = text,
                style = style,
                color = if (active) primary.copy(alpha = 0.30f) else dimColor,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
            if (active) {
                Text(
                    text = text,
                    style = style,
                    color = primary,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .drawWithContent {
                            clipRect(right = size.width * fraction.floatValue) {
                                this@drawWithContent.drawContent()
                            }
                        }
                )
            }
        }
        if (active && !translation.isNullOrBlank() && translation != text) {
            Text(
                text = translation,
                style = MaterialTheme.typography.labelSmall,
                color = Color.White.copy(alpha = 0.55f),
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
private fun LyricsFullPage(
    player: PlayerUiState,
    lyrics: List<LyricLine>,
    translations: List<LyricLine>,
    positionMs: Long,
    smoothPosition: State<Long>,
    offsetMs: Int,
    lyricSource: com.bilimusic.player.model.LyricSource,
    onSource: (com.bilimusic.player.model.LyricSource) -> Unit,
    onClose: () -> Unit
) {
    val adjusted = positionMs + offsetMs
    val active = lyrics.indexOfLast { it.timeMs <= adjusted }.coerceAtLeast(0)
    val listState = rememberLazyListState()
    LaunchedEffect(active) {
        if (lyrics.isNotEmpty()) listState.animateScrollToItem((active - 1).coerceAtLeast(0))
    }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xF20D1124))
            .pointerInput(Unit) {
                var total = 0f
                detectVerticalDragGestures(
                    onDragStart = { total = 0f },
                    onVerticalDrag = { _, delta -> total += delta },
                    onDragEnd = { if (total > 90.dp.toPx()) onClose() }
                )
            }
    ) {
        AsyncImage(
            model = player.artwork,
            contentDescription = null,
            modifier = Modifier.fillMaxSize().blur(70.dp),
            contentScale = ContentScale.Crop
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(Color.Black.copy(alpha = 0.55f), Color(0xF20D1124))
                    )
                )
        )
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                AsyncImage(
                    model = player.artwork,
                    contentDescription = null,
                    modifier = Modifier
                        .size(54.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color.White.copy(alpha = 0.08f)),
                    contentScale = ContentScale.Crop
                )
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        player.title.ifBlank { "未在播放" },
                        style = MaterialTheme.typography.bodyLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        player.artist,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                }
                Text(
                    "收起",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.clickable { onClose() }
                )
            }
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                com.bilimusic.player.model.LyricSource.entries.forEach { source ->
                    GlassFilterChip(
                        selected = lyricSource == source,
                        onClick = { onSource(source) },
                        text = source.label
                    )
                }
            }
            Spacer(Modifier.height(4.dp))
            val windowStart = (active - 2).coerceAtLeast(0)
            val windowEnd = (active + 3).coerceAtMost(lyrics.size)
            Box(
                modifier = Modifier.fillMaxWidth().weight(1f),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(20.dp)
                ) {
                    for (index in windowStart until windowEnd) {
                        val line = lyrics[index]
                        val isActive = index == active
                        val nextTime = lyrics.getOrNull(index + 1)?.timeMs
                            ?: (line.timeMs + 6_000)
                        KaraokeLine(
                            text = line.text,
                            words = line.words,
                            startMs = line.timeMs,
                            endMs = nextTime,
                            smoothPosition = smoothPosition,
                            offsetMs = offsetMs,
                            active = isActive,
                            primary = MaterialTheme.colorScheme.primary,
                            dimColor = Color.White.copy(alpha = 0.35f),
                            style = if (isActive) {
                                MaterialTheme.typography.headlineMedium.copy(fontSize = 30.sp)
                            } else {
                                MaterialTheme.typography.titleMedium.copy(fontSize = 20.sp)
                            },
                            translation = translations.getOrNull(index)?.text
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LyricsView(
    lines: List<LyricLine>,
    translations: List<LyricLine>,
    positionMs: Long,
    smoothPosition: State<Long>,
    offsetMs: Int,
    loading: Boolean
) {
    val adjusted = positionMs + offsetMs
    when {
        loading && lines.isEmpty() -> Box(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 110.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                "歌词加载中…",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        lines.isEmpty() -> Box(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 110.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                "暂无歌词（该视频没有字幕）",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        else -> {
            val active = lines.indexOfLast { it.timeMs <= adjusted }.coerceAtLeast(0)
            val listState = rememberLazyListState()
            LaunchedEffect(active) {
                listState.animateScrollToItem((active - 2).coerceAtLeast(0))
            }
            val primary = MaterialTheme.colorScheme.primary
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 120.dp, max = 220.dp),
                contentPadding = PaddingValues(vertical = 30.dp)
            ) {
                itemsIndexed(lines) { index, line ->
                    val isActive = index == active
                    val nextTime = lines.getOrNull(index + 1)?.timeMs ?: (line.timeMs + 6_000)
                    KaraokeLine(
                        text = line.text,
                        words = line.words,
                        startMs = line.timeMs,
                        endMs = nextTime,
                        smoothPosition = smoothPosition,
                        offsetMs = offsetMs,
                        active = isActive,
                        primary = primary,
                        dimColor = Color.White.copy(alpha = 0.45f),
                        style = if (isActive) MaterialTheme.typography.titleMedium
                        else MaterialTheme.typography.bodyMedium,
                        translation = translations.getOrNull(index)?.text
                    )
                }
            }
        }
    }
}

private fun formatMs(ms: Long): String {
    if (ms <= 0) return "0:00"
    val totalSeconds = ms / 1000
    return "%d:%02d".format(totalSeconds / 60, totalSeconds % 60)
}
