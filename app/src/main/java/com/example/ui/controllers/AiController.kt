package com.example.ui.controllers

import android.app.Application
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.example.ai.AiAudioAssistant
import com.example.ai.AiStreamEvent
import com.example.ai.AiTrackInsights
import com.example.ai.CoverArtStyle
import com.example.data.AppDatabase
import com.example.data.AudioEntity
import com.example.data.AudioRepository
import com.example.data.CoverArtManager
import com.example.ui.StudioUiState
import com.example.work.AiBatchWorker
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import java.util.UUID
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class AiController(
    private val application: Application,
    private val scope: CoroutineScope,
    private val uiState: MutableStateFlow<StudioUiState>,
    private val db: AppDatabase,
    private val audioRepository: AudioRepository,
    private val aiAssistant: AiAudioAssistant,
    private val applyPersistedCoverArt: suspend (AudioEntity, String?, String, String, Boolean) -> Unit,
    private val updateMetadata: (Long, String, String, String, String, String) -> Unit,
    private val emitToast: (String, Boolean) -> Unit
) {
    private var aiJob: Job? = null
    private var aiBatchWorkId: UUID? = null
    private var aiCoverJob: Job? = null

    private fun workManagerOrNull(): WorkManager? =
        runCatching { WorkManager.getInstance(application) }.getOrNull()

    fun enqueueBatchAiEnrichment(tasks: List<Triple<AudioEntity, Boolean, Boolean>>) {
        if (uiState.value.aiBusyTrackId != null || tasks.isEmpty()) return
        aiJob?.cancel()
        val initialQueuedIds = tasks.map { it.first.id }.toSet()
        uiState.update {
            it.copy(
                aiQueuedTrackIds = initialQueuedIds,
                aiStatusMessage = "Queued ${initialQueuedIds.size} track${if (initialQueuedIds.size == 1) "" else "s"} for Gemini AI..."
            )
        }
        val wm = workManagerOrNull()
        if (wm != null) {
            val req = OneTimeWorkRequestBuilder<AiBatchWorker>()
                .setInputData(
                    workDataOf(
                        AiBatchWorker.KEY_TRACK_IDS to tasks.map { it.first.id }.toLongArray(),
                        AiBatchWorker.KEY_WANT_SRT to tasks.map { it.second }.toBooleanArray(),
                        AiBatchWorker.KEY_WANT_LRC to tasks.map { it.third }.toBooleanArray()
                    )
                )
                .build()
            aiBatchWorkId = req.id
            wm.enqueueUniqueWork(AiBatchWorker.UNIQUE_WORK_NAME, ExistingWorkPolicy.REPLACE, req)
            aiJob = scope.launch {
                wm.getWorkInfoByIdFlow(req.id).collect { info ->
                    when (info?.state) {
                        WorkInfo.State.RUNNING -> {
                            val activeId = info.progress.getLong(AiBatchWorker.KEY_ACTIVE_TRACK_ID, -1L)
                                .takeIf { it > 0L }
                            val remaining = info.progress.getLongArray(AiBatchWorker.KEY_REMAINING_IDS)?.toSet()
                            val partial = info.progress.getString(AiBatchWorker.KEY_PARTIAL_TEXT)
                            val status = info.progress.getString(AiBatchWorker.KEY_STATUS_MESSAGE)
                            val savedTxId = info.progress.getLong(AiBatchWorker.KEY_SAVED_TRANSCRIPT_TRACK_ID, -1L)
                            val savedTxText = info.progress.getString(AiBatchWorker.KEY_SAVED_TRANSCRIPT_TEXT)
                            val savedLrcId = info.progress.getLong(AiBatchWorker.KEY_SAVED_LRC_TRACK_ID, -1L)
                            val savedLrcText = info.progress.getString(AiBatchWorker.KEY_SAVED_LRC_TEXT)
                            uiState.update { state ->
                                var detail = state.selectedDetailRecord
                                if (detail != null && savedTxId == detail.id && savedTxText != null) {
                                    detail = detail.copy(transcriptText = savedTxText)
                                }
                                if (detail != null && savedLrcId == detail.id && savedLrcText != null) {
                                    detail = detail.copy(lyricsText = savedLrcText)
                                }
                                state.copy(
                                    aiBusyTrackId = activeId ?: state.aiBusyTrackId,
                                    aiQueuedTrackIds = remaining ?: state.aiQueuedTrackIds,
                                    aiStreamingTranscript = if (savedTxText != null) null else partial ?: state.aiStreamingTranscript,
                                    aiStatusMessage = status ?: state.aiStatusMessage,
                                    selectedDetailRecord = detail
                                )
                            }
                        }
                        WorkInfo.State.SUCCEEDED -> {
                            aiBatchWorkId = null
                            val completed = info.outputData.getInt(AiBatchWorker.KEY_COMPLETED_COUNT, 0)
                            val lastErr = info.outputData.getString(AiBatchWorker.KEY_ERROR_MESSAGE)
                            uiState.update {
                                it.copy(
                                    aiBusyTrackId = null,
                                    aiQueuedTrackIds = emptySet(),
                                    aiStreamingTranscript = null,
                                    aiStatusMessage = null,
                                    aiErrorMessage = lastErr
                                )
                            }
                            if (completed > 0) {
                                emitToast("Gemini AI finished captions/lyrics for converted tracks.", false)
                            } else if (lastErr != null) {
                                emitToast("AI enrichment failed: $lastErr", false)
                            }
                            return@collect
                        }
                        WorkInfo.State.FAILED, WorkInfo.State.CANCELLED -> {
                            aiBatchWorkId = null
                            val errMsg = info.outputData.getString(AiBatchWorker.KEY_ERROR_MESSAGE)
                            uiState.update {
                                it.copy(
                                    aiBusyTrackId = null,
                                    aiQueuedTrackIds = emptySet(),
                                    aiStreamingTranscript = null,
                                    aiStatusMessage = null,
                                    aiErrorMessage = errMsg
                                )
                            }
                            if (info.state == WorkInfo.State.FAILED && errMsg != null) {
                                emitToast("AI enrichment failed: $errMsg", false)
                            }
                            return@collect
                        }
                        else -> Unit
                    }
                }
            }
            return
        }
        aiJob = scope.launch {
            var completedAi = 0
            var lastError: String? = null
            try {
                for ((rec, wantSrt, wantLrc) in tasks) {
                    var currentRecord = rec
                    if (wantSrt) {
                        uiState.update {
                            it.copy(
                                aiBusyTrackId = rec.id,
                                aiQueuedTrackIds = it.aiQueuedTrackIds - rec.id,
                                aiStreamingTranscript = "",
                                aiStatusMessage = "Transcribing \"${rec.title}\" with Gemini AI...",
                                aiErrorMessage = null
                            )
                        }
                        aiAssistant.transcribeSrtStream(application, currentRecord).collect { ev ->
                            when (ev) {
                                AiStreamEvent.Preparing -> Unit
                                is AiStreamEvent.Streaming -> {
                                    uiState.update { it.copy(aiStreamingTranscript = ev.partialText) }
                                }
                                is AiStreamEvent.Completed -> {
                                    audioRepository.updateTranscript(rec.id, ev.text)
                                    currentRecord = currentRecord.copy(transcriptText = ev.text)
                                    completedAi++
                                    uiState.update { state ->
                                        state.copy(
                                            aiStreamingTranscript = null,
                                            selectedDetailRecord = if (state.selectedDetailRecord?.id == rec.id) {
                                                state.selectedDetailRecord.copy(transcriptText = ev.text)
                                            } else state.selectedDetailRecord
                                        )
                                    }
                                }
                                is AiStreamEvent.Error -> {
                                    lastError = ev.message
                                }
                            }
                        }
                    }
                    if (wantLrc) {
                        uiState.update {
                            it.copy(
                                aiBusyTrackId = rec.id,
                                aiQueuedTrackIds = it.aiQueuedTrackIds - rec.id,
                                aiStreamingTranscript = null,
                                aiStatusMessage = "Syncing LRC lyrics for \"${rec.title}\" with Gemini AI...",
                                aiErrorMessage = null
                            )
                        }
                        aiAssistant.generateSyncedLrc(application, currentRecord)
                            .onSuccess { lrc ->
                                audioRepository.updateLyrics(rec.id, lrc)
                                completedAi++
                                uiState.update { state ->
                                    state.copy(
                                        selectedDetailRecord = if (state.selectedDetailRecord?.id == rec.id) {
                                            state.selectedDetailRecord.copy(lyricsText = lrc)
                                        } else state.selectedDetailRecord
                                    )
                                }
                            }
                            .onFailure { err ->
                                lastError = err.localizedMessage ?: "AI LRC sync failed."
                            }
                    }
                }
                if (completedAi > 0) {
                    emitToast("Gemini AI finished captions/lyrics for converted tracks.", false)
                } else if (lastError != null) {
                    emitToast("AI enrichment failed: $lastError", false)
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                lastError = t.localizedMessage ?: "AI enrichment failed."
                emitToast("AI enrichment failed: $lastError", false)
            } finally {
                uiState.update {
                    it.copy(
                        aiBusyTrackId = null,
                        aiQueuedTrackIds = emptySet(),
                        aiStreamingTranscript = null,
                        aiStatusMessage = null,
                        aiErrorMessage = lastError
                    )
                }
            }
        }
    }

    fun startAiTranscription(record: AudioEntity) {
        if (uiState.value.aiBusyTrackId != null) return
        aiJob?.cancel()
        aiJob = scope.launch {
            uiState.update {
                it.copy(
                    aiBusyTrackId = record.id,
                    aiStreamingTranscript = "",
                    aiStatusMessage = "Preparing audio for Gemini AI...",
                    aiErrorMessage = null
                )
            }
            aiAssistant.transcribeSrtStream(application, record).collect { ev ->
                when (ev) {
                    AiStreamEvent.Preparing -> {
                        uiState.update { it.copy(aiStatusMessage = "Uploading audio to Gemini...") }
                    }
                    is AiStreamEvent.Streaming -> {
                        uiState.update {
                            it.copy(
                                aiStatusMessage = "Streaming timed captions...",
                                aiStreamingTranscript = ev.partialText
                            )
                        }
                    }
                    is AiStreamEvent.Completed -> {
                        audioRepository.updateTranscript(record.id, ev.text)
                        uiState.update { state ->
                            state.copy(
                                aiBusyTrackId = null,
                                aiStreamingTranscript = null,
                                aiStatusMessage = null,
                                selectedDetailRecord = if (state.selectedDetailRecord?.id == record.id) {
                                    state.selectedDetailRecord.copy(transcriptText = ev.text)
                                } else state.selectedDetailRecord
                            )
                        }
                        emitToast(
                            if (ev.usedCompressedPreview) {
                                "AI transcript saved (optimized preview audio)."
                            } else {
                                "AI SRT transcript generated & saved."
                            },
                            false
                        )
                    }
                    is AiStreamEvent.Error -> {
                        uiState.update {
                            it.copy(
                                aiBusyTrackId = null,
                                aiStreamingTranscript = null,
                                aiStatusMessage = null,
                                aiErrorMessage = ev.message
                            )
                        }
                    }
                }
            }
        }
    }

    fun generateAiSyncedLrc(record: AudioEntity) {
        if (uiState.value.aiBusyTrackId != null) return
        aiJob?.cancel()
        aiJob = scope.launch {
            uiState.update {
                it.copy(
                    aiBusyTrackId = record.id,
                    aiStatusMessage = "Generating synced LRC lyrics with Gemini...",
                    aiErrorMessage = null
                )
            }
            val res = aiAssistant.generateSyncedLrc(application, record)
            res.onSuccess { lrc ->
                audioRepository.updateLyrics(record.id, lrc)
                uiState.update { state ->
                    state.copy(
                        aiBusyTrackId = null,
                        aiStatusMessage = null,
                        selectedDetailRecord = if (state.selectedDetailRecord?.id == record.id) {
                            state.selectedDetailRecord.copy(lyricsText = lrc)
                        } else state.selectedDetailRecord
                    )
                }
                emitToast("AI synced LRC lyrics saved.", false)
            }.onFailure { err ->
                uiState.update {
                    it.copy(
                        aiBusyTrackId = null,
                        aiStatusMessage = null,
                        aiErrorMessage = err.localizedMessage ?: "AI LRC sync failed."
                    )
                }
            }
        }
    }

    fun analyzeAiInsights(record: AudioEntity) {
        if (uiState.value.aiBusyTrackId != null) return
        aiJob?.cancel()
        aiJob = scope.launch {
            uiState.update {
                it.copy(
                    aiBusyTrackId = record.id,
                    aiStatusMessage = "Analyzing chapters, summary & smart tags...",
                    aiErrorMessage = null
                )
            }
            val res = aiAssistant.analyzeTrackInsights(application, record)
            res.onSuccess { insights ->
                audioRepository.updateAiInsights(record.id, insights.smartTags, insights.summary)
                val joinedTags = insights.smartTags.joinToString(", ")
                uiState.update { state ->
                    state.copy(
                        aiBusyTrackId = null,
                        aiStatusMessage = null,
                        aiInsightsByTrack = state.aiInsightsByTrack + (record.id to insights),
                        selectedDetailRecord = if (state.selectedDetailRecord?.id == record.id) {
                            state.selectedDetailRecord.copy(
                                smartTags = joinedTags,
                                aiSummary = insights.summary
                            )
                        } else state.selectedDetailRecord
                    )
                }
                emitToast("AI summary, tags & ${insights.chapters.size} chapters ready.", false)
            }.onFailure { err ->
                uiState.update {
                    it.copy(
                        aiBusyTrackId = null,
                        aiStatusMessage = null,
                        aiErrorMessage = err.localizedMessage ?: "AI analysis failed."
                    )
                }
            }
        }
    }

    fun applyAiMetadataAndChapters(record: AudioEntity, insights: AiTrackInsights) {
        val nextArtist = insights.suggestedArtist.ifBlank { record.artist }
        val nextGenre = insights.suggestedGenre.ifBlank { record.genre }
        updateMetadata(
            record.id,
            insights.suggestedTitle.ifBlank { record.title },
            nextArtist,
            record.album,
            nextGenre,
            record.collectionName
        )
        if (insights.chapters.size >= 2 && record.durationMs > 0L) {
            val splitPoints = insights.chapters.drop(1).map { it.startMs }.filter { it in 500L until record.durationMs }
            if (splitPoints.isNotEmpty()) {
                uiState.update { state ->
                    state.copy(manualSplitMarkersMs = state.manualSplitMarkersMs + (record.id to splitPoints))
                }
            }
        }
        emitToast("Applied AI title, tags & chapter markers.", false)
    }

    fun cancelAiJob() {
        aiBatchWorkId?.let { id -> workManagerOrNull()?.cancelWorkById(id) }
        aiBatchWorkId = null
        aiJob?.cancel()
        aiJob = null
        uiState.update {
            it.copy(
                aiBusyTrackId = null,
                aiQueuedTrackIds = emptySet(),
                aiStreamingTranscript = null,
                aiStatusMessage = null
            )
        }
    }

    fun generateAiCoverArt(
        record: AudioEntity,
        style: CoverArtStyle,
        customPrompt: String,
        useProModel: Boolean = true,
        remixExistingCover: Boolean = false
    ) {
        if (uiState.value.aiCoverBusyTrackId != null) return
        aiCoverJob?.cancel()
        aiCoverJob = scope.launch {
            uiState.update {
                it.copy(
                    aiCoverBusyTrackId = record.id,
                    aiCoverErrorMessage = null
                )
            }
            val remixBitmap = if (remixExistingCover && !record.albumArtUri.isNullOrBlank()) {
                withContext(Dispatchers.IO) {
                    CoverArtManager.loadBitmapForSession(application, record.albumArtUri, 768)
                }
            } else null

            if (remixExistingCover && remixBitmap == null) {
                uiState.update {
                    it.copy(
                        aiCoverBusyTrackId = null,
                        aiCoverErrorMessage = "Unable to load the current cover image for remixing."
                    )
                }
                return@launch
            }

            val result = aiAssistant.generateAlbumCoverArt(
                context = application,
                record = record,
                style = style,
                customPrompt = customPrompt,
                useProModel = useProModel,
                remixSourceBitmap = remixBitmap
            )
            result.onSuccess { generatedBitmap ->
                val latestRecord = db.audioRecordDao().getRecordById(record.id) ?: record
                val persistedUri = CoverArtManager.persistGeneratedCover(
                    context = application,
                    bitmap = generatedBitmap,
                    recordId = record.id
                )
                if (!generatedBitmap.isRecycled) {
                    generatedBitmap.recycle()
                }
                if (persistedUri == null) {
                    uiState.update {
                        it.copy(
                            aiCoverBusyTrackId = null,
                            aiCoverErrorMessage = "Generated artwork could not be saved to device storage."
                        )
                    }
                    return@onSuccess
                }
                applyPersistedCoverArt(
                    latestRecord,
                    persistedUri,
                    if (remixExistingCover) "Remixed cover art applied." else "Nano Banana cover art applied.",
                    style.label,
                    true
                )
            }.onFailure { err ->
                uiState.update {
                    it.copy(
                        aiCoverBusyTrackId = null,
                        aiCoverErrorMessage = err.localizedMessage ?: "AI cover generation failed."
                    )
                }
            }
        }
    }

    fun cancelAiCoverJob() {
        aiCoverJob?.cancel()
        aiCoverJob = null
        uiState.update { it.copy(aiCoverBusyTrackId = null) }
    }

    fun clearAiCoverError() {
        uiState.update { it.copy(aiCoverErrorMessage = null) }
    }

    fun release() {
        aiJob?.cancel()
        aiJob = null
        aiCoverJob?.cancel()
        aiCoverJob = null
    }
}
