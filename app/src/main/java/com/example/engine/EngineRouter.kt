package com.example.engine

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
        return if (spec.format == OutputFormat.ORIGINAL) {
            val track = probe.track(spec.selectedAudioTrackIndex) ?: probe.audioTracks.firstOrNull()
            OutputFormat.ORIGINAL.resolvedExt(track?.codec)
        } else {
            spec.format.ext
        }
    }
}
