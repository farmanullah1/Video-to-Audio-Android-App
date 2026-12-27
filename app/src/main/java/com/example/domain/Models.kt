package com.example.domain

import android.net.Uri

enum class OutputFormat(
    val ext: String,
    val mime: String,
    val lossless: Boolean,
    val maxSampleRate: Int,
    val hasBitrate: Boolean,
    val label: String
) {
    MP3("mp3", "audio/mpeg", false, 48_000, true, "MP3"),
    M4A("m4a", "audio/mp4", false, 48_000, true, "M4A (AAC)"),
    WAV("wav", "audio/wav", true, 192_000, false, "WAV (Lossless)"),
    FLAC("flac", "audio/flac", true, 96_000, false, "FLAC"),
    OGG("ogg", "audio/ogg", false, 48_000, true, "OGG (Vorbis/Opus)"),
    ORIGINAL("", "", false, Int.MAX_VALUE, false, "Original (No Re-encode)");

    fun resolvedExt(sourceCodec: String?): String {
        if (this != ORIGINAL) return ext
        return when (sourceCodec?.lowercase()) {
            "aac", "audio/mp4a-latm" -> "m4a"
            "opus", "audio/opus" -> "opus"
            "vorbis", "audio/vorbis" -> "ogg"
            "flac", "audio/flac" -> "flac"
            "mp3", "audio/mpeg" -> "mp3"
            else -> "m4a"
        }
    }

    fun resolvedMime(sourceCodec: String?): String {
        if (this != ORIGINAL) return mime
        return when (sourceCodec?.lowercase()) {
            "aac", "audio/mp4a-latm" -> "audio/mp4"
            "opus", "audio/opus" -> "audio/ogg"
            "vorbis", "audio/vorbis" -> "audio/ogg"
            "flac", "audio/flac" -> "audio/flac"
            "mp3", "audio/mpeg" -> "audio/mpeg"
            else -> "audio/mp4"
        }
    }
}

enum class Preset(val label: String, val description: String) {
    MUSIC("Music", "192 kbps high quality AAC/MP3 stereo"),
    VOICE("Voice", "64 kbps mono tuned for spoken clarity"),
    PODCAST("Podcast", "96 kbps mono with loudness normalization"),
    CLEAN_PODCAST("Clean Podcast", "Noise gate, trim silence, vocal EQ & -16 LUFS leveling"),
    RINGTONE("Ringtone", "128 kbps max 30s audio for notifications"),
    ORIGINAL("Original", "Direct stream copy without re-encoding"),
    LOSSLESS("Lossless", "Uncompressed 16-bit PCM WAV master")
}

data class AudioTrack(
    val index: Int,
    val codec: String?,
    val language: String?,
    val sampleRate: Int?,
    val channels: Int?,
    val bitrate: Long?,
    val isDefault: Boolean = false
)

data class MediaProbe(
    val uri: Uri,
    val displayName: String,
    val sizeBytes: Long?,
    val mimeType: String?,
    val durationMs: Long?,
    val container: String?,
    val videoCodec: String?,
    val audioTracks: List<AudioTrack>,
    val probeError: String? = null,
    val thumbnailUri: String? = null,
    val hasSubtitles: Boolean = false
) {
    fun track(i: Int) = audioTracks.firstOrNull { it.index == i }
    val isConvertible: Boolean get() = probeError == null && audioTracks.isNotEmpty()
}

data class StorageStats(
    val libraryBytes: Long = 0L,
    val cacheBytes: Long = 0L,
    val availableBytes: Long = 0L,
    val trackCount: Int = 0
)

data class Trim(val startMs: Long?, val endMs: Long?)

