package com.bilimusic.player

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModelProvider
import com.bilimusic.player.player.PlayerController
import com.bilimusic.player.ui.AppRoot
import com.bilimusic.player.ui.AppViewModel
import com.bilimusic.player.ui.Screen
import com.bilimusic.player.ui.theme.BiliMusicTheme

class MainActivity : ComponentActivity() {

    private lateinit var viewModel: AppViewModel

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        PlayerController.connect(this)

        viewModel = ViewModelProvider(this)[AppViewModel::class.java]

        requestNotificationPermission()

        if (intent?.getBooleanExtra(EXTRA_OPEN_PLAYER, false) == true) {
            viewModel.navigate(Screen.Player)
        }

        setContent {
            BiliMusicTheme {
                AppRoot(viewModel)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.getBooleanExtra(EXTRA_OPEN_PLAYER, false)) {
            viewModel.navigate(Screen.Player)
        }
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        enterPipIfVideo()
    }

    private fun enterPipIfVideo() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val state = PlayerController.state.value
        if (!state.hasMedia || !state.isVideo || !state.isPlaying) return
        val params = android.app.PictureInPictureParams.Builder()
            .setAspectRatio(android.util.Rational(16, 9))
            .build()
        runCatching { enterPictureInPictureMode(params) }
    }

    private fun requestNotificationPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                ActivityCompat.requestPermissions(
                    this,
                    arrayOf(Manifest.permission.POST_NOTIFICATIONS),
                    REQ_NOTIFICATION
                )
            }
        }
    }

    companion object {
        const val EXTRA_OPEN_PLAYER = "open_player"
        private const val REQ_NOTIFICATION = 1001
    }
}
