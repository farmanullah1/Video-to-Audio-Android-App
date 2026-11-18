package com.example.ui

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.AudioEntity
import com.example.ui.components.EqualizerSheet
import com.example.ui.components.FloatingTabBar
import com.example.ui.components.SleepTimerDialog
import com.example.ui.components.SpectrumVisualizer
import com.example.ui.components.StudioConfirmDialog
import com.example.ui.components.StudioProgress
import com.example.ui.components.Tab
import com.example.ui.components.WifiShareDialog
import com.example.ui.convert.ConvertScreen
import com.example.ui.convert.ItemCustomSettings
import com.example.ui.convert.ItemSheet
import com.example.ui.convert.OptionsSheet
import com.example.ui.convert.ReviewSheet
import com.example.ui.library.AudioDetailScreen
import com.example.ui.library.LibraryScreen
import com.example.ui.settings.SettingsScreen
import com.example.ui.theme.Studio
import com.example.ui.theme.StudioTheme
import com.example.ui.theme.StudioType
import com.example.ui.theme.glass

@Composable
fun StudioApp(
    viewModel: ExtractionViewModel,
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val libraryRecords by viewModel.libraryRecords.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val layoutDirection = LocalLayoutDirection.current
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(uiState.toastMessage) {
        uiState.toastMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.clearToast()
        }
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(),
        onResult = { uris ->
            if (uris.isNotEmpty()) {
                viewModel.addVideos(uris)
            }
        }
    )

    val documentPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments(),
        onResult = { uris ->
            if (uris.isNotEmpty()) {
                viewModel.addVideos(uris)
            }
        }
    )

    StudioTheme(mode = uiState.appearanceMode) {
        val c = Studio.colors

        Scaffold(
            modifier = modifier
                .fillMaxSize()
                .background(c.background),
            containerColor = c.background,
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = {
                SnackbarHost(snackbarHostState) { data ->
                    Snackbar(
                        snackbarData = data,
                        containerColor = c.surfaceElevated,
                        contentColor = c.label,
                        actionColor = c.accent,
                        shape = Studio.cardShape
                    )
                }
            },
            bottomBar = {
                if (uiState.selectedDetailRecord == null) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding(),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .widthIn(max = 680.dp)
                        ) {
                            AnimatedVisibility(
                                visible = uiState.currentlyPlayingRecord != null,
                                enter = fadeIn() + slideInVertically { it / 2 },
                                exit = fadeOut() + slideOutVertically { it / 2 }
                            ) {
                                uiState.currentlyPlayingRecord?.let { record ->
                                    FloatingMiniPlayerPill(
                                        record = record,
                                        isPlaying = uiState.isPlaying,
                                        progress = uiState.playbackProgress,
                                        reduceTransparency = uiState.reduceTransparency,
                                        onTogglePlay = { viewModel.togglePlayRecord(record) },
                                        onOpenDetail = { viewModel.openDetailRecord(record) },
                                        onClose = { viewModel.stopPlayback() }
                                    )
                                }
                            }

                            FloatingTabBar(
                                selected = uiState.activeTab,
                                onSelect = { viewModel.setActiveTab(it) },
                                reduceTransparency = uiState.reduceTransparency,
                                queueBadgeCount = uiState.probes.size
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            val topInset = innerPadding.calculateTopPadding()
            val startInset = innerPadding.calculateStartPadding(layoutDirection)
            val endInset = innerPadding.calculateEndPadding(layoutDirection)
            val bottomClearance = innerPadding.calculateBottomPadding()

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = topInset, start = startInset, end = endInset),
                contentAlignment = Alignment.TopCenter
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = 680.dp)
                ) {
                when {
                    uiState.selectedDetailRecord != null -> {
                        val record = uiState.selectedDetailRecord!!
                        AudioDetailScreen(
                            record = record,
                            isPlaying = (uiState.currentlyPlayingRecord?.id == record.id) && uiState.isPlaying,
                            isBusy = uiState.isDetailBusy,
                            playbackProgress = if (uiState.currentlyPlayingRecord?.id == record.id) uiState.playbackProgress else 0f,
                            currentPositionMs = if (uiState.currentlyPlayingRecord?.id == record.id) uiState.currentPositionMs else 0L,
                            playbackSpeed = uiState.playbackSpeed,
                            bottomClearance = bottomClearance,
                            onTogglePlay = { viewModel.togglePlayRecord(record) },
                            onSeek = { viewModel.seekPlayback(it) },
                            onSkip = { viewModel.skipPlayback(it) },
                            onSpeedChange = { viewModel.setPlaybackSpeed(it) },
                            onToggleFavorite = { viewModel.toggleFavorite(record, it) },
                            onTrimAndSave = { start, end -> viewModel.trimAndSaveRecord(record, start, end) },
                            onUpdateTranscript = { viewModel.updateTranscript(record.id, it) },
                            onUpdateLyrics = { viewModel.updateLyrics(record.id, it) },
                            onUpdateMetadata = { title, artist, album, genre ->
                                viewModel.updateMetadata(record.id, title, artist, album, genre)
                            },
                            onOpenEqualizer = { viewModel.setEqualizerSheetVisible(true) },
                            onOpenSleepTimer = { viewModel.setSleepTimerDialogVisible(true) },
                            onSetRingtone = { viewModel.setRingtone(record) },
                            onTranscodeFormat = { fmt -> viewModel.transcodeRecord(record, fmt) },
                            onShareZipBundle = {
                                viewModel.getZipBundleIntent(record) { shareIntent ->
                                    runCatching {
                                        context.startActivity(Intent.createChooser(shareIntent, "Share Audio Bundle"))
                                    }
                                }
                            },
                            onStartWifiShare = { viewModel.startWifiShare(record) },
                            onExportToMusic = { viewModel.exportToMusic(record) },
                            onShare = {
                                viewModel.createShareIntentSafe(record).onSuccess { intent ->
                                    runCatching {
                                        context.startActivity(Intent.createChooser(intent, "Share Audio"))
                                    }
                                }
                            },
                            onBack = { viewModel.openDetailRecord(null) }
                        )
                    }
                    uiState.activeTab == Tab.CONVERT -> {
                        ConvertScreen(
                            probes = uiState.probes,
                            customSettings = uiState.customSettings,
                            conversionErrors = uiState.conversionErrors,
                            globalOptions = uiState.globalOptions,
                            isProbing = uiState.isProbing,
                            isLoadingSample = uiState.isLoadingSample,
                            isConverting = uiState.isConverting,
                            progressFraction = uiState.progressFraction,
                            currentStage = uiState.currentStage,
                            errorBanner = uiState.errorBanner,
                            bottomClearance = bottomClearance,
                            onPickVideos = {
                                photoPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)
                                )
                            },
                            onBrowseFiles = {
                                documentPickerLauncher.launch(arrayOf("video/*"))
                            },
                            onLoadSampleVideo = { viewModel.loadSampleVideo() },
                            onQuickFormatSelect = { viewModel.setQuickFormat(it) },
                            onOpenOptions = { viewModel.setOptionsSheetVisible(true) },
                            onOpenItemEdit = { viewModel.openItemEdit(it) },
                            onRemoveProbe = { viewModel.removeProbe(it) },
                            onRemoveInvalid = { viewModel.removeInvalidProbes() },
                            onClearAll = { viewModel.requestConfirmation(ConfirmationAction.ClearQueue) },
                            onStartConversion = { viewModel.setReviewSheetVisible(true) },
                            onRetryFailed = { viewModel.retryFailedConversions() },
                            onCancelConversion = { viewModel.cancelConversion() },
                            onDismissErrorBanner = { viewModel.dismissErrorBanner() }
                        )
                    }
                    uiState.activeTab == Tab.LIBRARY -> {
                        LibraryScreen(
                            records = libraryRecords,
                            currentlyPlayingId = uiState.currentlyPlayingRecord?.id,
                            isPlaying = uiState.isPlaying,
                            playbackProgress = uiState.playbackProgress,
                            bottomClearance = bottomClearance,
                            onSelectRecord = { viewModel.openDetailRecord(it) },
                            onTogglePlay = { viewModel.togglePlayRecord(it) },
                            onToggleFavorite = { record, fav -> viewModel.toggleFavorite(record, fav) },
                            onShare = { record ->
                                viewModel.createShareIntentSafe(record).onSuccess { intent ->
                                    runCatching {
                                        context.startActivity(Intent.createChooser(intent, "Share Audio"))
                                    }
                                }
                            },
                            onExportToMusic = { viewModel.exportToMusic(it) },
                            onDelete = { viewModel.requestConfirmation(ConfirmationAction.DeleteRecord(it)) },
                            onBatchFavorite = { ids, fav -> viewModel.batchSetFavorite(ids, fav) },
                            onBatchExportToMusic = { ids -> viewModel.batchExportToMusic(ids) },
                            onBatchDelete = { ids -> viewModel.requestConfirmation(ConfirmationAction.BatchDelete(ids)) },
                            onNavigateToConvert = { viewModel.setActiveTab(Tab.CONVERT) }
                        )
                    }
                    uiState.activeTab == Tab.SETTINGS -> {
                        SettingsScreen(
                            appearanceMode = uiState.appearanceMode,
                            reduceTransparency = uiState.reduceTransparency,
                            defaultPreset = uiState.defaultPreset,
                            defaultFormat = uiState.defaultFormat,
                            namingTemplate = uiState.namingTemplate,
                            storageStats = uiState.storageStats,
                            bottomClearance = bottomClearance,
                            onAppearanceChange = { viewModel.setAppearanceMode(it) },
                            onReduceTransparencyChange = { viewModel.setReduceTransparency(it) },
                            onDefaultPresetChange = { viewModel.setDefaultPreset(it) },
                            onDefaultFormatChange = { viewModel.setDefaultFormat(it) },
                            onNamingTemplateChange = { viewModel.setNamingTemplate(it) },
                            onClearTempCache = { viewModel.requestConfirmation(ConfirmationAction.ClearCache) }
                        )
                    }
                }

                // Item Edit Modal Sheet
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
                        transcribe = uiState.globalOptions.transcribe,
                        lyrics = uiState.globalOptions.lyrics
                    )

                    ItemSheet(
                        probe = probe,
                        currentSettings = initialCustom,
                        onSave = { updated ->
                            viewModel.saveItemSettings(probe.uri.toString(), updated)
                        },
                        onDismiss = { viewModel.closeItemEdit() }
                    )
                }

                if (uiState.showOptionsSheet) {
                    OptionsSheet(
                        initialOptions = uiState.globalOptions,
                        onSave = { updated -> viewModel.updateGlobalOptions(updated) },
                        onDismiss = { viewModel.setOptionsSheetVisible(false) }
                    )
                }

                if (uiState.showReviewSheet) {
                    ReviewSheet(
                        probes = uiState.probes,
                        format = uiState.globalOptions.format,
                        bitrateKbps = uiState.globalOptions.bitrateKbps,
                        onConfirm = { viewModel.startConversion() },
                        onDismiss = { viewModel.setReviewSheetVisible(false) }
                    )
                }

                if (uiState.showEqualizerSheet) {
                    EqualizerSheet(
                        initialState = uiState.equalizerState,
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

                if (uiState.wifiShareUrl != null && uiState.wifiSharingRecord != null) {
                    WifiShareDialog(
                        record = uiState.wifiSharingRecord!!,
                        shareUrl = uiState.wifiShareUrl!!,
                        onDismiss = { viewModel.stopWifiShare() }
                    )
                }

                // Confirmation Dialog Host for Destructive Actions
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
            }
            }
        }
    }
}

