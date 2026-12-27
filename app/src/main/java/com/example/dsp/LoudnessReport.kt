package com.example.dsp

import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.sqrt

data class PlatformReadiness(
    val platform: String,
    val targetLufs: Double,
    val deltaDb: Double,
    val ready: Boolean,
    val note: String
)

data class LoudnessReport(
    val integratedLufs: Double,
    val peakDbfs: Double,
    val crestFactorDb: Double,
    val silencePercent: Float,
    val clippedSamples: Int,
    val totalSamples: Int,
    val platformReadiness: List<PlatformReadiness>
) {
    val isClipping: Boolean get() = clippedSamples > 0 || peakDbfs >= -0.1
}

/**
 * Pure-Kotlin loudness, true-peak approximation, dynamic range, and streaming readiness analyzer.
 */
object LoudnessReportAnalyzer {

    private const val SILENCE_THRESHOLD_NORM = 0.005 // ~-46 dBFS
    private const val CLIP_THRESHOLD = 32700

    fun analyzeSamples(samples: ShortArray): LoudnessReport {
        if (samples.isEmpty()) {
            return buildReport(
                lufs = -70.0,
                peakDbfs = -70.0,
                rmsDbfs = -70.0,
                silencePct = 100f,
                clipped = 0,
                total = 0
            )
        }
        var sumSq = 0.0
        var maxAbs = 0
        var silent = 0
        var clipped = 0
        for (s in samples) {
            val a = abs(s.toInt())
            if (a > maxAbs) maxAbs = a
            if (a >= CLIP_THRESHOLD) clipped++
            val norm = s.toDouble() / 32768.0
            if (abs(norm) < SILENCE_THRESHOLD_NORM) silent++
            sumSq += norm * norm
        }
        val rms = sqrt(sumSq / samples.size)
        val rmsDbfs = if (rms <= 1e-6) -70.0 else (20.0 * log10(rms)).coerceIn(-70.0, 0.0)
        val peakNorm = maxAbs.toDouble() / 32768.0
        val peakDbfs = if (peakNorm <= 1e-6) -70.0 else (20.0 * log10(peakNorm)).coerceIn(-70.0, 0.0)
        val lufs = LoudnessNormalizer.calculateLufs(samples).coerceIn(-70.0, 0.0)
        val silencePct = (silent.toFloat() / samples.size.toFloat()) * 100f

        return buildReport(
            lufs = lufs,
            peakDbfs = peakDbfs,
            rmsDbfs = rmsDbfs,
            silencePct = silencePct,
            clipped = clipped,
            total = samples.size
        )
    }

    /**
     * Estimates a loudness & dynamic-range report from a track's stored normalized peak waveform envelope
     * when raw PCM isn't loaded into memory.
     */
    fun estimateFromWaveform(waveform: List<Float>): LoudnessReport {
        if (waveform.isEmpty()) return analyzeSamples(ShortArray(0))
        val safe = waveform.map { it.coerceIn(0f, 1f) }
        val peak = safe.maxOrNull()?.toDouble()?.coerceAtLeast(1e-5) ?: 1e-5
        val rms = sqrt(safe.map { (it * 0.7071).let { v -> v * v } }.average()).coerceAtLeast(1e-5)
        val peakDbfs = (20.0 * log10(peak)).coerceIn(-70.0, 0.0)
        val rmsDbfs = (20.0 * log10(rms)).coerceIn(-70.0, 0.0)
        val lufs = (rmsDbfs - 0.691).coerceIn(-70.0, 0.0)
        val silentPct = (safe.count { it <= 0.06f }.toFloat() / safe.size.toFloat()) * 100f
        val clippedEst = safe.count { it >= 0.99f }
        return buildReport(
            lufs = lufs,
            peakDbfs = peakDbfs,
            rmsDbfs = rmsDbfs,
            silencePct = silentPct,
            clipped = clippedEst,
            total = safe.size
        )
    }

    private fun buildReport(
        lufs: Double,
        peakDbfs: Double,
        rmsDbfs: Double,
        silencePct: Float,
        clipped: Int,
        total: Int
    ): LoudnessReport {
        val crest = max(0.0, peakDbfs - rmsDbfs)
        val targets = listOf(
            "Spotify / YouTube" to LoudnessNormalizer.TARGET_LUFS_MUSIC,
            "Apple Podcasts" to LoudnessNormalizer.TARGET_LUFS_SPEECH,
            "Broadcast EBU R128" to -23.0
        )
        val readiness = targets.map { (name, target) ->
            val delta = lufs - target
            val ready = abs(delta) <= 2.0 && peakDbfs <= -0.5
            val note = when {
                peakDbfs > -0.5 -> "Peak hot (${"%.1f".format(peakDbfs)} dBFS)"
                ready -> "Ready (${"%+.1f".format(delta)} dB)"
                delta > 2.0 -> "Too loud (${"%+.1f".format(delta)} dB)"
                else -> "Quiet (${"%+.1f".format(delta)} dB)"
            }
            PlatformReadiness(name, target, delta, ready, note)
        }
        return LoudnessReport(
            integratedLufs = lufs,
            peakDbfs = peakDbfs,
            crestFactorDb = crest,
            silencePercent = silencePct.coerceIn(0f, 100f),
            clippedSamples = clipped,
            totalSamples = total,
            platformReadiness = readiness
        )
    }
}
