package com.bilimusic.player.ui

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.ui.Alignment
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.bilimusic.player.player.PlayerController
import com.bilimusic.player.ui.theme.AnimeNightBackground
import com.bilimusic.player.ui.screens.CollectionScreen
import com.bilimusic.player.ui.screens.HomeScreen
import com.bilimusic.player.ui.screens.LibraryScreen
import com.bilimusic.player.ui.screens.PlayerScreen
import com.bilimusic.player.ui.screens.SearchScreen
import com.bilimusic.player.ui.screens.SettingsScreen

@Composable
fun AppRoot(vm: AppViewModel) {
    val ui by vm.ui.collectAsState()
    val player by PlayerController.state.collectAsState()
    val context = LocalContext.current

    LaunchedEffect(ui.toast) {
        ui.toast?.let {
            Toast.makeText(context, it, Toast.LENGTH_SHORT).show()
            vm.consumeToast()
        }
    }

    LaunchedEffect(player.error) {
        player.error?.let {
            Toast.makeText(context, it, Toast.LENGTH_LONG).show()
            PlayerController.clearError()
        }
    }

    BackHandler(enabled = ui.stack.size > 1) { vm.back() }

    AnimeNightBackground(
        imagePath = ui.bgPath,
        blurDp = ui.bgBlur,
        dimPercent = ui.bgDim
    ) {
        AnimatedVisibility(visible = ui.screen != Screen.Player, enter = fadeIn(), exit = fadeOut()) {
            Box(modifier = Modifier.fillMaxSize()) {
                when (val screen = ui.screen) {
                    Screen.Home -> HomeScreen(vm, ui.home, ui.favoriteBvids, ui.quote, ui.quoteFrom, ui.homeTab)
                    Screen.Search -> SearchScreen(vm, ui.search, ui.favoriteBvids, ui.searchHistory)
                    Screen.Library -> LibraryScreen(vm, ui.library, ui.profile, ui.importing) {
                        vm.navigate(Screen.Settings)
                    }
                    Screen.Settings -> SettingsScreen(vm)
                    Screen.Player -> Unit
                    is Screen.Collection -> CollectionScreen(vm, ui.collection, ui.favoriteBvids)
                }
            }
        }

        if (ui.screen == Screen.Player) {
            PlayerScreen(
                vm = vm,
                player = player,
                lyrics = ui.lyrics,
                lyricsLoading = ui.lyricsLoading,
                favorites = ui.favoriteBvids
            )
        }

        if (ui.screen != Screen.Player) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(230.dp)
                    .background(
                        Brush.verticalGradient(
                            listOf(Color.Transparent, Color(0xE60D1224))
                        )
                    )
            )
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
            ) {
                if (player.hasMedia) {
                    MiniPlayer(state = player) { vm.navigate(Screen.Player) }
                }
                FloatingTabBar(current = ui.screen) { vm.switchTab(it) }
            }
        }
    }

    val update = ui.update
    if (update != null) {
        AlertDialog(
            onDismissRequest = { vm.dismissUpdate() },
            title = { Text("发现新版本 v${update.version}") },
            text = {
                Column {
                    Text(
                        "当前版本 ${vm.appVersion()}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (update.notes.isNotBlank()) {
                        Text(
                            update.notes.take(800),
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(top = 8.dp)
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { vm.downloadAndInstallUpdate() }) { Text("下载并安装") }
            },
            dismissButton = {
                androidx.compose.foundation.layout.Row {
                    TextButton(onClick = {
                        vm.openUrl(
                            if (ui.ghProxy) "https://gh-proxy.com/${update.pageUrl}"
                            else update.pageUrl
                        )
                    }) { Text("发布页") }
                    TextButton(onClick = { vm.dismissUpdate() }) { Text("稍后") }
                }
            }
        )
    }
}
