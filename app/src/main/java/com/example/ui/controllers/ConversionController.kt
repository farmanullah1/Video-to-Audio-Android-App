package com.example.ui.controllers

import android.app.Application
import android.net.Uri
import androidx.core.net.toUri
import com.example.data.AudioEntity
import com.example.data.AudioRepository
import com.example.data.CoverArtManager
import com.example.data.OutputRepository
import com.example.diagnostics.ErrorLogManager
import com.example.diagnostics.ErrorSeverity
import com.example.domain.AppError
import com.example.domain.ConversionEstimator
import com.example.domain.Effects
import com.example.domain.EngineEvent
import com.example.domain.JobSpec
import com.example.domain.OutputFormat
import com.example.domain.Preset
import com.example.domain.Trim
import com.example.dsp.LoudnessNormalizer
import com.example.dsp.LoudnessReport
import com.example.dsp.LoudnessReportAnalyzer
import com.example.engine.EngineRouter
import com.example.export.AudioTagger
import com.example.naming.NamingEngine
import com.example.service.AudioExtractionService
import com.example.text.SrtCodec
import com.example.text.SubtitleExtractor
import com.example.ui.ConfirmationAction
import com.example.ui.ErrorBannerState
import com.example.ui.StudioUiState
import com.example.ui.WorkflowResolution
import com.example.ui.components.Tab
import com.example.ui.convert.MergeCandidateItem
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

