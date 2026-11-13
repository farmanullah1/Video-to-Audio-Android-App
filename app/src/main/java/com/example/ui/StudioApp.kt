package com.example.ui

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.AudioEntity
import com.example.ui.components.EqualizerSheet
import com.example.ui.components.FloatingTabBar
import com.example.ui.components.SleepTimerDialog
import com.example.ui.components.SpectrumVisualizer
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
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(uiState.toastMessage) {
        uiState.toastMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.clearToast()
        }
    }

    // Photo Picker (Android modern zero-permission video picker)
    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(),
        onResult = { uris ->
            if (uris.isNotEmpty()) {
                viewModel.addVideos(uris)
            }
        }
    )

    // Storage Access Framework Document Picker (browse all storage folders)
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
            snackbarHost = { SnackbarHost(snackbarHostState) },
            bottomBar = {
                // If detail screen is open, hide tab bar and miniplayer
                if (uiState.selectedDetailRecord == null) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                    ) {
                        // Floating Mini-Player if playing and not on detail screen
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

                        // Floating Liquid Glass 3-Tab Bar
                        FloatingTabBar(
                            selected = uiState.activeTab,
                            onSelect = { viewModel.setActiveTab(it) },
                            reduceTransparency = uiState.reduceTransparency
                        )
                    }
                }
            }
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                // Active Screen
                when {
                    uiState.selectedDetailRecord != null -> {
                        val record = uiState.selectedDetailRecord!!
                        AudioDetailScreen(
                            record = record,
                            isPlaying = (uiState.currentlyPlayingRecord?.id == record.id) && uiState.isPlaying,
                            playbackProgress = if (uiState.currentlyPlayingRecord?.id == record.id) uiState.playbackProgress else 0f,
                            currentPositionMs = if (uiState.currentlyPlayingRecord?.id == record.id) uiState.currentPositionMs else 0L,
                            playbackSpeed = uiState.playbackSpeed,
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
                                    context.startActivity(Intent.createChooser(shareIntent, "Share Audio Bundle"))
                                }
                            },
                            onStartWifiShare = { viewModel.startWifiShare(record) },
                            onExportToMusic = { viewModel.exportToMusic(record) },
                            onExportToRingtone = { viewModel.exportToRingtone(record) },
                            onShare = {
                                val intent = viewModel.getShareIntent(record)
                                context.startActivity(Intent.createChooser(intent, "Share Audio"))
                            },
                            onBack = { viewModel.openDetailRecord(null) }
                        )
                    }
                    uiState.activeTab == Tab.CONVERT -> {
                        ConvertScreen(
                            probes = uiState.probes,
                            customSettings = uiState.customSettings,
                            globalOptions = uiState.globalOptions,
                            isConverting = uiState.isConverting,
                            progressFraction = uiState.progressFraction,
                            currentStage = uiState.currentStage,
                            onPickVideos = {
                                photoPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)
                                )
                            },
                            onBrowseFiles = {
                                documentPickerLauncher.launch(arrayOf("video/*"))
                            },
                            onOpenOptions = { viewModel.setOptionsSheetVisible(true) },
                            onOpenItemEdit = { viewModel.openItemEdit(it) },
                            onRemoveProbe = { viewModel.removeProbe(it) },
                            onClearAll = { viewModel.clearQueue() },
                            onStartConversion = { viewModel.setReviewSheetVisible(true) },
                            onCancelConversion = { viewModel.cancelConversion() }
                        )
                    }
                    uiState.activeTab == Tab.LIBRARY -> {
                        LibraryScreen(
                            records = libraryRecords,
                            currentlyPlayingId = uiState.currentlyPlayingRecord?.id,
                            isPlaying = uiState.isPlaying,
                            playbackProgress = uiState.playbackProgress,
                            onSelectRecord = { viewModel.openDetailRecord(it) },
                            onTogglePlay = { viewModel.togglePlayRecord(it) },
                            onToggleFavorite = { record, fav -> viewModel.toggleFavorite(record, fav) },
                            onShare = { record ->
                                val intent = viewModel.getShareIntent(record)
                                context.startActivity(Intent.createChooser(intent, "Share Audio"))
                            },
                            onDelete = { viewModel.deleteRecord(it) },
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
                            onAppearanceChange = { viewModel.setAppearanceMode(it) },
                            onReduceTransparencyChange = { viewModel.setReduceTransparency(it) },
                            onDefaultPresetChange = { viewModel.setDefaultPreset(it) },
                            onDefaultFormatChange = { viewModel.setDefaultFormat(it) },
                            onNamingTemplateChange = { viewModel.setNamingTemplate(it) },
                            onClearTempCache = { viewModel.clearTempCache() }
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

                // Global Options Sheet
                if (uiState.showOptionsSheet) {
                    OptionsSheet(
                        initialOptions = uiState.globalOptions,
                        onSave = { updated ->
                            viewModel.updateGlobalOptions(updated)
                        },
                        onDismiss = { viewModel.setOptionsSheetVisible(false) }
                    )
                }

                // Review & Convert Confirmation Sheet
                if (uiState.showReviewSheet) {
                    ReviewSheet(
                        probes = uiState.probes,
                        format = uiState.globalOptions.format,
                        bitrateKbps = uiState.globalOptions.bitrateKbps,
                        onConfirm = { viewModel.startConversion() },
                        onDismiss = { viewModel.setReviewSheetVisible(false) }
                    )
                }

                // Equalizer & Audio DSP Bottom Sheet
                if (uiState.showEqualizerSheet) {
                    EqualizerSheet(
                        initialState = uiState.equalizerState,
                        onSaveState = { newState ->
                            viewModel.updateEqualizerState(newState)
                        },
                        onDismiss = { viewModel.setEqualizerSheetVisible(false) }
                    )
                }

                // Sleep Timer Dialog
                if (uiState.showSleepTimerDialog) {
                    SleepTimerDialog(
                        remainingSeconds = uiState.sleepTimerRemainingSeconds,
                        onSetTimer = { minutes -> viewModel.startSleepTimer(minutes) },
                        onCancelTimer = { viewModel.cancelSleepTimer() },
                        onDismiss = { viewModel.setSleepTimerDialogVisible(false) }
                    )
                }

                // Wi-Fi Local Sharing Dialog
                if (uiState.wifiShareUrl != null && uiState.wifiSharingRecord != null) {
                    WifiShareDialog(
                        record = uiState.wifiSharingRecord!!,
                        shareUrl = uiState.wifiShareUrl!!,
                        onDismiss = { viewModel.stopWifiShare() }
                    )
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
            .padding(horizontal = 24.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .shadow(12.dp, pillShape, spotColor = Color.Black.copy(alpha = if (c.isDark) 0.5f else 0.1f))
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
                            .size(32.dp)
                            .clip(CircleShape)
                            .background(c.accent.copy(alpha = 0.15f)),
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
                            style = StudioType.headline,
                            color = c.label,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${record.format.uppercase()} • ${record.artist}",
                            style = StudioType.caption,
                            color = c.labelSecondary,
                            maxLines = 1
                        )
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onTogglePlay) {
                        Icon(
                            imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                            contentDescription = "Play/Pause",
                            tint = c.accent,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                    IconButton(onClick = onClose) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Dismiss",
                            tint = c.labelTertiary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            // Real-time mini spectrum bar
            if (isPlaying) {
                SpectrumVisualizer(
                    isPlaying = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(20.dp)
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                )
            } else {
                StudioProgress(
                    fraction = progress,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                )
            }
        }
    }
}
