package com.bilimusic.player.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.bilimusic.player.ServiceLocator
import com.bilimusic.player.data.BiliRepository
import com.bilimusic.player.data.Settings
import com.bilimusic.player.model.AudioQuality
import com.bilimusic.player.model.HomeData
import com.bilimusic.player.model.LyricLine
import com.bilimusic.player.model.PlayMode
import com.bilimusic.player.model.PlaylistRef
import com.bilimusic.player.model.SavedCollection
import com.bilimusic.player.model.Track
import com.bilimusic.player.player.PlayerController
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class HomeUiState(
    val loading: Boolean = true,
    val data: HomeData = HomeData(),
    val error: String? = null,
)

data class SearchUiState(
    val query: String = "",
    val loading: Boolean = false,
    val results: List<Track> = emptyList(),
    val error: String? = null,
)

data class LibraryUiState(
    val favorites: List<Track> = emptyList(),
    val playlists: List<PlaylistRef> = emptyList(),
    val collections: List<SavedCollection> = emptyList(),
)

data class CollectionUiState(
    val listId: String = "",
    val title: String = "",
    val loading: Boolean = true,
    val tracks: List<Track> = emptyList(),
    val error: String? = null,
)

data class AppUiState(
    val screen: Screen = Screen.Home,
    val homeTab: Int = 0,
    val stack: List<Screen> = listOf(Screen.Home),
    val home: HomeUiState = HomeUiState(),
    val search: SearchUiState = SearchUiState(),
    val library: LibraryUiState = LibraryUiState(),
    val collection: CollectionUiState = CollectionUiState(),
    val favoriteBvids: Set<String> = emptySet(),
    val profile: com.bilimusic.player.model.UserProfile? = null,
    val themeId: String = "purple",
    val bgSource: com.bilimusic.player.model.BackgroundSource =
        com.bilimusic.player.model.BackgroundSource.BING,
    val coverSource: com.bilimusic.player.model.CoverSource =
        com.bilimusic.player.model.CoverSource.BILI,
    val muYunLyrics: Boolean = true,
    val aiEnabled: Boolean = true,
    val floatingLyrics: Boolean = false,
    val speed: Float = 1f,
    val introSkipSec: Int = 0,
    val lyricOffsetMs: Int = 0,
    val lyricTranslation: Boolean = false,
    val sleepRemainingMs: Long = 0L,
    val sleepAfterTrack: Boolean = false,
    val update: com.bilimusic.player.net.GitHubRelease? = null,
    val btAutoPlay: Boolean = true,
    val autoCheckUpdate: Boolean = true,
    val ghProxy: Boolean = true,
    val lyricSource: com.bilimusic.player.model.LyricSource =
        com.bilimusic.player.model.LyricSource.AUTO,
    val bassBoost: Int = 0,
    val loudnessGain: Int = 0,
    val eqPreset: String = "flat",
    val bgPath: String? = null,
    val bgBlur: Int = 18,
    val bgDim: Int = 35,
    val quote: String = "",
    val quoteFrom: String = "",
    val searchHistory: List<String> = emptyList(),
    val toast: String? = null,
    val importing: Boolean = false,
    val lyrics: List<LyricLine> = emptyList(),
    val lyricsLoading: Boolean = false,
    val lyricsFor: String = "",
)

class AppViewModel : ViewModel() {

    private companion object {
        const val APK_MIME = "application/vnd.android.package-archive"
    }

    private val repo: BiliRepository = ServiceLocator.repo
    private val settings: Settings = ServiceLocator.settings

    private var lastPlayerCoverKey: String = ""

    private val _ui = MutableStateFlow(
        AppUiState(
            profile = settings.loadProfile(),
            themeId = settings.themeId,
            bgSource = settings.backgroundSource,
            coverSource = settings.coverSource,
            muYunLyrics = settings.muYunLyrics,
            aiEnabled = settings.aiEnabled,
            floatingLyrics = settings.floatingLyrics,
            speed = settings.playSpeed,
            introSkipSec = settings.introSkipSec,
            lyricOffsetMs = settings.lyricOffsetMs,
            lyricTranslation = settings.lyricTranslation,
            btAutoPlay = settings.btAutoPlay,
            autoCheckUpdate = settings.autoCheckUpdate,
            ghProxy = settings.ghProxy,
            lyricSource = settings.lyricSource,
            bassBoost = settings.bassBoost,
            loudnessGain = settings.loudnessGainMb,
            eqPreset = settings.eqPreset,
            bgBlur = settings.backgroundBlur,
            bgDim = settings.backgroundDim,
            quote = settings.lastQuote,
            quoteFrom = settings.lastQuoteFrom
        )
    )
    val ui: StateFlow<AppUiState> = _ui.asStateFlow()