data class Effects(
    val normalizeLoudness: Boolean = false,
    val volumeDb: Float = 0f,
    val gainMultiplier: Float = 1.0f,
    val fadeInMs: Long = 0,
    val fadeOutMs: Long = 0,
    val noiseReduction: Boolean = false,
    val trimSilence: Boolean = false,
    val eqBands: List<Int> = emptyList(),
    val eqQFactors: List<Float> = emptyList(),
    val eqFilterTypes: List<com.example.dsp.EqFilterType> = emptyList(),
    val bassBoostStrength: Int = 0,
    val vocalEnhancer: Boolean = false,
    val bakeSpeed: Float = 1.0f,
    val bakePitch: Float = 1.0f,
    val compressDynamics: Boolean = false,
    val vocalRemover: Boolean = false,
    val vocalRemoverStrength: Float = 0.92f,
    val humNotchPreset: com.example.dsp.HumNotchPreset = com.example.dsp.HumNotchPreset.OFF,
    val targetLufs: Double = -14.0,
    val gainEnvelope: com.example.dsp.GainEnvelopeConfig = com.example.dsp.GainEnvelopeConfig(),
    val clarityDynamics: com.example.dsp.ClarityDynamicsState = com.example.dsp.ClarityDynamicsState(),
    val spatialReverb: com.example.dsp.SpatialReverbState = com.example.dsp.SpatialReverbState()
) {
    fun hasBakedEq(): Boolean =
        eqBands.any { it != 0 } || bassBoostStrength > 0 || vocalEnhancer ||
            humNotchPreset != com.example.dsp.HumNotchPreset.OFF

    fun hasBakedSpeedOrPitch(): Boolean =
        kotlin.math.abs(bakeSpeed - 1.0f) > 0.01f || kotlin.math.abs(bakePitch - 1.0f) > 0.01f

    fun hasMasteringFx(): Boolean =
        compressDynamics || vocalRemover || clarityDynamics.hasActiveProcessing ||
            gainEnvelope.hasActiveEnvelope || spatialReverb.isActive

    fun any() = normalizeLoudness ||
        volumeDb != 0f ||
        gainMultiplier != 1.0f ||
        fadeInMs > 0 ||
        fadeOutMs > 0 ||
        noiseReduction ||
        trimSilence ||
        hasBakedEq() ||
        hasBakedSpeedOrPitch() ||
        hasMasteringFx()
}

enum class JobState {
    QUEUED,
    RUNNING,
    POST_PROCESSING,
    SAVING,
    VERIFYING,
    COMPLETED,
    FAILED,
    CANCELLED,
    INTERRUPTED
}

data class JobSpec(
    val jobId: String,
    val sourceId: String,
    val format: OutputFormat = OutputFormat.MP3,
    val bitrateKbps: Int? = 192,
    val sampleRateHz: Int? = 44100,
    val channels: Int? = 2,
    val selectedAudioTrackIndex: Int = 0,
    val trim: Trim? = null,
    val effects: Effects = Effects(),
    val outputBaseName: String = "audio_output",
    val artist: String = "Video to Audio Tool",
    val album: String = "",
    val transcribe: Boolean = false,
    val lyrics: Boolean = false
)

sealed interface EngineEvent {
    data class Stage(val stage: String) : EngineEvent
    data class Progress(val fraction: Float) : EngineEvent
    data class Finished(
        val tempFile: java.io.File,
        val durationMs: Long,
        val sampleRate: Int,
        val channels: Int,
        val bitrateKbps: Int,
        val waveformPoints: String
    ) : EngineEvent
}

sealed interface AppError {
    val message: String

    data object UnsupportedFormat : AppError {
        override val message = "This video's audio format is not supported on this device."
    }
    data object MissingAudioStream : AppError {
        override val message = "This video has no audio track."
    }
    data object CorruptedMedia : AppError {
        override val message = "This file appears to be damaged or truncated."
    }
    data object PermissionDenied : AppError {
        override val message = "Access permission to this file has expired."
    }
    data object InsufficientStorage : AppError {
        override val message = "Not enough storage space available on device."
    }
    data object EncoderUnavailable : AppError {
        override val message = "Selected audio encoder is not available on this device."
    }
    data object OutputWriteFailed : AppError {
        override val message = "Could not write audio to destination storage."
    }
    data object Cancelled : AppError {
        override val message = "Conversion was cancelled by user."
    }
    data class Failed(val reason: String, val detail: String? = null) : AppError {
        override val message = "Conversion failed: $reason"
    }
}
