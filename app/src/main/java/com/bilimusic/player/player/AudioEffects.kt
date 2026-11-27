package com.bilimusic.player.player

import android.media.audiofx.BassBoost
import android.media.audiofx.LoudnessEnhancer
import com.bilimusic.player.ServiceLocator

/** 系统音效：低音增强 + 响度均衡（绑定 ijk 的 audio session） */
object AudioEffects {

    private var bass: BassBoost? = null
    private var loudness: LoudnessEnhancer? = null
    private var sessionId: Int = 0

    fun attach(id: Int) {
        release()
        if (id <= 0) return
        sessionId = id
        val settings = ServiceLocator.settings
        runCatching {
            bass = BassBoost(0, id).apply {
                setStrength(settings.bassBoost.toShort())
                enabled = settings.bassBoost > 0
            }
        }
        runCatching {
            loudness = LoudnessEnhancer(id).apply {
                setTargetGain(settings.loudnessGainMb)
                enabled = settings.loudnessGainMb > 0
            }
        }
        com.bilimusic.player.util.Diag.log(
            "AudioEffects attach session=$id bass=${settings.bassBoost} loudness=${settings.loudnessGainMb}"
        )
    }

    fun update() {
        val settings = ServiceLocator.settings
        runCatching {
            bass?.setStrength(settings.bassBoost.toShort())
            bass?.enabled = settings.bassBoost > 0
        }
        runCatching {
            loudness?.setTargetGain(settings.loudnessGainMb)
            loudness?.enabled = settings.loudnessGainMb > 0
        }
    }

    fun release() {
        runCatching { bass?.release() }
        runCatching { loudness?.release() }
        bass = null
        loudness = null
        sessionId = 0
    }
}
