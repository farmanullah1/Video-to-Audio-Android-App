package com.example.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "audio_records")
data class AudioEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val title: String,
    val artist: String = "Unknown Artist",
    val album: String = "",
    val genre: String = "General",
    val year: String = "",
    val albumArtUri: String? = null,
    val originalFileName: String,
    val outputFileName: String,
    val filePath: String,
    val uriString: String,
    val format: String,
    val bitrateKbps: Int,
    val sampleRateHz: Int,
    val channels: Int,
    val durationMs: Long,
    val fileSizeBytes: Long,
    val favorite: Boolean = false,
    val timestamp: Long = System.currentTimeMillis(),
    val waveformPoints: String = "",
    val transcriptText: String = "",
    val lyricsText: String = "",
    val collectionName: String = ""
) {
    val waveformList: List<Float>
        get() = if (waveformPoints.isBlank()) emptyList() else waveformPoints.split(",").mapNotNull { it.toFloatOrNull() }
}

@Entity(tableName = "naming_presets")
data class NamingPresetEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val name: String,
    val template: String,
    val isDefault: Boolean = false
)
