package com.example.dsp

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Hum and rumble notch presets for eliminating AC mains hum (50/60 Hz + harmonics)
 * and low-frequency handling/plosive rumble.
 */
enum class HumNotchPreset(val label: String, val summary: String) {
    OFF("Off", "No notch filtering"),
    HUM_50HZ("50 Hz Hum", "Removes 50/100 Hz EU mains hum"),
    HUM_60HZ("60 Hz Hum", "Removes 60/120 Hz US mains hum"),
    RUMBLE_80HZ("80 Hz Cut", "High-pass removes desk & wind rumble"),
    CLEAN_MIC("Hum + Rumble", "60 Hz notch + 80 Hz high-pass")
}

/**
 * Stateful direct-form-I RBJ biquad stage for mono or stereo interleaved audio.
 */
class BiquadStage(
    private val b0: Double,
    private val b1: Double,
    private val b2: Double,
    private val a1: Double,
    private val a2: Double
) {
    private var x1L = 0.0
    private var x2L = 0.0
    private var y1L = 0.0
    private var y2L = 0.0
    private var x1R = 0.0
    private var x2R = 0.0
    private var y1R = 0.0
    private var y2R = 0.0

    fun processSample(x: Double, channel: Int): Double {
        return if (channel == 0) {
            val y = b0 * x + b1 * x1L + b2 * x2L - a1 * y1L - a2 * y2L
            x2L = x1L
            x1L = x
            y2L = y1L
            y1L = y
            y
        } else {
            val y = b0 * x + b1 * x1R + b2 * x2R - a1 * y1R - a2 * y2R
            x2R = x1R
            x1R = x
            y2R = y1R
            y1R = y
            y
        }
    }
}

/**
 * Pure-Kotlin RBJ Audio EQ Cookbook biquad coefficient generators extracted from [PcmDspProcessor].
 */
object BiquadFilterMath {

    fun createPeakingBiquad(fs: Double, f0: Double, q: Double, gainDb: Double): BiquadStage {
        val a = 10.0.pow(gainDb / 40.0)
        val w0 = 2.0 * PI * f0 / fs
        val cosW0 = cos(w0)
        val alpha = sin(w0) / (2.0 * q)

        val b0 = 1.0 + alpha * a
        val b1 = -2.0 * cosW0
        val b2 = 1.0 - alpha * a
        val a0 = 1.0 + alpha / a
        val a1 = -2.0 * cosW0
        val a2 = 1.0 - alpha / a
        return BiquadStage(b0 / a0, b1 / a0, b2 / a0, a1 / a0, a2 / a0)
    }

    fun createLowShelfBiquad(fs: Double, f0: Double, q: Double, gainDb: Double): BiquadStage {
        val a = 10.0.pow(gainDb / 40.0)
        val w0 = 2.0 * PI * f0 / fs
        val cosW0 = cos(w0)
        val sinW0 = sin(w0)
        val slope = q.coerceIn(0.4, 2.5)
        val alpha = sinW0 / 2.0 * sqrt((a + 1.0 / a) * (1.0 / slope - 1.0) + 2.0).let {
            if (it.isFinite()) it else sinW0 / (2.0 * 0.707)
        }
        val twoSqrtAAlpha = 2.0 * sqrt(a) * alpha

        val b0 = a * ((a + 1.0) - (a - 1.0) * cosW0 + twoSqrtAAlpha)
        val b1 = 2.0 * a * ((a - 1.0) - (a + 1.0) * cosW0)
        val b2 = a * ((a + 1.0) - (a - 1.0) * cosW0 - twoSqrtAAlpha)
        val a0 = (a + 1.0) + (a - 1.0) * cosW0 + twoSqrtAAlpha
        val a1 = -2.0 * ((a - 1.0) + (a + 1.0) * cosW0)
        val a2 = (a + 1.0) + (a - 1.0) * cosW0 - twoSqrtAAlpha
        return BiquadStage(b0 / a0, b1 / a0, b2 / a0, a1 / a0, a2 / a0)
    }

