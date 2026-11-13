package com.example.dsp

import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.sqrt

object LoudnessNormalizer {

    const val TARGET_LUFS_MUSIC = -14.0 // EBU R128 standard for music streaming
    const val TARGET_LUFS_SPEECH = -16.0 // Standard for podcasts and spoken voice

    /**
     * Calculates the RMS level of a 16-bit PCM buffer and returns estimated LUFS.
     */
    fun calculateLufs(pcmData: ShortArray): Double {
        if (pcmData.isEmpty()) return -70.0
        var sumSquares = 0.0
        for (sample in pcmData) {
            val normalized = sample.toDouble() / 32768.0
            sumSquares += normalized * normalized
        }
        val rms = sqrt(sumSquares / pcmData.size)
        if (rms <= 0.000001) return -70.0
        return 20.0 * log10(rms) - 0.691 // Approximate K-weighted integrated loudness
    }

    /**
     * Calculates the linear gain multiplier required to achieve target LUFS.
     */
    fun calculateGainMultiplier(currentLufs: Double, targetLufs: Double = TARGET_LUFS_MUSIC): Float {
        val diffDb = targetLufs - currentLufs
        val linearGain = 10.0.pow(diffDb / 20.0).toFloat()
        // Soft limit gain to prevent extreme clipping
        return linearGain.coerceIn(0.2f, 3.5f)
    }

    /**
     * Normalizes a PCM ShortArray in-place with soft limiter protection.
     */
    fun normalize(pcmData: ShortArray, gainMultiplier: Float) {
        for (i in pcmData.indices) {
            val sample = pcmData[i] * gainMultiplier
            pcmData[i] = sample.coerceIn(Short.MIN_VALUE.toFloat(), Short.MAX_VALUE.toFloat()).toInt().toShort()
        }
    }
}
