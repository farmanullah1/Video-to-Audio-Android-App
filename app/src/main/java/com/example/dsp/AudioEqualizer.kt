package com.example.dsp

import android.media.MediaPlayer
import android.media.audiofx.BassBoost
import android.media.audiofx.Equalizer

data class EqualizerState(
    val isEnabled: Boolean = false,
    val presetName: String = "Flat",
    val bandLevels: List<Int> = listOf(0, 0, 0, 0, 0), // 5 bands in dB (-12 to +12)
    val bassBoostStrength: Int = 0, // 0 to 1000
    val vocalEnhancer: Boolean = false
)

object AudioEqualizerHelper {

    val PRESETS = mapOf(
        "Flat" to listOf(0, 0, 0, 0, 0),
        "Bass Boost" to listOf(7, 5, 0, -2, -3),
        "Vocal" to listOf(-4, -2, 4, 6, 2),
        "Acoustic" to listOf(3, 2, 0, 3, 4),
        "Club" to listOf(5, 3, -1, 2, 4),
        "Rock" to listOf(6, 3, -2, 2, 5)
    )

    private var equalizer: Equalizer? = null
    private var bassBoost: BassBoost? = null

    fun attach(player: MediaPlayer, state: EqualizerState) {
        release()
        try {
            val sessionId = player.audioSessionId
            if (sessionId != 0) {
                equalizer = Equalizer(0, sessionId).apply {
                    enabled = state.isEnabled
                    applyState(this, state)
                }
                bassBoost = BassBoost(0, sessionId).apply {
                    enabled = state.isEnabled && state.bassBoostStrength > 0
                    if (strengthSupported) {
                        setStrength(state.bassBoostStrength.toShort())
                    }
                }
            }
        } catch (_: Exception) {}
    }

    fun applyState(eq: Equalizer, state: EqualizerState) {
        try {
            eq.enabled = state.isEnabled
            val numBands = eq.numberOfBands.toInt().coerceAtMost(5)
            for (i in 0 until numBands) {
                val db = state.bandLevels.getOrElse(i) { 0 }
                // Equalizer uses millibels (mB), so 1 dB = 100 mB
                val minMb = eq.bandLevelRange[0]
                val maxMb = eq.bandLevelRange[1]
                val targetMb = (db * 100).toShort().coerceIn(minMb, maxMb)
                eq.setBandLevel(i.toShort(), targetMb)
            }
        } catch (_: Exception) {}
    }

    fun release() {
        try {
            equalizer?.release()
        } catch (_: Exception) {}
        equalizer = null
        try {
            bassBoost?.release()
        } catch (_: Exception) {}
        bassBoost = null
    }
}
