package com.example.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class AudioRepository(private val context: Context, private val dao: AudioRecordDao) {

    val allRecords: Flow<List<AudioEntity>> = dao.getAllRecords()

    fun search(query: String): Flow<List<AudioEntity>> = dao.searchRecords(query)

    val favorites: Flow<List<AudioEntity>> = dao.getFavoriteRecords()

    val playlistsWithTracks: Flow<List<PlaylistWithTracks>> = combine(
        dao.getAllPlaylists(),
        dao.getAllPlaylistItems(),
        dao.getAllRecords()
    ) { playlists, refs, records ->
        val recordMap = records.associateBy { it.id }
        val refsByPlaylist = refs.groupBy { it.playlistId }
        playlists.map { playlist ->
            val orderedTracks = refsByPlaylist[playlist.id]
                .orEmpty()
                .sortedBy { it.sortOrder }
                .mapNotNull { ref -> recordMap[ref.recordId] }
            PlaylistWithTracks(playlist = playlist, tracks = orderedTracks)
        }
    }

    suspend fun insertRecord(record: AudioEntity): Long {
        val normalized = if (record.syncId.isBlank()) {
            val id = dao.insertRecord(record)
            val generatedSync = "trk_${id}_${record.timestamp}"
            dao.updateSyncId(id, generatedSync)
            return id
        } else {
            record
        }
        return dao.insertRecord(normalized)
    }

    suspend fun updateRecord(record: AudioEntity) {
        dao.updateRecord(record.copy(updatedAtMs = System.currentTimeMillis()))
    }

    suspend fun toggleFavorite(id: Long, isFav: Boolean) {
        dao.setFavorite(id, isFav, System.currentTimeMillis())
    }

    suspend fun updateTranscript(id: Long, transcriptText: String) {
        dao.updateTranscript(id, transcriptText, System.currentTimeMillis())
    }

    suspend fun updateLyrics(id: Long, lyricsText: String) {
        dao.updateLyrics(id, lyricsText, System.currentTimeMillis())
    }

    suspend fun updateAiInsights(id: Long, smartTags: List<String>, aiSummary: String) {
        val joined = smartTags.map { it.trim() }.filter { it.isNotEmpty() }.distinct().take(12).joinToString(", ")
        dao.updateAiInsights(id, joined, aiSummary.trim(), System.currentTimeMillis())
    }

    suspend fun updateCollectionBatch(ids: Set<Long>, collectionName: String) {
        if (ids.isEmpty()) return
        dao.updateCollectionBatch(ids.toList(), collectionName.trim(), System.currentTimeMillis())
    }

    suspend fun updateTagsBatch(ids: Set<Long>, artist: String, album: String, genre: String) {
        if (ids.isEmpty()) return
        dao.updateTagsBatch(
            ids = ids.toList(),
            artist = artist.trim().ifEmpty { "Video to Audio Tool" },
            album = album.trim(),
            genre = genre.trim().ifEmpty { "General" },
            updatedAtMs = System.currentTimeMillis()
        )
    }

    suspend fun updatePlaybackSettings(
        id: Long,
        playbackSpeed: Float,
        playbackPitch: Float,
        loopStartMs: Long?,
        loopEndMs: Long?
    ) {
        dao.updatePlaybackSettings(
            id = id,
            playbackSpeed = playbackSpeed.coerceIn(0.5f, 3.0f),
            playbackPitch = playbackPitch.coerceIn(0.5f, 2.5f),
            loopStartMs = loopStartMs,
            loopEndMs = loopEndMs,
            updatedAtMs = System.currentTimeMillis()
        )
    }

    suspend fun deleteRecordDbOnly(record: AudioEntity) {
        dao.deleteRecord(record)
    }

    fun observeBookmarks(recordId: Long): Flow<List<BookmarkEntity>> = dao.getBookmarksForRecord(recordId)

    val allBookmarks: Flow<List<BookmarkEntity>> = dao.getAllBookmarks()

    suspend fun addBookmark(recordId: Long, positionMs: Long, label: String): Long {
        val now = System.currentTimeMillis()
        val id = dao.insertBookmark(
            BookmarkEntity(
                recordId = recordId,
                positionMs = positionMs.coerceAtLeast(0L),
                label = label.trim(),
                createdAt = now
            )
        )
        val sync = "bm_${id}_$now"
        dao.updateBookmarkSyncId(id, sync)
        return id
    }

    suspend fun deleteBookmark(bookmarkId: Long) {
        dao.deleteBookmarkById(bookmarkId)
    }

    // Playlist operations
    suspend fun createPlaylist(
        name: String,
        description: String = "",
        accentHex: String = "#007AFF",
        initialTrackIds: List<Long> = emptyList()
    ): Long {
        val now = System.currentTimeMillis()
        val cleanName = name.trim().ifEmpty { "Untitled Playlist" }
        val id = dao.insertPlaylist(
            PlaylistEntity(
                name = cleanName,
                description = description.trim(),
                accentHex = accentHex,
                createdAtMs = now,
                updatedAtMs = now
            )
        )
        dao.updatePlaylist(
            PlaylistEntity(
                id = id,
                name = cleanName,
                description = description.trim(),
                accentHex = accentHex,
                syncId = "pl_${id}_$now",
                createdAtMs = now,
                updatedAtMs = now
            )
        )
        initialTrackIds.distinct().forEachIndexed { idx, recId ->
            dao.insertPlaylistItem(
                PlaylistTrackCrossRef(
                    playlistId = id,
                    recordId = recId,
                    sortOrder = idx
                )
            )
        }
        return id
    }

    suspend fun renamePlaylist(playlist: PlaylistEntity, newName: String, newDescription: String) {
        val cleanName = newName.trim().ifEmpty { playlist.name }
        dao.updatePlaylist(
            playlist.copy(
                name = cleanName,
                description = newDescription.trim(),
                updatedAtMs = System.currentTimeMillis()
            )
        )
    }

    suspend fun deletePlaylist(playlistId: Long) {
        dao.deletePlaylistById(playlistId)
    }

    suspend fun addTracksToPlaylist(playlistId: Long, recordIds: List<Long>) {
        if (recordIds.isEmpty()) return
        val existing = dao.getPlaylistItemsForPlaylist(playlistId)
        val existingIds = existing.map { it.recordId }.toSet()
        var nextOrder = (existing.maxOfOrNull { it.sortOrder } ?: -1) + 1
        recordIds.distinct().forEach { recId ->
            if (recId !in existingIds) {
                dao.insertPlaylistItem(
                    PlaylistTrackCrossRef(
                        playlistId = playlistId,
                        recordId = recId,
                        sortOrder = nextOrder++
                    )
                )
            }
        }
        touchPlaylist(playlistId)
    }

    suspend fun removeTrackFromPlaylist(playlistId: Long, recordId: Long) {
        dao.removeTrackFromPlaylist(playlistId, recordId)
        touchPlaylist(playlistId)
    }

    suspend fun moveTrackInPlaylist(playlistId: Long, fromIndex: Int, toIndex: Int) {
        val items = dao.getPlaylistItemsForPlaylist(playlistId).toMutableList()
        if (fromIndex !in items.indices || toIndex !in items.indices || fromIndex == toIndex) return
        val moved = items.removeAt(fromIndex)
        items.add(toIndex, moved)
        items.forEachIndexed { idx, ref ->
            dao.updatePlaylistItemOrder(playlistId, ref.recordId, idx)
        }
        touchPlaylist(playlistId)
    }

    private suspend fun touchPlaylist(playlistId: Long) {
        val playlists = dao.getAllPlaylistsSnapshot()
        val target = playlists.firstOrNull { it.id == playlistId } ?: return
        dao.updatePlaylist(target.copy(updatedAtMs = System.currentTimeMillis()))
    }

    suspend fun getAllRecordsSnapshot(): List<AudioEntity> = dao.getAllRecordsSnapshot()
    suspend fun getAllBookmarksSnapshot(): List<BookmarkEntity> = dao.getAllBookmarksSnapshot()
    suspend fun getAllPlaylistsSnapshot(): List<PlaylistEntity> = dao.getAllPlaylistsSnapshot()
    suspend fun getAllPlaylistItemsSnapshot(): List<PlaylistTrackCrossRef> = dao.getAllPlaylistItemsSnapshot()

    fun deleteRecordFiles(record: AudioEntity) {
        try {
            val file = File(record.filePath)
            if (file.exists()) file.delete()
        } catch (_: Exception) {}
        CoverArtManager.deleteCoverIfInternal(context, record.albumArtUri)
        CoverArtManager.deleteCoverHistory(context, record.id)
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
