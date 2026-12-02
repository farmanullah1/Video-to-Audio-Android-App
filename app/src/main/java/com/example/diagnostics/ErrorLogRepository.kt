package com.example.diagnostics

import android.content.Context
import androidx.room.withTransaction
import com.example.data.AppDatabase
import com.example.data.ErrorLogDao
import com.example.data.ErrorLogEntity
import kotlinx.coroutines.flow.Flow
import org.json.JSONObject
import java.io.File

class ErrorLogRepository(
    context: Context,
    private val db: AppDatabase = AppDatabase.getInstance(context),
    private val dao: ErrorLogDao = db.errorLogDao()
) {
    private val pendingCrashDir = File(context.filesDir, "diagnostics/pending_crashes")

    val allLogs: Flow<List<ErrorLogEntity>> = dao.observeAll()
    val openCount: Flow<Int> = dao.observeOpenCount()

    suspend fun getAllSnapshot(): List<ErrorLogEntity> = dao.getAllSnapshot()

    suspend fun insertAndPrune(entry: ErrorLogEntity): Long {
        var insertedId = 0L
        db.withTransaction {
            insertedId = dao.insert(entry)
            enforceRetentionCapInTx()
        }
        return insertedId
    }

    suspend fun ingestPendingCrashes(): Int {
        if (!pendingCrashDir.exists()) return 0
        val files = pendingCrashDir.listFiles { f -> f.isFile && f.name.endsWith(".json") }
            ?.sortedBy { it.name }
            .orEmpty()
        if (files.isEmpty()) return 0

        val parsed = mutableListOf<Pair<File, ErrorLogEntity>>()
        for (file in files) {
            runCatching {
                val json = JSONObject(file.readText(Charsets.UTF_8))
                val entity = ErrorLogEntity(
                    timestampMs = json.optLong("timestampMs", System.currentTimeMillis()),
                    appVersion = PrivacyRedactor.redactText(json.optString("appVersion", "1.0"), 64),
                    deviceModel = PrivacyRedactor.redactText(json.optString("deviceModel", "Android"), 100),
                    osVersion = PrivacyRedactor.redactText(json.optString("osVersion", "Android"), 64),
                    severity = ErrorSeverity.fromRaw(json.optString("severity", ErrorSeverity.FATAL.name)).name,
                    likelyCause = ErrorCause.fromRaw(json.optString("likelyCause", ErrorCause.UNKNOWN.name)).name,
                    causeReason = PrivacyRedactor.redactText(json.optString("causeReason", ""), 240),
                    status = ErrorStatus.OPEN.name,
                    operationTag = PrivacyRedactor.redactText(json.optString("operationTag", "uncaught_crash"), 64),
                    errorTitle = PrivacyRedactor.redactText(json.optString("errorTitle", "App Crash"), 180),
                    errorMessage = PrivacyRedactor.redactText(
                        json.optString("errorMessage", "Unexpected crash"),
                        PrivacyRedactor.MAX_MESSAGE_LENGTH
                    ),
                    stackTrace = PrivacyRedactor.redactText(
                        json.optString("stackTrace", ""),
                        PrivacyRedactor.MAX_TRACE_LENGTH
                    ),
                    contextSummary = PrivacyRedactor.redactText(
                        json.optString("contextSummary", "{}"),
                        PrivacyRedactor.MAX_CONTEXT_LENGTH
                    ),
                    stepsToReproduce = PrivacyRedactor.redactText(
                        json.optString("stepsToReproduce", ""),
                        PrivacyRedactor.MAX_CONTEXT_LENGTH
                    ),
                    userNote = ""
                )
                parsed.add(file to entity)
            }.onFailure {
                // Remove corrupt crash staging file so it never blocks startup repeatedly
                runCatching { file.delete() }
            }
        }

        if (parsed.isEmpty()) return 0

        db.withTransaction {
            dao.insertAll(parsed.map { it.second })
            enforceRetentionCapInTx()
        }
        parsed.forEach { (file, _) ->
            runCatching { file.delete() }
        }
        return parsed.size
    }

    suspend fun updateStatus(id: Long, status: ErrorStatus) {
        dao.updateStatus(id, status.name)
    }

    suspend fun markAllOpenAs(status: ErrorStatus) {
        dao.bulkUpdateStatus(ErrorStatus.OPEN.name, status.name)
    }

    suspend fun updateUserNote(id: Long, note: String) {
        val clean = PrivacyRedactor.redactText(note, 600)
        dao.updateUserNote(id, clean)
    }

    suspend fun deleteById(id: Long) {
        dao.deleteById(id)
    }

    suspend fun clearResolved() {
        dao.deleteByStatus(ErrorStatus.RESOLVED.name)
    }

    suspend fun clearAll() {
        dao.clearAll()
        if (pendingCrashDir.exists()) {
            pendingCrashDir.listFiles()?.forEach { runCatching { it.delete() } }
        }
    }

    private suspend fun enforceRetentionCapInTx() {
        val candidates = dao.getPruneCandidates()
        val surplus = candidates.size - MAX_LOG_ENTRIES
        if (surplus <= 0) return

        val toDelete = candidates
            .sortedWith(
                compareBy(
                    { row ->
                        when (ErrorStatus.fromRaw(row.status)) {
                            ErrorStatus.RESOLVED -> 0
                            ErrorStatus.ACKNOWLEDGED -> 1
                            ErrorStatus.OPEN -> 2
                        }
                    },
                    { row ->
                        if (ErrorSeverity.fromRaw(row.severity) == ErrorSeverity.FATAL) 1 else 0
                    },
                    { it.timestampMs },
                    { it.id }
                )
            )
            .take(surplus)
            .map { it.id }

        if (toDelete.isNotEmpty()) {
            dao.deleteByIds(toDelete)
        }
    }

    companion object {
        const val MAX_LOG_ENTRIES = 200
    }
}
