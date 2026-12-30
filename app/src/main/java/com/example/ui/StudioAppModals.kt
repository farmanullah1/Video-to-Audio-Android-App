package com.example.ui

import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.AudioEntity
import com.example.data.AudioRepository
import com.example.data.ErrorLogEntity
import com.example.diagnostics.ErrorExportFormat
import com.example.ui.components.AmbientSoundscapeSheet
import com.example.ui.components.AudioRecorderSheet
import com.example.ui.components.CustomPresetsSheet
import com.example.ui.components.EqualizerSheet
import com.example.ui.components.PlaybackQueueSheet
import com.example.ui.components.QuickPinsEditorSheet
import com.example.ui.components.ReferenceToneSheet
import com.example.ui.components.SleepTimerDialog
import com.example.ui.components.StudioConfirmDialog
import com.example.ui.components.WifiShareDialog
import com.example.ui.convert.ItemCustomSettings
import com.example.ui.convert.ItemSheet
import com.example.ui.convert.MergeSheet
import com.example.ui.convert.MultiTrackMixerSheet
import com.example.ui.convert.OptionsSheet
import com.example.ui.convert.ReviewSheet
import com.example.ui.convert.VoiceoverDuckSheet
import com.example.ui.library.AudiogramExportSheet
import com.example.ui.library.BatchSplitSheet
import com.example.ui.library.BatchTranscodeSheet
import com.example.ui.library.LiveCrossfadeDeckSheet
import com.example.ui.library.PodcastRssDialog
import com.example.ui.library.QuoteCardExportSheet
import com.example.ui.library.TrackCompareSheet
import com.example.ui.settings.ErrorLogSheet
import com.example.ui.theme.Studio
import com.example.ui.theme.StudioType

