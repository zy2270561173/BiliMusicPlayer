package com.bilimusic.player.ui.screens

import android.graphics.Bitmap
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.bilimusic.player.model.AudioQuality
import com.bilimusic.player.model.BackgroundSource
import com.bilimusic.player.model.CoverSource
import com.bilimusic.player.model.DecodeMode
import com.bilimusic.player.model.PlayMode
import com.bilimusic.player.ui.AppViewModel
import com.bilimusic.player.ui.GlassCard
import com.bilimusic.player.ui.GlassFilterChip
import com.bilimusic.player.ui.SectionTitle
import com.bilimusic.player.ui.theme.PALETTES
import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive

@Composable
fun SettingsScreen(vm: AppViewModel) {
    val settings = vm.currentSettings()
    val ui by vm.ui.collectAsState()
    var cookie by remember { mutableStateOf(settings.cookie) }
    var showQrLogin by remember { mutableStateOf(false) }
    var aiBase by remember { mutableStateOf(settings.aiBaseUrl) }
    var aiModel by remember { mutableStateOf(settings.aiModel) }
    var aiKey by remember { mutableStateOf(settings.aiKey) }
    val pickImage = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        uri?.let { vm.pickLocalBackground(it) }
    }
    val context = LocalContext.current
    val overlayPermission = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        if (vm.hasOverlayPermission()) vm.setFloatingLyrics(true)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = { vm.back() }) {
                Icon(Icons.Rounded.ArrowBack, contentDescription = "返回")
            }
            Text("设置", style = MaterialTheme.typography.titleLarge)
        }

        SectionTitle("主题")
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            PALETTES.forEach { palette ->
                GlassFilterChip(
                    selected = ui.themeId == palette.id,
                    onClick = { vm.setTheme(palette.id) },
                    text = palette.label
                )
            }
        }

        SectionTitle("背景")
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            BackgroundSource.entries.forEach { source ->
                GlassFilterChip(
                    selected = ui.bgSource == source,
                    onClick = { vm.setBackgroundSource(source) },
                    text = source.label
                )
            }
        }
        when (ui.bgSource) {
            BackgroundSource.LOCAL -> {
                Button(onClick = { pickImage.launch("image/*") }) { Text("选择本地图片") }
            }

            BackgroundSource.BING, BackgroundSource.ALCY -> {
                Button(onClick = { vm.refreshWallpaper() }) { Text("换一张") }
            }

            else -> Unit
        }
        Spacer(Modifier.height(8.dp))
        Text("背景模糊 ${ui.bgBlur}dp", style = MaterialTheme.typography.bodyMedium)
        Slider(
            value = ui.bgBlur.toFloat(),
            onValueChange = { vm.setBackgroundBlur(it.toInt()) },
            valueRange = 0f..60f
        )
        Text("背景暗化 ${ui.bgDim}%", style = MaterialTheme.typography.bodyMedium)
        Slider(
            value = ui.bgDim.toFloat(),
            onValueChange = { vm.setBackgroundDim(it.toInt()) },
            valueRange = 0f..80f
        )

        SectionTitle("扫码登录")
        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                    "用 B 站手机客户端扫码登录，自动写入登录态，不用手动复制 Cookie。",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(10.dp))
                Button(onClick = { showQrLogin = true }) { Text("生成登录二维码") }
            }
        }

        SectionTitle("账号 Cookie（可选）")
        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.fillMaxWidth()) {
                OutlinedTextField(
                    value = cookie,
                    onValueChange = { cookie = it },
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 3,
                    maxLines = 6,
                    shape = RoundedCornerShape(14.dp),
                    placeholder = { Text("SESSDATA=xxxx; bili_jct=xxxx; ...", style = MaterialTheme.typography.bodyMedium) }
                )
                Spacer(Modifier.height(10.dp))
                Button(onClick = { vm.saveCookie(cookie) }) { Text("保存 Cookie") }
                Spacer(Modifier.height(8.dp))
                Text(
                    "说明：在浏览器登录 bilibili.com，按 F12 → Network → 任意请求 → 复制请求头里的 Cookie 粘贴到这里。" +
                        "Hi-Res 无损、杜比音效、1080P+ MV 都需要大会员账号；不填也能听 192K 以内的普通音质。",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        SectionTitle("默认音质")
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            AudioQuality.entries.forEach { quality ->
                GlassFilterChip(
                    selected = settings.quality == quality,
                    onClick = { vm.setQuality(quality) },
                    text = quality.label
                )
            }
        }

        Spacer(Modifier.height(6.dp))
        SectionTitle("播放模式")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            GlassFilterChip(
                selected = settings.playMode == PlayMode.AUDIO,
                onClick = {
                    if (settings.playMode != PlayMode.AUDIO) vm.toggleMvMode()
                },
                text = "音频优先（后台听歌）"
            )
            GlassFilterChip(
                selected = settings.playMode == PlayMode.VIDEO,
                onClick = {
                    if (settings.playMode != PlayMode.VIDEO) vm.toggleMvMode()
                },
                text = "MV 模式（看视频）"
            )
        }
        Spacer(Modifier.height(8.dp))
        Text(
            "播放页可以随时用底部标签切换「音频 / MV」，切换时会保持当前进度。",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        SectionTitle("AI 自动纠错（OpenAI 兼容）")
        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("封面 / 歌词匹配失败时用 AI 清洗歌名", style = MaterialTheme.typography.bodyLarge)
                        Text(
                            "只把标题和上传者发给配置的 AI 服务；Key 仅保存在本机。",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(checked = ui.aiEnabled, onCheckedChange = { vm.setAiEnabled(it) })
                }
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = aiBase,
                    onValueChange = { aiBase = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text("Base URL") },
                    placeholder = { Text("https://ai.zicyun.cn/v1") }
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = aiModel,
                    onValueChange = { aiModel = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text("模型") },
                    placeholder = { Text("gpt-5.6-sol") }
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = aiKey,
                    onValueChange = { aiKey = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text("API Key") },
                    visualTransformation = PasswordVisualTransformation()
                )
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(onClick = { vm.saveAiConfig(aiBase, aiModel, aiKey) }) {
                        Text("保存")
                    }
                    Button(onClick = {
                        vm.saveAiConfig(aiBase, aiModel, aiKey)
                        vm.testAi()
                    }) {
                        Text("测试连接")
                    }
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    "网关的 x-openai-actor-authorization 等请求头已内置，无需填写。",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        SectionTitle("播放与歌词")
        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Text("跳过片头 ${ui.introSkipSec}s", style = MaterialTheme.typography.bodyMedium)
                Slider(
                    value = ui.introSkipSec.toFloat(),
                    onValueChange = { vm.setIntroSkip(it.toInt()) },
                    valueRange = 0f..30f
                )
                Text("歌词偏移 ${ui.lyricOffsetMs} ms", style = MaterialTheme.typography.bodyMedium)
                Slider(
                    value = ui.lyricOffsetMs.toFloat(),
                    onValueChange = { vm.setLyricOffset((it / 100).toInt() * 100) },
                    valueRange = -2000f..2000f
                )
                Text("音效预设", style = MaterialTheme.typography.bodyMedium)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    com.bilimusic.player.player.EqPresets.all.take(4).forEach { preset ->
                        GlassFilterChip(
                            selected = ui.eqPreset == preset.id,
                            onClick = { vm.setEqPreset(preset.id) },
                            text = preset.label
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    com.bilimusic.player.player.EqPresets.all.drop(4).forEach { preset ->
                        GlassFilterChip(
                            selected = ui.eqPreset == preset.id,
                            onClick = { vm.setEqPreset(preset.id) },
                            text = preset.label
                        )
                    }
                }
                Text("低音增强 ${ui.bassBoost / 10}%", style = MaterialTheme.typography.bodyMedium)
                Slider(
                    value = ui.bassBoost.toFloat(),
                    onValueChange = { vm.setBassBoost(it.toInt()) },
                    valueRange = 0f..1000f
                )
                Text(
                    "响度均衡 %.1f dB".format(ui.loudnessGain / 100f),
                    style = MaterialTheme.typography.bodyMedium
                )
                Slider(
                    value = ui.loudnessGain.toFloat(),
                    onValueChange = { vm.setLoudnessGain(it.toInt()) },
                    valueRange = 0f..1500f
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("AI 翻译歌词", style = MaterialTheme.typography.bodyLarge)
                        Text(
                            "按行翻译并缓存，播放页和悬浮窗显示译文",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = ui.lyricTranslation,
                        onCheckedChange = { vm.setLyricTranslation(it) }
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("蓝牙连接自动播放", style = MaterialTheme.typography.bodyLarge)
                        Text(
                            "耳机断开时暂停；重新连接且 App 在后台时继续播放",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = ui.btAutoPlay,
                        onCheckedChange = { vm.setBtAutoPlay(it) }
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("自动检查更新", style = MaterialTheme.typography.bodyLarge)
                        Text(
                            "启动时检查 GitHub Releases",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = ui.autoCheckUpdate,
                        onCheckedChange = { vm.setAutoCheckUpdate(it) }
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("GitHub 加速（gh-proxy.com）", style = MaterialTheme.typography.bodyLarge)
                        Text(
                            "检查更新和下载 APK 走代理，国内网络更稳定",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = ui.ghProxy,
                        onCheckedChange = { vm.setGhProxy(it) }
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "当前版本 ${vm.appVersion()}",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Spacer(Modifier.weight(1f))
                    TextButton(onClick = { vm.checkUpdate(true) }) { Text("检查更新") }
                }
            }
        }

        SectionTitle("解码方式")
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            DecodeMode.entries.forEach { mode ->
                GlassFilterChip(
                    selected = settings.decodeMode == mode,
                    onClick = { vm.setDecodeMode(mode) },
                    text = mode.label
                )
            }
        }
        Spacer(Modifier.height(4.dp))
        Text(
            "「自动」会先用硬件解码，失败后自动换软解重试当前进度。",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        SectionTitle("封面与歌词")
        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Column {
                Text("封面来源", style = MaterialTheme.typography.bodyMedium)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CoverSource.entries.forEach { source ->
                        GlassFilterChip(
                            selected = ui.coverSource == source,
                            onClick = { vm.setCoverSource(source) },
                            text = source.label
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("无字幕时用方块电台歌词", style = MaterialTheme.typography.bodyLarge)
                        Text(
                            "按歌名匹配 QQ 音乐歌词；关闭则只显示 B 站字幕",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = ui.muYunLyrics,
                        onCheckedChange = { vm.setMuYunLyrics(it) }
                    )
                }
                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("悬浮窗歌词", style = MaterialTheme.typography.bodyLarge)
                        Text(
                            "在其他应用上显示当前歌词，可拖动位置，点一下回到 App",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = ui.floatingLyrics,
                        onCheckedChange = { checked ->
                            if (checked && Build.VERSION.SDK_INT >= Build.VERSION_CODES.M &&
                                !android.provider.Settings.canDrawOverlays(context)
                            ) {
                                overlayPermission.launch(
                                    Intent(
                                        android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                        Uri.parse("package:${context.packageName}")
                                    )
                                )
                            } else {
                                vm.setFloatingLyrics(checked)
                            }
                        }
                    )
                }
            }
        }

        SectionTitle("关于")
        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Column {
                Text("哔哩音乐 v${vm.appVersion()}", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(6.dp))
                Text(
                    "数据来自哔哩哔哩公开接口，接口文档参考 bilibili-API-collect（WBI 签名 / playurl）。" +
                        "本应用仅用于学习与个人听歌，音乐版权归原作者与哔哩哔哩所有。",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    "通知栏 / 锁屏 / vivo 原子播放器 通过 MediaSession 同步歌曲信息与播放控制。",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Spacer(Modifier.height(180.dp))
    }

    if (showQrLogin) {
        QrLoginDialog(vm) { showQrLogin = false }
    }
}

@Composable
private fun QrLoginDialog(vm: AppViewModel, onDismiss: () -> Unit) {
    var qrUrl by remember { mutableStateOf("") }
    var status by remember { mutableStateOf("正在生成二维码…") }
    var finished by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        val qr = runCatching { vm.generateQr() }.getOrNull()
        if (qr == null || qr.url.isBlank()) {
            status = "二维码生成失败，请检查网络后重试"
            return@LaunchedEffect
        }
        qrUrl = qr.url
        status = "请用 B 站 App 扫码"
        while (!finished && isActive) {
            delay(2000)
            val result = runCatching { vm.pollQr(qr.qrcodeKey) }.getOrNull() ?: continue
            when (result.code) {
                0 -> {
                    status = "登录成功"
                    vm.onQrLoginSuccess(result.cookie)
                    finished = true
                    delay(800)
                    onDismiss()
                }
                86090 -> status = "已扫码，请在手机上点击确认"
                86038 -> {
                    status = "二维码已过期，请关闭后重新打开"
                    finished = true
                }
                86101 -> Unit
                else -> if (result.message.isNotBlank()) status = result.message
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("扫码登录 B 站") },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                if (qrUrl.isNotBlank()) {
                    QrImage(content = qrUrl, modifier = Modifier.size(220.dp))
                } else {
                    Box(modifier = Modifier.size(220.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }
                Spacer(Modifier.height(10.dp))
                Text(
                    text = status,
                    style = MaterialTheme.typography.bodyMedium,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "登录后可获取 Hi-Res 无损 / 杜比音效 / 高清 MV，无需手动填 Cookie。",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("关闭") }
        }
    )
}

@Composable
private fun QrImage(content: String, modifier: Modifier = Modifier) {
    val bitmap = remember(content) {
        runCatching {
            val size = 480
            val matrix = QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, size, size)
            val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
            for (x in 0 until size) {
                for (y in 0 until size) {
                    bmp.setPixel(
                        x,
                        y,
                        if (matrix.get(x, y)) android.graphics.Color.BLACK else android.graphics.Color.WHITE
                    )
                }
            }
            bmp
        }.getOrNull()
    }
    if (bitmap != null) {
        Image(
            bitmap = bitmap.asImageBitmap(),
            contentDescription = "登录二维码",
            modifier = modifier
        )
    }
}
