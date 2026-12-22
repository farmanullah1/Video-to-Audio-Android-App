package com.example.dsp

import android.media.MediaPlayer
import android.media.audiofx.BassBoost
import android.media.audiofx.DynamicsProcessing
import android.media.audiofx.Equalizer
import android.os.Build

enum class EqFilterType(val label: String) {
    PEAKING("Bell"),
    LOW_SHELF("Low Shelf"),
    HIGH_SHELF("High Shelf")
}

data class EqualizerState(
    val isEnabled: Boolean = false,
    val presetName: String = "Flat",
    val bandLevels: List<Int> = listOf(0, 0, 0, 0, 0), // 5 bands in dB (-12 to +12)
    val bassBoostStrength: Int = 0, // 0 to 1000
    val vocalEnhancer: Boolean = false,
    val bandQFactors: List<Float> = List(5) { DEFAULT_Q_FACTOR },
    val bandFilterTypes: List<EqFilterType> = List(5) { EqFilterType.PEAKING }
) {
    companion object {
        const val MIN_Q_FACTOR = 0.4f
        const val MAX_Q_FACTOR = 4.0f
        const val DEFAULT_Q_FACTOR = 1.05f
    }
}

object AudioEqualizerHelper {

    val PRESETS = mapOf(
        "Flat" to listOf(0, 0, 0, 0, 0),
        "Bass Boost" to listOf(7, 5, 0, -2, -3),
        "Vocal" to listOf(-4, -2, 4, 6, 2),
        "Acoustic" to listOf(3, 2, 0, 3, 4),
        "Club" to listOf(5, 3, -1, 2, 4),
        "Rock" to listOf(6, 3, -2, 2, 5)
    )

    val supportsRealtimeDynamics: Boolean
        get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.P

    private val lock = Any()
    private var equalizer: Equalizer? = null
    private var bassBoost: BassBoost? = null
    private var dynamicsProcessing: DynamicsProcessing? = null

    internal fun computeEffectiveBandLevels(state: EqualizerState): List<Int> {
        val base = List(5) { idx -> state.bandLevels.getOrElse(idx) { 0 }.coerceIn(-12, 12) }
        if (!state.isEnabled || !state.vocalEnhancer) return base
        return base.mapIndexed { idx, db ->
            when (idx) {
                0 -> (db - 2).coerceIn(-12, 12) // Reduce low-end rumble
                3 -> (db + 3).coerceIn(-12, 12) // Boost 3.6 kHz speech presence
                else -> db
            }
        }
    }

    fun attach(
        player: MediaPlayer,
        state: EqualizerState,
        compressDynamics: Boolean = false
    ) {
        synchronized(lock) {
            releaseInternal()
            try {
                val sessionId = player.audioSessionId
                if (sessionId > 0) {
                    equalizer = Equalizer(0, sessionId).apply {
                        enabled = state.isEnabled
                        applyState(this, state)
                    }
                    bassBoost = BassBoost(0, sessionId).apply {
                        enabled = state.isEnabled && state.bassBoostStrength > 0
                        if (strengthSupported) {
                            setStrength(state.bassBoostStrength.coerceIn(0, 1000).toShort())
                        }
                    }
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && compressDynamics) {
                        attachRealtimeDynamics(sessionId)
                    }
                }
            } catch (_: Throwable) {
                releaseInternal()
            }
        }
    }

    private fun attachRealtimeDynamics(sessionId: Int) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return
        try {
            val config = DynamicsProcessing.Config.Builder(
                DynamicsProcessing.VARIANT_FAVOR_FREQUENCY_RESOLUTION,
                2,
                false,
                0,
                true,
                1,
                false,
                0,
                true
            ).build()

            val mbcBand = DynamicsProcessing.MbcBand(
                true,      // enabled
                20_000f,   // cutoffFrequencyHz (full-band soft compressor)
                15f,       // attackTimeMs
                120f,      // releaseTimeMs
                3.0f,      // ratio
                -18f,      // thresholdDb
                6f,        // kneeWidthDb
                -70f,      // noiseGateThresholdDb
                1.0f,      // expanderRatio
                0f,        // preGainDb
                2.5f       // postGainDb makeup
            )
            config.setMbcBandAllChannelsTo(0, mbcBand)

            val limiter = DynamicsProcessing.Limiter(
                true,   // inUse
                true,   // enabled
                0,      // linkGroup
                2f,     // attackTimeMs
                50f,    // releaseTimeMs
                10f,    // ratio
                -1.5f,  // thresholdDb
                0f      // postGainDb
            )
            config.setLimiterAllChannelsTo(limiter)

            dynamicsProcessing = DynamicsProcessing(0, sessionId, config).apply {
                enabled = true
            }
        } catch (_: Throwable) {
            dynamicsProcessing = null
        }
    }

    fun applyState(eq: Equalizer, state: EqualizerState) {
        try {
            eq.enabled = state.isEnabled
            val numBands = eq.numberOfBands.toInt().coerceAtMost(5)
            val effectiveBands = computeEffectiveBandLevels(state)
            for (i in 0 until numBands) {
                val db = effectiveBands.getOrElse(i) { 0 }
                // Equalizer uses millibels (mB), so 1 dB = 100 mB
                val minMb = eq.bandLevelRange[0]
                val maxMb = eq.bandLevelRange[1]
                val targetMb = (db * 100).toShort().coerceIn(minMb, maxMb)
                eq.setBandLevel(i.toShort(), targetMb)
            }
        } catch (_: Throwable) {}
    }

    fun release() {
        synchronized(lock) {
            releaseInternal()
        }
    }

    private fun releaseInternal() {
        runCatching { equalizer?.release() }
        equalizer = null
        runCatching { bassBoost?.release() }
        bassBoost = null
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            runCatching { dynamicsProcessing?.release() }
        }
        dynamicsProcessing = null
    }
}