    fun createHighShelfBiquad(fs: Double, f0: Double, q: Double, gainDb: Double): BiquadStage {
        val a = 10.0.pow(gainDb / 40.0)
        val w0 = 2.0 * PI * f0 / fs
        val cosW0 = cos(w0)
        val sinW0 = sin(w0)
        val slope = q.coerceIn(0.4, 2.5)
        val alpha = sinW0 / 2.0 * sqrt((a + 1.0 / a) * (1.0 / slope - 1.0) + 2.0).let {
            if (it.isFinite()) it else sinW0 / (2.0 * 0.707)
        }
        val twoSqrtAAlpha = 2.0 * sqrt(a) * alpha

        val b0 = a * ((a + 1.0) + (a - 1.0) * cosW0 + twoSqrtAAlpha)
        val b1 = -2.0 * a * ((a - 1.0) + (a + 1.0) * cosW0)
        val b2 = a * ((a + 1.0) + (a - 1.0) * cosW0 - twoSqrtAAlpha)
        val a0 = (a + 1.0) - (a - 1.0) * cosW0 + twoSqrtAAlpha
        val a1 = 2.0 * ((a - 1.0) - (a + 1.0) * cosW0)
        val a2 = (a + 1.0) - (a - 1.0) * cosW0 - twoSqrtAAlpha
        return BiquadStage(b0 / a0, b1 / a0, b2 / a0, a1 / a0, a2 / a0)
    }

    fun createNotchBiquad(fs: Double, f0: Double, q: Double = 10.0): BiquadStage {
        val w0 = 2.0 * PI * f0 / fs
        val cosW0 = cos(w0)
        val alpha = sin(w0) / (2.0 * q.coerceIn(1.0, 30.0))

        val b0 = 1.0
        val b1 = -2.0 * cosW0
        val b2 = 1.0
        val a0 = 1.0 + alpha
        val a1 = -2.0 * cosW0
        val a2 = 1.0 - alpha
        return BiquadStage(b0 / a0, b1 / a0, b2 / a0, a1 / a0, a2 / a0)
    }

    fun createHighPassBiquad(fs: Double, f0: Double, q: Double = 0.707): BiquadStage {
        val w0 = 2.0 * PI * f0 / fs
        val cosW0 = cos(w0)
        val alpha = sin(w0) / (2.0 * q.coerceIn(0.4, 10.0))

        val b0 = (1.0 + cosW0) / 2.0
        val b1 = -(1.0 + cosW0)
        val b2 = (1.0 + cosW0) / 2.0
        val a0 = 1.0 + alpha
        val a1 = -2.0 * cosW0
        val a2 = 1.0 - alpha
        return BiquadStage(b0 / a0, b1 / a0, b2 / a0, a1 / a0, a2 / a0)
    }

    fun buildHumNotchStages(sampleRateHz: Int, preset: HumNotchPreset): List<BiquadStage> {
        val fs = sampleRateHz.coerceIn(8000, 192000).toDouble()
        return when (preset) {
            HumNotchPreset.OFF -> emptyList()
            HumNotchPreset.HUM_50HZ -> listOf(
                createNotchBiquad(fs, 50.0, q = 12.0),
                createNotchBiquad(fs, 100.0, q = 14.0)
            )
            HumNotchPreset.HUM_60HZ -> listOf(
                createNotchBiquad(fs, 60.0, q = 12.0),
                createNotchBiquad(fs, 120.0, q = 14.0)
            )
            HumNotchPreset.RUMBLE_80HZ -> listOf(
                createHighPassBiquad(fs, 80.0, q = 0.707)
            )
            HumNotchPreset.CLEAN_MIC -> listOf(
                createHighPassBiquad(fs, 80.0, q = 0.707),
                createNotchBiquad(fs, 60.0, q = 12.0)
            )
        }
    }

    fun applyHumNotch(samples: ShortArray, channels: Int, sampleRateHz: Int, preset: HumNotchPreset): ShortArray {
        val stages = buildHumNotchStages(sampleRateHz, preset)
        if (stages.isEmpty() || samples.isEmpty()) return samples
        val chCount = channels.coerceIn(1, 2)
        val out = ShortArray(samples.size)
        for (i in samples.indices) {
            val ch = i % chCount
            var v = samples[i].toDouble()
            for (stage in stages) v = stage.processSample(v, ch)
            out[i] = LoudnessNormalizer.softLimit(v.toFloat())
        }
        return out
    }
}
