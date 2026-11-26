package com.bilimusic.player.util

import com.bilimusic.player.ServiceLocator
import java.io.File

/**
 * 极简诊断日志：写入应用私有目录 files/diag.log，便于 adb run-as 拉取
 * （部分国产 ROM 会关闭 logcat，这个文件是唯一可靠的自诊断通道）。
 */
object Diag {

    private const val FILE_NAME = "diag.log"
    private const val MAX_BYTES = 512 * 1024L

    @Synchronized
    fun log(message: String) {
        runCatching {
            val file = File(ServiceLocator.context.filesDir, FILE_NAME)
            if (file.length() > MAX_BYTES) file.delete()
            file.appendText("${System.currentTimeMillis()} $message\n")
        }
        runCatching { android.util.Log.d("BiliMusicDiag", message) }
    }

    fun error(tag: String, throwable: Throwable) {
        log("$tag EXCEPTION ${throwable.javaClass.simpleName}: ${throwable.message}\n${throwable.stackTraceToString()}")
    }

    fun file(): File = File(ServiceLocator.context.filesDir, FILE_NAME)
}
