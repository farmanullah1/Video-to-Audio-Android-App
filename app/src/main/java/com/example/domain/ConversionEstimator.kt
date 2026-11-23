package com.example.domain

import com.example.ui.convert.GlobalConversionOptions
import com.example.ui.convert.ItemCustomSettings

object ConversionEstimator {

    fun estimateProbeBytes(
        probe: MediaProbe,
        custom: ItemCustomSettings?,
        global: GlobalConversionOptions
    ): Long {
        if (!probe.isConvertible) return 0L
        val totalMs = probe.durationMs ?: 0L
        val startMs = (custom?.startMs ?: 0L).coerceIn(0L, totalMs)
        val rawEndMs = custom?.endMs ?: totalMs
        val endMs = if (rawEndMs > startMs) rawEndMs.coerceAtMost(totalMs) else totalMs
        val effectiveMs = (endMs - startMs).coerceAtLeast(0L)
        if (effectiveMs == 0L) return 0L

        val format = custom?.format ?: global.format
        val bitrateKbps = custom?.bitrateKbps ?: global.bitrateKbps
        val track = probe.track(custom?.selectedTrackIndex ?: 0) ?: probe.audioTracks.firstOrNull()
        val effectiveRate = if (global.sampleRateHz > 0) global.sampleRateHz else (track?.sampleRate ?: 44100)

        return estimateAudioBytes(
            durationMs = effectiveMs,
            format = format,
            bitrateKbps = bitrateKbps,
            sampleRateHz = effectiveRate,
            channels = global.channels,
            sourceBitrateBps = track?.bitrate
        )
    }

    fun estimateAudioBytes(
        durationMs: Long,
        format: OutputFormat,
        bitrateKbps: Int,
        sampleRateHz: Int,
        channels: Int,
        sourceBitrateBps: Long? = null
    ): Long {
        if (durationMs <= 0L) return 0L
        val resolvedRate = if (sampleRateHz > 0) sampleRateHz else 44100
        val safeRate = resolvedRate.coerceIn(8000, 48000)
        val safeChannels = channels.coerceIn(1, 2)

        return when (format) {
            OutputFormat.WAV -> {
                (durationMs * safeRate.toLong() * safeChannels.toLong() * 2L) / 1000L + 44L
            }
            OutputFormat.FLAC -> {
                val pcmBytes = (durationMs * safeRate.toLong() * safeChannels.toLong() * 2L) / 1000L
                (pcmBytes * 0.55).toLong()
            }
            OutputFormat.ORIGINAL -> {
                val srcKbps = ((sourceBitrateBps ?: 192_000L) / 1000L).coerceIn(32L, 1536L)
                (durationMs * srcKbps * 1000L) / (8L * 1000L)
            }
            OutputFormat.MP3, OutputFormat.M4A, OutputFormat.OGG -> {
                (durationMs * bitrateKbps.toLong() * 1000L) / (8L * 1000L)
            }
        }
    }

    fun estimateQueueBytes(
        probes: List<MediaProbe>,
        customSettings: Map<String, ItemCustomSettings>,
        global: GlobalConversionOptions
    ): Long {
        return probes.filter { it.isConvertible }.sumOf { probe ->
            estimateProbeBytes(
                probe = probe,
                custom = customSettings[probe.uri.toString()],
                global = global
            )
        }
    }

    fun estimateMergeBytes(
        totalDurationMs: Long,
        format: OutputFormat,
        bitrateKbps: Int = 192,
        sampleRateHz: Int = 44100,
        channels: Int = 2
    ): Long {
        return estimateAudioBytes(
            durationMs = totalDurationMs,
            format = format,
            bitrateKbps = bitrateKbps,
            sampleRateHz = sampleRateHz,
            channels = channels
        )
    }

    fun effectiveDurationMs(
        probes: List<MediaProbe>,
        customSettings: Map<String, ItemCustomSettings>
    ): Long {
        return probes.filter { it.isConvertible }.sumOf { probe ->
            val totalMs = probe.durationMs ?: 0L
            val custom = customSettings[probe.uri.toString()]
            val startMs = (custom?.startMs ?: 0L).coerceIn(0L, totalMs)
            val rawEndMs = custom?.endMs ?: totalMs
            val endMs = if (rawEndMs > startMs) rawEndMs.coerceAtMost(totalMs) else totalMs
            (endMs - startMs).coerceAtLeast(0L)
        }
    }
}
