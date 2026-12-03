package com.example.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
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
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.Audiotrack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.AudioEntity
import com.example.data.AudioRepository
import com.example.data.ErrorLogEntity
import com.example.diagnostics.ErrorExportFormat
import com.example.diagnostics.ErrorLogExporter
import com.example.dsp.ChapterMarker
import com.example.dsp.SilenceDetector
import com.example.ui.components.AlbumCoverArt
import com.example.ui.components.AudioRecorderSheet
import com.example.ui.components.EqualizerSheet
import com.example.ui.components.FloatingTabBar
import com.example.ui.components.GroupedCard
import com.example.ui.components.PlaybackQueueSheet
import com.example.ui.components.SleepTimerChip
import com.example.ui.components.SleepTimerDialog
import com.example.ui.components.SpectrumVisualizer
import com.example.ui.components.StudioConfirmDialog
import com.example.ui.components.StudioNavigationRail
import com.example.ui.components.StudioProgress
import com.example.ui.components.Tab
import com.example.ui.components.WifiShareDialog
import com.example.ui.convert.ConvertScreen
import com.example.ui.convert.ItemCustomSettings
import com.example.ui.convert.ItemSheet
import com.example.ui.convert.MergeSheet
import com.example.ui.convert.OptionsSheet
import com.example.ui.convert.ReviewSheet
import com.example.ui.convert.VoiceoverDuckSheet
import com.example.ui.library.AudioDetailScreen
import com.example.ui.library.AudiogramExportSheet
import com.example.ui.library.LibraryScreen
import com.example.ui.settings.ErrorLogSheet
import com.example.ui.settings.SettingsScreen
import com.example.ui.theme.Studio
import com.example.ui.theme.StudioTheme
import com.example.ui.theme.StudioType
import com.example.ui.theme.glass
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun StudioApp(
    viewModel: ExtractionViewModel,
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val libraryRecords by viewModel.libraryRecords.collectAsStateWithLifecycle()
    val playlists by viewModel.playlistsWithTracks.collectAsStateWithLifecycle()
    val errorLogs by viewModel.errorLogs.collectAsStateWithLifecycle()
    val openErrorCount by viewModel.openErrorCount.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val layoutDirection = LocalLayoutDirection.current
    val snackbarHostState = remember { SnackbarHostState() }

    var pendingOnlyFailedConversion by remember { mutableStateOf<Boolean?>(null) }
    var pendingImportState by remember { mutableStateOf<Pair<Long, TextImportTarget>?>(null) }
    var pendingExportContent by remember { mutableStateOf("") }
    var pendingErrorExportEntries by remember { mutableStateOf<List<ErrorLogEntity>>(emptyList()) }

    LaunchedEffect(uiState.toastId, uiState.toastMessage) {
        uiState.toastMessage?.let { msg ->
            val result = snackbarHostState.showSnackbar(
                message = msg,
                actionLabel = if (uiState.toastCanUndo) "Undo" else null,
                withDismissAction = uiState.toastCanUndo,
                duration = if (uiState.toastCanUndo) SnackbarDuration.Long else SnackbarDuration.Short
            )
            if (result == SnackbarResult.ActionPerformed && uiState.toastCanUndo) {
                viewModel.undoLastAction()
            } else {
                viewModel.finalizePendingUndo()
            }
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

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
        onResult = {
            val onlyFailed = pendingOnlyFailedConversion ?: false
            pendingOnlyFailedConversion = null
            viewModel.startConversion(onlyFailed = onlyFailed)
        }
    )

    val startConversionWithPermissionCheck: (Boolean) -> Unit = { onlyFailed ->
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            pendingOnlyFailedConversion = onlyFailed
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            viewModel.startConversion(onlyFailed = onlyFailed)
        }
    }

    val recordAudioPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
        onResult = { granted ->
            if (granted) {
                viewModel.setRecorderSheetVisible(true)
            } else {
                android.widget.Toast.makeText(
                    context,
                    "Microphone permission is required to record audio.",
                    android.widget.Toast.LENGTH_SHORT
                ).show()
            }
        }
    )

    val openRecorderWithPermissionCheck: () -> Unit = {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
        ) {
            viewModel.setRecorderSheetVisible(true)
        } else {
            recordAudioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    val importTextLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
        onResult = { uri ->
            val targetPair = pendingImportState
            pendingImportState = null
            if (uri != null && targetPair != null) {
                viewModel.importTextFromUri(targetPair.first, targetPair.second, uri)
            }
        }
    )

    val exportLrcLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/plain"),
        onResult = { uri ->
            val content = pendingExportContent
            pendingExportContent = ""
            if (uri != null && content.isNotBlank()) {
                viewModel.exportTextToUri(content, uri, "LRC lyrics")
            }
        }
    )

    val exportSrtLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/x-subrip"),
        onResult = { uri ->
            val content = pendingExportContent
            pendingExportContent = ""
            if (uri != null && content.isNotBlank()) {
                viewModel.exportTextToUri(content, uri, "SRT transcript")
            }
        }
    )

    val exportCueLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/plain"),
        onResult = { uri ->
            val content = pendingExportContent
            pendingExportContent = ""
            if (uri != null && content.isNotBlank()) {
                viewModel.exportTextToUri(content, uri, "CUE chapter sheet")
            }
        }
    )

    val exportBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/zip"),
        onResult = { uri ->
            if (uri != null) {
                viewModel.exportFullBackupToUri(uri)
            }
        }
    )

    val restoreBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
        onResult = { uri ->
            if (uri != null) {
                viewModel.restoreFullBackupFromUri(uri)
            }
        }
    )

    val exportErrorJsonLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json"),
        onResult = { uri ->
            val entries = pendingErrorExportEntries
            pendingErrorExportEntries = emptyList()
            if (uri != null && entries.isNotEmpty()) {
                viewModel.exportErrorLogsToUri(entries, ErrorExportFormat.JSON, uri)
            }
        }
    )

    val exportErrorTextLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/plain"),
        onResult = { uri ->
            val entries = pendingErrorExportEntries
            pendingErrorExportEntries = emptyList()
            if (uri != null && entries.isNotEmpty()) {
                viewModel.exportErrorLogsToUri(entries, ErrorExportFormat.TEXT, uri)
            }
        }
    )

    val exportErrorZipLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/zip"),
        onResult = { uri ->
            val entries = pendingErrorExportEntries
            pendingErrorExportEntries = emptyList()
            if (uri != null && entries.isNotEmpty()) {
                viewModel.exportErrorLogsToUri(entries, ErrorExportFormat.ZIP, uri)
            }
        }
    )

    LaunchedEffect(uiState.pendingOpenRecorderShortcut) {
        if (uiState.pendingOpenRecorderShortcut) {
            viewModel.consumeOpenRecorderShortcut()
            openRecorderWithPermissionCheck()
        }
    }

    val launchDetailCallbacks: (AudioEntity) -> DetailActions = { record ->
        DetailActions(
            onImportText = { target ->
                pendingImportState = record.id to target
                importTextLauncher.launch(arrayOf("*/*"))
            },
            onExportLyrics = { lyrics ->
                pendingExportContent = lyrics
                val safeTitle = record.title.replace(Regex("""[^\w.-]"""), "_").ifBlank { "lyrics" }
                exportLrcLauncher.launch("$safeTitle.lrc")
            },
            onExportTranscript = { transcript ->
                pendingExportContent = transcript
                val safeTitle = record.title.replace(Regex("""[^\w.-]"""), "_").ifBlank { "transcript" }
                exportSrtLauncher.launch("$safeTitle.srt")
            },
            onExportChaptersCue = { markers ->
                pendingExportContent = SilenceDetector.chaptersToCueSheet(
                    title = record.title,
                    fileName = record.outputFileName,
                    formatExt = record.format,
                    markers = markers
                )
                val safeTitle = record.title.replace(Regex("""[^\w.-]"""), "_").ifBlank { "chapters" }
                exportCueLauncher.launch("$safeTitle.cue")
            },
            onExportChaptersSrt = { markers ->
                pendingExportContent = SilenceDetector.chaptersToSrt(markers)
                val safeTitle = record.title.replace(Regex("""[^\w.-]"""), "_").ifBlank { "chapters" }
                exportSrtLauncher.launch("${safeTitle}_chapters.srt")
            }
        )
    }

    StudioTheme(
        mode = uiState.appearanceMode,
        accentPalette = uiState.accentPalette,
        dynamicArtworkAccent = uiState.dynamicArtworkAccent,
        reduceMotion = uiState.reduceTransparency
    ) {
        val c = Studio.colors

        BoxWithConstraints(
            modifier = modifier
                .fillMaxSize()
                .background(c.background)
        ) {
            val isMediumOrExpanded = maxWidth >= 600.dp
            val isExpandedTwoPane = maxWidth >= 840.dp
            val showStandaloneDetail = uiState.selectedDetailRecord != null &&
                !(isExpandedTwoPane && uiState.activeTab == Tab.LIBRARY)

            Scaffold(
                modifier = Modifier.fillMaxSize(),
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
                    if (!showStandaloneDetail) {
                        val showMiniPlayer = uiState.currentlyPlayingRecord != null
                        if (!isMediumOrExpanded || showMiniPlayer) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .navigationBarsPadding(),
                                contentAlignment = Alignment.Center
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .widthIn(max = if (isMediumOrExpanded) 760.dp else 680.dp)
                                ) {
                                    val effectiveQueueIds = if (uiState.playbackQueueIds.isNotEmpty()) {
                                        uiState.playbackQueueIds
                                    } else {
                                        libraryRecords.map { it.id }
                                    }
                                    val canMiniSkipNext = uiState.currentlyPlayingRecord?.let { rec ->
                                        val idx = effectiveQueueIds.indexOf(rec.id)
                                        (idx in 0 until effectiveQueueIds.lastIndex) ||
                                            (uiState.repeatMode == RepeatMode.ALL && effectiveQueueIds.size > 1)
                                    } ?: false

                                    AnimatedVisibility(
                                        visible = showMiniPlayer,
                                        enter = fadeIn() + slideInVertically { it / 2 },
                                        exit = fadeOut() + slideOutVertically { it / 2 }
                                    ) {
                                        uiState.currentlyPlayingRecord?.let { record ->
                                            FloatingMiniPlayerPill(
                                                record = record,
                                                isPlaying = uiState.isPlaying,
                                                progress = uiState.playbackProgress,
                                                spectrumBands = uiState.spectrumBands,
                                                sleepTimerRemainingSeconds = uiState.sleepTimerRemainingSeconds,
                                                reduceTransparency = uiState.reduceTransparency,
                                                canSkipNext = canMiniSkipNext,
                                                onTogglePlay = { viewModel.togglePlayRecord(record) },
                                                onSkipNext = { viewModel.skipToNext() },
                                                onOpenQueue = { viewModel.setQueueSheetVisible(true) },
                                                onOpenDetail = { viewModel.openDetailRecord(record) },
                                                onOpenSleepTimer = { viewModel.setSleepTimerDialogVisible(true) },
                                                onClose = { viewModel.stopPlayback() }
                                            )
                                        }
                                    }

                                    if (!isMediumOrExpanded) {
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
                    }
                }
            ) { innerPadding ->
                val topInset = innerPadding.calculateTopPadding()
                val startInset = innerPadding.calculateStartPadding(layoutDirection)
                val endInset = innerPadding.calculateEndPadding(layoutDirection)
                val bottomClearance = innerPadding.calculateBottomPadding()

                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(top = topInset, start = startInset, end = endInset)
                ) {
                    if (isMediumOrExpanded && !showStandaloneDetail) {
                        Box(
                            modifier = Modifier
                                .fillMaxHeight()
                                .padding(bottom = bottomClearance),
                            contentAlignment = Alignment.Center
                        ) {
                            StudioNavigationRail(
                                selected = uiState.activeTab,
                                onSelect = { viewModel.setActiveTab(it) },
                                reduceTransparency = uiState.reduceTransparency,
                                queueBadgeCount = uiState.probes.size
                            )
                        }
                    }

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                        contentAlignment = Alignment.TopCenter
                    ) {
                        val contentMaxWidth = if (isExpandedTwoPane) 1280.dp else 720.dp
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .widthIn(max = contentMaxWidth)
                        ) {
                            when {
                                showStandaloneDetail -> {
                                    val record = uiState.selectedDetailRecord!!
                                    val textActions = launchDetailCallbacks(record)
                                    val queueIds = if (uiState.playbackQueueIds.isNotEmpty()) {
                                        uiState.playbackQueueIds
                                    } else {
                                        libraryRecords.map { it.id }
                                    }
                                    val queueIdx = queueIds.indexOf(record.id)
                                    val isCurrentPlaying = uiState.currentlyPlayingRecord?.id == record.id
                                    val canPrev = queueIdx > 0 ||
                                        (uiState.repeatMode == RepeatMode.ALL && queueIds.size > 1) ||
                                        (isCurrentPlaying && uiState.currentPositionMs > 3000L)
                                    val canNext = (queueIdx in 0 until queueIds.lastIndex) ||
                                        (uiState.repeatMode == RepeatMode.ALL && queueIds.size > 1)
                                    val hasActiveFx = kotlin.math.abs(uiState.playbackSpeed - 1.0f) > 0.01f ||
                                        kotlin.math.abs(uiState.playbackPitch - 1.0f) > 0.01f ||
                                        uiState.masteringCompress ||
                                        (uiState.masteringVocalRemover && record.channels >= 2) ||
                                        (uiState.equalizerState.isEnabled && (uiState.equalizerState.bandLevels.any { it != 0 } || uiState.equalizerState.bassBoostStrength > 0 || uiState.equalizerState.vocalEnhancer))
                                    AudioDetailScreen(
                                        record = record,
                                        isPlaying = isCurrentPlaying && uiState.isPlaying,
                                        isBusy = uiState.isDetailBusy,
                                        playbackProgress = if (isCurrentPlaying) uiState.playbackProgress else 0f,
                                        currentPositionMs = if (isCurrentPlaying) uiState.currentPositionMs else 0L,
                                        playbackSpeed = uiState.playbackSpeed,
                                        playbackPitch = uiState.playbackPitch,
                                        bottomClearance = bottomClearance,
                                        sleepTimerRemainingSeconds = uiState.sleepTimerRemainingSeconds,
                                        showBackButton = true,
                                        canSkipPrevious = canPrev,
                                        canSkipNext = canNext,
                                        autoPlayNext = uiState.autoPlayNext,
                                        isShuffleEnabled = uiState.isShuffleEnabled,
                                        repeatMode = uiState.repeatMode,
                                        isTrimPreviewPlaying = isCurrentPlaying && uiState.trimPreviewActive && uiState.isPlaying,
                                        abLoopStartMs = if (isCurrentPlaying) uiState.abLoopStartMs else null,
                                        abLoopEndMs = if (isCurrentPlaying) uiState.abLoopEndMs else null,
                                        isAbLoopEnabled = isCurrentPlaying && uiState.isAbLoopEnabled,
                                        manualSplitMarkersMs = uiState.manualSplitMarkersMs[record.id].orEmpty(),
                                        hasActiveFx = hasActiveFx,
                                        spectrumBands = if (isCurrentPlaying) uiState.spectrumBands else emptyList(),
                                        bookmarks = uiState.activeRecordBookmarks,
                                        masteringCompress = uiState.masteringCompress,
                                        masteringVocalRemover = uiState.masteringVocalRemover,
                                        onAddBookmark = { note -> viewModel.addBookmarkAtCurrentPosition(record, note) },
                                        onDeleteBookmark = { viewModel.deleteBookmark(it) },
                                        onMasteringCompressChange = { viewModel.setMasteringCompress(it) },
                                        onMasteringVocalRemoverChange = { viewModel.setMasteringVocalRemover(it) },
                                        onTogglePlay = { viewModel.togglePlayRecord(record) },
                                        onSeek = { viewModel.seekPlayback(it) },
                                        onSkip = { viewModel.skipPlayback(it) },
                                        onSkipPrevious = { viewModel.skipToPrevious() },
                                        onSkipNext = { viewModel.skipToNext() },
                                        onToggleAutoPlayNext = { viewModel.toggleAutoPlayNext() },
                                        onToggleShuffle = { viewModel.toggleShuffle() },
                                        onCycleRepeat = { viewModel.cycleRepeatMode() },
                                        onOpenQueue = { viewModel.setQueueSheetVisible(true) },
                                        onSetAbLoopStart = { viewModel.setAbLoopStart() },
                                        onSetAbLoopEnd = { viewModel.setAbLoopEnd() },
                                        onToggleAbLoop = { viewModel.toggleAbLoop() },
                                        onClearAbLoop = { viewModel.clearAbLoop() },
                                        onAddSplitMarker = { pos -> viewModel.addSplitMarker(record.id, pos, record.durationMs) },
                                        onRemoveSplitMarker = { pos -> viewModel.removeSplitMarker(record.id, pos) },
                                        onClearSplitMarkers = { viewModel.clearSplitMarkers(record.id) },
                                        onSplitChapters = { chapters -> viewModel.splitTrackIntoChapters(record, chapters) },
                                        onExportChaptersCue = textActions.onExportChaptersCue,
                                        onExportChaptersSrt = textActions.onExportChaptersSrt,
                                        onGenerateSpeechCues = { viewModel.generateSpeechCues(record) },
                                        onBakePlaybackEffects = { viewModel.bakePlaybackEffects(record) },
                                        onToggleTrimPreview = { start, end -> viewModel.toggleTrimPreview(record, start, end) },
                                        onUpdateCoverArt = { uri -> viewModel.updateCoverArt(record.id, uri) },
                                        onSpeedChange = { viewModel.setPlaybackSpeed(it) },
                                        onPitchChange = { viewModel.setPlaybackPitch(it) },
                                        onToggleFavorite = { viewModel.toggleFavorite(record, it) },
                                        onTrimAndSave = { start, end -> viewModel.trimAndSaveRecord(record, start, end) },
                                        onUpdateTranscript = { viewModel.updateTranscript(record.id, it) },
                                        onUpdateLyrics = { viewModel.updateLyrics(record.id, it) },
                                        onUpdateMetadata = { title, artist, album, genre, collectionName ->
                                            viewModel.updateMetadata(record.id, title, artist, album, genre, collectionName)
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
                                        onBack = { viewModel.openDetailRecord(null) },
                                        onImportText = textActions.onImportText,
                                        onExportLyrics = textActions.onExportLyrics,
                                        onExportTranscript = textActions.onExportTranscript,
                                        aiBusyTrackId = uiState.aiBusyTrackId,
                                        aiStreamingTranscript = uiState.aiStreamingTranscript,
                                        aiStatusMessage = uiState.aiStatusMessage,
                                        aiErrorMessage = uiState.aiErrorMessage,
                                        aiInsights = uiState.aiInsightsByTrack[record.id],
                                        onStartAiTranscription = { viewModel.startAiTranscription(record) },
                                        onGenerateAiSyncedLrc = { viewModel.generateAiSyncedLrc(record) },
                                        onAnalyzeAiInsights = { viewModel.analyzeAiInsights(record) },
                                        onApplyAiInsights = { insights -> viewModel.applyAiMetadataAndChapters(record, insights) },
                                        onCancelAiJob = { viewModel.cancelAiJob() },
                                        onExportAudiogram = { viewModel.openAudiogramSheet(record) }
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
                                        isWideLayout = isExpandedTwoPane,
                                        onboardingDismissed = uiState.onboardingDismissed,
                                        onDismissOnboarding = { viewModel.dismissOnboarding() },
                                        onPickVideos = {
                                            photoPickerLauncher.launch(
                                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)
                                            )
                                        },
                                        onBrowseFiles = {
                                            documentPickerLauncher.launch(arrayOf("video/*", "audio/*"))
                                        },
                                        onLoadSampleVideo = { viewModel.loadSampleVideo() },
                                        onQuickFormatSelect = { viewModel.setQuickFormat(it) },
                                        onOpenOptions = { viewModel.setOptionsSheetVisible(true) },
                                        onOpenItemEdit = { viewModel.openItemEdit(it) },
                                        onRemoveProbe = { viewModel.removeProbe(it) },
                                        onRemoveInvalid = { viewModel.removeInvalidProbes() },
                                        onClearAll = { viewModel.requestConfirmation(ConfirmationAction.ClearQueue) },
                                        onMergeQueue = { viewModel.openMergeSheetForQueue() },
                                        onOpenRecorder = { openRecorderWithPermissionCheck() },
                                        onOpenVoiceoverDuck = { viewModel.setVoiceoverDuckSheetVisible(true) },
                                        onStartConversion = { viewModel.setReviewSheetVisible(true) },
                                        onRetryFailed = { startConversionWithPermissionCheck(true) },
                                        onCancelConversion = { viewModel.cancelConversion() },
                                        onDismissErrorBanner = { viewModel.dismissErrorBanner() }
                                    )
                                }

                                uiState.activeTab == Tab.LIBRARY && isExpandedTwoPane -> {
                                    val activeDetail = uiState.selectedDetailRecord
                                    Row(
                                        modifier = Modifier.fillMaxSize(),
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        LibraryScreen(
                                            records = libraryRecords,
                                            currentlyPlayingId = uiState.currentlyPlayingRecord?.id,
                                            isPlaying = uiState.isPlaying,
                                            playbackProgress = uiState.playbackProgress,
                                            bottomClearance = bottomClearance,
                                            selectedRecordId = activeDetail?.id,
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
                                            onDelete = { viewModel.deleteRecordWithUndo(it) },
                                            onBatchFavorite = { ids, fav -> viewModel.batchSetFavorite(ids, fav) },
                                            onBatchExportToMusic = { ids -> viewModel.batchExportToMusic(ids) },
                                            onBatchDelete = { ids -> viewModel.requestConfirmation(ConfirmationAction.BatchDelete(ids)) },
                                            onNavigateToConvert = { viewModel.setActiveTab(Tab.CONVERT) },
                                            onCleanDuplicates = { viewModel.requestCleanDuplicates() },
                                            onBatchShareZip = { ids ->
                                                viewModel.getBatchZipBundleIntent(ids) { shareIntent ->
                                                    runCatching {
                                                        context.startActivity(Intent.createChooser(shareIntent, "Share Audio Archive"))
                                                    }
                                                }
                                            },
                                            onBatchMerge = { ids -> viewModel.openMergeSheetForLibrary(ids) },
                                            onBatchTagAndCollection = { ids, col, artist, album, genre ->
                                                viewModel.batchUpdateCollectionAndTags(ids, col, artist, album, genre)
                                            },
                                            playlists = playlists,
                                            onCreatePlaylist = { name, desc, ids -> viewModel.createPlaylist(name, desc, ids) },
                                            onRenamePlaylist = { pl, name, desc -> viewModel.renamePlaylist(pl, name, desc) },
                                            onDeletePlaylist = { id -> viewModel.deletePlaylist(id) },
                                            onAddTracksToPlaylist = { plId, ids -> viewModel.addTracksToPlaylist(plId, ids) },
                                            onRemoveTrackFromPlaylist = { plId, trackId -> viewModel.removeTrackFromPlaylist(plId, trackId) },
                                            onMoveTrackInPlaylist = { plId, fromIdx, toIdx -> viewModel.moveTrackInPlaylist(plId, fromIdx, toIdx) },
                                            onPlayPlaylist = { pl -> viewModel.playPlaylist(pl) },
                                            aiBusyTrackId = uiState.aiBusyTrackId,
                                            aiQueuedTrackIds = uiState.aiQueuedTrackIds,
                                            aiStatusMessage = uiState.aiStatusMessage,
                                            onCancelAi = { viewModel.cancelAiJob() },
                                            modifier = Modifier.weight(0.45f)
                                        )

                                        Box(
                                            modifier = Modifier
                                                .weight(0.55f)
                                                .fillMaxHeight()
                                        ) {
                                            if (activeDetail != null) {
                                                val textActions = launchDetailCallbacks(activeDetail)
                                                val queueIds = if (uiState.playbackQueueIds.isNotEmpty()) {
                                                    uiState.playbackQueueIds
                                                } else {
                                                    libraryRecords.map { it.id }
                                                }
                                                val queueIdx = queueIds.indexOf(activeDetail.id)
                                                val isCurrentPlaying = uiState.currentlyPlayingRecord?.id == activeDetail.id
                                                val canPrev = queueIdx > 0 ||
                                                    (uiState.repeatMode == RepeatMode.ALL && queueIds.size > 1) ||
                                                    (isCurrentPlaying && uiState.currentPositionMs > 3000L)
                                                val canNext = (queueIdx in 0 until queueIds.lastIndex) ||
                                                    (uiState.repeatMode == RepeatMode.ALL && queueIds.size > 1)
                                                val hasActiveFx = kotlin.math.abs(uiState.playbackSpeed - 1.0f) > 0.01f ||
                                                    kotlin.math.abs(uiState.playbackPitch - 1.0f) > 0.01f ||
                                                    uiState.masteringCompress ||
                                                    (uiState.masteringVocalRemover && activeDetail.channels >= 2) ||
                                                    (uiState.equalizerState.isEnabled && (uiState.equalizerState.bandLevels.any { it != 0 } || uiState.equalizerState.bassBoostStrength > 0 || uiState.equalizerState.vocalEnhancer))
                                                AudioDetailScreen(
                                                    record = activeDetail,
                                                    isPlaying = isCurrentPlaying && uiState.isPlaying,
                                                    isBusy = uiState.isDetailBusy,
                                                    playbackProgress = if (isCurrentPlaying) uiState.playbackProgress else 0f,
                                                    currentPositionMs = if (isCurrentPlaying) uiState.currentPositionMs else 0L,
                                                    playbackSpeed = uiState.playbackSpeed,
                                                    playbackPitch = uiState.playbackPitch,
                                                    bottomClearance = bottomClearance,
                                                    sleepTimerRemainingSeconds = uiState.sleepTimerRemainingSeconds,
                                                    showBackButton = false,
                                                    canSkipPrevious = canPrev,
                                                    canSkipNext = canNext,
                                                    autoPlayNext = uiState.autoPlayNext,
                                                    isShuffleEnabled = uiState.isShuffleEnabled,
                                                    repeatMode = uiState.repeatMode,
                                                    isTrimPreviewPlaying = isCurrentPlaying && uiState.trimPreviewActive && uiState.isPlaying,
                                                    abLoopStartMs = if (isCurrentPlaying) uiState.abLoopStartMs else null,
                                                    abLoopEndMs = if (isCurrentPlaying) uiState.abLoopEndMs else null,
                                                    isAbLoopEnabled = isCurrentPlaying && uiState.isAbLoopEnabled,
                                                    manualSplitMarkersMs = uiState.manualSplitMarkersMs[activeDetail.id].orEmpty(),
                                                    hasActiveFx = hasActiveFx,
                                                    spectrumBands = if (isCurrentPlaying) uiState.spectrumBands else emptyList(),
                                                    bookmarks = uiState.activeRecordBookmarks,
                                                    masteringCompress = uiState.masteringCompress,
                                                    masteringVocalRemover = uiState.masteringVocalRemover,
                                                    onAddBookmark = { note -> viewModel.addBookmarkAtCurrentPosition(activeDetail, note) },
                                                    onDeleteBookmark = { viewModel.deleteBookmark(it) },
                                                    onMasteringCompressChange = { viewModel.setMasteringCompress(it) },
                                                    onMasteringVocalRemoverChange = { viewModel.setMasteringVocalRemover(it) },
                                                    onTogglePlay = { viewModel.togglePlayRecord(activeDetail) },
                                                    onSeek = { viewModel.seekPlayback(it) },
                                                    onSkip = { viewModel.skipPlayback(it) },
                                                    onSkipPrevious = { viewModel.skipToPrevious() },
                                                    onSkipNext = { viewModel.skipToNext() },
                                                    onToggleAutoPlayNext = { viewModel.toggleAutoPlayNext() },
                                                    onToggleShuffle = { viewModel.toggleShuffle() },
                                                    onCycleRepeat = { viewModel.cycleRepeatMode() },
                                                    onOpenQueue = { viewModel.setQueueSheetVisible(true) },
                                                    onSetAbLoopStart = { viewModel.setAbLoopStart() },
                                                    onSetAbLoopEnd = { viewModel.setAbLoopEnd() },
                                                    onToggleAbLoop = { viewModel.toggleAbLoop() },
                                                    onClearAbLoop = { viewModel.clearAbLoop() },
                                                    onAddSplitMarker = { pos -> viewModel.addSplitMarker(activeDetail.id, pos, activeDetail.durationMs) },
                                                    onRemoveSplitMarker = { pos -> viewModel.removeSplitMarker(activeDetail.id, pos) },
                                                    onClearSplitMarkers = { viewModel.clearSplitMarkers(activeDetail.id) },
                                                    onSplitChapters = { chapters -> viewModel.splitTrackIntoChapters(activeDetail, chapters) },
                                                    onExportChaptersCue = textActions.onExportChaptersCue,
                                                    onExportChaptersSrt = textActions.onExportChaptersSrt,
                                                    onGenerateSpeechCues = { viewModel.generateSpeechCues(activeDetail) },
                                                    onBakePlaybackEffects = { viewModel.bakePlaybackEffects(activeDetail) },
                                                    onToggleTrimPreview = { start, end -> viewModel.toggleTrimPreview(activeDetail, start, end) },
                                                    onUpdateCoverArt = { uri -> viewModel.updateCoverArt(activeDetail.id, uri) },
                                                    onSpeedChange = { viewModel.setPlaybackSpeed(it) },
                                                    onPitchChange = { viewModel.setPlaybackPitch(it) },
                                                    onToggleFavorite = { viewModel.toggleFavorite(activeDetail, it) },
                                                    onTrimAndSave = { start, end -> viewModel.trimAndSaveRecord(activeDetail, start, end) },
                                                    onUpdateTranscript = { viewModel.updateTranscript(activeDetail.id, it) },
                                                    onUpdateLyrics = { viewModel.updateLyrics(activeDetail.id, it) },
                                                    onUpdateMetadata = { title, artist, album, genre, collectionName ->
                                                        viewModel.updateMetadata(activeDetail.id, title, artist, album, genre, collectionName)
                                                    },
                                                    onOpenEqualizer = { viewModel.setEqualizerSheetVisible(true) },
                                                    onOpenSleepTimer = { viewModel.setSleepTimerDialogVisible(true) },
                                                    onSetRingtone = { viewModel.setRingtone(activeDetail) },
                                                    onTranscodeFormat = { fmt -> viewModel.transcodeRecord(activeDetail, fmt) },
                                                    onShareZipBundle = {
                                                        viewModel.getZipBundleIntent(activeDetail) { shareIntent ->
                                                            runCatching {
                                                                context.startActivity(Intent.createChooser(shareIntent, "Share Audio Bundle"))
                                                            }
                                                        }
                                                    },
                                                    onStartWifiShare = { viewModel.startWifiShare(activeDetail) },
                                                    onExportToMusic = { viewModel.exportToMusic(activeDetail) },
                                                    onShare = {
                                                        viewModel.createShareIntentSafe(activeDetail).onSuccess { intent ->
                                                            runCatching {
                                                                context.startActivity(Intent.createChooser(intent, "Share Audio"))
                                                            }
                                                        }
                                                    },
                                                    onBack = { viewModel.openDetailRecord(null) },
                                                    onImportText = textActions.onImportText,
                                                    onExportLyrics = textActions.onExportLyrics,
                                                    onExportTranscript = textActions.onExportTranscript,
                                                    aiBusyTrackId = uiState.aiBusyTrackId,
                                                    aiStreamingTranscript = uiState.aiStreamingTranscript,
                                                    aiStatusMessage = uiState.aiStatusMessage,
                                                    aiErrorMessage = uiState.aiErrorMessage,
                                                    aiInsights = uiState.aiInsightsByTrack[activeDetail.id],
                                                    onStartAiTranscription = { viewModel.startAiTranscription(activeDetail) },
                                                    onGenerateAiSyncedLrc = { viewModel.generateAiSyncedLrc(activeDetail) },
                                                    onAnalyzeAiInsights = { viewModel.analyzeAiInsights(activeDetail) },
                                                    onApplyAiInsights = { insights -> viewModel.applyAiMetadataAndChapters(activeDetail, insights) },
                                                    onCancelAiJob = { viewModel.cancelAiJob() },
                                                    onExportAudiogram = { viewModel.openAudiogramSheet(activeDetail) }
                                                )
                                            } else {
                                                EmptyDetailPanePlaceholder(
                                                    modifier = Modifier
                                                        .fillMaxSize()
                                                        .padding(end = Studio.screenPadding, top = Studio.topHeaderSpacing, bottom = bottomClearance + 20.dp)
                                                )
                                            }
                                        }
                                    }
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
                                        onDelete = { viewModel.deleteRecordWithUndo(it) },
                                        onBatchFavorite = { ids, fav -> viewModel.batchSetFavorite(ids, fav) },
                                        onBatchExportToMusic = { ids -> viewModel.batchExportToMusic(ids) },
                                        onBatchDelete = { ids -> viewModel.requestConfirmation(ConfirmationAction.BatchDelete(ids)) },
                                        onNavigateToConvert = { viewModel.setActiveTab(Tab.CONVERT) },
                                        onCleanDuplicates = { viewModel.requestCleanDuplicates() },
                                        onBatchShareZip = { ids ->
                                            viewModel.getBatchZipBundleIntent(ids) { shareIntent ->
                                                runCatching {
                                                    context.startActivity(Intent.createChooser(shareIntent, "Share Audio Archive"))
                                                }
                                            }
                                        },
                                        onBatchMerge = { ids -> viewModel.openMergeSheetForLibrary(ids) },
                                        onBatchTagAndCollection = { ids, col, artist, album, genre ->
                                            viewModel.batchUpdateCollectionAndTags(ids, col, artist, album, genre)
                                        },
                                        playlists = playlists,
                                        onCreatePlaylist = { name, desc, ids -> viewModel.createPlaylist(name, desc, ids) },
                                        onRenamePlaylist = { pl, name, desc -> viewModel.renamePlaylist(pl, name, desc) },
                                        onDeletePlaylist = { id -> viewModel.deletePlaylist(id) },
                                        onAddTracksToPlaylist = { plId, ids -> viewModel.addTracksToPlaylist(plId, ids) },
                                        onRemoveTrackFromPlaylist = { plId, trackId -> viewModel.removeTrackFromPlaylist(plId, trackId) },
                                        onMoveTrackInPlaylist = { plId, fromIdx, toIdx -> viewModel.moveTrackInPlaylist(plId, fromIdx, toIdx) },
                                        onPlayPlaylist = { pl -> viewModel.playPlaylist(pl) },
                                        aiBusyTrackId = uiState.aiBusyTrackId,
                                        aiQueuedTrackIds = uiState.aiQueuedTrackIds,
                                        aiStatusMessage = uiState.aiStatusMessage,
                                        onCancelAi = { viewModel.cancelAiJob() }
                                    )
                                }

                                uiState.activeTab == Tab.SETTINGS -> {
                                    SettingsScreen(
                                        appearanceMode = uiState.appearanceMode,
                                        accentPalette = uiState.accentPalette,
                                        dynamicArtworkTint = uiState.dynamicArtworkTint,
                                        lastCloudSyncMs = uiState.lastCloudSyncMs,
                                        backupProgress = uiState.backupProgress,
                                        audioRepository = viewModel.audioRepository,
                                        settingsRepository = viewModel.settingsRepository,
                                        reduceTransparency = uiState.reduceTransparency,
                                        defaultPreset = uiState.defaultPreset,
                                        defaultFormat = uiState.defaultFormat,
                                        namingTemplate = uiState.namingTemplate,
                                        captureWorkflowMode = uiState.captureWorkflowMode,
                                        shareWorkflowMode = uiState.shareWorkflowMode,
                                        storageStats = uiState.storageStats,
                                        openErrorCount = openErrorCount,
                                        totalErrorCount = errorLogs.size,
                                        diagnosticsNonFatalEnabled = uiState.diagnosticsNonFatalEnabled,
                                        bottomClearance = bottomClearance,
                                        onAppearanceChange = { viewModel.setAppearanceMode(it) },
                                        onAccentPaletteChange = { viewModel.setAccentPalette(it) },
                                        onDynamicArtworkTintChange = { viewModel.setDynamicArtworkTint(it) },
                                        onReduceTransparencyChange = { viewModel.setReduceTransparency(it) },
                                        onDefaultPresetChange = { viewModel.setDefaultPreset(it) },
                                        onDefaultFormatChange = { viewModel.setDefaultFormat(it) },
                                        onNamingTemplateChange = { viewModel.setNamingTemplate(it) },
                                        onCaptureWorkflowChange = { viewModel.setCaptureWorkflowMode(it) },
                                        onShareWorkflowChange = { viewModel.setShareWorkflowMode(it) },
                                        onDiagnosticsNonFatalChange = { viewModel.setDiagnosticsNonFatalEnabled(it) },
                                        onOpenErrorLog = { viewModel.setErrorLogSheetVisible(true) },
                                        onExportFullBackup = {
                                            val dateTag = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
                                            exportBackupLauncher.launch("VideoToAudio_Backup_$dateTag.zip")
                                        },
                                        onRestoreFullBackup = {
                                            restoreBackupLauncher.launch(arrayOf("application/zip", "application/x-zip-compressed", "*/*"))
                                        },
                                        onToastMessage = { msg -> viewModel.showToast(msg) },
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
                                    noiseReduction = uiState.globalOptions.noiseReduction,
                                    trimSilence = uiState.globalOptions.trimSilence,
                                    transcribe = uiState.globalOptions.transcribe,
                                    lyrics = uiState.globalOptions.lyrics
                                )

                                ItemSheet(
                                    probe = probe,
                                    currentSettings = initialCustom,
                                    globalOptions = uiState.globalOptions,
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
                                    customSettings = uiState.customSettings,
                                    globalOptions = uiState.globalOptions,
                                    onConfirm = { startConversionWithPermissionCheck(false) },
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
                                    onStopAndSave = { title, format -> viewModel.stopAndSaveRecording(title, format) },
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

                            uiState.audiogramTargetRecord?.let { targetRecord ->
                                AudiogramExportSheet(
                                    record = targetRecord,
                                    progress = uiState.audiogramProgress,
                                    exportedFile = uiState.audiogramExportedFile,
                                    onGenerate = { aspect, includeCaptions ->
                                        viewModel.exportAudiogram(targetRecord, aspect, includeCaptions)
                                    },
                                    onSaveToMovies = { file ->
                                        viewModel.saveAudiogramToMovies(file, targetRecord.title)
                                    },
                                    onShareVideo = { file ->
                                        val shareIntent = viewModel.createAudiogramShareIntent(file, targetRecord.title)
                                        runCatching {
                                            context.startActivity(Intent.createChooser(shareIntent, "Share Audiogram Video"))
                                        }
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
                                            runCatching {
                                                context.startActivity(Intent.createChooser(intent, "Share Diagnostic Logs"))
                                            }
                                        }
                                    },
                                    onSaveLogsToFile = { entries, format ->
                                        pendingErrorExportEntries = entries
                                        val fileName = ErrorLogExporter.defaultExportFileName(
                                            format = format,
                                            singleEntry = entries.size == 1
                                        )
                                        when (format) {
                                            ErrorExportFormat.JSON -> exportErrorJsonLauncher.launch(fileName)
                                            ErrorExportFormat.TEXT -> exportErrorTextLauncher.launch(fileName)
                                            ErrorExportFormat.ZIP -> exportErrorZipLauncher.launch(fileName)
                                        }
                                    },
                                    onCopiedTrace = { viewModel.showToast("Redacted stack trace copied.") },
                                    onDismiss = { viewModel.setErrorLogSheetVisible(false) }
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
                                            title = {
                                                Text(
                                                    text = "Recording Saved",
                                                    style = StudioType.title,
                                                    color = c.label
                                                )
                                            },
                                            text = {
                                                Text(
                                                    text = "\"${prompt.record.title}\" is saved to Voice Memos. Where would you like to send it?",
                                                    style = StudioType.subhead,
                                                    color = c.labelSecondary
                                                )
                                            },
                                            confirmButton = {
                                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                    TextButton(
                                                        onClick = { viewModel.resolvePendingWorkflow(WorkflowResolution.ADD_TO_QUEUE) },
                                                        modifier = Modifier.testTag("workflow_capture_queue")
                                                    ) {
                                                        Text("Add to Queue", color = c.label)
                                                    }
                                                    TextButton(
                                                        onClick = { viewModel.resolvePendingWorkflow(WorkflowResolution.OPEN_EDITOR) },
                                                        modifier = Modifier.testTag("workflow_capture_editor")
                                                    ) {
                                                        Text("Open Editor", color = c.accent)
                                                    }
                                                }
                                            },
                                            dismissButton = {
                                                TextButton(
                                                    onClick = { viewModel.resolvePendingWorkflow(WorkflowResolution.SAVE_TO_LIBRARY) },
                                                    modifier = Modifier.testTag("workflow_capture_library")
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
                                            title = {
                                                Text(
                                                    text = "Shared Audio Ready",
                                                    style = StudioType.title,
                                                    color = c.label
                                                )
                                            },
                                            text = {
                                                Text(
                                                    text = "Choose how to handle $count shared audio file${if (count == 1) "" else "s"}:",
                                                    style = StudioType.subhead,
                                                    color = c.labelSecondary
                                                )
                                            },
                                            confirmButton = {
                                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                    TextButton(
                                                        onClick = { viewModel.resolvePendingWorkflow(WorkflowResolution.ADD_TO_QUEUE) },
                                                        modifier = Modifier.testTag("workflow_share_queue")
                                                    ) {
                                                        Text("Queue", color = c.label)
                                                    }
                                                    TextButton(
                                                        onClick = { viewModel.resolvePendingWorkflow(WorkflowResolution.OPEN_EDITOR) },
                                                        modifier = Modifier.testTag("workflow_share_editor")
                                                    ) {
                                                        Text("Open Editor", color = c.accent)
                                                    }
                                                }
                                            },
                                            dismissButton = {
                                                TextButton(
                                                    onClick = { viewModel.resolvePendingWorkflow(WorkflowResolution.SAVE_TO_LIBRARY) },
                                                    modifier = Modifier.testTag("workflow_share_library")
                                                ) {
                                                    Text("Save to Library", color = c.labelSecondary)
                                                }
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private data class DetailActions(
    val onImportText: (TextImportTarget) -> Unit,
    val onExportLyrics: (String) -> Unit,
    val onExportTranscript: (String) -> Unit,
    val onExportChaptersCue: (List<ChapterMarker>) -> Unit,
    val onExportChaptersSrt: (List<ChapterMarker>) -> Unit
)

@Composable
private fun EmptyDetailPanePlaceholder(
    modifier: Modifier = Modifier
) {
    val c = Studio.colors
    Box(
        modifier = modifier,
        contentAlignment = Alignment.Center
    ) {
        GroupedCard(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 420.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(28.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .clip(CircleShape)
                        .background(c.accentSoft),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Audiotrack,
                        contentDescription = null,
                        tint = c.accent,
                        modifier = Modifier.size(30.dp)
                    )
                }
                Text(
                    text = "Select an Audio Track",
                    style = StudioType.title,
                    color = c.label,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = "Choose any track from your library to play, trim audio, sync lyrics, or export bundles.",
                    style = StudioType.subhead,
                    color = c.labelSecondary,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}

@Composable
private fun FloatingMiniPlayerPill(
    record: AudioEntity,
    isPlaying: Boolean,
    progress: Float,
    spectrumBands: List<Float>,
    sleepTimerRemainingSeconds: Long?,
    reduceTransparency: Boolean,
    canSkipNext: Boolean = false,
    onTogglePlay: () -> Unit,
    onSkipNext: () -> Unit = {},
    onOpenQueue: () -> Unit = {},
    onOpenDetail: () -> Unit,
    onOpenSleepTimer: () -> Unit,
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
                    AlbumCoverArt(
                        albumArtUri = record.albumArtUri,
                        title = record.title,
                        size = 38.dp,
                        cornerRadius = 10.dp
                    )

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

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(0.dp)
                ) {
                    if (sleepTimerRemainingSeconds != null && sleepTimerRemainingSeconds > 0L) {
                        SleepTimerChip(
                            remainingSeconds = sleepTimerRemainingSeconds,
                            onClick = onOpenSleepTimer
                        )
                    }
                    IconButton(onClick = onOpenQueue) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.QueueMusic,
                            contentDescription = "Open Playback Queue",
                            tint = c.labelSecondary,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                    IconButton(onClick = onTogglePlay) {
                        Icon(
                            imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                            contentDescription = if (isPlaying) "Pause" else "Play",
                            tint = c.accent,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    if (canSkipNext) {
                        IconButton(onClick = onSkipNext) {
                            Icon(
                                imageVector = Icons.Default.SkipNext,
                                contentDescription = "Next Track",
                                tint = c.label,
                                modifier = Modifier.size(20.dp)
                            )
                        }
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
                    bands = spectrumBands,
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
