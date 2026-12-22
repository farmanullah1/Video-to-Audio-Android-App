package com.example.ui.controllers

import android.app.Application
import android.net.Uri
import androidx.core.net.toUri
import com.example.data.AppDatabase
import com.example.data.AudioEntity
import com.example.data.AudioRepository
import com.example.data.CoverArtManager
import com.example.data.CoverHistoryEntry
import com.example.export.AudioTagger
import com.example.ui.StudioUiState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File

internal class ExportCoverArtDelegate(
    private val application: Application,
    private val scope: CoroutineScope,
    private val uiState: MutableStateFlow<StudioUiState>,
    private val db: AppDatabase,
    private val audioRepository: AudioRepository,
    private val refreshDynamicArtworkAccent: () -> Unit,
    private val syncPlaybackNotification: () -> Unit,
    private val emitToast: (String, Boolean) -> Unit
) {
    fun readCoverBytes(artUri: String?): ByteArray? {
        if (artUri.isNullOrBlank()) return null
        val maxBytes = 1_500_000
        return runCatching {
            val uri = artUri.toUri()
            if (uri.scheme == "file") {
                val path = uri.path ?: return null
                val f = File(path)
                if (f.exists() && f.length() in 1L..maxBytes.toLong()) f.readBytes() else null
            } else {
                application.contentResolver.openInputStream(uri)?.use { stream ->
                    val buffer = ByteArray(8192)
                    val out = ByteArrayOutputStream()
                    var total = 0
                    while (true) {
                        val read = stream.read(buffer)
                        if (read <= 0) break
                        total += read
                        if (total > maxBytes) return@use null
                        out.write(buffer, 0, read)
                    }
                    out.toByteArray().takeIf { it.isNotEmpty() }
                }
            }
        }.getOrNull()
    }

    fun updateCoverArt(recordId: Long, pickedUri: Uri?) {
        scope.launch {
            val record = db.audioRecordDao().getRecordById(recordId) ?: return@launch
            val newArtUri = if (pickedUri != null) {
                val persisted = CoverArtManager.persistPickedCover(application, pickedUri, recordId)
                if (persisted == null) {
                    emitToast("Unable to decode selected cover image.", false)
                    return@launch
                }
                persisted
            } else {
                null
            }

            applyPersistedCoverArt(
                record = record,
                newArtUri = newArtUri,
                toastMessage = if (newArtUri != null) "Cover artwork updated." else "Cover artwork reset.",
                styleLabel = "Photo",
                isAiGenerated = false
            )
        }
    }

    fun selectCoverFromHistory(record: AudioEntity, entry: CoverHistoryEntry) {
        scope.launch {
            val latest = db.audioRecordDao().getRecordById(record.id) ?: record
            applyPersistedCoverArt(
                record = latest,
                newArtUri = entry.uriString,
                toastMessage = "Applied saved ${entry.styleLabel} cover.",
                styleLabel = entry.styleLabel,
                isAiGenerated = entry.isAiGenerated
            )
        }
    }

    fun deleteCoverHistoryEntry(record: AudioEntity, entry: CoverHistoryEntry) {
        if (record.albumArtUri == entry.uriString) {
            emitToast("Cannot delete the currently active cover.", false)
            return
        }
        scope.launch {
            val deleted = withContext(Dispatchers.IO) {
                CoverArtManager.deleteCoverHistoryEntry(application, record.id, entry.uriString)
            }
            val updatedList = withContext(Dispatchers.IO) {
                CoverArtManager.listCoverHistory(application, record.id)
            }
            uiState.update { state ->
                if (state.selectedDetailRecord?.id == record.id) {
                    state.copy(activeCoverHistory = updatedList)
                } else state
            }
            if (deleted) {
                emitToast("Removed cover from history.", false)
            }
        }
    }

    suspend fun applyPersistedCoverArt(
        record: AudioEntity,
        newArtUri: String?,
        toastMessage: String,
        styleLabel: String = "Cover",
        isAiGenerated: Boolean = false
    ) {
        var resolvedArtUri = newArtUri
        withContext(Dispatchers.IO) {
            if (!record.albumArtUri.isNullOrBlank() &&
                record.albumArtUri != newArtUri &&
                !CoverArtManager.isInsideCoverHistory(application, record.id, record.albumArtUri)
            ) {
                CoverArtManager.saveToCoverHistory(
                    context = application,
                    recordId = record.id,
                    sourceUriString = record.albumArtUri,
                    styleLabel = "Original",
                    isAiGenerated = false
                )
            }
            if (!newArtUri.isNullOrBlank()) {
                val archived = CoverArtManager.saveToCoverHistory(
                    context = application,
                    recordId = record.id,
                    sourceUriString = newArtUri,
                    styleLabel = styleLabel,
                    isAiGenerated = isAiGenerated
                )
                if (archived != null) {
                    if (archived != newArtUri) {
                        CoverArtManager.deleteCoverIfInternal(application, newArtUri)
                    }
                    resolvedArtUri = archived
                }
            }
        }

        if (record.albumArtUri != null && record.albumArtUri != resolvedArtUri) {
            CoverArtManager.deleteCoverIfInternal(application, record.albumArtUri)
        }

        val audioFile = File(record.filePath)
        withContext(Dispatchers.IO) {
            val coverBytes = readCoverBytes(resolvedArtUri)
            AudioTagger.writeTags(
                file = audioFile,
                formatExt = record.format,
                title = record.title,
                artist = record.artist,
                album = record.album,
                genre = record.genre,
                year = record.year,
                coverBytes = coverBytes
            )
        }
        val updated = record.copy(
            albumArtUri = resolvedArtUri,
            fileSizeBytes = if (audioFile.exists()) audioFile.length() else record.fileSizeBytes
        )
        audioRepository.updateRecord(updated)
        val refreshedHistory = withContext(Dispatchers.IO) {
            CoverArtManager.listCoverHistory(application, record.id)
        }
        uiState.update { state ->
            state.copy(
                aiCoverBusyTrackId = null,
                aiCoverErrorMessage = null,
                selectedDetailRecord = if (state.selectedDetailRecord?.id == record.id) updated else state.selectedDetailRecord,
                currentlyPlayingRecord = if (state.currentlyPlayingRecord?.id == record.id) updated else state.currentlyPlayingRecord,
                activeCoverHistory = if (state.selectedDetailRecord?.id == record.id) refreshedHistory else state.activeCoverHistory
            )
        }
        emitToast(toastMessage, false)
        if (uiState.value.currentlyPlayingRecord?.id == record.id) {
            syncPlaybackNotification()
        }
        refreshDynamicArtworkAccent()
    }
}
