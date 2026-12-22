package com.example.dsp

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

enum class HeadroomStatus(val label: String) {
    OK("OK"),
    WARN("Hot"),
    CLIP("Clip Risk")
}

data class DynamicsMeterSample(
    val inputLevelFraction: Float = 0f,
    val outputLevelFraction: Float = 0f,
    val gainReductionDb: Float = 0f,
    val momentaryLufs: Float = -60f,
    val shortTermLufs: Float = -60f,
    val peakDbFs: Float = -60f,
    val headroomStatus: HeadroomStatus = HeadroomStatus.OK
)

object EqCurveMath {

    val CENTER_FREQUENCIES_HZ = floatArrayOf(60f, 230f, 910f, 3600f, 14000f)
    const val MIN_FREQ_HZ = 30f
    const val MAX_FREQ_HZ = 18000f
    const val SAMPLE_RATE_HZ = 44100.0
    const val WARN_PEAK_DBFS = -1.0f
    const val CLIP_PEAK_DBFS = -0.2f

    private data class BiquadCoeff(
        val b0: Double,
        val b1: Double,
        val b2: Double,
        val a1: Double,
        val a2: Double
    )

    fun frequencyToLogFraction(freqHz: Float): Float {
        val clamped = freqHz.coerceIn(MIN_FREQ_HZ, MAX_FREQ_HZ)
        val num = ln(clamped / MIN_FREQ_HZ)
        val den = ln(MAX_FREQ_HZ / MIN_FREQ_HZ)
        return (num / den).coerceIn(0f, 1f)
    }

    fun logFractionToFrequency(fraction: Float): Float {
        val clamped = fraction.coerceIn(0f, 1f)
        return (MIN_FREQ_HZ * (MAX_FREQ_HZ / MIN_FREQ_HZ).pow(clamped)).coerceIn(MIN_FREQ_HZ, MAX_FREQ_HZ)
    }

    fun classifyHeadroom(peakDbFs: Float): HeadroomStatus = when {
        peakDbFs > CLIP_PEAK_DBFS -> HeadroomStatus.CLIP
        peakDbFs > WARN_PEAK_DBFS -> HeadroomStatus.WARN
        else -> HeadroomStatus.OK
    }

    /**
     * Evaluates the composite magnitude response in dB (clamped to [-15f, +15f])
     * across [pointCount] logarithmically spaced frequencies between 30 Hz and 18 kHz,
     * matching the RBJ biquad math used by [PcmDspProcessor.BiquadEqFilterChain].
     */
    fun evaluateResponseCurveDb(
        bandLevelsDb: List<Int>,
        bassBoostStrength: Int,
        vocalEnhancer: Boolean,
        enabled: Boolean = true,
        pointCount: Int = 56,
        qFactors: List<Float> = List(5) { EqualizerState.DEFAULT_Q_FACTOR },
        filterTypes: List<EqFilterType> = List(5) { EqFilterType.PEAKING }
    ): List<Float> {
        if (pointCount <= 1) return listOf(0f)
        if (!enabled) return List(pointCount) { 0f }

        val stages = buildStages(bandLevelsDb, bassBoostStrength, vocalEnhancer, qFactors, filterTypes)
        if (stages.isEmpty()) return List(pointCount) { 0f }

        return List(pointCount) { idx ->
            val t = idx.toFloat() / (pointCount - 1).toFloat()
            val freqHz = logFractionToFrequency(t).toDouble()
            val w = 2.0 * PI * freqHz / SAMPLE_RATE_HZ
            val cosW = cos(w)
            val cos2W = cos(2.0 * w)
            val sinW = sin(w)
            val sin2W = sin(2.0 * w)

            var totalMagSq = 1.0
            for (s in stages) {
                val numRe = s.b0 + s.b1 * cosW + s.b2 * cos2W
                val numIm = -(s.b1 * sinW + s.b2 * sin2W)
                val denRe = 1.0 + s.a1 * cosW + s.a2 * cos2W
                val denIm = -(s.a1 * sinW + s.a2 * sin2W)
                val denSq = (denRe * denRe + denIm * denIm).coerceAtLeast(1e-12)
                val stageMagSq = (numRe * numRe + numIm * numIm) / denSq
                totalMagSq *= stageMagSq
            }
            val db = 10.0 * log10(totalMagSq.coerceAtLeast(1e-6))
            db.toFloat().coerceIn(-15f, 15f)
        }
    }

