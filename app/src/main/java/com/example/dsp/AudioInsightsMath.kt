package com.example.dsp

import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sqrt

data class PeakWindowResult(
    val startMs: Long,
    val endMs: Long,
    val energyScore: Float
)

data class BpmEstimate(
    val bpm: Int,
    val confidence: Float,
    val energyLabel: String
)

/**
 * Pure-Kotlin tempo/BPM estimator and peak-window locator for 30s ringtone clipping.
 */
object AudioInsightsMath {

    /**
     * Finds the highest-energy contiguous window of length [windowMs] using a track's waveform envelope.
     */
    fun findPeakWindowFromWaveform(
        waveform: List<Float>,
        durationMs: Long,
        windowMs: Long = 30_000L
    ): PeakWindowResult {
        val safeDur = durationMs.coerceAtLeast(1000L)
        if (waveform.isEmpty() || safeDur <= windowMs) {
            val avg = if (waveform.isEmpty()) 0.5f else waveform.average().toFloat().coerceIn(0f, 1f)
            return PeakWindowResult(0L, safeDur.coerceAtMost(windowMs), avg)
        }

        val count = waveform.size
        val windowBins = ((windowMs.toDouble() / safeDur.toDouble()) * count).roundToInt().coerceIn(1, count)
        var bestStartBin = 0
        var bestScore = -1.0

        for (start in 0..(count - windowBins)) {
            var sum = 0.0
            for (i in start until (start + windowBins)) {
                val v = waveform[i].coerceIn(0f, 1f)
                sum += v * v
            }
            val score = sqrt(sum / windowBins)
            if (score > bestScore) {
                bestScore = score
                bestStartBin = start
            }
        }

        val startMs = ((bestStartBin.toDouble() / count) * safeDur).toLong().coerceIn(0L, (safeDur - windowMs).coerceAtLeast(0L))
        val endMs = (startMs + windowMs).coerceAtMost(safeDur)
        return PeakWindowResult(startMs = startMs, endMs = endMs, energyScore = bestScore.toFloat().coerceIn(0f, 1f))
    }

    /**
     * Estimates tempo (BPM) from PCM samples using half-wave rectified energy onset flux + autocorrelation.
     */
    fun estimateBpmFromSamples(
        samples: ShortArray,
        sampleRateHz: Int,
        minBpm: Int = 65,
        maxBpm: Int = 185
    ): BpmEstimate {
        if (sampleRateHz <= 0 || samples.size < sampleRateHz * 2) {
            return BpmEstimate(bpm = 0, confidence = 0f, energyLabel = "Too Short")
        }

        val hop = (sampleRateHz / 50).coerceAtLeast(128) // ~20ms frames
        val frameCount = samples.size / hop
        if (frameCount < 64) {
            return BpmEstimate(bpm = 0, confidence = 0f, energyLabel = "Low Signal")
        }

        val envelope = FloatArray(frameCount)
        var prevEnergy = 0f
        var avgFlux = 0f
        for (f in 0 until frameCount) {
            val base = f * hop
            var sumSq = 0.0
            for (i in 0 until hop) {
                val s = samples[base + i] / 32768.0
                sumSq += s * s
            }
            val rms = sqrt(sumSq / hop).toFloat()
            val flux = (rms - prevEnergy).coerceAtLeast(0f)
            envelope[f] = flux
            avgFlux += flux
            prevEnergy = rms
        }
        avgFlux /= frameCount
        if (avgFlux < 0.0005f) {
            return BpmEstimate(bpm = 0, confidence = 0f, energyLabel = "Ambient / Flat")
        }

        val framesPerSec = sampleRateHz.toDouble() / hop.toDouble()
        val minLag = ((60.0 * framesPerSec) / maxBpm).roundToInt().coerceAtLeast(1)
        val maxLag = ((60.0 * framesPerSec) / minBpm).roundToInt().coerceAtMost(frameCount / 2)
        if (minLag >= maxLag) {
            return BpmEstimate(bpm = 0, confidence = 0f, energyLabel = "Uncertain")
        }

        var bestLag = minLag
        var bestCorr = -1.0
        var sumCorr = 0.0
        var lagCount = 0

        for (lag in minLag..maxLag) {
            var corr = 0.0
            val upper = frameCount - lag
            for (i in 0 until upper) {
                corr += (envelope[i] * envelope[i + lag]).toDouble()
            }
            val norm = corr / upper
            sumCorr += norm
            lagCount++
            if (norm > bestCorr) {
                bestCorr = norm
                bestLag = lag
            }
        }

        val meanCorr = if (lagCount > 0) sumCorr / lagCount else 0.0
        val confidence = if (meanCorr > 1e-9) ((bestCorr / (meanCorr * 2.2))).toFloat().coerceIn(0f, 1f) else 0f
        val bpm = ((60.0 * framesPerSec) / bestLag).roundToInt().coerceIn(minBpm, maxBpm)

        val energyLabel = when {
            bpm >= 140 -> "High Energy"
            bpm >= 105 -> "Upbeat Groove"
            bpm >= 85 -> "Mid-Tempo"
            else -> "Slow / Chill"
        }
        return BpmEstimate(bpm = bpm, confidence = confidence, energyLabel = energyLabel)
    }

    /**
     * Quick waveform-based energy descriptor when full PCM isn't decoded.
     */
    fun classifyWaveformEnergy(waveform: List<Float>): String {
        if (waveform.isEmpty()) return "Unknown"
        val avg = waveform.average().toFloat()
        val variance = waveform.map { abs(it - avg) }.average().toFloat()
        return when {
            avg > 0.62f && variance > 0.14f -> "High Dynamic Energy"
            avg > 0.55f -> "Full / Loud"
            variance > 0.18f -> "Punchy Transients"
            avg < 0.25f -> "Soft / Ambient"
            else -> "Balanced"
        }
    }
}
