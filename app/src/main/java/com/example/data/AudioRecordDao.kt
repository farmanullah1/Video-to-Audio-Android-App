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

    @Query("SELECT * FROM audio_records WHERE id = :id LIMIT 1")
    suspend fun getRecordById(id: Long): AudioEntity?

    @Query("SELECT * FROM audio_records WHERE title LIKE '%' || :query || '%' OR outputFileName LIKE '%' || :query || '%' ORDER BY timestamp DESC")
    fun searchRecords(query: String): Flow<List<AudioEntity>>

    @Query("SELECT * FROM audio_records WHERE favorite = 1 ORDER BY timestamp DESC")
    fun getFavoriteRecords(): Flow<List<AudioEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRecord(record: AudioEntity): Long

    @Update
    suspend fun updateRecord(record: AudioEntity)

    @Query("UPDATE audio_records SET favorite = :fav WHERE id = :id")
    suspend fun setFavorite(id: Long, fav: Boolean)

    @Query("UPDATE audio_records SET transcriptText = :transcript WHERE id = :id")
    suspend fun updateTranscript(id: Long, transcript: String)

    @Query("UPDATE audio_records SET lyricsText = :lyrics WHERE id = :id")
    suspend fun updateLyrics(id: Long, lyrics: String)

    @Query("UPDATE audio_records SET collectionName = :collectionName WHERE id IN (:ids)")
    suspend fun updateCollectionBatch(ids: List<Long>, collectionName: String)

    @Query("UPDATE audio_records SET artist = :artist, album = :album, genre = :genre WHERE id IN (:ids)")
    suspend fun updateTagsBatch(ids: List<Long>, artist: String, album: String, genre: String)

    @Delete
    suspend fun deleteRecord(record: AudioEntity)

    @Query("DELETE FROM audio_records WHERE id = :id")
    suspend fun deleteRecordById(id: Long)

    @Query("DELETE FROM audio_records")
    suspend fun clearAll()
}
