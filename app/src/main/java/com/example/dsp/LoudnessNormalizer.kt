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
     * Converts 16-bit PCM byte arrays from 1..8 input channels into mono (1ch) or stereo (2ch).
     */
    fun mixChannels(chunk: ByteArray, inputChannels: Int, targetChannels: Int): ByteArray {
        val safeIn = inputChannels.coerceIn(1, 8)
        if (safeIn == targetChannels || targetChannels !in 1..2 || chunk.size < safeIn * 2) {
            return chunk
        }
        val frameCount = chunk.size / (safeIn * 2)
        if (frameCount <= 0) return ByteArray(0)
        val shortBuf = ByteBuffer.wrap(chunk, 0, frameCount * safeIn * 2)
            .order(ByteOrder.LITTLE_ENDIAN)
            .asShortBuffer()
        val inSamples = ShortArray(frameCount * safeIn)
        shortBuf.get(inSamples)

        if (targetChannels == 1) {
            val outBytes = ByteArray(frameCount * 2)
            val outBuf = ByteBuffer.wrap(outBytes).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
            for (f in 0 until frameCount) {
                val base = f * safeIn
                var sum = 0L
                for (c in 0 until safeIn) {
                    sum += inSamples[base + c].toLong()
                }
                val mixed = (sum / safeIn).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                outBuf.put(mixed.toShort())
            }
            return outBytes
        }

        // targetChannels == 2
        if (safeIn == 1) {
            val outBytes = ByteArray(frameCount * 4)
            val outBuf = ByteBuffer.wrap(outBytes).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
            for (f in 0 until frameCount) {
                val s = inSamples[f]
                outBuf.put(s)
                outBuf.put(s)
            }
            return outBytes
        }

        // Downmix 3..8ch surround (L, R, C, [LFE], Ls, Rs, [Lrs, Rrs]) to stereo
        val outBytes = ByteArray(frameCount * 4)
        val outBuf = ByteBuffer.wrap(outBytes).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
        val surroundGain = 0.707f
        val lfeGain = 0.25f
        for (f in 0 until frameCount) {
            val base = f * safeIn
            var left = inSamples[base].toFloat()
            var right = inSamples[base + 1].toFloat()

            when (safeIn) {
                3 -> {
                    val center = inSamples[base + 2].toFloat() * surroundGain
                    left += center
                    right += center
                }
                4 -> {
                    left += inSamples[base + 2].toFloat() * surroundGain
                    right += inSamples[base + 3].toFloat() * surroundGain
                }
                5 -> {
                    val center = inSamples[base + 2].toFloat() * surroundGain
                    left += center + inSamples[base + 3].toFloat() * surroundGain
                    right += center + inSamples[base + 4].toFloat() * surroundGain
                }
                else -> {
                    // 6ch (5.1) / 7ch / 8ch (7.1): L, R, C, LFE, Ls, Rs, ...
                    val center = inSamples[base + 2].toFloat() * surroundGain
                    val lfe = inSamples[base + 3].toFloat() * lfeGain
                    left += center + lfe
                    right += center + lfe
                    var c = 4
                    while (c < safeIn) {
                        if (c + 1 < safeIn) {
                            left += inSamples[base + c].toFloat() * surroundGain
                            right += inSamples[base + c + 1].toFloat() * surroundGain
                            c += 2
                        } else {
                            val remCenter = inSamples[base + c].toFloat() * surroundGain
                            left += remCenter
                            right += remCenter
                            c++
                        }
                    }
                }
            }
            outBuf.put(softLimit(left))
            outBuf.put(softLimit(right))
        }
        return outBytes
    }
}