class ConversionController(
    private val application: Application,
    private val scope: CoroutineScope,
    private val uiState: MutableStateFlow<StudioUiState>,
    libraryRecords: StateFlow<List<AudioEntity>>,
    private val audioRepository: AudioRepository,
    private val outputRepository: OutputRepository,
    private val engineRouter: EngineRouter,
    private val readCoverBytes: (String?) -> ByteArray?,
    stopPlayback: () -> Unit,
    private val refreshStorageStats: () -> Unit,
    openDetailRecord: (AudioEntity?) -> Unit,
    requestConfirmation: (ConfirmationAction) -> Unit,
    private val enqueueBatchAiEnrichment: (List<Triple<AudioEntity, Boolean, Boolean>>) -> Unit,
    emitToast: (String, Boolean) -> Unit
) {
    private var conversionJob: Job? = null

    private val queueDelegate = ConversionQueueDelegate(
        application = application,
        scope = scope,
        uiState = uiState,
        libraryRecords = libraryRecords,
        audioRepository = audioRepository,
        outputRepository = outputRepository,
        stopPlayback = stopPlayback,
        refreshStorageStats = refreshStorageStats,
        openDetailRecord = openDetailRecord,
        requestConfirmation = requestConfirmation,
        emitToast = emitToast
    )

    private val mergeDelegate = ConversionMergeRunnerDelegate(
        application = application,
        scope = scope,
        uiState = uiState,
        audioRepository = audioRepository,
        outputRepository = outputRepository,
        readCoverBytes = readCoverBytes,
        refreshStorageStats = refreshStorageStats,
        setActiveJob = { conversionJob = it }
    )

    fun handleSharedMedia(uris: List<Uri>, mimeType: String) = queueDelegate.handleSharedMedia(uris, mimeType)
    fun resolvePendingWorkflow(resolution: WorkflowResolution) = queueDelegate.resolvePendingWorkflow(resolution)
    fun requestCleanDuplicates() = queueDelegate.requestCleanDuplicates()
    fun cleanDuplicateTracks() = queueDelegate.cleanDuplicateTracks()
    fun loadSampleVideo() = queueDelegate.loadSampleVideo()
    fun addVideos(uris: List<Uri>) = queueDelegate.addVideos(uris)
    fun moveQueueItem(fromIndex: Int, toIndex: Int) = queueDelegate.moveQueueItem(fromIndex, toIndex)
    fun removeInvalidProbes() = queueDelegate.removeInvalidProbes()
    fun clearQueue() = queueDelegate.clearQueue()
    fun openMergeSheetForQueue() = queueDelegate.openMergeSheetForQueue()
    fun openMergeSheetForLibrary(ids: Set<Long>) = queueDelegate.openMergeSheetForLibrary(ids)
    fun dismissMergeSheet() = queueDelegate.dismissMergeSheet()

    fun executeMerge(
        orderedItems: List<MergeCandidateItem>,
        outputTitle: String,
        format: OutputFormat,
        gapMs: Long,
        crossfadeMs: Long = 0L,
        compressDynamics: Boolean = false,
        vocalRemover: Boolean = false
    ) = mergeDelegate.executeMerge(
        orderedItems = orderedItems,
        outputTitle = outputTitle,
        format = format,
        gapMs = gapMs,
        crossfadeMs = crossfadeMs,
        compressDynamics = compressDynamics,
        vocalRemover = vocalRemover
    )

    fun startConversion(onlyFailed: Boolean = false) {
        if (uiState.value.isConverting) return
        val currentProbes = uiState.value.probes
        val currentErrors = uiState.value.conversionErrors
        val probesToConvert = if (onlyFailed) {
            currentProbes.filter { it.uri.toString() in currentErrors && it.isConvertible }
        } else {
            currentProbes.filter { it.isConvertible }
        }

        if (probesToConvert.isEmpty()) {
            uiState.update {
                it.copy(
                    errorBanner = ErrorBannerState(
                        title = "No convertible videos",
                        message = "Add videos containing a valid audio track to start conversion."
                    )
                )
            }
            return
        }

        val estimatedRequiredBytes = ConversionEstimator.estimateQueueBytes(
            probes = probesToConvert,
            customSettings = uiState.value.customSettings,
            global = uiState.value.globalOptions
        ).coerceAtLeast(256 * 1024L)
        if (!outputRepository.hasSpace(estimatedRequiredBytes)) {
            ErrorLogManager.recordNonFatal(
                tag = "conversion_storage",
                title = "Insufficient Storage for Conversion",
                message = AppError.InsufficientStorage.message,
                severity = ErrorSeverity.WARNING,
                contextMap = mapOf("requiredBytes" to estimatedRequiredBytes.toString())
            )
            uiState.update {
                it.copy(
                    errorBanner = ErrorBannerState(
                        title = "Low Device Storage",
                        message = AppError.InsufficientStorage.message,
                        canRetry = true
                    )
                )
            }
            return
        }

        ErrorLogManager.recordBreadcrumb(
            "Convert",
            "Started ${if (onlyFailed) "retry" else "batch"} conversion (${probesToConvert.size} item(s), ${uiState.value.globalOptions.format.name})"
        )

        conversionJob = scope.launch {
            uiState.update {
                it.copy(
                    isConverting = true,
                    progressFraction = 0f,
                    currentStage = "Preparing on-device conversion...",
                    errorBanner = null
                )
            }
            AudioExtractionService.start(
                application,
                "${probesToConvert.size} track${if (probesToConvert.size == 1) "" else "s"}"
            )

            var completedCount = 0
            val succeededUris = mutableSetOf<String>()
            val failedErrors = mutableMapOf<String, String>()
            val pendingBatchAi = mutableListOf<Triple<AudioEntity, Boolean, Boolean>>()
            var lastLoudnessReport: LoudnessReport? = null
            var lastLoudnessTitle: String? = null
            val total = probesToConvert.size

            try {
                for ((index, probe) in probesToConvert.withIndex()) {
                    val uriKey = probe.uri.toString()
                    val custom = uiState.value.customSettings[uriKey]
                    val global = uiState.value.globalOptions

                    val format = custom?.format ?: global.format
                    val bitrate = custom?.bitrateKbps ?: global.bitrateKbps
                    val channels = global.channels
                    val title = custom?.title?.ifBlank { null } ?: probe.displayName.substringBeforeLast(".")
                    val artist = custom?.artist?.ifBlank { null } ?: "Video to Audio Tool"
                    val album = custom?.album ?: ""
                    val genre = custom?.genre?.ifBlank { null } ?: "General"
                    val rawArtUri = custom?.albumArtUri ?: probe.thumbnailUri
                    val persistedArtUri = if (rawArtUri != null && !rawArtUri.startsWith("file://")) {
                        CoverArtManager.persistPickedCover(
                            application,
                            rawArtUri.toUri(),
                            System.currentTimeMillis()
                        ) ?: probe.thumbnailUri
                    } else {
                        rawArtUri
                    }

                    val startMs = custom?.startMs ?: 0L
                    val endMs = custom?.endMs ?: (probe.durationMs ?: 0L)
                    val gain = custom?.gainMultiplier ?: global.gainMultiplier
                    val fadeInOut = custom?.fadeInOut ?: global.fadeInOut

                    val sanitizedBase = NamingEngine.applyTemplate(
                        template = global.namingTemplate,
                        sourceName = probe.displayName,
                        format = format.ext,
                        title = title,
                        artist = artist
                    ).substringBeforeLast(".")

                    val jobId = UUID.randomUUID().toString()
                    val jobSpec = JobSpec(
                        jobId = jobId,
                        sourceId = uriKey,
                        format = format,
                        bitrateKbps = bitrate,
                        sampleRateHz = if (global.sampleRateHz > 0) global.sampleRateHz else null,
                        channels = channels,
                        selectedAudioTrackIndex = custom?.selectedTrackIndex ?: 0,
                        trim = if (startMs > 0 || (probe.durationMs != null && endMs < probe.durationMs)) {
                            Trim(startMs, endMs)
                        } else null,
                        effects = Effects(
                            gainMultiplier = gain,
                            normalizeLoudness = global.normalizeLoudness,
                            fadeInMs = if (fadeInOut) 2000L else 0L,
                            fadeOutMs = if (fadeInOut) 2000L else 0L,
                            noiseReduction = custom?.noiseReduction ?: global.noiseReduction,
                            trimSilence = custom?.trimSilence ?: global.trimSilence,
                            vocalEnhancer = global.preset == Preset.CLEAN_PODCAST,
                            compressDynamics = global.preset == Preset.CLEAN_PODCAST,
                            targetLufs = if (global.preset == Preset.CLEAN_PODCAST) {
                                LoudnessNormalizer.TARGET_LUFS_SPEECH
                            } else {
                                LoudnessNormalizer.TARGET_LUFS_MUSIC
                            }
                        ),
                        outputBaseName = sanitizedBase,
                        artist = artist,
                        album = album,
                        transcribe = custom?.transcribe ?: global.transcribe,
                        lyrics = custom?.lyrics ?: global.lyrics
                    )

                    val engine = engineRouter.select(jobSpec, probe)
                    val resolvedExt = engineRouter.resolveExtension(jobSpec, probe)
                    val resolvedMime = engineRouter.resolveMime(jobSpec, probe)
                    val tempFile = outputRepository.jobTempFile(jobId, resolvedExt)

                    try {
                        var finishedHandled = false
                        engine.run(
                            context = application,
                            spec = jobSpec,
                            probe = probe,
                            tempFile = tempFile
                        ).collect { event ->
                            when (event) {
                                is EngineEvent.Stage -> {
                                    uiState.update { it.copy(currentStage = "[${index + 1}/$total] ${event.stage}") }
                                }
                                is EngineEvent.Progress -> {
                                    val overall = (index + event.fraction) / total.toFloat()
                                    uiState.update { it.copy(progressFraction = overall) }
                                    AudioExtractionService.update(application, title, (overall * 100).toInt())
                                }
                                is EngineEvent.Finished -> {
                                    uiState.update {
                                        it.copy(currentStage = "[${index + 1}/$total] Verifying audio integrity...")
                                    }
                                    if (!outputRepository.verifyTemp(tempFile, event.durationMs)) {
                                        tempFile.delete()
                                        throw IllegalStateException("Audio integrity check failed (empty or invalid output).")
                                    }
                                    val coverBytes = readCoverBytes(persistedArtUri)
                                    withContext(Dispatchers.IO) {
                                        AudioTagger.writeTags(
                                            file = tempFile,
                                            formatExt = resolvedExt,
                                            title = title,
                                            artist = artist,
                                            album = album,
                                            genre = genre,
                                            year = "",
                                            coverBytes = coverBytes
                                        )
                                    }
                                    val published = outputRepository.publish(
                                        tempFile = tempFile,
                                        finalName = "$sanitizedBase.$resolvedExt",
                                        mimeType = resolvedMime,
                                        artist = artist,
                                        album = album
                                    ).getOrElse { err ->
                                        tempFile.delete()
                                        throw IllegalStateException(err.localizedMessage ?: AppError.OutputWriteFailed.message)
                                    }
                                    val extractedSubs = if (probe.hasSubtitles) {
                                        SubtitleExtractor.extractSubtitles(
                                            context = application,
                                            uri = probe.uri,
                                            trimStartMs = startMs,
                                            trimEndMs = if (endMs > startMs) endMs else Long.MAX_VALUE
                                        )
                                    } else emptyList()
                                    val hasEmbeddedSubs = extractedSubs.isNotEmpty()
                                    val record = AudioEntity(
                                        title = title,
                                        artist = artist,
                                        album = album,
                                        genre = genre,
                                        albumArtUri = persistedArtUri,
                                        originalFileName = probe.displayName,
                                        outputFileName = published.file.name,
                                        filePath = published.file.absolutePath,
                                        uriString = published.uri.toString(),
                                        format = resolvedExt,
                                        bitrateKbps = event.bitrateKbps,
                                        sampleRateHz = event.sampleRate,
                                        channels = event.channels,
                                        durationMs = event.durationMs,
                                        fileSizeBytes = published.file.length(),
                                        waveformPoints = event.waveformPoints,
                                        transcriptText = if (hasEmbeddedSubs) SrtCodec.formatSrt(extractedSubs) else "",
                                        lyricsText = if (hasEmbeddedSubs) SubtitleExtractor.segmentsToLrc(extractedSubs) else ""
                                    )
                                    val insertedId = audioRepository.insertRecord(record)
                                    lastLoudnessReport = LoudnessReportAnalyzer.estimateFromWaveform(record.waveformList)
                                    lastLoudnessTitle = title
                                    val needAiTranscript = !hasEmbeddedSubs && jobSpec.transcribe
                                    val needAiLyrics = !hasEmbeddedSubs && jobSpec.lyrics
                                    if (needAiTranscript || needAiLyrics) {
                                        pendingBatchAi.add(Triple(record.copy(id = insertedId), needAiTranscript, needAiLyrics))
                                    }
                                    completedCount++
                                    succeededUris.add(uriKey)
                                    finishedHandled = true
                                }
                            }
                        }
                        if (!finishedHandled) {
                            throw IllegalStateException("Conversion ended before audio output was finalized.")
                        }
                    } catch (ce: CancellationException) {
                        tempFile.delete()
                        throw ce
                    } catch (e: Exception) {
                        tempFile.delete()
                        ErrorLogManager.recordNonFatal(
                            tag = "conversion_item",
                            throwable = e,
                            title = "Audio Conversion Item Failed",
                            severity = ErrorSeverity.ERROR,
                            contextMap = mapOf(
                                "format" to uiState.value.globalOptions.format.name,
                                "preset" to uiState.value.globalOptions.preset.name
                            )
                        )
                        failedErrors[uriKey] = e.localizedMessage ?: AppError.Failed("Unexpected codec error").message
                    }
                }

                uiState.update { state ->
                    val remainingProbes = state.probes.filterNot { it.uri.toString() in succeededUris }
                    val remainingCustom = state.customSettings.filterKeys { it !in succeededUris }
                    val mergedErrors = (state.conversionErrors - succeededUris) + failedErrors
                    val banner = if (mergedErrors.isNotEmpty()) {
                        val detailLines = remainingProbes.mapNotNull { p ->
                            mergedErrors[p.uri.toString()]?.let { err -> "• ${p.displayName}: $err" }
                        }.joinToString("\n")
                        ErrorBannerState(
                            title = if (completedCount > 0) "$completedCount converted, ${mergedErrors.size} failed"
                            else "Conversion failed for ${mergedErrors.size} video(s)",
                            message = "Failed items remain in your queue. Inspect the error details below and tap Retry Failed.",
                            detail = detailLines.ifBlank { null },
                            canRetry = true
                        )
                    } else null
                    state.copy(
                        isConverting = false,
                        progressFraction = null,
                        currentStage = null,
                        probes = remainingProbes,
                        customSettings = remainingCustom,
                        conversionErrors = mergedErrors,
                        errorBanner = banner,
                        lastConvertedLoudness = lastLoudnessReport ?: state.lastConvertedLoudness,
                        lastConvertedTitle = lastLoudnessTitle ?: state.lastConvertedTitle,
                        activeTab = if (mergedErrors.isEmpty() && completedCount > 0) Tab.LIBRARY else state.activeTab,
                        toastMessage = if (mergedErrors.isEmpty() && completedCount > 0) {
                            "Saved $completedCount audio track${if (completedCount == 1) "" else "s"} to Library."
                        } else null
                    )
                }
                refreshStorageStats()
                if (pendingBatchAi.isNotEmpty()) enqueueBatchAiEnrichment(pendingBatchAi)
            } finally {
                AudioExtractionService.stop(application)
            }
        }
    }

    fun cancelConversion() {
        conversionJob?.cancel()
        conversionJob = null
        AudioExtractionService.stop(application)
        outputRepository.clearTempFiles()
        uiState.update {
            it.copy(
                isConverting = false,
                progressFraction = null,
                currentStage = null,
                toastMessage = "Conversion cancelled."
            )
        }
    }

    fun release() {
        conversionJob?.cancel()
        conversionJob = null
    }
}
