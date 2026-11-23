package com.example.engine

import android.os.Build
import com.example.domain.JobSpec
import com.example.domain.MediaProbe
import com.example.domain.OutputFormat

class EngineRouter {

    private val streamCopyEngine = StreamCopyEngine()
    private val wavEngine = WavEngine()
    private val muxedAudioEngine = MuxedAudioEngine()

    private val engines: List<AudioEngine> = listOf(
        streamCopyEngine,
        wavEngine,
        muxedAudioEngine
    )

    fun select(spec: JobSpec, probe: MediaProbe): AudioEngine {
        return engines.firstOrNull { it.canHandle(spec, probe) }
            ?: muxedAudioEngine
    }

    fun resolveExtension(spec: JobSpec, probe: MediaProbe): String {
        val caps = CapabilityProber.probe()
        return when (spec.format) {
            OutputFormat.ORIGINAL -> {
                if (streamCopyEngine.canHandle(spec, probe)) {
                    val track = probe.track(spec.selectedAudioTrackIndex) ?: probe.audioTracks.firstOrNull()
                    OutputFormat.ORIGINAL.resolvedExt(track?.codec)
                } else {
                    "m4a"
                }
            }
            OutputFormat.WAV -> "wav"
            OutputFormat.M4A -> "m4a"
            OutputFormat.MP3 -> if (caps.hasMp3) "mp3" else "m4a"
            OutputFormat.FLAC -> if (caps.hasFlac) "flac" else "m4a"
            OutputFormat.OGG -> {
                val canOggOpus = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && caps.hasOpus
                if (canOggOpus) "ogg" else "m4a"
            }
        }
    }

    fun resolveMime(spec: JobSpec, probe: MediaProbe): String {
        return mimeForExtension(resolveExtension(spec, probe))
    }

    companion object {
        fun isFallbackToM4a(
            format: OutputFormat,
            caps: ProbedCapabilities = CapabilityProber.probe()
        ): Boolean {
            return when (format) {
                OutputFormat.MP3 -> !caps.hasMp3
                OutputFormat.FLAC -> !caps.hasFlac
                OutputFormat.OGG -> !(Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && caps.hasOpus)
                else -> false
            }
        }

        fun resolveFormatExtension(
            format: OutputFormat,
            caps: ProbedCapabilities = CapabilityProber.probe()
        ): String {
            return when (format) {
                OutputFormat.WAV -> "wav"
                OutputFormat.MP3 -> if (caps.hasMp3) "mp3" else "m4a"
                OutputFormat.FLAC -> if (caps.hasFlac) "flac" else "m4a"
                OutputFormat.OGG -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && caps.hasOpus) "ogg" else "m4a"
                OutputFormat.M4A, OutputFormat.ORIGINAL -> "m4a"
            }
        }

        fun mimeForExtension(ext: String): String {
            return when (ext.lowercase()) {
                "wav" -> "audio/wav"
                "flac" -> "audio/flac"
                "ogg", "opus" -> "audio/ogg"
                "mp3" -> "audio/mpeg"
                else -> "audio/mp4"
            }
        }
    }
}