@Composable
internal fun StudioModalSheetsHost(
    uiState: StudioUiState,
    libraryRecords: List<AudioEntity>,
    errorLogs: List<ErrorLogEntity>,
    viewModel: ExtractionViewModel,
    onStartConversionWithPermissionCheck: (Boolean) -> Unit,
    onSafeStartChooser: (Intent, String) -> Unit,
    onExportErrorLogsToFile: (List<ErrorLogEntity>, ErrorExportFormat) -> Unit
) {
    uiState.editingProbe?.let { probe ->
        val initialCustom = uiState.customSettings[probe.uri.toString()] ?: ItemCustomSettings(
            title = probe.displayName.substringBeforeLast("."),
            artist = "Video to Audio Tool",
            startMs = 0L,
            endMs = probe.durationMs ?: 0L,
            selectedTrackIndex = 0,
            hasCustomSettings = false,
            format = uiState.globalOptions.format,
            bitrateKbps = uiState.globalOptions.bitrateKbps,
            gainMultiplier = uiState.globalOptions.gainMultiplier,
            fadeInOut = uiState.globalOptions.fadeInOut,
            noiseReduction = uiState.globalOptions.noiseReduction,
            trimSilence = uiState.globalOptions.trimSilence,
            transcribe = uiState.globalOptions.transcribe,
            lyrics = uiState.globalOptions.lyrics
        )

        ItemSheet(
            probe = probe,
            currentSettings = initialCustom,
            globalOptions = uiState.globalOptions,
            onSave = { updated -> viewModel.saveItemSettings(probe.uri.toString(), updated) },
            onDismiss = { viewModel.closeItemEdit() },
            onShowMessage = { viewModel.showToast(it) }
        )
    }

    if (uiState.showOptionsSheet) {
        OptionsSheet(
            initialOptions = uiState.globalOptions,
            onOpenCustomPresets = { viewModel.setCustomPresetsSheetVisible(true) },
            onSave = { updated -> viewModel.updateGlobalOptions(updated) },
            onDismiss = { viewModel.setOptionsSheetVisible(false) }
        )
    }

    if (uiState.showCustomPresetsSheet) {
        CustomPresetsSheet(
            presets = uiState.customPresets,
            onSaveCurrentPreset = { name -> viewModel.saveCurrentAsCustomPreset(name) },
            onApplyPreset = { preset -> viewModel.applyCustomPreset(preset) },
            onDeletePreset = { id -> viewModel.deleteCustomPreset(id) },
            onImportPresets = { imported -> viewModel.mergeImportedPresets(imported) },
            onDismiss = { viewModel.setCustomPresetsSheetVisible(false) }
        )
    }

    uiState.batchSplitTargets?.let { targets ->
        BatchSplitSheet(
            targets = targets,
            isBusy = uiState.isDetailBusy,
            onRunBatchSplit = { thresholdDb, minPauseMs ->
                viewModel.batchSilenceSplit(targets, thresholdDb, minPauseMs)
            },
            onDismiss = { viewModel.dismissBatchSplitSheet() }
        )
    }

    uiState.batchTranscodeTargets?.let { targets ->
        BatchTranscodeSheet(
            targets = targets,
            isBusy = uiState.isDetailBusy,
            onConfirm = { format, normalizeLufs ->
                viewModel.runBatchTranscode(targets, format, normalizeLufs)
            },
            onConfirmWithTemplate = { format, normalizeLufs, template ->
                viewModel.runBatchTranscode(targets, format, normalizeLufs, template)
            },
            onDismiss = { viewModel.dismissBatchTranscodeSheet() }
        )
    }

    uiState.compareTracksPair?.let { (left, right) ->
        TrackCompareSheet(
            trackA = left,
            trackB = right,
            onOpenCrossfadeDeck = {
                viewModel.dismissTrackCompare()
                viewModel.setCrossfadeDeckSheetVisible(true)
            },
            onDismiss = { viewModel.dismissTrackCompare() }
        )
    }

    uiState.rssDialogEpisodes?.let { (feedTitle, episodes) ->
        PodcastRssDialog(
            initialTitle = feedTitle,
            initialAuthor = episodes.firstOrNull()?.artist?.ifBlank { "Creator" } ?: "Creator",
            episodes = episodes,
            onShareIntent = { intent -> onSafeStartChooser(intent, "Share Podcast RSS Feed") },
            onResultMessage = { msg -> viewModel.showToast(msg) },
            onDismiss = { viewModel.dismissRssDialog() }
        )
    }

    if (uiState.showReviewSheet) {
        ReviewSheet(
            probes = uiState.probes,
            format = uiState.globalOptions.format,
            bitrateKbps = uiState.globalOptions.bitrateKbps,
            customSettings = uiState.customSettings,
            globalOptions = uiState.globalOptions,
            onConfirm = { onStartConversionWithPermissionCheck(false) },
            onDismiss = { viewModel.setReviewSheetVisible(false) }
        )
    }

    uiState.mergeCandidates?.let { candidates ->
        MergeSheet(
            initialItems = candidates,
            defaultFormat = uiState.globalOptions.format,
            defaultSampleRateHz = uiState.globalOptions.sampleRateHz,
            defaultChannels = uiState.globalOptions.channels,
            onConfirmMerge = { items, title, fmt, gapMs, crossfadeMs, compressDynamics, vocalRemover ->
                viewModel.executeMerge(
                    orderedItems = items,
                    outputTitle = title,
                    format = fmt,
                    gapMs = gapMs,
                    crossfadeMs = crossfadeMs,
                    compressDynamics = compressDynamics,
                    vocalRemover = vocalRemover
                )
            },
            onDismiss = { viewModel.dismissMergeSheet() }
        )
    }

    if (uiState.showRecorderSheet) {
        AudioRecorderSheet(
            recorderState = uiState.recorderState,
            onStart = { viewModel.startRecording() },
            onTogglePause = { viewModel.togglePauseRecording() },
            onDropMarker = { viewModel.dropRecordingMarker() },
            onInputGainChange = { db -> viewModel.setRecorderInputGainDb(db) },
            onStopAndSave = { title, format, postAction ->
                viewModel.stopAndSaveRecording(title, format, postAction)
            },
            onCancel = { viewModel.cancelRecording() }
        )
    }

    if (uiState.showQueueSheet) {
        val effectiveIds = if (uiState.playbackQueueIds.isNotEmpty()) {
            uiState.playbackQueueIds
        } else {
            libraryRecords.map { it.id }
        }
        val queueRecords = effectiveIds.mapNotNull { id ->
            libraryRecords.firstOrNull { it.id == id }
        }
        PlaybackQueueSheet(
            queueRecords = queueRecords,
            currentlyPlayingId = uiState.currentlyPlayingRecord?.id,
            isPlaying = uiState.isPlaying,
            isShuffleEnabled = uiState.isShuffleEnabled,
            repeatMode = uiState.repeatMode,
            onToggleShuffle = { viewModel.toggleShuffle() },
            onCycleRepeat = { viewModel.cycleRepeatMode() },
            onPlayRecord = { rec -> viewModel.playFromQueue(rec) },
            onMoveItem = { from, to -> viewModel.moveQueueItem(from, to) },
            onRemoveFromQueue = { id -> viewModel.removeFromQueue(id) },
            onDismiss = { viewModel.setQueueSheetVisible(false) }
        )
    }

    if (uiState.showEqualizerSheet) {
        EqualizerSheet(
            initialState = uiState.equalizerState,
            isPlaying = uiState.isPlaying,
            spectrumBands = uiState.spectrumBands,
            compressDynamics = uiState.masteringCompress,
            initialFftCalibration = uiState.fftCalibration,
            initialClarityState = uiState.clarityDynamics,
            masteringBypassActive = uiState.masteringBypassActive,
            onToggleMasteringBypass = { viewModel.toggleMasteringBypass() },
            customEqPresets = uiState.customEqPresets,
            onSaveCustomEqPreset = { name, eq -> viewModel.saveCustomEqPreset(name, eq) },
            onDeleteCustomEqPreset = { id -> viewModel.deleteCustomEqPreset(id) },
            onSaveFftCalibration = { cal -> viewModel.updateFftCalibration(cal) },
            onSaveClarityState = { clarity -> viewModel.updateClarityDynamics(clarity) },
            onSaveState = { newState -> viewModel.updateEqualizerState(newState) },
            onDismiss = { viewModel.setEqualizerSheetVisible(false) }
        )
    }

    if (uiState.showSleepTimerDialog) {
        SleepTimerDialog(
            remainingSeconds = uiState.sleepTimerRemainingSeconds,
            onSetTimer = { minutes -> viewModel.startSleepTimer(minutes) },
            onCancelTimer = { viewModel.cancelSleepTimer() },
            onDismiss = { viewModel.setSleepTimerDialogVisible(false) }
        )
    }

    val wifiShareUrl = uiState.wifiShareUrl
    val wifiSharingRecord = uiState.wifiSharingRecord
    if (wifiShareUrl != null && wifiSharingRecord != null) {
        WifiShareDialog(
            record = wifiSharingRecord,
            shareUrl = wifiShareUrl,
            qrUrl = uiState.wifiShareQrUrl ?: wifiShareUrl,
            pin = uiState.wifiSharePin.orEmpty(),
            onDismiss = { viewModel.stopWifiShare() }
        )
    }

    if (uiState.showVoiceoverDuckSheet) {
        VoiceoverDuckSheet(
            records = libraryRecords,
            progress = uiState.duckingProgress,
            stage = uiState.duckingStage,
            onStartMix = { voiceRec, bedRec, title, fmt, depthDb, bedGain, threshold, loopBed ->
                viewModel.runVoiceoverDucking(
                    voiceoverRecord = voiceRec,
                    musicBedRecord = bedRec,
                    outputTitle = title,
                    outputFormat = fmt,
                    duckDepthDb = depthDb,
                    bedBaseGain = bedGain,
                    threshold = threshold,
                    loopBed = loopBed
                )
            },
            onDismiss = { viewModel.setVoiceoverDuckSheetVisible(false) }
        )
    }

    if (uiState.showMultiTrackMixerSheet) {
        MultiTrackMixerSheet(
            libraryRecords = libraryRecords,
            initialVoiceRecord = uiState.pendingMixerPreloadRecord,
            onMixComplete = { title, result ->
                viewModel.saveMultiTrackMixResult(title, result)
            },
            onDismiss = { viewModel.setMultiTrackMixerSheetVisible(false) }
        )
    }

    uiState.audiogramTargetRecord?.let { targetRecord ->
        AudiogramExportSheet(
            record = targetRecord,
            progress = uiState.audiogramProgress,
            exportedFile = uiState.audiogramExportedFile,
            highlightRangeMs = uiState.audiogramHighlightRangeMs,
            brandTemplates = uiState.audiogramTemplates,
            onSaveBrandTemplate = { name, aspect, captions, style ->
                viewModel.saveAudiogramBrandTemplate(name, aspect, captions, style)
            },
            onDeleteBrandTemplate = { id -> viewModel.deleteAudiogramBrandTemplate(id) },
            onGenerate = { aspect, includeCaptions, styleConfig ->
                viewModel.exportAudiogram(targetRecord, aspect, includeCaptions, styleConfig)
            },
            onSaveToMovies = { file ->
                viewModel.saveAudiogramToMovies(file, targetRecord.title)
            },
            onShareVideo = { file ->
                val shareIntent = viewModel.createAudiogramShareIntent(file, targetRecord.title)
                onSafeStartChooser(shareIntent, "Share Audiogram Video")
            },
            onDismiss = { viewModel.closeAudiogramSheet() }
        )
    }

    if (uiState.showErrorLogSheet) {
        ErrorLogSheet(
            logs = errorLogs,
            onUpdateStatus = { id, status -> viewModel.updateErrorLogStatus(id, status) },
            onMarkAllOpenAcknowledged = { viewModel.markAllOpenErrorLogsAcknowledged() },
            onSaveUserNote = { id, note -> viewModel.updateErrorLogUserNote(id, note) },
            onDeleteEntry = { id -> viewModel.deleteErrorLogEntry(id) },
            onClearResolved = { viewModel.clearResolvedErrorLogs() },
            onClearAll = { viewModel.clearAllErrorLogs() },
            onShareLogs = { entries, format ->
                viewModel.shareErrorLogs(entries, format) { intent ->
                    onSafeStartChooser(intent, "Share Diagnostic Logs")
                }
            },
            onSaveLogsToFile = onExportErrorLogsToFile,
            onCopiedTrace = { viewModel.showToast("Redacted stack trace copied.") },
            onDismiss = { viewModel.setErrorLogSheetVisible(false) }
        )
    }

    if (uiState.showAmbientSheet) {
        AmbientSoundscapeSheet(
            selectedSoundscape = uiState.ambientSoundscape,
            mixLevel = uiState.ambientMixLevel,
            sleepTimerRemainingSeconds = uiState.sleepTimerRemainingSeconds,
            onSelectSoundscape = { viewModel.setAmbientSoundscape(it) },
            onMixLevelChange = { viewModel.setAmbientMixLevel(it) },
            onOpenSleepTimer = { viewModel.setSleepTimerDialogVisible(true) },
            onDismiss = { viewModel.setAmbientSheetVisible(false) }
        )
    }

    if (uiState.showQuickPinsEditorSheet) {
        QuickPinsEditorSheet(
            currentPins = uiState.pinnedTools,
            onSavePins = { pins -> viewModel.setPinnedTools(pins) },
            onDismiss = { viewModel.setQuickPinsEditorSheetVisible(false) }
        )
    }

    if (uiState.showToneTunerSheet) {
        ReferenceToneSheet(
            onDismiss = { viewModel.setToneTunerSheetVisible(false) }
        )
    }

    if (uiState.showCrossfadeDeckSheet) {
        LiveCrossfadeDeckSheet(
            records = libraryRecords,
            initialTrackA = uiState.compareTracksPair?.first ?: uiState.currentlyPlayingRecord,
            initialTrackB = uiState.compareTracksPair?.second,
            onPlayTrack = { rec -> viewModel.togglePlayRecord(rec) },
            onDismiss = { viewModel.setCrossfadeDeckSheetVisible(false) }
        )
    }

    uiState.quoteCardTargetRecord?.let { target ->
        val ctx = androidx.compose.ui.platform.LocalContext.current
        QuoteCardExportSheet(
            record = target,
            onExportedAndShare = { file, theme, aspect ->
                val uri = runCatching {
                    androidx.core.content.FileProvider.getUriForFile(
                        ctx,
                        "${ctx.packageName}.fileprovider",
                        file
                    )
                }.getOrNull()
                if (uri != null) {
                    viewModel.appendExportHistory(
                        com.example.domain.ExportHistoryEntry(
                            id = "qc_${file.name}_${file.lastModified()}",
                            recordId = target.id,
                            title = "${target.title} (${theme.label} ${aspect.label})",
                            kind = com.example.domain.ExportHistoryKind.AUDIOGRAM,
                            formatLabel = "PNG",
                            fileSizeBytes = file.length().coerceAtLeast(0L),
                            timestampMs = System.currentTimeMillis(),
                            uriString = uri.toString()
                        )
                    )
                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                        type = "image/png"
                        putExtra(Intent.EXTRA_STREAM, uri)
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    onSafeStartChooser(shareIntent, "Share Quote Card PNG")
                } else {
                    viewModel.showToast("Quote card saved, but share URI unavailable.")
                }
                viewModel.closeQuoteCardSheet()
            },
            onDismiss = { viewModel.closeQuoteCardSheet() }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun StudioDialogsHost(
    uiState: StudioUiState,
    viewModel: ExtractionViewModel
) {
    val c = Studio.colors

    uiState.pendingConfirmation?.let { pending ->
        val (title, message, confirmLabel) = when (pending) {
            ConfirmationAction.ClearQueue -> Triple(
                "Clear Conversion Queue?",
                "All queued videos and unsaved per-item edits will be removed.",
                "Clear Queue"
            )
            is ConfirmationAction.DeleteRecord -> Triple(
                "Delete Audio Track?",
                "\"${pending.record.title}\" will be permanently removed from your device.",
                "Delete"
            )
            is ConfirmationAction.BatchDelete -> Triple(
                "Delete ${pending.ids.size} Tracks?",
                "The selected audio tracks will be permanently deleted from your device.",
                "Delete All"
            )
            is ConfirmationAction.CleanDuplicates -> Triple(
                "Clean ${pending.count} Duplicate Track${if (pending.count == 1) "" else "s"}?",
                "Keeps the highest-quality copy in each group and frees ${AudioRepository.formatFileSize(pending.bytesToFree)} of storage.",
                "Clean Duplicates"
            )
            ConfirmationAction.ClearCache -> Triple(
                "Clear Temporary Cache?",
                "Deletes temporary conversion chunks and sample clips. Your Audio Library remains untouched.",
                "Clear Cache"
            )
        }
        StudioConfirmDialog(
            title = title,
            message = message,
            confirmLabel = confirmLabel,
            onConfirm = { viewModel.confirmPendingAction() },
            onDismiss = { viewModel.dismissConfirmation() }
        )
    }

    uiState.pendingWorkflowPrompt?.let { prompt ->
        when (prompt) {
            is PendingWorkflowPrompt.CapturedRecording -> {
                AlertDialog(
                    onDismissRequest = { viewModel.dismissWorkflowPrompt() },
                    containerColor = c.surfaceElevated,
                    shape = Studio.cardShape,
                    title = {
                        Text(
                            text = "Recording Saved",
                            style = StudioType.title,
                            color = c.label
                        )
                    },
                    text = {
                        Box(modifier = Modifier.verticalScroll(rememberScrollState())) {
                            Text(
                                text = "\"${prompt.record.title}\" is saved to Voice Memos. Where would you like to send it?",
                                style = StudioType.subhead,
                                color = c.labelSecondary
                            )
                        }
                    },
                    confirmButton = {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            TextButton(
                                onClick = { viewModel.resolvePendingWorkflow(WorkflowResolution.ADD_TO_QUEUE) },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("workflow_capture_queue")
                            ) {
                                Text("Add to Queue", color = c.label)
                            }
                            TextButton(
                                onClick = { viewModel.resolvePendingWorkflow(WorkflowResolution.OPEN_EDITOR) },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("workflow_capture_editor")
                            ) {
                                Text("Open Editor", color = c.accent)
                            }
                        }
                    },
                    dismissButton = {
                        TextButton(
                            onClick = { viewModel.resolvePendingWorkflow(WorkflowResolution.SAVE_TO_LIBRARY) },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("workflow_capture_library")
                        ) {
                            Text("Stay Saved", color = c.labelSecondary)
                        }
                    }
                )
            }
            is PendingWorkflowPrompt.SharedMedia -> {
                val count = prompt.uris.size
                AlertDialog(
                    onDismissRequest = { viewModel.dismissWorkflowPrompt() },
                    containerColor = c.surfaceElevated,
                    shape = Studio.cardShape,
                    title = {
                        Text(
                            text = "Shared Audio Ready",
                            style = StudioType.title,
                            color = c.label
                        )
                    },
                    text = {
                        Box(modifier = Modifier.verticalScroll(rememberScrollState())) {
                            Text(
                                text = "Choose how to handle $count shared audio file${if (count == 1) "" else "s"}:",
                                style = StudioType.subhead,
                                color = c.labelSecondary
                            )
                        }
                    },
                    confirmButton = {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            TextButton(
                                onClick = { viewModel.resolvePendingWorkflow(WorkflowResolution.ADD_TO_QUEUE) },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("workflow_share_queue")
                            ) {
                                Text("Queue", color = c.label)
                            }
                            TextButton(
                                onClick = { viewModel.resolvePendingWorkflow(WorkflowResolution.OPEN_EDITOR) },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("workflow_share_editor")
                            ) {
                                Text("Open Editor", color = c.accent)
                            }
                        }
                    },
                    dismissButton = {
                        TextButton(
                            onClick = { viewModel.resolvePendingWorkflow(WorkflowResolution.SAVE_TO_LIBRARY) },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("workflow_share_library")
                        ) {
                            Text("Save to Library", color = c.labelSecondary)
                        }
                    }
                )
            }
        }
    }
}
