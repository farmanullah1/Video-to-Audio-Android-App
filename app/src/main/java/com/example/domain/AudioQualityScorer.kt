package com.example.domain

import com.example.data.AudioEntity
import java.util.Locale
import kotlin.math.log10
import kotlin.math.sqrt

/**
 * Fidelity classification derived purely from a track's container/codec, sample rate,
 * bitrate, and channel count.
 */
enum class AudioQualityTier(val label: String) {
    HI_RES("Hi-Res"),
    LOSSLESS("Lossless"),
    STUDIO_HQ("Studio HQ"),
    STANDARD("Standard"),
    COMPACT("Compact")
}

data class TrackQualityReport(
    val tier: AudioQualityTier,
    val sampleRateLabel: String?,
    val channelLabel: String?,
    val crestFactorDb: Float?,
    val clippingRiskCount: Int,
    val peakDbfs: Float? = null,
    val rmsDbfs: Float? = null,
    val estimatedLufs: Float? = null
) {
    val hasPeakWarning: Boolean get() = clippingRiskCount >= 3

    val shortSpec: String
        get() = listOfNotNull(sampleRateLabel, channelLabel).joinToString(" · ")

    val acousticReadout: String?
        get() = buildList {
            estimatedLufs?.let { add(String.format(Locale.US, "~%.1f LUFS", it)) }
            peakDbfs?.let { add(String.format(Locale.US, "%.1f dBpk", it)) }
            rmsDbfs?.let { add(String.format(Locale.US, "%.1f dBFS RMS", it)) }
        }.takeIf { it.isNotEmpty() }?.joinToString(" · ")
}

data class LibraryInsightsSummary(
    val trackCount: Int,
    val totalDurationMs: Long,
    val totalBytes: Long,
    val losslessCount: Int,
    val hiResCount: Int,
    val averageBitrateKbps: Int,
    val peakWarningCount: Int = 0
) {
    val formattedDuration: String
        get() {
            val totalSec = (totalDurationMs / 1000L).coerceAtLeast(0L)
            val hours = totalSec / 3600L
            val mins = (totalSec % 3600L) / 60L
            val secs = totalSec % 60L
            return when {
                hours > 0L -> "${hours}h ${mins}m"
                mins > 0L -> "${mins}m ${secs}s"
                else -> "${secs}s"
            }
        }
}

object AudioQualityScorer {

    private val LOSSLESS_FORMATS = setOf("FLAC", "WAV", "ALAC", "AIFF")

    fun formatSampleRate(sampleRateHz: Int): String? = when {
        sampleRateHz <= 0 -> null
        sampleRateHz % 1000 == 0 -> "${sampleRateHz / 1000} kHz"
        else -> String.format(Locale.US, "%.1f kHz", sampleRateHz / 1000f)
    }

    fun formatChannels(channels: Int): String? = when {
        channels >= 2 -> "Stereo"
        channels == 1 -> "Mono"
        else -> null
    }

    fun classifyTier(
        format: String,
        sampleRateHz: Int,
        bitrateKbps: Int
    ): AudioQualityTier {
        val upper = format.trim().uppercase(Locale.US)
        val isLossless = upper in LOSSLESS_FORMATS
        return when {
            isLossless && sampleRateHz > 48_000 -> AudioQualityTier.HI_RES
            isLossless -> AudioQualityTier.LOSSLESS
            bitrateKbps >= 256 || (bitrateKbps >= 192 && sampleRateHz >= 48_000) -> AudioQualityTier.STUDIO_HQ
            bitrateKbps >= 128 -> AudioQualityTier.STANDARD
            else -> AudioQualityTier.COMPACT
        }
    }

    fun analyzeTrack(record: AudioEntity): TrackQualityReport {
        val tier = classifyTier(record.format, record.sampleRateHz, record.bitrateKbps)
        val wf = record.waveformList
        var peak = 0f
        var sumSq = 0.0
        var clipCount = 0
        if (wf.isNotEmpty()) {
            for (v in wf) {
                val a = kotlin.math.abs(v).coerceIn(0f, 1f)
                if (a > peak) peak = a
                sumSq += (a * a).toDouble()
                if (a >= 0.985f) clipCount++
            }
        }
        val rms = if (wf.isNotEmpty()) sqrt(sumSq / wf.size).toFloat() else 0f
        val crestDb = if (peak > 0.001f && rms > 0.001f) {
            (20.0 * log10((peak / rms).toDouble())).toFloat().coerceIn(0f, 36f)
        } else null
        val peakDbfs = if (peak > 0.0001f) {
            (20.0 * log10(peak.toDouble())).toFloat().coerceIn(-60f, 0f)
        } else null
        val rmsDbfs = if (rms > 0.0001f) {
            (20.0 * log10(rms.toDouble())).toFloat().coerceIn(-60f, 0f)
        } else null
        // Approximate integrated LUFS offset from envelope RMS (-0.691 dB ITU-R BS.1770 baseline).
        val estimatedLufs = rmsDbfs?.let { (it - 0.691f).coerceIn(-60f, 0f) }

        return TrackQualityReport(
            tier = tier,
            sampleRateLabel = formatSampleRate(record.sampleRateHz),
            channelLabel = formatChannels(record.channels),
            crestFactorDb = crestDb,
            clippingRiskCount = clipCount,
            peakDbfs = peakDbfs,
            rmsDbfs = rmsDbfs,
            estimatedLufs = estimatedLufs
        )
    }

    fun summarizeLibrary(records: List<AudioEntity>): LibraryInsightsSummary {
        if (records.isEmpty()) {
            return LibraryInsightsSummary(0, 0L, 0L, 0, 0, 0, 0)
        }
        var totalDur = 0L
        var totalBytes = 0L
        var lossless = 0
        var hiRes = 0
        var peakWarnings = 0
        var bitrateSum = 0L
        var bitrateCount = 0
        for (r in records) {
            totalDur += r.durationMs.coerceAtLeast(0L)
            totalBytes += r.fileSizeBytes.coerceAtLeast(0L)
            val report = analyzeTrack(r)
            when (report.tier) {
                AudioQualityTier.HI_RES -> {
                    hiRes++
                    lossless++
                }
                AudioQualityTier.LOSSLESS -> lossless++
                else -> Unit
            }
            if (report.hasPeakWarning) {
                peakWarnings++
            }
            if (r.bitrateKbps > 0) {
                bitrateSum += r.bitrateKbps
                bitrateCount++
            }
        }
        val avgBr = if (bitrateCount > 0) (bitrateSum / bitrateCount).toInt() else 0
        return LibraryInsightsSummary(
            trackCount = records.size,
            totalDurationMs = totalDur,
            totalBytes = totalBytes,
            losslessCount = lossless,
            hiResCount = hiRes,
            averageBitrateKbps = avgBr,
            peakWarningCount = peakWarnings
        )
    }
}