@Composable
private fun FloatingMiniPlayerPill(
    record: AudioEntity,
    isPlaying: Boolean,
    progress: Float,
    reduceTransparency: Boolean,
    onTogglePlay: () -> Unit,
    onOpenDetail: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val c = Studio.colors
    val pillShape = Studio.pill

    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = Studio.screenPadding, vertical = 4.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .shadow(
                    elevation = if (c.isDark) 10.dp else 6.dp,
                    shape = pillShape,
                    spotColor = Color.Black.copy(alpha = if (c.isDark) 0.5f else 0.1f)
                )
                .glass(pillShape, opaque = reduceTransparency)
                .clickable { onOpenDetail() }
                .padding(horizontal = 14.dp, vertical = 8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(c.accentSoft),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.MusicNote,
                            contentDescription = null,
                            tint = c.accent,
                            modifier = Modifier.size(18.dp)
                        )
                    }

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = record.title,
                            style = StudioType.subhead,
                            color = c.label,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${record.format.uppercase()} • ${record.artist}",
                            style = StudioType.caption,
                            color = c.labelSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onTogglePlay) {
                        Icon(
                            imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                            contentDescription = if (isPlaying) "Pause" else "Play",
                            tint = c.accent,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    IconButton(onClick = onClose) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Dismiss player",
                            tint = c.labelTertiary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            if (isPlaying) {
                SpectrumVisualizer(
                    isPlaying = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(16.dp)
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                )
            } else {
                StudioProgress(
                    fraction = progress,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                )
            }
        }
    }
}
