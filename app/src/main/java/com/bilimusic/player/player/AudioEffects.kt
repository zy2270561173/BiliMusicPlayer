package com.bilimusic.player.player

import android.media.audiofx.BassBoost
import android.media.audiofx.Equalizer
import android.media.audiofx.LoudnessEnhancer
import com.bilimusic.player.ServiceLocator

/** 系统音效：5 段均衡器 + 低音增强 + 响度均衡（绑定 ijk 的 audio session） */
object AudioEffects {

    private var bass: BassBoost? = null
    private var loudness: LoudnessEnhancer? = null
    private var equalizer: Equalizer? = null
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
        runCatching { equalizer = Equalizer(0, id) }
        applyPreset(settings.eqPreset)
        com.bilimusic.player.util.Diag.log(
            "AudioEffects attach session=$id preset=${settings.eqPreset}"
        )
    }

    fun applyPreset(id: String) {
        val preset = EqPresets.byId(id)
        runCatching {
            equalizer?.let { eq ->
                val bands = eq.numberOfBands.toInt()
                for (i in 0 until bands) {
                    val level = preset.bands.getOrElse(i) { 0 }
                    eq.setBandLevel(i.toShort(), level.coerceIn(-1500, 1500).toShort())
                }
                eq.enabled = true
            }
        }
        runCatching {
            bass?.setStrength(preset.bass.coerceIn(0, 1000).toShort())
            bass?.enabled = preset.bass > 0
        }
        runCatching {
            loudness?.setTargetGain(preset.loudness.coerceIn(0, 1500))
            loudness?.enabled = preset.loudness > 0
        }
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
        runCatching { equalizer?.release() }
        bass = null
        loudness = null
        equalizer = null
        sessionId = 0
    }
}
