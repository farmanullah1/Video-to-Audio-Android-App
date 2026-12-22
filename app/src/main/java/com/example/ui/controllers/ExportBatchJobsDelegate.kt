package com.example.ui.controllers

import android.app.Application
import com.example.data.AudioEntity
import com.example.domain.Effects
import com.example.domain.OutputFormat
import com.example.domain.Trim
import com.example.dsp.ChapterMarker
import com.example.dsp.SilenceDetector
import com.example.service.AudioExtractionService
import com.example.ui.StudioUiState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File

internal class ExportBatchJobsDelegate(
    private val application: Application,
    private val scope: CoroutineScope,
    private val uiState: MutableStateFlow<StudioUiState>,
    private val transformDelegate: ExportTransformDelegate,
    private val refreshStorageStats: () -> Unit,
    private val emitToast: (String, Boolean) -> Unit
) {

    fun splitTrackIntoChapters(record: AudioEntity, chapters: List<ChapterMarker>) {
        val validChapters = chapters.filter { it.endMs - it.startMs >= 500L }
        if (validChapters.size < 2) {
            emitToast("Need at least 2 sections (0.5s+ each) to split.", false)
            return
        }
        val sourceFile = File(record.filePath)
        if (!sourceFile.exists()) {
            emitToast("Source audio file missing.", false)
            return
        }
        if (uiState.value.isDetailBusy) return

        scope.launch {
            uiState.update { it.copy(isDetailBusy = true) }
            AudioExtractionService.start(application, "Splitting ${record.title}")
            val targetFormat = OutputFormat.entries.firstOrNull {
                it.ext.equals(record.format, ignoreCase = true)
            } ?: OutputFormat.M4A
            val collectionTitle = record.collectionName.ifBlank { record.title }
            var savedCount = 0

            try {
                for ((idx, ch) in validChapters.withIndex()) {
                    AudioExtractionService.update(
                        application,
                        "${record.title} (${idx + 1}/${validChapters.size})",
                        (idx * 100) / validChapters.size
                    )
                    val chapterTitle = "${record.title} - ${ch.title}"
                    val ok = transformDelegate.runAudioTransform(
                        record = record,
                        sourceFile = sourceFile,
                        targetFormat = targetFormat,
                        newTitle = chapterTitle,
                        trim = Trim(ch.startMs, ch.endMs),
                        effects = Effects(),
                        collectionOverride = collectionTitle,
                        suppressUiFinish = true,
                        successMessage = ""
                    )
                    if (ok) savedCount++
                }
                refreshStorageStats()
                emitToast("Split into $savedCount chapter tracks in \"$collectionTitle\".", false)
            } finally {
                uiState.update { it.copy(isDetailBusy = false) }
                AudioExtractionService.stop(application)
            }
        }
    }

    fun batchMasterCleanPodcast(records: List<AudioEntity>) {
        if (records.isEmpty()) return
        if (records.size == 1) {
            transformDelegate.masterCleanPodcast(records.first())
            return
        }
        if (uiState.value.isDetailBusy) {
            emitToast("Another audio process is already running.", false)
            return
        }
        val cleanFx = transformDelegate.cleanPodcastEffects()
        scope.launch {
            uiState.update { it.copy(isDetailBusy = true) }
            var succeeded = 0
            var skipped = 0
            try {
                for ((index, record) in records.withIndex()) {
                    val sourceFile = File(record.filePath)
                    if (!sourceFile.exists()) {
                        skipped++
                        continue
                    }
                    emitToast("Mastering ${index + 1}/${records.size}: ${record.title}", false)
                    val targetFormat = OutputFormat.entries.firstOrNull {
                        it.ext.equals(record.format, ignoreCase = true) && it != OutputFormat.ORIGINAL
                    } ?: OutputFormat.M4A
                    val ok = transformDelegate.runAudioTransform(
                        record = record,
                        sourceFile = sourceFile,
                        targetFormat = targetFormat,
                        newTitle = "${record.title} (Clean Podcast)",
                        trim = null,
                        effects = cleanFx,
                        channelsOverride = 1,
                        suppressUiFinish = true,
                        successMessage = ""
                    )
                    if (ok) succeeded++ else skipped++
                }
                refreshStorageStats()
                val summary = if (skipped == 0) {
                    "Mastered $succeeded Clean Podcast track${if (succeeded == 1) "" else "s"}."
                } else {
                    "Mastered $succeeded of ${records.size} tracks ($skipped skipped)."
                }
                emitToast(summary, false)
            } finally {
                uiState.update { it.copy(isDetailBusy = false) }
            }
        }
    }

    fun batchSilenceSplit(
        records: List<AudioEntity>,
        thresholdDb: Double,
        minSilenceMs: Long
    ) {
        if (records.isEmpty()) return
        if (uiState.value.isDetailBusy) {
            emitToast("Another audio process is already running.", false)
            return
        }
        scope.launch {
            uiState.update { it.copy(isDetailBusy = true, batchSplitTargets = null) }
            AudioExtractionService.start(application, "Batch silence-splitting ${records.size} track(s)")
            var totalSegmentsSaved = 0
            var processedTracks = 0
            var skippedTracks = 0

            try {
                for ((tIdx, record) in records.withIndex()) {
                    val sourceFile = File(record.filePath)
                    if (!sourceFile.exists()) {
                        skippedTracks++
                        continue
                    }
                    AudioExtractionService.update(
                        application,
                        "Scanning ${record.title} (${tIdx + 1}/${records.size})",
                        (tIdx * 100) / records.size
                    )
                    val chapters = SilenceDetector.detectSilenceChapters(
                        file = sourceFile,
                        totalDurationMs = record.durationMs,
                        thresholdDb = thresholdDb,
                        minSilenceMs = minSilenceMs
                    ).filter { it.endMs - it.startMs >= 500L }

                    if (chapters.size < 2) {
                        skippedTracks++
                        continue
                    }

                    val targetFormat = OutputFormat.entries.firstOrNull {
                        it.ext.equals(record.format, ignoreCase = true) && it != OutputFormat.ORIGINAL
                    } ?: OutputFormat.M4A
                    val collectionTitle = record.collectionName.ifBlank { record.title }

                    for ((cIdx, ch) in chapters.withIndex()) {
                        AudioExtractionService.update(
                            application,
                            "${record.title} · Part ${cIdx + 1}/${chapters.size}",
                            ((tIdx * 100) + ((cIdx * 100) / chapters.size)) / records.size
                        )
                        val ok = transformDelegate.runAudioTransform(
                            record = record,
                            sourceFile = sourceFile,
                            targetFormat = targetFormat,
                            newTitle = "${record.title} - Part ${cIdx + 1}",
                            trim = Trim(ch.startMs, ch.endMs),
                            effects = Effects(),
                            collectionOverride = collectionTitle,
                            suppressUiFinish = true,
                            successMessage = ""
                        )
                        if (ok) totalSegmentsSaved++
                    }
                    processedTracks++
                }
                refreshStorageStats()
                val msg = if (totalSegmentsSaved > 0) {
                    "Split $processedTracks track(s) into $totalSegmentsSaved segment(s) ($skippedTracks skipped)."
                } else {
                    "No multi-part silence splits detected across ${records.size} track(s)."
                }
                emitToast(msg, false)
            } finally {
                uiState.update { it.copy(isDetailBusy = false) }
                AudioExtractionService.stop(application)
            }
        }
    }
}
