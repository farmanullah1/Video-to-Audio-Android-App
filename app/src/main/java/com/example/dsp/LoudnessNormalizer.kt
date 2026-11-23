package com.example.dsp

import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.sqrt
import kotlin.math.tanh

object LoudnessNormalizer {

    const val TARGET_LUFS_MUSIC = -14.0
    const val TARGET_LUFS_SPEECH = -16.0

    fun calculateLufs(pcmData: ShortArray): Double {
        if (pcmData.isEmpty()) return -70.0
        var sumSquares = 0.0
        for (sample in pcmData) {
            val normalized = sample.toDouble() / 32768.0
            sumSquares += normalized * normalized
        }
        val rms = sqrt(sumSquares / pcmData.size)
        if (rms <= 0.000001) return -70.0
        return 20.0 * log10(rms) - 0.691
    }

    fun calculateGainMultiplier(currentLufs: Double, targetLufs: Double = TARGET_LUFS_MUSIC): Float {
        val diffDb = targetLufs - currentLufs
        val linearGain = 10.0.pow(diffDb / 20.0).toFloat()
        return linearGain.coerceIn(0.25f, 3.2f)
    }

    /**
     * Smooths frame-to-frame gain adjustments with an exponential moving average
     * and noise-gate floor so silent gaps never pump background noise.
     */
    class SmoothedGainEnvelope(
        private val targetLufs: Double = TARGET_LUFS_MUSIC,
        private val alpha: Float = 0.16f
    ) {
        private var smoothedGain: Float = 1.0f

        fun nextGain(pcmData: ShortArray): Float {
            if (pcmData.isEmpty()) return smoothedGain
            val lufs = calculateLufs(pcmData)
            if (lufs < -52.0) {
                return smoothedGain
            }
            val desired = calculateGainMultiplier(lufs, targetLufs)
            smoothedGain = (smoothedGain * (1f - alpha)) + (desired * alpha)
            return smoothedGain.coerceIn(0.25f, 3.2f)
        }
    }

    fun softLimit(sample: Float): Short {
        val norm = sample / 32768f
        val limited = if (abs(norm) > 0.90f) {
            val sign = if (norm >= 0f) 1f else -1f
            sign * (0.90f + 0.10f * tanh((abs(norm) - 0.90f) * 5f))
        } else {
            norm
        }
        return (limited * 32767f).coerceIn(Short.MIN_VALUE.toFloat(), Short.MAX_VALUE.toFloat()).toInt().toShort()
    }

    fun normalize(pcmData: ShortArray, gainMultiplier: Float) {
        for (i in pcmData.indices) {
            pcmData[i] = softLimit(pcmData[i] * gainMultiplier)
        }
    }

    /**
     * Converts 16-bit PCM byte arrays between mono (1ch) and stereo (2ch).
     */
    fun mixChannels(chunk: ByteArray, inputChannels: Int, targetChannels: Int): ByteArray {
        if (inputChannels == targetChannels || inputChannels !in 1..2 || targetChannels !in 1..2) {
            return chunk
        }
        val shortBuf = ByteBuffer.wrap(chunk).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
        val inCount = shortBuf.remaining()
        val inSamples = ShortArray(inCount)
        shortBuf.get(inSamples)

        return if (inputChannels == 2 && targetChannels == 1) {
            val frameCount = inCount / 2
            val outBytes = ByteArray(frameCount * 2)
            val outBuf = ByteBuffer.wrap(outBytes).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
            for (f in 0 until frameCount) {
                val mixed = (inSamples[f * 2].toInt() + inSamples[f * 2 + 1].toInt()) / 2
                outBuf.put(mixed.toShort())
            }
            outBytes
        } else {
            // 1 -> 2 channels
            val outBytes = ByteArray(inCount * 4)
            val outBuf = ByteBuffer.wrap(outBytes).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
            for (s in inSamples) {
                outBuf.put(s)
                outBuf.put(s)
            }
            outBytes
        }
    }
}
