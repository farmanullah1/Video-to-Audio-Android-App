package com.example.ui.controllers

import android.app.Application
import android.net.Uri
import com.example.data.AudioEntity
import com.example.data.AudioRepository
import com.example.data.CustomSmartRule
import com.example.data.SettingsRepository
import com.example.ui.StudioUiState
import com.example.ui.TextImportTarget
import com.example.ui.UndoSnapshot
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Handles library record CRUD, favorites, batch deletes, transcript/lyrics editing & SAF import/export,
 * split markers, notes/version tags, custom smart rules, compare sheet, and RSS dialog state.
 */
internal class LibraryAndBookmarkDelegate(
    private val application: Application,
    private val scope: CoroutineScope,
    private val uiState: MutableStateFlow<StudioUiState>,
    private val libraryRecords: StateFlow<List<AudioEntity>>,
    private val audioRepository: AudioRepository,
    private val settingsRepository: SettingsRepository,
    private val refreshStorageStats: () -> Unit,
    private val stopPlayback: () -> Unit,
    private val replacePendingUndo: (UndoSnapshot) -> Unit,
    private val emitToast: (String, Boolean) -> Unit
) {

    fun addCustomSmartRule(rule: CustomSmartRule) {
        val next = (uiState.value.customSmartRules + rule).take(20)
        uiState.update { it.copy(customSmartRules = next) }
        scope.launch { settingsRepository.setCustomSmartRules(next) }
        emitToast("Created smart rule \"${rule.name}\".", false)
    }

    fun deleteCustomSmartRule(ruleId: String) {
        val next = uiState.value.customSmartRules.filterNot { it.id == ruleId }
        uiState.update { it.copy(customSmartRules = next) }
        scope.launch { settingsRepository.setCustomSmartRules(next) }
        emitToast("Removed smart rule.", false)
    }

    fun openBatchTranscodeSheet(ids: Set<Long>) {
        val targets = libraryRecords.value.filter { it.id in ids }
        if (targets.isEmpty()) {
            emitToast("Select at least one track to convert.", false)
            return
        }
        uiState.update { it.copy(batchTranscodeTargets = targets) }
    }

    fun dismissBatchTranscodeSheet() {
        uiState.update { it.copy(batchTranscodeTargets = null) }
    }

    fun updateTrackNoteAndTag(recordId: Long, note: String, versionTag: String) {
        scope.launch {
            settingsRepository.setTrackNote(recordId, note)
            settingsRepository.setTrackVersionTag(recordId, versionTag)
            emitToast("Saved track note & version tag.", false)
        }
    }

    fun batchSetVersionTags(ids: Set<Long>, versionTag: String) {
        val clean = versionTag.trim()
        if (ids.isEmpty() || clean.isBlank()) return
        scope.launch {
            ids.forEach { id -> settingsRepository.setTrackVersionTag(id, clean) }
            emitToast("Tagged ${ids.size} track(s) as \"$clean\".", false)
        }
    }

    fun openTrackCompare(ids: Set<Long>) {
        val pair = libraryRecords.value.filter { it.id in ids }
        if (pair.size != 2) {
            emitToast("Select exactly 2 tracks to compare.", false)
            return
        }
        uiState.update { it.copy(compareTracksPair = pair[0] to pair[1]) }
    }

    fun openTrackComparePair(trackA: AudioEntity, trackB: AudioEntity) {
        uiState.update { it.copy(compareTracksPair = trackA to trackB) }
    }

    fun dismissTrackCompare() {
        uiState.update { it.copy(compareTracksPair = null) }
    }

    fun openRssDialog(feedTitle: String, episodes: List<AudioEntity>) {
        if (episodes.isEmpty()) {
            emitToast("No tracks available to export as RSS.", false)
            return
        }
        uiState.update { it.copy(rssDialogEpisodes = feedTitle to episodes) }
    }

    fun dismissRssDialog() {
        uiState.update { it.copy(rssDialogEpisodes = null) }
    }

    fun toggleFavorite(record: AudioEntity, isFav: Boolean) {
        scope.launch {
            audioRepository.toggleFavorite(record.id, isFav)
            if (uiState.value.selectedDetailRecord?.id == record.id) {
                uiState.update { it.copy(selectedDetailRecord = record.copy(favorite = isFav)) }
            }
        }
    }

    fun batchSetFavorite(ids: Set<Long>, favorite: Boolean) {
        if (ids.isEmpty()) return
        scope.launch {
            ids.forEach { id -> audioRepository.toggleFavorite(id, favorite) }
            emitToast(
                if (favorite) "Marked ${ids.size} track(s) as favorites."
                else "Removed ${ids.size} track(s) from favorites.",
                false
            )
        }
    }

    fun deleteRecordWithUndo(record: AudioEntity) {
        scope.launch {
            if (uiState.value.currentlyPlayingRecord?.id == record.id) {
                stopPlayback()
            }
            if (uiState.value.selectedDetailRecord?.id == record.id) {
                uiState.update { it.copy(selectedDetailRecord = null) }
            }
            replacePendingUndo(UndoSnapshot.TrackDeletion(record))
            audioRepository.deleteRecordDbOnly(record)
            refreshStorageStats()
            emitToast("Deleted \"${record.title}\"", true)
        }
    }

    fun deleteRecord(record: AudioEntity) {
        scope.launch {
            if (uiState.value.currentlyPlayingRecord?.id == record.id) {
                stopPlayback()
            }
            if (uiState.value.selectedDetailRecord?.id == record.id) {
                uiState.update { it.copy(selectedDetailRecord = null) }
            }
            audioRepository.deleteRecord(record)
            refreshStorageStats()
            emitToast("Deleted \"${record.title}\".", false)
        }
    }

    fun batchDeleteRecords(ids: Set<Long>) {
        if (ids.isEmpty()) return
        scope.launch {
            val targets = libraryRecords.value.filter { it.id in ids }
            targets.forEach { record ->
                if (uiState.value.currentlyPlayingRecord?.id == record.id) {
                    stopPlayback()
                }
                if (uiState.value.selectedDetailRecord?.id == record.id) {
                    uiState.update { it.copy(selectedDetailRecord = null) }
                }
                audioRepository.deleteRecord(record)
            }
            refreshStorageStats()
            emitToast("Deleted ${targets.size} track(s).", false)
        }
    }

    fun updateTranscript(id: Long, text: String) {
        scope.launch {
            audioRepository.updateTranscript(id, text)
            if (uiState.value.selectedDetailRecord?.id == id) {
                uiState.update { state ->
                    state.copy(selectedDetailRecord = state.selectedDetailRecord?.copy(transcriptText = text))
                }
            }
            emitToast("Transcript updated.", false)
        }
    }

    fun updateLyrics(id: Long, text: String) {
        scope.launch {
            audioRepository.updateLyrics(id, text)
            if (uiState.value.selectedDetailRecord?.id == id) {
                uiState.update { state ->
                    state.copy(selectedDetailRecord = state.selectedDetailRecord?.copy(lyricsText = text))
                }
            }
            emitToast("Synced lyrics saved.", false)
        }
    }

    fun importTextFromUri(recordId: Long, target: TextImportTarget, uri: Uri) {
        scope.launch(Dispatchers.IO) {
            val res = runCatching {
                application.contentResolver.openInputStream(uri)?.use { stream ->
                    val bytes = stream.readBytes()
                    if (bytes.size > 512 * 1024) error("File exceeds 512 KB text limit.")
                    bytes.toString(Charsets.UTF_8)
                } ?: error("Cannot read selected file.")
            }
            withContext(Dispatchers.Main) {
                res.onSuccess { text ->
                    when (target) {
                        TextImportTarget.TRANSCRIPT -> updateTranscript(recordId, text)
                        TextImportTarget.LYRICS -> updateLyrics(recordId, text)
                    }
                }.onFailure { err ->
                    emitToast("Import failed: ${err.localizedMessage ?: "Unsupported file"}", false)
                }
            }
        }
    }

    fun exportTextToUri(content: String, uri: Uri, label: String) {
        if (content.isBlank()) {
            emitToast("Nothing to export yet.", false)
            return
        }
        scope.launch(Dispatchers.IO) {
            val res = runCatching {
                application.contentResolver.openOutputStream(uri)?.use { os ->
                    os.write(content.toByteArray(Charsets.UTF_8))
                } ?: error("Cannot write destination file.")
            }
            withContext(Dispatchers.Main) {
                emitToast(
                    res.fold(
                        onSuccess = { "$label exported successfully." },
                        onFailure = { err -> "Export failed: ${err.localizedMessage ?: "Write error"}" }
                    ),
                    false
                )
            }
        }
    }

    fun addSplitMarker(recordId: Long, posMs: Long, totalDurationMs: Long) {
        if (posMs < 500L || posMs > totalDurationMs - 500L) {
            emitToast("Place split markers at least 0.5s inside the track.", false)
            return
        }
        uiState.update { state ->
            val current = state.manualSplitMarkersMs[recordId].orEmpty()
            if (current.any { kotlin.math.abs(it - posMs) < 500L }) {
                return@update state
            }
            val updated = (current + posMs).sorted()
            state.copy(manualSplitMarkersMs = state.manualSplitMarkersMs + (recordId to updated))
        }
    }

    fun removeSplitMarker(recordId: Long, markerMs: Long) {
        uiState.update { state ->
            val updated = state.manualSplitMarkersMs[recordId].orEmpty().filterNot { it == markerMs }
            state.copy(
                manualSplitMarkersMs = if (updated.isEmpty()) {
                    state.manualSplitMarkersMs - recordId
                } else {
                    state.manualSplitMarkersMs + (recordId to updated)
                }
            )
        }
    }

    fun clearSplitMarkers(recordId: Long) {
        uiState.update { state ->
            state.copy(manualSplitMarkersMs = state.manualSplitMarkersMs - recordId)
        }
    }
}
