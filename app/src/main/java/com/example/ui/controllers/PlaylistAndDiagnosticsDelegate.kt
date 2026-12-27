package com.example.ui.controllers

import android.app.Application
import android.content.Intent
import android.net.Uri
import com.example.data.AudioRepository
import com.example.data.ErrorLogEntity
import com.example.data.PlaylistEntity
import com.example.data.SettingsRepository
import com.example.diagnostics.ErrorExportFormat
import com.example.diagnostics.ErrorLogExporter
import com.example.diagnostics.ErrorLogManager
import com.example.diagnostics.ErrorLogRepository
import com.example.diagnostics.ErrorSeverity
import com.example.diagnostics.ErrorStatus
import com.example.ui.StudioUiState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Handles playlist CRUD and local error diagnostics actions extracted from ExtractionViewModel.
 */
class PlaylistAndDiagnosticsDelegate(
    private val application: Application,
    private val scope: CoroutineScope,
    private val uiState: MutableStateFlow<StudioUiState>,
    private val audioRepository: AudioRepository,
    private val settingsRepository: SettingsRepository,
    private val diagnosticsRepository: ErrorLogRepository,
    private val emitToast: (String, Boolean) -> Unit
) {
    fun createPlaylist(name: String, description: String = "", initialTrackIds: List<Long> = emptyList()) {
        scope.launch {
            audioRepository.createPlaylist(name = name, description = description, initialTrackIds = initialTrackIds)
            emitToast("Created playlist \"${name.trim().ifEmpty { "Untitled Playlist" }}\".", false)
        }
    }

    fun renamePlaylist(playlist: PlaylistEntity, name: String, description: String) {
        scope.launch {
            audioRepository.renamePlaylist(playlist, name, description)
            emitToast("Playlist updated.", false)
        }
    }

    fun deletePlaylist(playlistId: Long) {
        scope.launch {
            audioRepository.deletePlaylist(playlistId)
            emitToast("Playlist deleted.", false)
        }
    }

    fun addTracksToPlaylist(playlistId: Long, recordIds: List<Long>) {
        scope.launch {
            audioRepository.addTracksToPlaylist(playlistId, recordIds)
            emitToast("Added ${recordIds.size} track${if (recordIds.size == 1) "" else "s"} to playlist.", false)
        }
    }

    fun removeTrackFromPlaylist(playlistId: Long, recordId: Long) {
        scope.launch { audioRepository.removeTrackFromPlaylist(playlistId, recordId) }
    }

    fun moveTrackInPlaylist(playlistId: Long, fromIndex: Int, toIndex: Int) {
        scope.launch { audioRepository.moveTrackInPlaylist(playlistId, fromIndex, toIndex) }
    }

    fun setDiagnosticsNonFatalEnabled(enabled: Boolean) {
        scope.launch {
            settingsRepository.setDiagnosticsNonFatalEnabled(enabled)
            ErrorLogManager.setNonFatalCaptureEnabled(enabled)
        }
    }

    fun setErrorLogSheetVisible(visible: Boolean) {
        uiState.update { it.copy(showErrorLogSheet = visible) }
        if (visible) ErrorLogManager.recordBreadcrumb("Settings", "Opened Error Log inspector")
    }

    fun updateErrorLogStatus(id: Long, status: ErrorStatus) {
        scope.launch { diagnosticsRepository.updateStatus(id, status) }
    }

    fun markAllOpenErrorLogsAcknowledged() {
        scope.launch {
            diagnosticsRepository.markAllOpenAs(ErrorStatus.ACKNOWLEDGED)
            emitToast("Marked all open errors as Acknowledged.", false)
        }
    }

    fun updateErrorLogUserNote(id: Long, note: String) {
        scope.launch {
            diagnosticsRepository.updateUserNote(id, note)
            emitToast("Diagnostic note saved.", false)
        }
    }

    fun deleteErrorLogEntry(id: Long) {
        scope.launch {
            diagnosticsRepository.deleteById(id)
            emitToast("Error log entry deleted.", false)
        }
    }

    fun clearResolvedErrorLogs() {
        scope.launch {
            diagnosticsRepository.clearResolved()
            emitToast("Resolved error logs cleared.", false)
        }
    }

    fun clearAllErrorLogs() {
        scope.launch {
            diagnosticsRepository.clearAll()
            emitToast("All local error logs cleared.", false)
        }
    }

    fun exportErrorLogsToUri(entries: List<ErrorLogEntity>, format: ErrorExportFormat, uri: Uri) {
        scope.launch(Dispatchers.IO) {
            val res = ErrorLogExporter.writeToUri(application, uri, entries, format)
            withContext(Dispatchers.Main) {
                res.onSuccess {
                    emitToast("Saved ${entries.size} redacted log entr${if (entries.size == 1) "y" else "ies"} (${format.extension.uppercase()}).", false)
                }.onFailure { err ->
                    ErrorLogManager.recordNonFatal(
                        tag = "error_log_export",
                        throwable = err,
                        title = "Error Log Export Failed",
                        severity = ErrorSeverity.WARNING
                    )
                    emitToast("Failed to save log export: ${err.localizedMessage ?: "Write error"}", false)
                }
            }
        }
    }

    fun shareErrorLogs(entries: List<ErrorLogEntity>, format: ErrorExportFormat, onReady: (Intent) -> Unit) {
        scope.launch(Dispatchers.IO) {
            val res = ErrorLogExporter.createShareIntent(application, entries, format)
            withContext(Dispatchers.Main) {
                res.onSuccess { intent -> onReady(intent) }
                    .onFailure { err ->
                        emitToast("Unable to prepare log share: ${err.localizedMessage ?: "Cache write failed"}", false)
                    }
            }
        }
    }
}
