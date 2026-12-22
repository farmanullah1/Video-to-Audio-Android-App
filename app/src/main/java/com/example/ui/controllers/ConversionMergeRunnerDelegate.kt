package com.example.ui.controllers

import android.app.Application
import com.example.data.AudioEntity
import com.example.data.AudioRepository
import com.example.data.OutputRepository
import com.example.diagnostics.ErrorLogManager
import com.example.diagnostics.ErrorSeverity
import com.example.domain.AppError
import com.example.domain.ConversionEstimator
import com.example.domain.EngineEvent
import com.example.domain.OutputFormat
import com.example.engine.AudioMergeEngine
import com.example.engine.EngineRouter
import com.example.engine.MergeSource
import com.example.engine.MergeSpec
import com.example.export.AudioTagger
import com.example.service.AudioExtractionService
import com.example.ui.ErrorBannerState
import com.example.ui.StudioUiState
import com.example.ui.components.Tab
import com.example.ui.convert.MergeCandidateItem
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

internal class ConversionMergeRunnerDelegate(
    private val application: Application,
    private val scope: CoroutineScope,
    private val uiState: MutableStateFlow<StudioUiState>,
    private val audioRepository: AudioRepository,
    private val outputRepository: OutputRepository,
    private val readCoverBytes: (String?) -> ByteArray?,
    private val refreshStorageStats: () -> Unit,
    private val setActiveJob: (Job?) -> Unit
) {
    fun executeMerge(
        orderedItems: List<MergeCandidateItem>,
        outputTitle: String,
        format: OutputFormat,
        gapMs: Long,
        crossfadeMs: Long = 0L,
        compressDynamics: Boolean = false,
        vocalRemover: Boolean = false
    ) {
        if (uiState.value.isConverting || orderedItems.size < 2) return
        val global = uiState.value.globalOptions
        val sampleRate = if (global.sampleRateHz > 0) global.sampleRateHz else 44100
        val channels = global.channels
        val rawSumMs = orderedItems.sumOf {
            val end = it.trimEndMs ?: it.durationMs
            (end - it.trimStartMs).coerceAtLeast(0L)
        }
        val effectiveCrossfade = if (gapMs == 0L) crossfadeMs.coerceIn(0L, 5000L) else 0L
        val transitions = (orderedItems.size - 1).coerceAtLeast(0)
        val totalDurationMs = (rawSumMs + (gapMs * transitions) - (effectiveCrossfade * transitions)).coerceAtLeast(500L)
        val estimatedBytes = ConversionEstimator.estimateMergeBytes(
            totalDurationMs = totalDurationMs,
            format = format,
            bitrateKbps = global.bitrateKbps,
            sampleRateHz = sampleRate,
            channels = channels
        ).coerceAtLeast(256 * 1024L)

        if (!outputRepository.hasSpace(estimatedBytes)) {
            ErrorLogManager.recordNonFatal(
                tag = "audio_merge_storage",
                title = "Insufficient Storage for Merge",
                message = AppError.InsufficientStorage.message,
                severity = ErrorSeverity.WARNING,
                contextMap = mapOf("requiredBytes" to estimatedBytes.toString())
            )
            uiState.update {
                it.copy(
                    errorBanner = ErrorBannerState(
                        title = "Low Device Storage",
                        message = AppError.InsufficientStorage.message
                    )
                )
            }
            return
        }

        ErrorLogManager.recordBreadcrumb("Merge", "Started merge (${orderedItems.size} tracks, ${format.name})")

        val job = scope.launch {
            uiState.update {
                it.copy(
                    isConverting = true,
                    progressFraction = 0f,
                    currentStage = "Preparing track merge...",
                    errorBanner = null
                )
            }
            AudioExtractionService.start(application, outputTitle)

            val jobId = UUID.randomUUID().toString()
            val resolvedExt = EngineRouter.resolveFormatExtension(format)
            val resolvedMime = EngineRouter.mimeForExtension(resolvedExt)
            val tempFile = outputRepository.jobTempFile(jobId, resolvedExt)

            try {
                val mergeSpec = MergeSpec(
                    jobId = jobId,
                    sources = orderedItems.map {
                        MergeSource(
                            uri = it.uri,
                            title = it.title,
                            trimStartMs = it.trimStartMs,
                            trimEndMs = it.trimEndMs
                        )
                    },
                    format = format,
                    bitrateKbps = global.bitrateKbps,
                    sampleRateHz = sampleRate,
                    channels = channels,
                    gapMs = gapMs,
                    crossfadeMs = effectiveCrossfade,
                    normalizeLoudness = global.normalizeLoudness,
                    noiseReduction = global.noiseReduction,
                    compressDynamics = compressDynamics,
                    vocalRemover = vocalRemover
                )

                var finishedEvent: EngineEvent.Finished? = null
                AudioMergeEngine.run(application, mergeSpec, tempFile).collect { event ->
                    when (event) {
                        is EngineEvent.Stage -> uiState.update { it.copy(currentStage = event.stage) }
                        is EngineEvent.Progress -> {
                            uiState.update { it.copy(progressFraction = event.fraction) }
                            AudioExtractionService.update(application, outputTitle, (event.fraction * 100).toInt())
                        }
                        is EngineEvent.Finished -> finishedEvent = event
                    }
                }

                val finished = finishedEvent ?: throw IllegalStateException("Merge ended unexpectedly.")
                if (!outputRepository.verifyTemp(tempFile, finished.durationMs)) {
                    throw IllegalStateException("Merged audio integrity check failed.")
                }

                val mergeArtist = orderedItems.firstOrNull()?.artist ?: "Video to Audio Tool"
                val mergeArtUri = orderedItems.firstOrNull()?.albumArtUri
                val mergeCoverBytes = readCoverBytes(mergeArtUri)
                withContext(Dispatchers.IO) {
                    AudioTagger.writeTags(
                        file = tempFile,
                        formatExt = resolvedExt,
                        title = outputTitle,
                        artist = mergeArtist,
                        album = "Merged Mix",
                        genre = "Mix",
                        year = "",
                        coverBytes = mergeCoverBytes
                    )
                }

                val safeBase = outputTitle.replace(Regex("""[^\w.-]"""), "_").ifBlank { "merged_audio" }
                val finalName = "${safeBase}_${System.currentTimeMillis()}.$resolvedExt"
                val published = outputRepository.publish(
                    tempFile = tempFile,
                    finalName = finalName,
                    mimeType = resolvedMime,
                    artist = mergeArtist,
                    album = "Merged Mix"
                ).getOrThrow()

                val record = AudioEntity(
                    title = outputTitle,
                    artist = mergeArtist,
                    album = "Merged Mix",
                    genre = "Mix",
                    albumArtUri = mergeArtUri,
                    originalFileName = "${orderedItems.size} merged tracks",
                    outputFileName = published.file.name,
                    filePath = published.file.absolutePath,
                    uriString = published.uri.toString(),
                    format = resolvedExt,
                    bitrateKbps = finished.bitrateKbps,
                    sampleRateHz = finished.sampleRate,
                    channels = finished.channels,
                    durationMs = finished.durationMs,
                    fileSizeBytes = published.file.length(),
                    waveformPoints = finished.waveformPoints
                )

                audioRepository.insertRecord(record)
                refreshStorageStats()
                uiState.update {
                    it.copy(
                        isConverting = false,
                        progressFraction = null,
                        currentStage = null,
                        activeTab = Tab.LIBRARY,
                        toastMessage = "Merged \"$outputTitle\" saved to Library."
                    )
                }
            } catch (ce: CancellationException) {
                tempFile.delete()
                throw ce
            } catch (e: Exception) {
                tempFile.delete()
                ErrorLogManager.recordNonFatal(
                    tag = "audio_merge",
                    throwable = e,
                    title = "Audio Merge Failed",
                    severity = ErrorSeverity.ERROR,
                    contextMap = mapOf("format" to format.name, "trackCount" to orderedItems.size.toString())
                )
                uiState.update {
                    it.copy(
                        isConverting = false,
                        progressFraction = null,
                        currentStage = null,
                        errorBanner = ErrorBannerState(
                            title = "Merge failed",
                            message = e.localizedMessage ?: "Unable to merge selected tracks."
                        )
                    )
                }
            } finally {
                AudioExtractionService.stop(application)
            }
        }
        setActiveJob(job)
    }
}
