package com.example.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

data class ErrorLogPruneRow(
    val id: Long,
    val timestampMs: Long,
    val severity: String,
    val status: String
)

@Dao
interface ErrorLogDao {

    @Query("SELECT * FROM error_logs ORDER BY timestampMs DESC, id DESC")
    fun observeAll(): Flow<List<ErrorLogEntity>>

    @Query("SELECT COUNT(*) FROM error_logs WHERE status = 'OPEN'")
    fun observeOpenCount(): Flow<Int>

    @Query("SELECT * FROM error_logs ORDER BY timestampMs DESC, id DESC")
    suspend fun getAllSnapshot(): List<ErrorLogEntity>

    @Query("SELECT id, timestampMs, severity, status FROM error_logs ORDER BY timestampMs ASC, id ASC")
    suspend fun getPruneCandidates(): List<ErrorLogPruneRow>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entry: ErrorLogEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(entries: List<ErrorLogEntity>)

    @Query("UPDATE error_logs SET status = :status WHERE id = :id")
    suspend fun updateStatus(id: Long, status: String)

    @Query("UPDATE error_logs SET status = :toStatus WHERE status = :fromStatus")
    suspend fun bulkUpdateStatus(fromStatus: String, toStatus: String)

    @Query("UPDATE error_logs SET userNote = :userNote WHERE id = :id")
    suspend fun updateUserNote(id: Long, userNote: String)

    @Query("DELETE FROM error_logs WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM error_logs WHERE id IN (:ids)")
    suspend fun deleteByIds(ids: List<Long>)

    @Query("DELETE FROM error_logs WHERE status = :status")
    suspend fun deleteByStatus(status: String)

    @Query("DELETE FROM error_logs")
    suspend fun clearAll()
}
