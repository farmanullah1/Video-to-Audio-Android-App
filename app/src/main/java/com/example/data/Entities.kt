package com.example.data

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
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
    val collectionName: String = "",
    val smartTags: String = "",
    val aiSummary: String = "",
    val syncId: String = "",
    val updatedAtMs: Long = System.currentTimeMillis()
) {
    val waveformList: List<Float>
        get() = if (waveformPoints.isBlank()) emptyList() else waveformPoints.split(",").mapNotNull { it.toFloatOrNull() }

    val smartTagList: List<String>
        get() = smartTags.split(",").map { it.trim() }.filter { it.isNotEmpty() }.distinct()

    fun effectiveSyncId(): String = syncId.ifBlank { "trk_${id}_$timestamp" }
}

@Entity(
    tableName = "audio_bookmarks",
    foreignKeys = [
        ForeignKey(
            entity = AudioEntity::class,
            parentColumns = ["id"],
            childColumns = ["recordId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["recordId"])]
)
data class BookmarkEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val recordId: Long,
    val positionMs: Long,
    val label: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val syncId: String = ""
) {
    fun effectiveSyncId(trackSyncId: String): String =
        syncId.ifBlank { "bm_${id}_${trackSyncId}_$positionMs" }
}

@Entity(tableName = "playlists")
data class PlaylistEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val name: String,
    val description: String = "",
    val accentHex: String = "#007AFF",
    val syncId: String = "",
    val createdAtMs: Long = System.currentTimeMillis(),
    val updatedAtMs: Long = System.currentTimeMillis()
) {
    fun effectiveSyncId(): String = syncId.ifBlank { "pl_${id}_$createdAtMs" }
}

@Entity(
    tableName = "playlist_items",
    foreignKeys = [
        ForeignKey(
            entity = PlaylistEntity::class,
            parentColumns = ["id"],
            childColumns = ["playlistId"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = AudioEntity::class,
            parentColumns = ["id"],
            childColumns = ["recordId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["playlistId"]),
        Index(value = ["recordId"]),
        Index(value = ["playlistId", "recordId"], unique = true)
    ]
)
data class PlaylistTrackCrossRef(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val playlistId: Long,
    val recordId: Long,
    val sortOrder: Int = 0
)

data class PlaylistWithTracks(
    val playlist: PlaylistEntity,
    val tracks: List<AudioEntity>
) {
    val totalDurationMs: Long
        get() = tracks.sumOf { it.durationMs.coerceAtLeast(0L) }
}

@Entity(tableName = "naming_presets")
data class NamingPresetEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val name: String,
    val template: String,
    val isDefault: Boolean = false
)

@Entity(
    tableName = "error_logs",
    indices = [
        Index(value = ["timestampMs"]),
        Index(value = ["status"]),
        Index(value = ["severity"]),
        Index(value = ["likelyCause"])
    ]
)
data class ErrorLogEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val timestampMs: Long = System.currentTimeMillis(),
    val appVersion: String,
    val deviceModel: String,
    val osVersion: String,
    val severity: String,
    val likelyCause: String,
    val causeReason: String,
    val status: String = "OPEN",
    val operationTag: String,
    val errorTitle: String,
    val errorMessage: String,
    val stackTrace: String,
    val contextSummary: String,
    val stepsToReproduce: String,
    val userNote: String = ""
)
