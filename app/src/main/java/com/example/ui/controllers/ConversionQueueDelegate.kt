package com.example.ui.controllers

import android.app.Application
import android.net.Uri
import androidx.core.content.FileProvider
import com.example.data.AudioEntity
import com.example.data.AudioRepository
import com.example.data.DuplicateDetector
import com.example.data.MediaProber
import com.example.data.OutputRepository
import com.example.data.ShareWorkflowMode
import com.example.diagnostics.ErrorLogManager
import com.example.diagnostics.ErrorSeverity
import com.example.domain.OutputFormat
import com.example.engine.EngineRouter
import com.example.ui.ConfirmationAction
import com.example.ui.ErrorBannerState
import com.example.ui.PendingWorkflowPrompt
import com.example.ui.StudioUiState
import com.example.ui.WorkflowResolution
import com.example.ui.components.Tab
import com.example.ui.convert.MergeCandidateItem
import com.example.util.SampleVideoGenerator
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

internal class ConversionQueueDelegate(
    private val application: Application,
    private val scope: CoroutineScope,
    private val uiState: MutableStateFlow<StudioUiState>,
    private val libraryRecords: StateFlow<List<AudioEntity>>,
    private val audioRepository: AudioRepository,
    private val outputRepository: OutputRepository,
    private val stopPlayback: () -> Unit,
    private val refreshStorageStats: () -> Unit,
    private val openDetailRecord: (AudioEntity?) -> Unit,
    private val requestConfirmation: (ConfirmationAction) -> Unit,
    private val emitToast: (String, Boolean) -> Unit
) {
    fun handleSharedMedia(uris: List<Uri>, mimeType: String) {
        if (uris.isEmpty()) return
        val isAudioShare = mimeType.startsWith("audio/")
        when (uiState.value.shareWorkflowMode) {
            ShareWorkflowMode.ADD_TO_QUEUE -> addVideos(uris)
            ShareWorkflowMode.AUTO_OPEN_AUDIO -> {
                if (isAudioShare) {
                    importSharedAudioDirectly(uris, openFirstInEditor = true)
                } else {
                    addVideos(uris)
                }
            }
            ShareWorkflowMode.ASK_EACH_TIME -> {
                if (isAudioShare) {
                    uiState.update {
                        it.copy(pendingWorkflowPrompt = PendingWorkflowPrompt.SharedMedia(uris, mimeType))
                    }
                } else {
                    addVideos(uris)
                }
            }
        }
    }

    fun resolvePendingWorkflow(resolution: WorkflowResolution) {
        val prompt = uiState.value.pendingWorkflowPrompt ?: return
        uiState.update { it.copy(pendingWorkflowPrompt = null) }
        when (prompt) {
            is PendingWorkflowPrompt.CapturedRecording -> {
                when (resolution) {
                    WorkflowResolution.SAVE_TO_LIBRARY -> {
                        emitToast("Saved \"${prompt.record.title}\" to Voice Memos.", false)
                    }
                    WorkflowResolution.OPEN_EDITOR -> {
                        uiState.update { it.copy(activeTab = Tab.LIBRARY) }
                        openDetailRecord(prompt.record)
                    }
                    WorkflowResolution.ADD_TO_QUEUE -> {
                        val file = File(prompt.record.filePath)
                        if (file.exists()) {
                            val uri = FileProvider.getUriForFile(
                                application,
                                "${application.packageName}.provider",
                                file
                            )
                            addVideos(listOf(uri))
                        } else {
                            emitToast("Recorded file missing.", false)
                        }
                    }
                }
            }
            is PendingWorkflowPrompt.SharedMedia -> {
                when (resolution) {
                    WorkflowResolution.OPEN_EDITOR -> importSharedAudioDirectly(prompt.uris, openFirstInEditor = true)
                    WorkflowResolution.SAVE_TO_LIBRARY -> importSharedAudioDirectly(prompt.uris, openFirstInEditor = false)
                    WorkflowResolution.ADD_TO_QUEUE -> addVideos(prompt.uris)
                }
            }
        }
    }

    private fun importSharedAudioDirectly(uris: List<Uri>, openFirstInEditor: Boolean) {
        if (uris.isEmpty()) return
        scope.launch {
            uiState.update { it.copy(isProbing = true, currentStage = "Importing shared audio...") }
            var firstSaved: AudioEntity? = null
            var importedCount = 0
            try {
                for (uri in uris) {
                    val probe = MediaProber.probe(application, uri)
                    if (!probe.isConvertible) continue
                    val track = probe.audioTracks.firstOrNull()
                    val ext = probe.displayName.substringAfterLast(".", "").lowercase()
                        .takeIf { it in setOf("mp3", "m4a", "wav", "flac", "ogg", "aac", "opus") }
                        ?: OutputFormat.ORIGINAL.resolvedExt(track?.codec)
                    val mime = EngineRouter.mimeForExtension(ext)
                    val tempFile = outputRepository.jobTempFile(UUID.randomUUID().toString(), ext)
                    val copied = withContext(Dispatchers.IO) {
                        runCatching {
                            application.contentResolver.openInputStream(uri)?.use { input ->
                                tempFile.outputStream().use { out -> input.copyTo(out) }
                            } ?: error("Cannot read shared audio.")
                            tempFile.length() > 128L
                        }.getOrDefault(false)
                    }
                    if (!copied) {
                        tempFile.delete()
                        continue
                    }
                    val title = probe.displayName.substringBeforeLast(".").ifBlank { "Shared Audio" }
                    val published = outputRepository.publish(
                        tempFile = tempFile,
                        finalName = "${title.replace(Regex("""[^\w.-]"""), "_")}_${System.currentTimeMillis()}.$ext",
                        mimeType = mime,
                        artist = "Shared Audio",
                        album = "Imported"
                    ).getOrNull()
                    if (published == null) {
                        tempFile.delete()
                        continue
                    }
                    val entity = AudioEntity(
                        title = title,
                        artist = "Shared Audio",
                        album = "Imported",
                        genre = "Imported",
                        originalFileName = probe.displayName,
                        outputFileName = published.file.name,
                        filePath = published.file.absolutePath,
                        uriString = published.uri.toString(),
                        format = ext,
                        bitrateKbps = ((track?.bitrate ?: 192_000L) / 1000L).toInt().coerceAtLeast(64),
                        sampleRateHz = track?.sampleRate ?: 44100,
                        channels = track?.channels?.coerceIn(1, 2) ?: 2,
                        durationMs = probe.durationMs ?: 0L,
                        fileSizeBytes = published.file.length(),
                        collectionName = "Imported"
                    )
                    val insertedId = audioRepository.insertRecord(entity)
                    val saved = entity.copy(id = insertedId)
                    if (firstSaved == null) firstSaved = saved
                    importedCount++
                }
                refreshStorageStats()
                uiState.update { state ->
                    state.copy(
                        isProbing = false,
                        currentStage = null,
                        activeTab = if (importedCount > 0) Tab.LIBRARY else state.activeTab
                    )
                }
                if (firstSaved != null && openFirstInEditor) {
                    openDetailRecord(firstSaved)
                }
                emitToast(
                    if (importedCount > 0) "Imported $importedCount shared audio track${if (importedCount == 1) "" else "s"}."
                    else "Could not import shared audio.",
                    false
                )
            } catch (e: Exception) {
                uiState.update { it.copy(isProbing = false, currentStage = null) }
                emitToast("Share import failed: ${e.localizedMessage ?: "Unsupported file"}", false)
            }
        }
    }

    fun requestCleanDuplicates() {
        val groups = DuplicateDetector.findDuplicates(libraryRecords.value)
        val count = groups.sumOf { it.duplicates.size }
        if (count == 0) {
            uiState.update { it.copy(toastMessage = "No duplicate tracks detected.") }
            return
        }
        val bytes = DuplicateDetector.reclaimableBytes(groups)
        requestConfirmation(ConfirmationAction.CleanDuplicates(count, bytes))
    }

    fun cleanDuplicateTracks() {
        scope.launch {
            val groups = DuplicateDetector.findDuplicates(libraryRecords.value)
            val targets = groups.flatMap { it.duplicates }
            if (targets.isEmpty()) return@launch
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
            uiState.update {
                it.copy(toastMessage = "Cleaned ${targets.size} duplicate track${if (targets.size == 1) "" else "s"}.")
            }
        }
    }

    fun loadSampleVideo() {
        if (uiState.value.isLoadingSample || uiState.value.isConverting) return
        ErrorLogManager.recordBreadcrumb("Convert", "Requested built-in sample video")
        scope.launch {
            uiState.update { it.copy(isLoadingSample = true, errorBanner = null) }
            try {
                val sampleUri = SampleVideoGenerator.createSampleVideo(application)
                val probe = MediaProber.probe(application, sampleUri)
                uiState.update { state ->
                    val nextProbes = if (state.probes.any { it.uri == probe.uri }) {
                        state.probes
                    } else {
                        state.probes + probe
                    }
                    state.copy(
                        isLoadingSample = false,
                        probes = nextProbes,
                        activeTab = Tab.CONVERT,
                        toastMessage = "Sample video added to queue."
                    )
                }
            } catch (e: Exception) {
                ErrorLogManager.recordNonFatal(
                    tag = "sample_video_generator",
                    throwable = e,
                    title = "Sample Video Generation Failed",
                    severity = ErrorSeverity.ERROR
                )
                uiState.update {
                    it.copy(
                        isLoadingSample = false,
                        errorBanner = ErrorBannerState(
                            title = "Could not create sample video",
                            message = e.localizedMessage ?: "Audio encoder unavailable on this device.",
                            detail = "${e::class.java.simpleName}: ${e.message ?: "No detail"}"
                        )
                    )
                }
            }
        }
    }

    fun addVideos(uris: List<Uri>) {
        if (uris.isEmpty()) return
        ErrorLogManager.recordBreadcrumb("Convert", "Queued ${uris.size} media item(s) for probing")
        scope.launch {
            uiState.update { it.copy(isProbing = true, currentStage = "Analyzing selected videos...", errorBanner = null) }
            try {
                val existingUris = uiState.value.probes.map { it.uri.toString() }.toSet()
                val uniqueUris = uris.filterNot { it.toString() in existingUris }
                val newProbes = coroutineScope {
                    val semaphore = Semaphore(4)
                    uniqueUris.map { uri ->
                        async(Dispatchers.IO) {
                            semaphore.withPermit {
                                MediaProber.probe(application, uri)
                            }
                        }
                    }.awaitAll()
                }
                val issueItems = newProbes.filter { !it.isConvertible }
                val issueCount = issueItems.size
                val skippedDuplicateCount = uris.size - uniqueUris.size
                if (issueCount > 0) {
                    ErrorLogManager.recordNonFatal(
                        tag = "media_probe",
                        title = "Unconvertible Media Detected",
                        message = issueItems.joinToString("; ") { it.probeError ?: "Missing audio track" },
                        severity = ErrorSeverity.WARNING,
                        contextMap = mapOf("issueCount" to issueCount.toString(), "totalAdded" to newProbes.size.toString())
                    )
                }

                uiState.update { state ->
                    state.copy(
                        probes = state.probes + newProbes,
                        activeTab = Tab.CONVERT,
                        isProbing = false,
                        currentStage = null,
                        errorBanner = if (issueCount > 0) {
                            ErrorBannerState(
                                title = "$issueCount video(s) cannot be converted",
                                message = "Some selected items lack an audio track or could not be read. Check the items marked in red.",
                                detail = issueItems.joinToString("\n") { p ->
                                    "• ${p.displayName}: ${p.probeError ?: "No audio stream"}"
                                }
                            )
                        } else null,
                        toastMessage = if (skippedDuplicateCount > 0 && newProbes.isEmpty()) {
                            "Selected video(s) are already in the queue."
                        } else null
                    )
                }
            } catch (e: Exception) {
                ErrorLogManager.recordNonFatal(
                    tag = "media_probe",
                    throwable = e,
                    title = "Media Queue Inspection Failed",
                    severity = ErrorSeverity.ERROR,
                    contextMap = mapOf("itemCount" to uris.size.toString())
                )
                uiState.update {
                    it.copy(
                        isProbing = false,
                        currentStage = null,
                        errorBanner = ErrorBannerState(
                            title = "Failed to inspect videos",
                            message = e.localizedMessage ?: "Unable to read selected files.",
                            detail = "${e::class.java.simpleName}: ${e.message ?: "No detail"}"
                        )
                    )
                }
            }
        }
    }

    fun moveQueueItem(fromIndex: Int, toIndex: Int) {
        uiState.update { state ->
            val current = state.probes
            if (current.size < 2 || fromIndex == toIndex) return@update state
            if (fromIndex !in current.indices || toIndex !in current.indices) return@update state
            val mutable = current.toMutableList()
            val moved = mutable.removeAt(fromIndex)
            mutable.add(toIndex, moved)
            state.copy(probes = mutable)
        }
    }

    fun removeInvalidProbes() {
        uiState.update { state ->
            val validProbes = state.probes.filter { it.isConvertible }
            val validKeys = validProbes.map { it.uri.toString() }.toSet()
            state.copy(
                probes = validProbes,
                customSettings = state.customSettings.filterKeys { it in validKeys },
                conversionErrors = state.conversionErrors.filterKeys { it in validKeys },
                errorBanner = null,
                toastMessage = "Removed unconvertible items from queue."
            )
        }
    }

    fun clearQueue() {
        uiState.update {
            it.copy(
                probes = emptyList(),
                customSettings = emptyMap(),
                conversionErrors = emptyMap(),
                errorBanner = null
            )
        }
    }

    fun openMergeSheetForQueue() {
        val candidates = uiState.value.probes.filter { it.isConvertible }.map { probe ->
            val custom = uiState.value.customSettings[probe.uri.toString()]
            MergeCandidateItem(
                key = probe.uri.toString(),
                uri = probe.uri,
                title = custom?.title?.ifBlank { null } ?: probe.displayName.substringBeforeLast("."),
                durationMs = probe.durationMs ?: 0L,
                albumArtUri = custom?.albumArtUri ?: probe.thumbnailUri,
                artist = custom?.artist?.ifBlank { null } ?: "Video to Audio Tool",
                trimStartMs = custom?.startMs ?: 0L,
                trimEndMs = custom?.endMs?.takeIf { it > custom.startMs }
            )
        }
        if (candidates.size < 2) {
            uiState.update { it.copy(toastMessage = "Add at least 2 convertible items to merge.") }
            return
        }
        uiState.update { it.copy(mergeCandidates = candidates) }
    }

    fun openMergeSheetForLibrary(ids: Set<Long>) {
        val records = libraryRecords.value.filter { it.id in ids }
        val authority = "${application.packageName}.provider"
        val candidates = records.mapNotNull { rec ->
            val file = File(rec.filePath)
            if (!file.exists()) null
            else {
                val uri = FileProvider.getUriForFile(application, authority, file)
                MergeCandidateItem(
                    key = "rec_${rec.id}",
                    uri = uri,
                    title = rec.title,
                    durationMs = rec.durationMs,
                    albumArtUri = rec.albumArtUri,
                    artist = rec.artist
                )
            }
        }
        if (candidates.size < 2) {
            uiState.update { it.copy(toastMessage = "Select at least 2 existing tracks to merge.") }
            return
        }
        uiState.update { it.copy(mergeCandidates = candidates) }
    }

    fun dismissMergeSheet() {
        uiState.update { it.copy(mergeCandidates = null) }
    }
}
