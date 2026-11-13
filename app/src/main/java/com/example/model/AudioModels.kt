package com.example.model

import android.net.Uri
import androidx.room.Entity
import androidx.room.PrimaryKey

enum class AudioFormat(
    val displayName: String,
    val extension: String,
    val mimeType: String,
    val supportsBitrate: Boolean
) {
    MP3("MP3", "mp3", "audio/mpeg", true),
    WAV("WAV", "wav", "audio/wav", false),
    AAC("AAC", "aac", "audio/aac", true),
    M4A("M4A", "m4a", "audio/mp4", true)
}

enum class AudioBitrate(val kbps: Int, val label: String) {
    KBPS_128(128, "128k"),
    KBPS_192(192, "192k"),
    KBPS_256(256, "256k"),
    KBPS_320(320, "320k")
}

enum class AudioSampleRate(val hz: Int, val label: String) {
    HZ_44100(44100, "44.1 kHz"),
    HZ_48000(48000, "48.0 kHz")
}

enum class AudioChannels(val count: Int, val label: String) {
    STEREO(2, "Stereo (2ch)"),
    MONO(1, "Mono (1ch)")
}

enum class QueueStatus {
    PENDING,
    EXTRACTING,
    COMPLETED,
    FAILED,
    CANCELLED
}

data class QueueItem(
    val id: String,
    val uri: Uri,
    val fileName: String,
    val durationMs: Long,
    val sizeBytes: Long,
    val format: AudioFormat,
    val bitrate: AudioBitrate,
    val sampleRate: AudioSampleRate,
    val channels: AudioChannels,
    val status: QueueStatus = QueueStatus.PENDING,
    val progress: Float = 0f,
    val errorMessage: String? = null,
    // Trimming & Studio enhancements
    val startMs: Long = 0L,
    val endMs: Long = 0L, // 0 means full duration
    val gainMultiplier: Float = 1.0f, // 1.0f = 100%, 2.0f = 200%, 3.0f = 300%
    val fadeInOut: Boolean = false,
    val customTitle: String? = null,
    val customArtist: String? = null
) {
    val effectiveEndMs: Long
        get() = if (endMs > startMs) endMs else durationMs

    val effectiveDurationMs: Long
        get() = (effectiveEndMs - startMs).coerceAtLeast(0L)
}

@Entity(tableName = "audio_records")
data class AudioRecord(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val title: String,
    val artist: String = "AuraExtract",
    val originalFileName: String,
    val outputFileName: String,
    val filePath: String,
    val format: String,
    val bitrateKbps: Int,
    val sampleRateHz: Int,
    val channels: Int,
    val durationMs: Long,
    val fileSizeBytes: Long,
    val timestamp: Long = System.currentTimeMillis(),
    val waveformPoints: String = "",
    val isMusicExported: Boolean = false,
    val isRingtoneExported: Boolean = false
) {
    val waveformList: List<Float>
        get() = if (waveformPoints.isBlank()) {
            emptyList()
        } else {
            waveformPoints.split(",").mapNotNull { it.toFloatOrNull() }
        }
}