    init {
        com.bilimusic.player.ui.theme.ThemeController.select(settings.themeId)
        refreshHome()
        refreshLibrary()
        com.bilimusic.player.util.Diag.log(
            "vm init hasCookie=${settings.hasCookie()} cachedProfile=${_ui.value.profile?.name}"
        )
        if (settings.hasCookie()) refreshProfile()
        if (settings.coverCacheVersion < 2) {
            viewModelScope.launch(Dispatchers.IO) {
                repo.clearCoverCache()
                withContext(Dispatchers.Main) { settings.coverCacheVersion = 2 }
                com.bilimusic.player.util.Diag.log("cover cache cleared for v2")
            }
        }
        resolveWallpaper()
        refreshQuote()
        reloadHistory()
        if (settings.autoCheckUpdate) {
            viewModelScope.launch { checkUpdate(manual = false) }
        }
        if (settings.floatingLyrics && hasOverlayPermission()) {
            startFloatingLyrics()
        }
        // 播放曲目变化就加载歌词，保证悬浮窗在不打开播放页时也有内容
        viewModelScope.launch {
            PlayerController.state.collect { player ->
                if (player.hasMedia && player.bvid.isNotBlank()) {
                    loadLyrics(player.bvid, player.cid, player.title, player.artist)
                    val coverKey = if (player.cid != 0L) "${player.bvid}#${player.cid}" else player.bvid
                    if (coverKey != lastPlayerCoverKey) {
                        lastPlayerCoverKey = coverKey
                        val track = PlayerController.currentTrack()
                        if (track != null) {
                            launch {
                                val covers = runCatching { repo.enrichCovers(listOf(track)) }
                                    .getOrDefault(emptyMap())
                                if (covers.isNotEmpty()) {
                                    PlayerController.syncArtworkForCurrent(covers)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // ------------------------------------------------------------ 悬浮窗歌词

    fun hasOverlayPermission(): Boolean =
        android.provider.Settings.canDrawOverlays(ServiceLocator.context)

    fun setFloatingLyrics(enabled: Boolean) {
        settings.floatingLyrics = enabled
        _ui.update { it.copy(floatingLyrics = enabled) }
        if (!enabled) {
            stopFloatingLyrics()
            toast("已关闭悬浮歌词")
            return
        }
        if (!hasOverlayPermission()) {
            settings.floatingLyrics = false
            _ui.update { it.copy(floatingLyrics = false) }
            toast("请先授予悬浮窗权限")
            return
        }
        startFloatingLyrics()
        toast("悬浮歌词已开启")
    }

    private fun startFloatingLyrics() {
        runCatching {
            androidx.core.content.ContextCompat.startForegroundService(
                ServiceLocator.context,
                android.content.Intent(
                    ServiceLocator.context,
                    com.bilimusic.player.player.LyricOverlayService::class.java
                )
            )
        }
    }

    private fun stopFloatingLyrics() {
        runCatching {
            ServiceLocator.context.stopService(
                android.content.Intent(
                    ServiceLocator.context,
                    com.bilimusic.player.player.LyricOverlayService::class.java
                )
            )
        }
    }

    // ------------------------------------------------------------ 播放参数 / 睡眠定时

    fun setPlaySpeed(value: Float) {
        settings.playSpeed = value
        _ui.update { it.copy(speed = settings.playSpeed) }
        PlayerController.setSpeed(settings.playSpeed)
    }

    fun setIntroSkip(seconds: Int) {
        settings.introSkipSec = seconds
        _ui.update { it.copy(introSkipSec = settings.introSkipSec) }
    }

    fun setLyricOffset(ms: Int) {
        settings.lyricOffsetMs = ms
        _ui.update { it.copy(lyricOffsetMs = settings.lyricOffsetMs) }
    }

    fun adjustLyricOffset(delta: Int) {
        setLyricOffset(settings.lyricOffsetMs + delta)
    }

    fun setLyricTranslation(enabled: Boolean) {
        settings.lyricTranslation = enabled
        _ui.update { it.copy(lyricTranslation = enabled) }
        if (!enabled) {
            com.bilimusic.player.player.LyricsStore.updateTranslations(emptyList())
        } else {
            translateCurrentLyrics()
        }
    }

    private fun translateCurrentLyrics() {
        val lines = com.bilimusic.player.player.LyricsStore.lines.value
        val track = PlayerController.currentTrack() ?: return
        if (lines.isEmpty()) return
        viewModelScope.launch {
            val translated = runCatching { repo.translateLyrics(track, lines) }.getOrDefault(emptyList())
            if (translated.isNotEmpty()) {
                com.bilimusic.player.player.LyricsStore.updateTranslations(translated)
            }
        }
    }

    private var sleepJob: kotlinx.coroutines.Job? = null

    fun startSleep(minutes: Int) {
        sleepJob?.cancel()
        PlayerController.stopAfterCurrent = false
        val total = minutes * 60_000L
        val endAt = System.currentTimeMillis() + total
        _ui.update { it.copy(sleepRemainingMs = total, sleepAfterTrack = false) }
        sleepJob = viewModelScope.launch {
            while (true) {
                val left = endAt - System.currentTimeMillis()
                _ui.update { it.copy(sleepRemainingMs = left.coerceAtLeast(0)) }
                if (left <= 0) {
                    PlayerController.pause()
                    _ui.update { it.copy(sleepRemainingMs = 0, sleepAfterTrack = false) }
                    break
                }
                delay(1000)
            }
        }
        toast("将在 $minutes 分钟后暂停")
    }

    fun sleepAfterCurrentTrack() {
        sleepJob?.cancel()
        PlayerController.stopAfterCurrent = true
        _ui.update { it.copy(sleepAfterTrack = true, sleepRemainingMs = 0) }
        toast("当前歌曲播完后暂停")
    }

    fun cancelSleep() {
        sleepJob?.cancel()
        sleepJob = null
        PlayerController.stopAfterCurrent = false
        _ui.update { it.copy(sleepRemainingMs = 0, sleepAfterTrack = false) }
        toast("已取消定时")
    }

    // ------------------------------------------------------------ 版本更新 / 蓝牙设置

    fun setBtAutoPlay(enabled: Boolean) {
        settings.btAutoPlay = enabled
        _ui.update { it.copy(btAutoPlay = enabled) }
        toast(if (enabled) "蓝牙连接后自动播放已开启" else "蓝牙连接后自动播放已关闭")
    }

    fun setAutoCheckUpdate(enabled: Boolean) {
        settings.autoCheckUpdate = enabled
        _ui.update { it.copy(autoCheckUpdate = enabled) }
    }

    fun setGhProxy(enabled: Boolean) {
        settings.ghProxy = enabled
        _ui.update { it.copy(ghProxy = enabled) }
        toast(if (enabled) "已开启 gh-proxy 加速" else "已关闭 gh-proxy 加速")
    }

    fun setLyricSource(source: com.bilimusic.player.model.LyricSource) {
        settings.lyricSource = source
        _ui.update { it.copy(lyricSource = source, lyricsFor = "") }
        val player = PlayerController.state.value
        if (player.hasMedia && player.bvid.isNotBlank()) {
            loadLyrics(player.bvid, player.cid, player.title, player.artist)
        }
    }

    fun setEqPreset(id: String) {
        val preset = com.bilimusic.player.player.EqPresets.byId(id)
        settings.eqPreset = id
        settings.bassBoost = preset.bass
        settings.loudnessGainMb = preset.loudness
        _ui.update {
            it.copy(
                eqPreset = id,
                bassBoost = preset.bass,
                loudnessGain = preset.loudness
            )
        }
        com.bilimusic.player.player.AudioEffects.applyPreset(id)
        toast("音效：${preset.label}")
    }

    fun setBassBoost(value: Int) {
        settings.bassBoost = value
        settings.eqPreset = "custom"
        _ui.update { it.copy(bassBoost = settings.bassBoost, eqPreset = "custom") }
        com.bilimusic.player.player.AudioEffects.update()
    }

    fun setLoudnessGain(value: Int) {
        settings.loudnessGainMb = value
        settings.eqPreset = "custom"
        _ui.update { it.copy(loudnessGain = settings.loudnessGainMb, eqPreset = "custom") }
        com.bilimusic.player.player.AudioEffects.update()
    }

    fun appVersion(): String = currentVersion()

    fun checkUpdate(manual: Boolean) {
        viewModelScope.launch {
            val release = com.bilimusic.player.net.UpdateChecker.latest(settings.ghProxy)
            if (release == null) {
                if (manual) toast("检查更新失败，请检查网络")
                return@launch
            }
            if (isNewerVersion(release.version, currentVersion())) {
                _ui.update { it.copy(update = release) }
            } else if (manual) {
                toast("已是最新版本 ${currentVersion()}")
            }
        }
    }

    fun dismissUpdate() {
        _ui.update { it.copy(update = null) }
    }

    fun openUrl(url: String) {
        if (url.isBlank()) return
        runCatching {
            ServiceLocator.context.startActivity(
                android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(url))
                    .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
    }

    fun downloadAndInstallUpdate() {
        val update = _ui.value.update ?: return
        if (update.apkUrl.isBlank()) {
            openUrl(update.pageUrl)
            return
        }
        val context = ServiceLocator.context
        if (android.os.Build.VERSION.SDK_INT >= 26 &&
            !context.packageManager.canRequestPackageInstalls()
        ) {
            toast("请允许「安装未知来源应用」后重试")
            runCatching {
                context.startActivity(
                    android.content.Intent(
                        android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                        android.net.Uri.parse("package:${context.packageName}")
                    ).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            }
            return
        }
        val fileName = "BiliMusicPlayer-${update.version}.apk"
        val downloadUrl = if (settings.ghProxy) {
            "https://gh-proxy.com/${update.apkUrl}"
        } else {
            update.apkUrl
        }
        val request = android.app.DownloadManager.Request(android.net.Uri.parse(downloadUrl))
            .setTitle("BiliMusicPlayer ${update.version}")
            .setMimeType(APK_MIME)
            .setNotificationVisibility(
                android.app.DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED
            )
            .setDestinationInExternalFilesDir(
                context,
                android.os.Environment.DIRECTORY_DOWNLOADS,
                fileName
            )
        val manager = context.getSystemService(android.app.DownloadManager::class.java) ?: return
        val id = manager.enqueue(request)
        toast("开始下载 ${update.version}…")
        registerDownloadReceiver(id, fileName)
    }

    private var downloadReceiver: android.content.BroadcastReceiver? = null

    private fun registerDownloadReceiver(id: Long, fileName: String) {
        val context = ServiceLocator.context
        val receiver = object : android.content.BroadcastReceiver() {
            override fun onReceive(ctx: android.content.Context?, intent: android.content.Intent?) {
                if (intent?.getLongExtra(android.app.DownloadManager.EXTRA_DOWNLOAD_ID, -1L) != id) {
                    return
                }
                runCatching { context.unregisterReceiver(this) }
                downloadReceiver = null
                val file = java.io.File(
                    context.getExternalFilesDir(android.os.Environment.DIRECTORY_DOWNLOADS),
                    fileName
                )
                if (!file.exists()) {
                    toast("安装包下载失败")
                    return
                }
                runCatching {
                    val uri = androidx.core.content.FileProvider.getUriForFile(
                        context, "${context.packageName}.fileprovider", file
                    )
                    context.startActivity(
                        android.content.Intent(android.content.Intent.ACTION_VIEW)
                            .setDataAndType(uri, APK_MIME)
                            .addFlags(
                                android.content.Intent.FLAG_ACTIVITY_NEW_TASK or
                                    android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION
                            )
                    )
                }.onFailure { toast("无法启动安装器") }
            }
        }
        downloadReceiver = receiver
        androidx.core.content.ContextCompat.registerReceiver(
            context,
            receiver,
            android.content.IntentFilter(android.app.DownloadManager.ACTION_DOWNLOAD_COMPLETE),
            androidx.core.content.ContextCompat.RECEIVER_EXPORTED
        )
    }

    private fun currentVersion(): String =
        runCatching {
            @Suppress("DEPRECATION")
            ServiceLocator.context.packageManager
                .getPackageInfo(ServiceLocator.context.packageName, 0).versionName
        }.getOrNull().orEmpty()

    private fun isNewerVersion(latest: String, current: String): Boolean {
        val a = latest.split('.').map { it.toIntOrNull() ?: 0 }
        val b = current.split('.').map { it.toIntOrNull() ?: 0 }
        val size = maxOf(a.size, b.size)
        for (i in 0 until size) {
            val x = a.getOrElse(i) { 0 }
            val y = b.getOrElse(i) { 0 }
            if (x != y) return x > y
        }
        return false
    }

    // ------------------------------------------------------------ 外观 / 背景

    fun setTheme(id: String) {
        settings.themeId = id
        com.bilimusic.player.ui.theme.ThemeController.select(id)
        _ui.update { it.copy(themeId = id) }
    }

    fun setBackgroundSource(source: com.bilimusic.player.model.BackgroundSource) {
        settings.backgroundSource = source
        _ui.update { it.copy(bgSource = source) }
        resolveWallpaper()
        if (source == com.bilimusic.player.model.BackgroundSource.LOCAL && settings.localBackgroundPath.isBlank()) {
            toast("请先选择一张本地图片")
        }
    }

    fun setBackgroundBlur(value: Int) {
        settings.backgroundBlur = value
        _ui.update { it.copy(bgBlur = settings.backgroundBlur) }
    }

    fun setBackgroundDim(value: Int) {
        settings.backgroundDim = value
        _ui.update { it.copy(bgDim = settings.backgroundDim) }
    }

    fun refreshWallpaper() {
        resolveWallpaper(force = true)
    }

    private fun resolveWallpaper(force: Boolean = false) {
        val source = settings.backgroundSource
        when (source) {
            com.bilimusic.player.model.BackgroundSource.GRADIENT -> {
                _ui.update { it.copy(bgPath = null) }
            }

            com.bilimusic.player.model.BackgroundSource.LOCAL -> {
                val path = settings.localBackgroundPath
                val exists = path.isNotBlank() && java.io.File(path).exists()
                _ui.update { it.copy(bgPath = if (exists) path else null) }
            }

            com.bilimusic.player.model.BackgroundSource.BING,
            com.bilimusic.player.model.BackgroundSource.ALCY -> {
                viewModelScope.launch(Dispatchers.IO) {
                    val dir = ServiceLocator.context.filesDir
                    val isBing = source == com.bilimusic.player.model.BackgroundSource.BING
                    val prefix = if (isBing) "bg_bing" else "bg_alcy"
                    val existing = dir.listFiles { file -> file.isFile && file.name.startsWith(prefix) }
                        .orEmpty()
                    val current = existing.maxByOrNull { it.lastModified() }
                    val today = java.text.SimpleDateFormat("yyyyMMdd", java.util.Locale.US)
                        .format(java.util.Date())
                    val currentIsToday = current != null &&
                        today == java.text.SimpleDateFormat("yyyyMMdd", java.util.Locale.US)
                            .format(java.util.Date(current.lastModified()))
                    val fresh = current != null && current.length() > 1024 && !force &&
                        (!isBing || currentIsToday)

                    if (fresh) {
                        withContext(Dispatchers.Main) {
                            _ui.update { it.copy(bgPath = current.absolutePath) }
                        }
                        return@launch
                    }

                    val url = if (isBing)
                        com.bilimusic.player.net.ExtraApi.bingImageUrl()
                    else com.bilimusic.player.net.ExtraApi.alcyImageUrl()
                    val dest = java.io.File(dir, "${prefix}_${System.currentTimeMillis()}.img")
                    val ok = url != null && com.bilimusic.player.net.ExtraApi.download(url, dest)
                    if (ok) {
                        existing.filter { it != dest }.forEach { runCatching { it.delete() } }
                        withContext(Dispatchers.Main) {
                            _ui.update { it.copy(bgPath = dest.absolutePath) }
                            toast("背景已更新")
                        }
                    } else {
                        runCatching { dest.delete() }
                        val fallback = current?.absolutePath
                        withContext(Dispatchers.Main) {
                            if (fallback != null) {
                                _ui.update { it.copy(bgPath = fallback) }
                                toast("换图失败，请检查网络")
                            } else {
                                _ui.update { it.copy(bgPath = null) }
                                toast("背景图获取失败")
                            }
                        }
                    }
                }
            }
        }
    }

    fun pickLocalBackground(uri: android.net.Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            val dir = ServiceLocator.context.filesDir
            val dest = java.io.File(dir, "bg_local_${System.currentTimeMillis()}.img")
            val ok = runCatching {
                ServiceLocator.context.contentResolver.openInputStream(uri)?.use { input ->
                    dest.outputStream().use { output -> input.copyTo(output) }
                }
                dest.length() > 1024
            }.getOrDefault(false)
            withContext(Dispatchers.Main) {
                if (ok) {
                    val old = settings.localBackgroundPath
                    if (old.isNotBlank() && old != dest.absolutePath) {
                        runCatching { java.io.File(old).delete() }
                    }
                    settings.localBackgroundPath = dest.absolutePath
                    settings.backgroundSource = com.bilimusic.player.model.BackgroundSource.LOCAL
                    _ui.update { it.copy(bgPath = dest.absolutePath, bgSource = com.bilimusic.player.model.BackgroundSource.LOCAL) }
                    toast("背景已更新")
                } else {
                    toast("图片读取失败")
                }
            }
        }
    }

    // ------------------------------------------------------------ 一言

    fun refreshQuote() {
        viewModelScope.launch {
            val quote = runCatching { com.bilimusic.player.net.ExtraApi.hitokoto() }.getOrNull()
            if (quote != null) {
                settings.lastQuote = quote.first
                settings.lastQuoteFrom = quote.second
                _ui.update { it.copy(quote = quote.first, quoteFrom = quote.second) }
            } else {
                _ui.update {
                    it.copy(quote = settings.lastQuote, quoteFrom = settings.lastQuoteFrom)
                }
            }
        }
    }

    // ------------------------------------------------------------ 搜索历史

    private fun reloadHistory() {
        viewModelScope.launch(Dispatchers.IO) {
            val list = repo.searches()
            withContext(Dispatchers.Main) {
                _ui.update { it.copy(searchHistory = list) }
            }
        }
    }

    fun deleteHistory(query: String) {
        viewModelScope.launch(Dispatchers.IO) {
            repo.deleteSearch(query)
            val list = repo.searches()
            withContext(Dispatchers.Main) { _ui.update { it.copy(searchHistory = list) } }
        }
    }

    fun clearHistory() {
        viewModelScope.launch(Dispatchers.IO) {
            repo.clearSearches()
            withContext(Dispatchers.Main) { _ui.update { it.copy(searchHistory = emptyList()) } }
        }
    }

    fun refreshProfile() {
        com.bilimusic.player.util.Diag.log("refreshProfile start")
        viewModelScope.launch {
            runCatching { repo.profile() }
                .onSuccess { profile ->
                    com.bilimusic.player.util.Diag.log("refreshProfile ok name=${profile.name} mid=${profile.mid}")
                    settings.saveProfile(profile)
                    _ui.update { it.copy(profile = profile) }
                    com.bilimusic.player.util.Diag.log("refreshProfile state=${_ui.value.profile?.name}")
                }
                .onFailure { com.bilimusic.player.util.Diag.error("refreshProfile", it) }
        }
    }

    fun logout() {
        settings.cookie = ""
        settings.clearProfile()
        _ui.update { it.copy(profile = null) }
        toast("已退出登录")
    }

    // ------------------------------------------------------------ 导航

    fun setHomeTab(tab: Int) {
        _ui.update { it.copy(homeTab = tab) }
    }

    fun navigate(screen: Screen) {
        _ui.update { state ->
            if (state.screen == screen) state
            else state.copy(screen = screen, stack = state.stack + screen)
        }
    }

    fun switchTab(screen: Screen) {
        _ui.update { it.copy(screen = screen, stack = listOf(screen)) }
        if (screen == Screen.Library) refreshLibrary()
    }

    fun back(): Boolean {
        val stack = _ui.value.stack
        if (stack.size <= 1) return false
        val newStack = stack.dropLast(1)
        _ui.update { it.copy(stack = newStack, screen = newStack.last()) }
        return true
    }

    // ------------------------------------------------------------ 首页

    fun refreshHome() {
        viewModelScope.launch {
            _ui.update { it.copy(home = it.home.copy(loading = true, error = null)) }
            runCatching { repo.home() }
                .onSuccess { data ->
                    _ui.update { it.copy(home = HomeUiState(loading = false, data = data)) }
                    enrichCovers(data.hot) { covers ->
                        _ui.update { state ->
                            state.copy(
                                home = state.home.copy(
                                    data = state.home.data.copy(
                                        hot = withCovers(state.home.data.hot, covers),
                                        recent = withCovers(state.home.data.recent, covers)
                                    )
                                )
                            )
                        }
                    }
                }
                .onFailure { e ->
                    _ui.update {
                        it.copy(home = it.home.copy(loading = false, error = e.message ?: "加载失败"))
                    }
                }
        }
    }

    // ------------------------------------------------------------ 搜索

    fun search(query: String) {
        val q = query.trim()
        if (q.isEmpty()) return
        _ui.update { it.copy(search = it.search.copy(query = q, loading = true, error = null)) }
        viewModelScope.launch(Dispatchers.IO) {
            repo.saveSearch(q)
            val list = repo.searches()
            withContext(Dispatchers.Main) { _ui.update { it.copy(searchHistory = list) } }
        }
        viewModelScope.launch {
            runCatching { repo.search(q) }
                .onSuccess { tracks ->
                    _ui.update {
                        it.copy(search = SearchUiState(query = q, loading = false, results = tracks))
                    }
                    enrichCovers(tracks) { covers ->
                        _ui.update { state ->
                            state.copy(
                                search = state.search.copy(
                                    results = withCovers(state.search.results, covers)
                                )
                            )
                        }
                    }
                }
                .onFailure { e ->
                    _ui.update {
                        it.copy(
                            search = SearchUiState(
                                query = q,
                                loading = false,
                                error = e.message ?: "搜索失败"
                            )
                        )
                    }
                }
        }
    }

    fun updateSearchQuery(text: String) {
        _ui.update { it.copy(search = it.search.copy(query = text)) }
    }

    // ------------------------------------------------------------ 列表

    fun openList(listId: String, title: String) {
        navigate(Screen.Collection(listId, title))
        loadList(listId, title)
    }

    private fun loadList(listId: String, title: String) {
        _ui.update {
            it.copy(collection = CollectionUiState(listId = listId, title = title, loading = true))
        }
        viewModelScope.launch {
            runCatching { repo.loadList(listId) }
                .onSuccess { tracks ->
                    _ui.update {
                        it.copy(
                            collection = CollectionUiState(
                                listId = listId,
                                title = title,
                                loading = false,
                                tracks = tracks
                            )
                        )
                    }
                    enrichCovers(tracks) { covers ->
                        _ui.update { state ->
                            state.copy(
                                collection = state.collection.copy(
                                    tracks = withCovers(state.collection.tracks, covers)
                                )
                            )
                        }
                    }
                }
                .onFailure { e ->
                    _ui.update {
                        it.copy(
                            collection = CollectionUiState(
                                listId = listId,
                                title = title,
                                loading = false,
                                error = e.message ?: "加载失败"
                            )
                        )
                    }
                }
        }
    }

    fun retryCollection() {
        val c = _ui.value.collection
        loadList(c.listId, c.title)
    }

    fun playCollection(index: Int) {
        val collection = _ui.value.collection
        collection.tracks.getOrNull(index)?.let { selected ->
            settings.lastPlayListId = collection.listId
            settings.lastPlayListTitle = collection.title
            settings.lastPlayIndex = index
            settings.lastPlayTrackTitle = selected.title
            settings.lastPlayPositionMs = runCatching { repo.progress(selected) }.getOrDefault(0L)
        }
        if (collection.listId == "favorites") {
            viewModelScope.launch {
                val expanded = mutableListOf<Track>()
                var start = 0
                collection.tracks.forEachIndexed { i, favorite ->
                    val pages = runCatching { repo.videoPages(favorite.bvid) }
                        .getOrDefault(emptyList())
                    val items = if (pages.size > 1) pages else listOf(favorite)
                    if (i == index) {
                        val offset = if (pages.size > 1) {
                            pages.indexOfFirst { it.cid == favorite.cid }.coerceAtLeast(0)
                        } else {
                            0
                        }
                        start = expanded.size + offset
                    }
                    expanded += items
                }
                playQueue(expanded, start)
            }
            return
        }
        val track = collection.tracks.getOrNull(index) ?: return
        // 收藏/歌单里存的是单个分P时，自动展开整个分P合集作为队列
        if (track.cid != 0L && !collection.listId.startsWith("video:")) {
            viewModelScope.launch {
                val pages = runCatching { repo.videoPages(track.bvid) }.getOrDefault(emptyList())
                if (pages.size > 1) {
                    val start = pages.indexOfFirst { it.cid == track.cid }.coerceAtLeast(0)
                    playQueue(pages, start)
                } else {
                    playQueue(collection.tracks, index)
                }
            }
            return
        }
        playQueue(collection.tracks, index)
    }

    fun playQueue(tracks: List<Track>, index: Int) {
        if (tracks.isEmpty()) return
        val track = tracks.getOrNull(index) ?: return
        viewModelScope.launch {
            val mode = settings.playMode
            if (mode == PlayMode.VIDEO && !settings.hasCookie()) {
                toast("MV 模式建议先填写 Cookie，否则清晰度受限")
            }
            PlayerController.play(tracks, index, mode, settings.quality)
            withContext(Dispatchers.IO) { repo.addHistory(track) }
        }
    }

    /** 点开一条视频：已经是具体分 P（cid 已知）就直接播；搜索结果的视频才展开分 P */
    fun openVideoOrPlay(tracks: List<Track>, index: Int) {
        val track = tracks.getOrNull(index) ?: return
        if (track.cid != 0L) {
            // 单条分P（最近播放/收藏）也展开整个合集，避免只播一首
            if (tracks.size == 1) {
                viewModelScope.launch {
                    val pages = runCatching { repo.videoPages(track.bvid) }.getOrDefault(emptyList())
                    if (pages.size > 1) {
                        val start = pages.indexOfFirst { it.cid == track.cid }.coerceAtLeast(0)
                        playQueue(pages, start)
                    } else {
                        playQueue(tracks, index)
                    }
                }
            } else {
                playQueue(tracks, index)
            }
            return
        }
        viewModelScope.launch {
            val pages = runCatching { repo.videoPages(track.bvid) }.getOrDefault(emptyList())
            if (pages.size > 1) {
                openList("video:${track.bvid}", track.title)
            } else {
                playQueue(tracks, index)
            }
        }
    }

    // ------------------------------------------------------------ 歌词

    fun saveLyrics(bvid: String, text: String) {
        if (bvid.isBlank()) return
        if (text.isBlank()) {
            toast("歌词内容为空")
            return
        }
        viewModelScope.launch(Dispatchers.IO) {
            repo.saveLyrics(bvid, text.trim())
            withContext(Dispatchers.Main) {
                _ui.update { it.copy(lyricsFor = "") }
                val current = PlayerController.state.value
                if (current.bvid == bvid) loadLyrics(bvid, current.cid, current.title, current.artist)
                toast("歌词已保存")
            }
        }
    }

    fun loadLyrics(bvid: String, cid: Long, title: String = "", artist: String = "") {
        com.bilimusic.player.util.Diag.log(
            "loadLyrics bvid=$bvid cid=$cid title=${title.take(30)} currentFor=${_ui.value.lyricsFor}"
        )
        if (bvid.isBlank()) return
        val key = if (cid != 0L) "$bvid#$cid" else bvid
        if (key == _ui.value.lyricsFor) return
        _ui.update { it.copy(lyrics = emptyList(), lyricsLoading = true, lyricsFor = key) }
        com.bilimusic.player.player.LyricsStore.clear()
        viewModelScope.launch {
            val result = runCatching {
                repo.lyrics(
                    Track(bvid = bvid, cid = cid, title = title, owner = artist),
                    source = settings.lyricSource
                )
            }
            result.onFailure { com.bilimusic.player.util.Diag.error("loadLyrics", it) }
            val lines = result.getOrDefault(emptyList())
            com.bilimusic.player.util.Diag.log("loadLyrics done bvid=$bvid lines=${lines.size}")
            _ui.update {
                if (it.lyricsFor == key) it.copy(lyrics = lines, lyricsLoading = false)
                else it
            }
            com.bilimusic.player.player.LyricsStore.update(lines, title)
        }
    }

    // ------------------------------------------------------------ 收藏 / 歌单

    fun toggleFavorite(track: Track) {
        viewModelScope.launch(Dispatchers.IO) {
            val added = repo.toggleFavorite(track)
            val favs = repo.favorites()
            withContext(Dispatchers.Main) {
                _ui.update {
                    it.copy(
                        favoriteBvids = favs.map { f -> f.bvid }.toSet(),
                        library = it.library.copy(favorites = favs)
                    )
                }
                toast(if (added) "已收藏到「我喜欢」" else "已取消收藏")
            }
        }
    }

    fun refreshLibrary() {
        viewModelScope.launch(Dispatchers.IO) {
            val favorites = repo.favorites()
            val playlists = repo.playlists()
            val collections = repo.collections()
            withContext(Dispatchers.Main) {
                _ui.update {
                    it.copy(
                        favoriteBvids = favorites.map { f -> f.bvid }.toSet(),
                        library = LibraryUiState(
                            favorites = favorites,
                            playlists = playlists,
                            collections = collections
                        )
                    )
                }
            }
        }
    }

    fun createPlaylist(name: String) {
        viewModelScope.launch(Dispatchers.IO) {
            repo.createPlaylist(name)
            withContext(Dispatchers.Main) {
                refreshLibrary()
                toast("歌单已创建")
            }
        }
    }

    fun addToPlaylist(playlistId: Long, track: Track) {
        viewModelScope.launch(Dispatchers.IO) {
            val added = repo.addToPlaylist(playlistId, track)
            withContext(Dispatchers.Main) {
                refreshLibrary()
                toast(if (added) "已添加到歌单" else "歌单中已有这首歌")
            }
        }
    }

    fun deletePlaylist(id: Long) {
        viewModelScope.launch(Dispatchers.IO) {
            repo.deletePlaylist(id)
            withContext(Dispatchers.Main) {
                refreshLibrary()
                toast("歌单已删除")
            }
        }
    }

    // ------------------------------------------------------------ 导入合集

    fun importCollection(url: String) {
        if (url.isBlank()) {
            toast("请先粘贴合集 / 收藏夹链接")
            return
        }
        if (_ui.value.importing) return
        _ui.update { it.copy(importing = true) }
        viewModelScope.launch {
            runCatching { repo.importTarget(url) }
                .onSuccess { imported ->
                    withContext(Dispatchers.IO) {
                        repo.saveCollection(
                            imported.title,
                            imported.cover,
                            imported.targetKey,
                            imported.kind
                        )
                    }
                    _ui.update { it.copy(importing = false) }
                    refreshLibrary()
                    toast("已导入「${imported.title}」，共 ${imported.tracks.size} 首")
                }
                .onFailure { e ->
                    _ui.update { it.copy(importing = false) }
                    toast(e.message ?: "导入失败")
                }
        }
    }

    fun openSavedCollection(collection: SavedCollection) {
        openList(collection.targetKey, collection.title)
    }

    fun removeCollection(targetKey: String) {
        viewModelScope.launch(Dispatchers.IO) {
            repo.removeCollection(targetKey)
            withContext(Dispatchers.Main) { refreshLibrary() }
        }
    }

    // ------------------------------------------------------------ 音质 / MV

    fun setQuality(quality: AudioQuality) {
        settings.quality = quality
        // 选音质即代表要听音频，自动回到音频模式
        settings.playMode = PlayMode.AUDIO
        toast("音质：${quality.label}")
        if (PlayerController.state.value.hasMedia) {
            viewModelScope.launch {
                PlayerController.reloadCurrent(PlayMode.AUDIO, quality)
            }
        }
    }

    fun toggleMvMode() {
        val next = if (settings.playMode == PlayMode.VIDEO) PlayMode.AUDIO else PlayMode.VIDEO
        settings.playMode = next
        toast(if (next == PlayMode.VIDEO) "已切换到 MV 模式" else "已切换到音频模式")
        if (PlayerController.state.value.hasMedia) {
            viewModelScope.launch {
                PlayerController.reloadCurrent(next, settings.quality)
            }
        }
    }

    fun setDecodeMode(mode: com.bilimusic.player.model.DecodeMode) {
        settings.decodeMode = mode
        toast("解码方式：${mode.label}")
    }

    fun setMuYunEnrich(enabled: Boolean) {
        settings.muYunEnrich = enabled
        toast(if (enabled) "已开启封面补全" else "已关闭封面补全")
    }

    fun setCoverSource(source: com.bilimusic.player.model.CoverSource) {
        settings.coverSource = source
        _ui.update { it.copy(coverSource = source) }
        com.bilimusic.player.util.Diag.log("setCoverSource $source")
        toast("封面来源：${source.label}")
        viewModelScope.launch {
            if (source == com.bilimusic.player.model.CoverSource.MUYUN) {
                withContext(Dispatchers.IO) { repo.clearCoverCache() }
            }
            refreshHome()
            val state = _ui.value
            when (val screen = state.screen) {
                is Screen.Collection -> {
                    openList(screen.listId, screen.title)
                }

                Screen.Search -> if (state.search.query.isNotBlank()) search(state.search.query)
                else -> Unit
            }
        }
    }

    fun setMuYunLyrics(enabled: Boolean) {
        settings.muYunLyrics = enabled
        _ui.update { it.copy(muYunLyrics = enabled) }
        toast(if (enabled) "已开启方块电台歌词" else "已关闭方块电台歌词")
    }

    // ------------------------------------------------------------ AI 纠错

    fun setAiEnabled(enabled: Boolean) {
        settings.aiEnabled = enabled
        _ui.update { it.copy(aiEnabled = enabled) }
        toast(if (enabled) "已开启 AI 自动纠错" else "已关闭 AI 自动纠错")
    }

    fun saveAiConfig(baseUrl: String, model: String, key: String) {
        settings.aiBaseUrl = baseUrl
        settings.aiModel = model
        settings.aiKey = key
        settings.aiActor = "local-image-extension"
        toast("AI 配置已保存")
    }

    fun clearRecent() {
        viewModelScope.launch(Dispatchers.IO) {
            repo.clearHistory()
            withContext(Dispatchers.Main) {
                _ui.update { state ->
                    state.copy(home = state.home.copy(data = state.home.data.copy(recent = emptyList())))
                }
                toast("最近播放已清空")
            }
        }
    }

    fun testAi() {
        if (settings.aiKey.isBlank()) {
            toast("请先填写 API Key")
            return
        }
        viewModelScope.launch {
            val answer = runCatching {
                com.bilimusic.player.net.AiClient.complete(
                    settings.aiBaseUrl,
                    settings.aiKey,
                    settings.aiModel,
                    settings.aiActor,
                    "只回复两个字：可用"
                )
            }.getOrNull()
            toast(if (answer != null) "AI 连接成功：${answer.take(20)}" else "AI 连接失败，请检查 Key / 网络")
        }
    }

    fun saveCookie(cookie: String) {
        settings.cookie = cookie
        toast(if (cookie.isBlank()) "已清空 Cookie" else "Cookie 已保存")
    }

    // ------------------------------------------------------------ 扫码登录

    suspend fun generateQr(): com.bilimusic.player.model.QrLogin = repo.qrGenerate()

    suspend fun pollQr(qrcodeKey: String): com.bilimusic.player.model.QrStatus =
        repo.qrPoll(qrcodeKey)

    fun onQrLoginSuccess(cookie: String) {
        if (cookie.isBlank()) {
            com.bilimusic.player.util.Diag.log("QR login success but empty cookie")
            toast("登录成功，但没拿到登录态，请重新扫码")
            return
        }
        com.bilimusic.player.util.Diag.log("QR login cookie length=${cookie.length}")
        settings.cookie = cookie
        viewModelScope.launch {
            var profile = runCatching { repo.profile() }.getOrNull()
            if (profile == null) {
                kotlinx.coroutines.delay(800)
                profile = runCatching { repo.profile() }.getOrNull()
            }
            if (profile != null) {
                com.bilimusic.player.util.Diag.log("QR login profile ok uid=${profile.mid} name=${profile.name}")
                settings.saveProfile(profile)
                _ui.update { it.copy(profile = profile) }
                toast("已登录：${profile.name}")
            } else {
                com.bilimusic.player.util.Diag.log("QR login profile fetch failed")
                toast("登录成功，但资料获取失败，可稍后重试")
            }
            refreshHome()
        }
    }

    // ------------------------------------------------------------ 提示

    fun toast(text: String) {
        _ui.update { it.copy(toast = text) }
    }

    fun consumeToast() {
        _ui.update { it.copy(toast = null) }
    }

    fun currentSettings(): Settings = settings

    // ------------------------------------------------------------ 封面补全

    private fun enrichCovers(tracks: List<Track>, apply: (Map<String, String>) -> Unit) {
        val source = settings.coverSource
        com.bilimusic.player.util.Diag.log("enrich gate source=$source tracks=${tracks.size}")
        if (source != com.bilimusic.player.model.CoverSource.MUYUN) return
        if (tracks.isEmpty()) return
        viewModelScope.launch {
            val covers = runCatching { repo.enrichCovers(tracks) }.getOrDefault(emptyMap())
            if (covers.isNotEmpty()) {
                apply(covers)
                PlayerController.syncArtworkForCurrent(covers)            }
        }
    }

    private fun withCovers(tracks: List<Track>, covers: Map<String, String>): List<Track> =
        tracks.map { track -> covers[track.cacheKey]?.let { track.copy(cover = it) } ?: track }
}
