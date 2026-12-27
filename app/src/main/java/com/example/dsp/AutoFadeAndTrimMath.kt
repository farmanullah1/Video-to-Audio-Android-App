package com.example.dsp

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.log10
import kotlin.math.sin
import kotlin.math.sqrt

enum class FadeCurve(val label: String) {
    LINEAR("Linear"),
    EQUAL_POWER("Equal Power"),
    SMOOTH_S("Smooth S")
}

data class StereoMetrics(
    val leftPeakDbfs: Float,
    val rightPeakDbfs: Float,
    val leftRmsDbfs: Float,
    val rightRmsDbfs: Float,
    val balance: Float,          // -1.0 (hard left) .. 0.0 (center) .. +1.0 (hard right)
    val phaseCorrelation: Float, // -1.0 (out of phase) .. +1.0 (mono-compatible)
    val hasPhaseWarning: Boolean
)

/**
 * Pure-Kotlin helpers for auto-trimming silence edges from waveform envelopes,
 * applying smooth fade curves to PCM audio, and computing stereo phase/balance metrics.
 */
object AutoFadeAndTrimMath {

    /**
     * Finds the active audio range `(startMs, endMs)` by stripping leading and trailing bins
     * at or below [threshold], keeping [padMs] of natural lead-in/out breathing room.
     */
    fun findActiveContentBounds(
        waveform: List<Float>,
        durationMs: Long,
        threshold: Float = 0.055f,
        padMs: Long = 150L
    ): Pair<Long, Long>? {
        if (waveform.isEmpty() || durationMs <= 500L) return null
        val firstIdx = waveform.indexOfFirst { it > threshold }
        val lastIdx = waveform.indexOfLast { it > threshold }
        if (firstIdx < 0 || lastIdx < firstIdx) return null

        val msPerBin = durationMs.toDouble() / waveform.size.toDouble()
        val startMs = ((firstIdx * msPerBin).toLong() - padMs).coerceIn(0L, durationMs)
        val endMs = (((lastIdx + 1) * msPerBin).toLong() + padMs).coerceIn(startMs, durationMs)
        if (endMs - startMs < 400L) return null
        return startMs to endMs
    }

    /**
     * Applies smooth fade-in and fade-out envelopes to interleaved 16-bit PCM samples in-place.
     */
    fun applyFadeEnvelope(
        samples: ShortArray,
        sampleRateHz: Int,
        channels: Int = 1,
        fadeInMs: Int = 0,
        fadeOutMs: Int = 0,
        curve: FadeCurve = FadeCurve.EQUAL_POWER
    ): ShortArray {
        val safeCh = channels.coerceIn(1, 2)
        val safeSr = sampleRateHz.coerceAtLeast(8000)
        val totalFrames = samples.size / safeCh
        if (totalFrames == 0) return samples

        val out = samples.copyOf()
        val inFrames = ((fadeInMs.coerceAtLeast(0) / 1000.0) * safeSr).toInt().coerceAtMost(totalFrames)
        val outFrames = ((fadeOutMs.coerceAtLeast(0) / 1000.0) * safeSr).toInt().coerceAtMost(totalFrames)

        fun shape(t: Float): Float {
            val c = t.coerceIn(0f, 1f)
            return when (curve) {
                FadeCurve.LINEAR -> c
                FadeCurve.EQUAL_POWER -> sin(c * (PI / 2.0)).toFloat()
                FadeCurve.SMOOTH_S -> (0.5 * (1.0 - cos(PI * c))).toFloat()
            }
        }

        for (f in 0 until inFrames) {
            val gain = shape(f.toFloat() / inFrames.coerceAtLeast(1))
            val base = f * safeCh
            for (ch in 0 until safeCh) {
                out[base + ch] = (out[base + ch] * gain).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
            }
        }
        for (f in 0 until outFrames) {
            val frameIdx = totalFrames - outFrames + f
            val gain = shape(1f - (f.toFloat() / outFrames.coerceAtLeast(1)))
            val base = frameIdx * safeCh
            for (ch in 0 until safeCh) {
                out[base + ch] = (out[base + ch] * gain).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
            }
        }
        return out
    }

    /**
     * Computes L/R peak dBFS, RMS dBFS, stereo balance, and Pearson phase correlation.
     */
    fun computeStereoMetrics(samples: ShortArray, channels: Int): StereoMetrics {
        if (samples.isEmpty()) {
            return StereoMetrics(-70f, -70f, -70f, -70f, 0f, 1f, false)
        }
        if (channels < 2) {
            var peak = 0
            var sumSq = 0.0
            for (s in samples) {
                val a = abs(s.toInt())
                if (a > peak) peak = a
                val norm = s.toDouble() / 32768.0
                sumSq += norm * norm
            }
            val rmsDb = normToDbfs(sqrt(sumSq / samples.size))
            val peakDb = normToDbfs(peak / 32768.0)
            return StereoMetrics(peakDb, peakDb, rmsDb, rmsDb, 0f, 1f, false)
        }

        val frames = samples.size / 2
        if (frames == 0) return StereoMetrics(-70f, -70f, -70f, -70f, 0f, 1f, false)

        var peakL = 0
        var peakR = 0
        var sumL2 = 0.0
        var sumR2 = 0.0
        var sumLR = 0.0
        for (f in 0 until frames) {
            val sl = samples[f * 2].toInt()
            val sr = samples[f * 2 + 1].toInt()
            val al = abs(sl)
            val ar = abs(sr)
            if (al > peakL) peakL = al
            if (ar > peakR) peakR = ar
            val l = sl / 32768.0
            val r = sr / 32768.0
            sumL2 += l * l
            sumR2 += r * r
            sumLR += l * r
        }

        val rmsL = sqrt(sumL2 / frames)
        val rmsR = sqrt(sumR2 / frames)
        val denom = sqrt(sumL2 * sumR2)
        val corr = if (denom > 1e-9) (sumLR / denom).toFloat().coerceIn(-1f, 1f) else 1f
        val balDenom = rmsL + rmsR
        val balance = if (balDenom > 1e-6) ((rmsR - rmsL) / balDenom).toFloat().coerceIn(-1f, 1f) else 0f

        return StereoMetrics(
            leftPeakDbfs = normToDbfs(peakL / 32768.0),
            rightPeakDbfs = normToDbfs(peakR / 32768.0),
            leftRmsDbfs = normToDbfs(rmsL),
            rightRmsDbfs = normToDbfs(rmsR),
            balance = balance,
            phaseCorrelation = corr,
            hasPhaseWarning = corr < 0f
        )
    }

    private fun normToDbfs(norm: Double): Float {
        if (norm <= 1e-5) return -70f
        return (20.0 * log10(norm)).toFloat().coerceIn(-70f, 0f)
    }
}
