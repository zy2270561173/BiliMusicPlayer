package com.bilimusic.player.player

import android.content.Context
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import com.bilimusic.player.AppVisibility
import com.bilimusic.player.ServiceLocator

/**
 * 蓝牙耳机联动：
 * - 断开：暂停播放
 * - 连接：若开启「蓝牙连接自动播放」且 App 在后台，则继续播放
 */
object BluetoothMonitor {

    private var registered = false
    private var bluetoothCount = 0

    fun init(context: Context) {
        if (registered) return
        val audioManager = context.getSystemService(AudioManager::class.java) ?: return
        bluetoothCount = countBluetooth(audioManager)
        val callback = object : AudioDeviceCallback() {
            override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>) {
                val before = bluetoothCount
                bluetoothCount = countBluetooth(audioManager)
                if (before == 0 && bluetoothCount > 0) onConnected()
            }

            override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>) {
                val before = bluetoothCount
                bluetoothCount = countBluetooth(audioManager)
                if (before > 0 && bluetoothCount == 0) onDisconnected()
            }
        }
        runCatching {
            audioManager.registerAudioDeviceCallback(callback, Handler(Looper.getMainLooper()))
            registered = true
            com.bilimusic.player.util.Diag.log("BluetoothMonitor init bt=$bluetoothCount")
        }
    }

    private fun countBluetooth(audioManager: AudioManager): Int =
        audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS).count { isBluetooth(it.type) }

    private fun isBluetooth(type: Int): Boolean = when (type) {
        AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
        AudioDeviceInfo.TYPE_BLUETOOTH_SCO -> true

        else -> Build.VERSION.SDK_INT >= 31 && type == AudioDeviceInfo.TYPE_BLE_HEADSET
    }

    private fun onConnected() {
        com.bilimusic.player.util.Diag.log("BluetoothMonitor connected")
        if (!ServiceLocator.settings.btAutoPlay) return
        if (AppVisibility.isForeground) return
        val state = PlayerController.state.value
        if (state.hasMedia && !state.isPlaying) {
            PlayerController.resume()
        }
    }

    private fun onDisconnected() {
        com.bilimusic.player.util.Diag.log("BluetoothMonitor disconnected")
        if (PlayerController.state.value.isPlaying) {
            PlayerController.pause()
        }
    }
}
