package com.example.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface AudioRecordDao {
    @Query("SELECT * FROM audio_records ORDER BY timestamp DESC")
    fun getAllRecords(): Flow<List<AudioEntity>>

    @Query("SELECT * FROM audio_records ORDER BY timestamp DESC")
    suspend fun getAllRecordsSnapshot(): List<AudioEntity>

    @Query("SELECT * FROM audio_records WHERE id = :id LIMIT 1")
    suspend fun getRecordById(id: Long): AudioEntity?

    @Query("SELECT * FROM audio_records WHERE syncId = :syncId LIMIT 1")
    suspend fun getRecordBySyncId(syncId: String): AudioEntity?

    @Query("SELECT * FROM audio_records WHERE title LIKE '%' || :query || '%' OR outputFileName LIKE '%' || :query || '%' ORDER BY timestamp DESC")
    fun searchRecords(query: String): Flow<List<AudioEntity>>

    @Query("SELECT * FROM audio_records WHERE favorite = 1 ORDER BY timestamp DESC")
    fun getFavoriteRecords(): Flow<List<AudioEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRecord(record: AudioEntity): Long

    @Update
    suspend fun updateRecord(record: AudioEntity)

    @Query("UPDATE audio_records SET favorite = :fav, updatedAtMs = :updatedAtMs WHERE id = :id")
    suspend fun setFavorite(id: Long, fav: Boolean, updatedAtMs: Long = System.currentTimeMillis())

    @Query("UPDATE audio_records SET transcriptText = :transcript, updatedAtMs = :updatedAtMs WHERE id = :id")
    suspend fun updateTranscript(id: Long, transcript: String, updatedAtMs: Long = System.currentTimeMillis())

    @Query("UPDATE audio_records SET lyricsText = :lyrics, updatedAtMs = :updatedAtMs WHERE id = :id")
    suspend fun updateLyrics(id: Long, lyrics: String, updatedAtMs: Long = System.currentTimeMillis())

    @Query("UPDATE audio_records SET smartTags = :smartTags, aiSummary = :aiSummary, updatedAtMs = :updatedAtMs WHERE id = :id")
    suspend fun updateAiInsights(id: Long, smartTags: String, aiSummary: String, updatedAtMs: Long = System.currentTimeMillis())

    @Query("UPDATE audio_records SET syncId = :syncId WHERE id = :id")
    suspend fun updateSyncId(id: Long, syncId: String)

    @Query("UPDATE audio_records SET collectionName = :collectionName, updatedAtMs = :updatedAtMs WHERE id IN (:ids)")
    suspend fun updateCollectionBatch(ids: List<Long>, collectionName: String, updatedAtMs: Long = System.currentTimeMillis())

    @Query("UPDATE audio_records SET artist = :artist, album = :album, genre = :genre, updatedAtMs = :updatedAtMs WHERE id IN (:ids)")
    suspend fun updateTagsBatch(ids: List<Long>, artist: String, album: String, genre: String, updatedAtMs: Long = System.currentTimeMillis())

    @Query("UPDATE audio_records SET playbackSpeed = :playbackSpeed, playbackPitch = :playbackPitch, loopStartMs = :loopStartMs, loopEndMs = :loopEndMs, updatedAtMs = :updatedAtMs WHERE id = :id")
    suspend fun updatePlaybackSettings(
        id: Long,
        playbackSpeed: Float,
        playbackPitch: Float,
        loopStartMs: Long?,
        loopEndMs: Long?,
        updatedAtMs: Long = System.currentTimeMillis()
    )

    @Delete
    suspend fun deleteRecord(record: AudioEntity)

    @Query("DELETE FROM audio_records WHERE id = :id")
    suspend fun deleteRecordById(id: Long)

    @Query("DELETE FROM audio_records")
    suspend fun clearAll()

    // Bookmarks
    @Query("SELECT * FROM audio_bookmarks WHERE recordId = :recordId ORDER BY positionMs ASC")
    fun getBookmarksForRecord(recordId: Long): Flow<List<BookmarkEntity>>

    @Query("SELECT * FROM audio_bookmarks ORDER BY createdAt ASC")
    fun getAllBookmarks(): Flow<List<BookmarkEntity>>

    @Query("SELECT * FROM audio_bookmarks ORDER BY createdAt ASC")
    suspend fun getAllBookmarksSnapshot(): List<BookmarkEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertBookmark(bookmark: BookmarkEntity): Long

    @Query("UPDATE audio_bookmarks SET syncId = :syncId WHERE id = :id")
    suspend fun updateBookmarkSyncId(id: Long, syncId: String)

    @Query("DELETE FROM audio_bookmarks WHERE id = :id")
    suspend fun deleteBookmarkById(id: Long)

    // Playlists
    @Query("SELECT * FROM playlists ORDER BY updatedAtMs DESC")
    fun getAllPlaylists(): Flow<List<PlaylistEntity>>

    @Query("SELECT * FROM playlists ORDER BY updatedAtMs DESC")
    suspend fun getAllPlaylistsSnapshot(): List<PlaylistEntity>

    @Query("SELECT * FROM playlist_items ORDER BY playlistId ASC, sortOrder ASC")
    fun getAllPlaylistItems(): Flow<List<PlaylistTrackCrossRef>>

    @Query("SELECT * FROM playlist_items WHERE playlistId = :playlistId ORDER BY sortOrder ASC")
    suspend fun getPlaylistItemsForPlaylist(playlistId: Long): List<PlaylistTrackCrossRef>

    @Query("SELECT * FROM playlist_items ORDER BY playlistId ASC, sortOrder ASC")
    suspend fun getAllPlaylistItemsSnapshot(): List<PlaylistTrackCrossRef>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPlaylist(playlist: PlaylistEntity): Long

    @Update
    suspend fun updatePlaylist(playlist: PlaylistEntity)

    @Query("DELETE FROM playlists WHERE id = :playlistId")
    suspend fun deletePlaylistById(playlistId: Long)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertPlaylistItem(item: PlaylistTrackCrossRef): Long

    @Query("DELETE FROM playlist_items WHERE playlistId = :playlistId AND recordId = :recordId")
    suspend fun removeTrackFromPlaylist(playlistId: Long, recordId: Long)

    @Query("DELETE FROM playlist_items WHERE playlistId = :playlistId")
    suspend fun clearPlaylistItems(playlistId: Long)

    @Query("UPDATE playlist_items SET sortOrder = :sortOrder WHERE playlistId = :playlistId AND recordId = :recordId")
    suspend fun updatePlaylistItemOrder(playlistId: Long, recordId: Long, sortOrder: Int)
}
