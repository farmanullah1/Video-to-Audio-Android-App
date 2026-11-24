package com.example.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import kotlinx.coroutines.flow.Flow
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class AudioRepository(private val context: Context, private val dao: AudioRecordDao) {

    val allRecords: Flow<List<AudioEntity>> = dao.getAllRecords()

    fun search(query: String): Flow<List<AudioEntity>> = dao.searchRecords(query)

    val favorites: Flow<List<AudioEntity>> = dao.getFavoriteRecords()

    suspend fun insertRecord(record: AudioEntity): Long {
        return dao.insertRecord(record)
    }

    suspend fun updateRecord(record: AudioEntity) {
        dao.updateRecord(record)
    }

    suspend fun toggleFavorite(id: Long, isFav: Boolean) {
        dao.setFavorite(id, isFav)
    }

    suspend fun updateTranscript(id: Long, transcriptText: String) {
        dao.updateTranscript(id, transcriptText)
    }

    suspend fun updateLyrics(id: Long, lyricsText: String) {
        dao.updateLyrics(id, lyricsText)
    }

    suspend fun updateCollectionBatch(ids: Set<Long>, collectionName: String) {
        if (ids.isEmpty()) return
        dao.updateCollectionBatch(ids.toList(), collectionName.trim())
    }

    suspend fun updateTagsBatch(ids: Set<Long>, artist: String, album: String, genre: String) {
        if (ids.isEmpty()) return
        dao.updateTagsBatch(
            ids = ids.toList(),
            artist = artist.trim().ifEmpty { "Video to Audio Tool" },
            album = album.trim(),
            genre = genre.trim().ifEmpty { "General" }
        )
    }

    suspend fun deleteRecordDbOnly(record: AudioEntity) {
        dao.deleteRecord(record)
    }

    fun deleteRecordFiles(record: AudioEntity) {
        try {
            val file = File(record.filePath)
            if (file.exists()) file.delete()
        } catch (_: Exception) {}
        CoverArtManager.deleteCoverIfInternal(context, record.albumArtUri)
    }

    suspend fun deleteRecord(record: AudioEntity) {
        dao.deleteRecord(record)
        deleteRecordFiles(record)
    }

    suspend fun clearAll() {
        dao.clearAll()
        try {
            val dir = File(context.filesDir, "audio")
            if (dir.exists()) dir.deleteRecursively()
            val covers = File(context.filesDir, "covers")
            if (covers.exists()) covers.deleteRecursively()
        } catch (_: Exception) {}
    }

    fun createShareIntent(record: AudioEntity): Intent {
        val file = File(record.filePath)
        if (!file.exists()) {
            throw IllegalStateException("Audio file is no longer available on device.")
        }
        val uri: Uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.provider",
            file
        )

        val mimeType = when (record.format.lowercase()) {
            "wav" -> "audio/wav"
            "mp3" -> "audio/mpeg"
            "aac" -> "audio/aac"
            "m4a" -> "audio/mp4"
            "flac" -> "audio/flac"
            "ogg" -> "audio/ogg"
            else -> "audio/*"
        }

        return Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, record.title)
            putExtra(Intent.EXTRA_TEXT, "Audio extracted with Video to Audio Tool: ${record.outputFileName}")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    companion object {
        fun formatFileSize(bytes: Long): String {
            if (bytes <= 0) return "0 B"
            val kb = bytes / 1024.0
            val mb = kb / 1024.0
            return when {
                mb >= 1.0 -> String.format(Locale.US, "%.1f MB", mb)
                kb >= 1.0 -> String.format(Locale.US, "%.1f KB", kb)
                else -> "$bytes B"
            }
        }

        fun formatDuration(durationMs: Long): String {
            val totalSeconds = durationMs / 1000
            val minutes = totalSeconds / 60
            val seconds = totalSeconds % 60
            return String.format(Locale.US, "%02d:%02d", minutes, seconds)
        }

        fun formatDate(timestamp: Long): String {
            val sdf = SimpleDateFormat("MMM d, yyyy", Locale.getDefault())
            return sdf.format(Date(timestamp))
        }
    }
}