    /**
     * Computes live input level, post-compressor output level, dB of gain reduction,
     * momentary/short-term LUFS estimates, and peak headroom status.
     */
    fun computeDynamicsMeterSample(
        spectrumBands: List<Float>,
        isPlaying: Boolean,
        compressDynamics: Boolean,
        equalizerState: EqualizerState,
        prevShortTermLufs: Float = -60f
    ): DynamicsMeterSample {
        if (!isPlaying || spectrumBands.isEmpty()) {
            return DynamicsMeterSample()
        }
        var sumSq = 0.0
        var peakBand = 0f
        for (band in spectrumBands) {
            val v = band.coerceIn(0f, 1f)
            if (v > peakBand) peakBand = v
            val vd = v.toDouble()
            sumSq += vd * vd
        }
        val rms = sqrt(sumSq / spectrumBands.size).toFloat().coerceIn(0f, 1f)
        val eqTiltDb = if (equalizerState.isEnabled) {
            val avgBand = equalizerState.bandLevels.take(5).average().toFloat()
            val maxPositiveBand = (equalizerState.bandLevels.take(5).maxOrNull() ?: 0).coerceAtLeast(0).toFloat()
            val bassTilt = (equalizerState.bassBoostStrength / 1000f) * 2.2f
            (avgBand * 0.35f + maxPositiveBand * 0.2f + bassTilt).coerceIn(-6f, 9f)
        } else 0f

        val eqScale = 10f.pow(eqTiltDb / 20f)
        val inputLevel = (rms * eqScale).coerceIn(0f, 1f)
        val inputDb = if (inputLevel <= 0.001f) -60f else (20f * log10(inputLevel)).coerceIn(-60f, 0f)
        val rawPeakDb = if (peakBand <= 0.001f) -60f else (20f * log10(peakBand) + eqTiltDb).coerceIn(-60f, 6f)

        val (outDb, gainReduction, peakOutDb) = if (!compressDynamics) {
            Triple(inputDb, 0f, rawPeakDb)
        } else {
            val thresholdDb = -18f
            val ratio = 3.5f
            val makeupDb = 2.5f
            val overThreshold = (inputDb - thresholdDb).coerceAtLeast(0f)
            val gr = if (overThreshold > 0f) {
                overThreshold * (1f - 1f / ratio)
            } else 0f
            val limitedOut = (inputDb - gr + makeupDb).coerceIn(-60f, -0.5f)
            val limitedPeak = (rawPeakDb - gr + makeupDb).coerceAtMost(-0.5f).coerceIn(-60f, 6f)
            Triple(limitedOut, gr.coerceIn(0f, 18f), limitedPeak)
        }

        val outFraction = 10f.pow(outDb / 20f).coerceIn(0f, 1f)
        val momentaryLufs = (outDb - 0.691f).coerceIn(-60f, 0f)
        val shortTermLufs = if (prevShortTermLufs <= -59f) {
            momentaryLufs
        } else {
            (prevShortTermLufs * 0.85f + momentaryLufs * 0.15f).coerceIn(-60f, 0f)
        }

        return DynamicsMeterSample(
            inputLevelFraction = inputLevel,
            outputLevelFraction = outFraction,
            gainReductionDb = gainReduction,
            momentaryLufs = momentaryLufs,
            shortTermLufs = shortTermLufs,
            peakDbFs = peakOutDb.coerceIn(-60f, 6f),
            headroomStatus = classifyHeadroom(peakOutDb)
        )
    }

    private fun buildStages(
        bandLevelsDb: List<Int>,
        bassBoostStrength: Int,
        vocalEnhancer: Boolean,
        qFactors: List<Float>,
        filterTypes: List<EqFilterType>
    ): List<BiquadCoeff> {
        val built = mutableListOf<BiquadCoeff>()
        val bassBonus0 = (bassBoostStrength.coerceIn(0, 1000) / 1000.0) * 6.0
        val bassBonus1 = (bassBoostStrength.coerceIn(0, 1000) / 1000.0) * 3.0

        CENTER_FREQUENCIES_HZ.forEachIndexed { idx, freq ->
            var db = bandLevelsDb.getOrElse(idx) { 0 }.toDouble().coerceIn(-12.0, 12.0)
            if (idx == 0) db = (db + bassBonus0).coerceIn(-12.0, 15.0)
            if (idx == 1) db = (db + bassBonus1).coerceIn(-12.0, 15.0)
            if (vocalEnhancer && idx == 0) db = (db - 2.0).coerceIn(-12.0, 12.0)
            if (vocalEnhancer && idx == 3) db = (db + 3.0).coerceIn(-12.0, 15.0)
            if (abs(db) >= 0.25) {
                val q = qFactors.getOrElse(idx) { EqualizerState.DEFAULT_Q_FACTOR }
                    .coerceIn(EqualizerState.MIN_Q_FACTOR, EqualizerState.MAX_Q_FACTOR)
                    .toDouble()
                val fType = filterTypes.getOrElse(idx) { EqFilterType.PEAKING }
                val stage = when (fType) {
                    EqFilterType.PEAKING -> createPeakingBiquad(SAMPLE_RATE_HZ, freq.toDouble(), q, db)
                    EqFilterType.LOW_SHELF -> createLowShelfBiquad(SAMPLE_RATE_HZ, freq.toDouble(), q, db)
                    EqFilterType.HIGH_SHELF -> createHighShelfBiquad(SAMPLE_RATE_HZ, freq.toDouble(), q, db)
                }
                built.add(stage)
            }
        }
        if (vocalEnhancer) {
            built.add(createPeakingBiquad(SAMPLE_RATE_HZ, 2800.0, q = 1.2, gainDb = 2.5))
        }
        return built
    }

    private fun createPeakingBiquad(fs: Double, f0: Double, q: Double, gainDb: Double): BiquadCoeff {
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

        return BiquadCoeff(b0 / a0, b1 / a0, b2 / a0, a1 / a0, a2 / a0)
    }

    private fun createLowShelfBiquad(fs: Double, f0: Double, q: Double, gainDb: Double): BiquadCoeff {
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

        return BiquadCoeff(b0 / a0, b1 / a0, b2 / a0, a1 / a0, a2 / a0)
    }

    private fun createHighShelfBiquad(fs: Double, f0: Double, q: Double, gainDb: Double): BiquadCoeff {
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

        return BiquadCoeff(b0 / a0, b1 / a0, b2 / a0, a1 / a0, a2 / a0)
    }
}
