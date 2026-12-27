package com.example.ui.controllers

import android.app.Application
import com.example.data.AudioEntity
import com.example.data.AudioRepository
import com.example.data.CaptureWorkflowMode
import com.example.data.OutputRepository
import com.example.diagnostics.ErrorLogManager
import com.example.diagnostics.ErrorSeverity
import com.example.domain.OutputFormat
import com.example.dsp.AudioRecorderController
import com.example.export.AudioTagger
import com.example.ui.PendingWorkflowPrompt
import com.example.ui.StudioUiState
import com.example.ui.components.RecorderPostAction
import com.example.ui.components.Tab
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

/**
 * Handles in-app microphone recording, live marker drops, bookmark persistence, and post-save routing.
 */
class RecorderDelegate(
    private val application: Application,
    private val scope: CoroutineScope,
    private val uiState: MutableStateFlow<StudioUiState>,
    private val recorderController: AudioRecorderController,
    private val audioRepository: AudioRepository,
    private val outputRepository: OutputRepository,
    private val pausePlaybackIfPlaying: () -> Unit,
    private val refreshStorageStats: () -> Unit,
    private val openDetailRecord: (AudioEntity?) -> Unit,
    private val masterCleanPodcast: (AudioEntity) -> Unit,
    private val openMixerSheet: (AudioEntity?) -> Unit,
    private val emitToast: (String, Boolean) -> Unit
) {
    private var isFinalizingRecording = false

    fun setRecorderSheetVisible(visible: Boolean) {
        uiState.update { it.copy(showRecorderSheet = visible) }
    }

    fun startRecording() {
        ErrorLogManager.recordBreadcrumb("Recorder", "Started microphone recording")
        if (uiState.value.isPlaying) {
            pausePlaybackIfPlaying()
        }
        recorderController.start(application, scope) { err ->
            ErrorLogManager.recordNonFatal(
                tag = "audio_recorder_start",
                title = "Microphone Recording Error",
                message = err,
                severity = ErrorSeverity.ERROR
            )
            emitToast(err, false)
        }
    }

    fun togglePauseRecording() {
        recorderController.togglePause()
    }

    fun dropMarker() {
        recorderController.addMarker()
    }

    fun cancelRecording() {
        scope.launch {
            recorderController.cancel()
            uiState.update { it.copy(showRecorderSheet = false) }
        }
    }

    fun stopAndSaveRecording(
        titleInput: String,
        targetFormat: OutputFormat,
        postAction: RecorderPostAction = RecorderPostAction.SAVE
    ) {
        if (isFinalizingRecording) return
        isFinalizingRecording = true
        scope.launch {
            try {
                val safeFormat = if (targetFormat == OutputFormat.WAV) OutputFormat.WAV else OutputFormat.M4A
                val jobId = UUID.randomUUID().toString()
                val tempFile = outputRepository.jobTempFile(jobId, safeFormat.ext)
                val result = recorderController.stopAndFinalize(safeFormat, tempFile)
                result.onSuccess { res ->
                    val cleanTitle = titleInput.trim().ifEmpty {
                        val sdf = SimpleDateFormat("MMM d, HH:mm", Locale.US)
                        "Voice Memo ${sdf.format(Date())}"
                    }
                    val artist = "Voice Memo"
                    val album = "Studio Recordings"
                    withContext(Dispatchers.IO) {
                        AudioTagger.writeTags(
                            file = tempFile,
                            formatExt = res.formatExt,
                            title = cleanTitle,
                            artist = artist,
                            album = album,
                            genre = "Voice Memo",
                            year = "",
                            coverBytes = null
                        )
                    }
                    val safeBase = cleanTitle.replace(Regex("""[^\w.-]"""), "_").ifBlank { "voice_memo" }
                    val finalName = "${safeBase}_${System.currentTimeMillis()}.${res.formatExt}"
                    val published = outputRepository.publish(
                        tempFile = tempFile,
                        finalName = finalName,
                        mimeType = res.mimeType,
                        artist = artist,
                        album = album
                    ).getOrElse { err ->
                        tempFile.delete()
                        ErrorLogManager.recordNonFatal(
                            tag = "audio_recorder_publish",
                            throwable = err,
                            title = "Failed to Save Voice Recording",
                            severity = ErrorSeverity.ERROR,
                            contextMap = mapOf("format" to safeFormat.name)
                        )
                        uiState.update { it.copy(showRecorderSheet = false) }
                        emitToast("Failed to save recording: ${err.localizedMessage ?: "Write error"}", false)
                        return@launch
                    }

                    val entity = AudioEntity(
                        title = cleanTitle,
                        artist = artist,
                        album = album,
                        genre = "Voice Memo",
                        originalFileName = finalName,
                        outputFileName = published.file.name,
                        filePath = published.file.absolutePath,
                        uriString = published.uri.toString(),
                        format = res.formatExt,
                        bitrateKbps = res.bitrateKbps,
                        sampleRateHz = res.sampleRate,
                        channels = res.channels,
                        durationMs = res.durationMs,
                        fileSizeBytes = published.file.length(),
                        waveformPoints = res.waveformPoints,
                        collectionName = "Voice Memos"
                    )
                    val insertedId = audioRepository.insertRecord(entity)
                    val savedRecord = entity.copy(id = insertedId)

                    if (res.markersMs.isNotEmpty()) {
                        withContext(Dispatchers.IO) {
                            res.markersMs.forEachIndexed { idx, markerMs ->
                                audioRepository.addBookmark(
                                    recordId = insertedId,
                                    positionMs = markerMs.coerceIn(0L, res.durationMs.coerceAtLeast(0L)),
                                    label = "Take Marker ${idx + 1}"
                                )
                            }
                        }
                    }

                    refreshStorageStats()
                    val markerNote = if (res.markersMs.isNotEmpty()) {
                        " (${res.markersMs.size} marker${if (res.markersMs.size == 1) "" else "s"})"
                    } else ""

                    when (postAction) {
                        RecorderPostAction.CLEAN_PODCAST -> {
                            uiState.update { it.copy(showRecorderSheet = false, activeTab = Tab.LIBRARY) }
                            openDetailRecord(savedRecord)
                            masterCleanPodcast(savedRecord)
                            emitToast("Saved \"$cleanTitle\"$markerNote & started Clean Podcast.", false)
                        }
                        RecorderPostAction.OPEN_MIXER -> {
                            uiState.update { it.copy(showRecorderSheet = false) }
                            openMixerSheet(savedRecord)
                            emitToast("Saved \"$cleanTitle\"$markerNote — ready in Mixer.", false)
                        }
                        RecorderPostAction.SAVE -> {
                            when (uiState.value.captureWorkflowMode) {
                                CaptureWorkflowMode.SAVE_TO_LIBRARY -> {
                                    uiState.update { it.copy(showRecorderSheet = false) }
                                    emitToast("Saved \"$cleanTitle\"$markerNote to Voice Memos.", false)
                                }
                                CaptureWorkflowMode.OPEN_EDITOR -> {
                                    uiState.update {
                                        it.copy(showRecorderSheet = false, activeTab = Tab.LIBRARY)
                                    }
                                    openDetailRecord(savedRecord)
                                    emitToast("Recording ready in editor$markerNote.", false)
                                }
                                CaptureWorkflowMode.ASK_EACH_TIME -> {
                                    uiState.update {
                                        it.copy(
                                            showRecorderSheet = false,
                                            pendingWorkflowPrompt = PendingWorkflowPrompt.CapturedRecording(savedRecord)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }.onFailure { err ->
                    tempFile.delete()
                    ErrorLogManager.recordNonFatal(
                        tag = "audio_recorder_finalize",
                        throwable = err,
                        title = "Recording Finalization Failed",
                        severity = ErrorSeverity.ERROR,
                        contextMap = mapOf("format" to safeFormat.name)
                    )
                    uiState.update { it.copy(showRecorderSheet = false) }
                    emitToast(err.localizedMessage ?: "Recording was not saved.", false)
                }
            } finally {
                isFinalizingRecording = false
            }
        }
    }
}
