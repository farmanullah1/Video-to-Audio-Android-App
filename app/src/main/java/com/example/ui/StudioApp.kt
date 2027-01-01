package com.example.ui

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.AudioEntity
import com.example.data.ErrorLogEntity
import com.example.diagnostics.ErrorExportFormat
import com.example.diagnostics.ErrorLogExporter
import com.example.domain.AudioEnergyMeter
import com.example.domain.StudioCustomizationJsonCodec
import com.example.dsp.SilenceDetector
import com.example.ui.components.FloatingTabBar
import com.example.ui.components.StudioNavigationRail
import com.example.ui.components.Tab
import com.example.ui.convert.ConvertScreen
import com.example.ui.settings.SettingsScreen
import com.example.ui.theme.LocalReduceMotion
import com.example.ui.theme.Studio
import com.example.ui.theme.StudioAmbientBackground
import com.example.ui.theme.StudioTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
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
    val libraryStats by viewModel.libraryStats.collectAsStateWithLifecycle()
    val errorLogs by viewModel.errorLogs.collectAsStateWithLifecycle()
    val openErrorCount by viewModel.openErrorCount.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val layoutDirection = LocalLayoutDirection.current
    val snackbarHostState = remember { SnackbarHostState() }
    val appScope = rememberCoroutineScope()

    var pendingOnlyFailedConversion by remember { mutableStateOf<Boolean?>(null) }
    var pendingImportState by remember { mutableStateOf<Pair<Long, TextImportTarget>?>(null) }
    var pendingExportContent by remember { mutableStateOf("") }
    var pendingErrorExportEntries by remember { mutableStateOf<List<ErrorLogEntity>>(emptyList()) }
    var showZenPlayer by remember { mutableStateOf(false) }
    var showCommandPalette by remember { mutableStateOf(false) }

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
        onResult = { uris -> if (uris.isNotEmpty()) viewModel.addVideos(uris) }
    )

    val documentPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments(),
        onResult = { uris -> if (uris.isNotEmpty()) viewModel.addVideos(uris) }
    )

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
        onResult = {
            val onlyFailed = pendingOnlyFailedConversion ?: false
            pendingOnlyFailedConversion = null
            viewModel.startConversion(onlyFailed = onlyFailed)
        }
    )

    val safeStartChooser: (Intent, String) -> Unit = { shareIntent, chooserTitle ->
        try {
            context.startActivity(Intent.createChooser(shareIntent, chooserTitle))
        } catch (_: ActivityNotFoundException) {
            viewModel.showToast("No app available on this device to open that.")
        } catch (t: Throwable) {
            viewModel.showToast(t.message ?: "Unable to open share sheet.")
        }
    }

    val safeLaunchPicker: (String, () -> Unit) -> Unit = { fallbackMessage, action ->
        try {
            action()
        } catch (_: ActivityNotFoundException) {
            viewModel.showToast(fallbackMessage)
        } catch (t: Throwable) {
            viewModel.showToast(t.message ?: fallbackMessage)
        }
    }

    val startConversionWithPermissionCheck: (Boolean) -> Unit = { onlyFailed ->
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            pendingOnlyFailedConversion = onlyFailed
            safeLaunchPicker("Starting conversion without notification prompt.") {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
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
                viewModel.showToast("Microphone permission is required to record audio.")
            }
        }
    )

    val openRecorderWithPermissionCheck: () -> Unit = {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
        ) {
            viewModel.setRecorderSheetVisible(true)
        } else {
            safeLaunchPicker("Microphone permission prompt unavailable.") {
                recordAudioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
            }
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
        onResult = { uri -> if (uri != null) viewModel.exportFullBackupToUri(uri) }
    )

    val restoreBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
        onResult = { uri -> if (uri != null) viewModel.restoreFullBackupFromUri(uri) }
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

    val exportPresetJsonLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json"),
        onResult = { uri ->
            if (uri != null) {
                val jsonPayload = StudioCustomizationJsonCodec.encodePresetJson(uiState.customizationConfig)
                appScope.launch {
                    val saved = withContext(Dispatchers.IO) {
                        runCatching {
                            context.contentResolver.openOutputStream(uri)?.use { out ->
                                out.write(jsonPayload.toByteArray(Charsets.UTF_8))
                            } ?: error("Unable to open output stream")
                        }.isSuccess
                    }
                    viewModel.showToast(if (saved) "Preset JSON exported" else "Failed to export preset JSON")
                }
            }
        }
    )

    val importPresetJsonLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
        onResult = { uri ->
            if (uri != null) {
                appScope.launch {
                    val raw = withContext(Dispatchers.IO) {
                        runCatching {
                            context.contentResolver.openInputStream(uri)?.use { input ->
                                input.bufferedReader(Charsets.UTF_8).readText()
                            }
                        }.getOrNull()
                    }
                    if (raw.isNullOrBlank()) {
                        viewModel.showToast("Could not read preset JSON file")
                    } else {
                        viewModel.importCustomizationJson(raw)
                    }
                }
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
                safeLaunchPicker("No file picker available to import text.") {
                    importTextLauncher.launch(arrayOf("*/*"))
                }
            },
            onExportLyrics = { lyrics ->
                pendingExportContent = lyrics
                val safeTitle = record.title.replace(Regex("""[^\w.-]"""), "_").ifBlank { "lyrics" }
                safeLaunchPicker("No document picker available to save LRC lyrics.") {
                    exportLrcLauncher.launch("$safeTitle.lrc")
                }
            },
            onExportTranscript = { transcript ->
                pendingExportContent = transcript
                val safeTitle = record.title.replace(Regex("""[^\w.-]"""), "_").ifBlank { "transcript" }
                safeLaunchPicker("No document picker available to save SRT transcript.") {
                    exportSrtLauncher.launch("$safeTitle.srt")
                }
            },
            onExportChaptersCue = { markers ->
                pendingExportContent = SilenceDetector.chaptersToCueSheet(
                    title = record.title,
                    fileName = record.outputFileName,
                    formatExt = record.format,
                    markers = markers
                )
                val safeTitle = record.title.replace(Regex("""[^\w.-]"""), "_").ifBlank { "chapters" }
                safeLaunchPicker("No document picker available to save CUE sheet.") {
                    exportCueLauncher.launch("$safeTitle.cue")
                }
            },
            onExportChaptersSrt = { markers ->
                pendingExportContent = SilenceDetector.chaptersToSrt(markers)
                val safeTitle = record.title.replace(Regex("""[^\w.-]"""), "_").ifBlank { "chapters" }
                safeLaunchPicker("No document picker available to save chapters SRT.") {
                    exportSrtLauncher.launch("${safeTitle}_chapters.srt")
                }
            }
        )
    }

    StudioTheme(
        mode = uiState.appearanceMode,
        accentPalette = uiState.accentPalette,
        dynamicArtworkAccent = uiState.dynamicArtworkAccent,
        reduceTransparency = uiState.reduceTransparency,
        reduceMotion = uiState.reduceMotion,
        customization = uiState.customizationConfig
    ) {
        val c = Studio.colors
        val reduceMotion = LocalReduceMotion.current
        val localView = LocalView.current
        val rootFocusRequester = remember { FocusRequester() }
        val uniqueQueueCount = remember(uiState.probes) {
            uiState.probes.distinctBy { it.uri.toString() }.size
        }

        LaunchedEffect(Unit) {
            runCatching { rootFocusRequester.requestFocus() }
        }

        BoxWithConstraints(
            modifier = modifier
                .fillMaxSize()
                .focusRequester(rootFocusRequester)
                .focusable()
                .onPreviewKeyEvent { event ->
                    handleStudioKeyboardShortcut(
                        event = event,
                        localView = localView,
                        uiState = uiState,
                        libraryRecords = libraryRecords,
                        viewModel = viewModel,
                        onOpenCommandPalette = { showCommandPalette = true }
                    )
                }
        ) {
            val ambientEnergy = remember(uiState.spectrumBands, uiState.isPlaying) {
                AudioEnergyMeter.computeEnergy(uiState.spectrumBands, uiState.isPlaying)
            }
            StudioAmbientBackground(
                opaque = uiState.reduceTransparency,
                isPlaying = uiState.isPlaying,
                audioEnergy = if (uiState.customizationConfig.ambientBassGlowEnabled) ambientEnergy else 0f
            )

            val isMediumOrExpanded = maxWidth >= 600.dp
            val isExpandedTwoPane = maxWidth >= 840.dp
            val selectedDetailRecord = uiState.selectedDetailRecord
            val showStandaloneDetail = selectedDetailRecord != null &&
                !(isExpandedTwoPane && uiState.activeTab == Tab.LIBRARY)

            val miniPlayerAtTop = uiState.customizationConfig.miniPlayerPosition == com.example.domain.MiniPlayerPosition.TOP
            val showMiniPlayerGlobal = !showStandaloneDetail && uiState.currentlyPlayingRecord != null
            val effectiveQueueIds = if (uiState.playbackQueueIds.isNotEmpty()) {
                uiState.playbackQueueIds
            } else {
                libraryRecords.map { it.id }
            }
            val canMiniSkipPrev = uiState.currentlyPlayingRecord?.let { rec ->
                val idx = effectiveQueueIds.indexOf(rec.id)
                idx > 0 ||
                    (uiState.repeatMode == RepeatMode.ALL && effectiveQueueIds.size > 1) ||
                    uiState.currentPositionMs > 3000L
            } ?: false
            val canMiniSkipNext = uiState.currentlyPlayingRecord?.let { rec ->
                val idx = effectiveQueueIds.indexOf(rec.id)
                (idx in 0 until effectiveQueueIds.lastIndex) ||
                    (uiState.repeatMode == RepeatMode.ALL && effectiveQueueIds.size > 1)
            } ?: false
            val miniPlayerSlot: @Composable () -> Unit = {
                AnimatedVisibility(
                    visible = showMiniPlayerGlobal,
                    enter = if (reduceMotion) fadeIn(tween(0)) else fadeIn(tween(180)) + slideInVertically(tween(200)) { if (miniPlayerAtTop) -it / 2 else it / 2 },
                    exit = if (reduceMotion) fadeOut(tween(0)) else fadeOut(tween(140)) + slideOutVertically(tween(160)) { if (miniPlayerAtTop) -it / 2 else it / 2 }
                ) {
                    uiState.currentlyPlayingRecord?.let { record ->
                        if (isExpandedTwoPane) {
                            TabletTransportBar(
                                record = record,
                                isPlaying = uiState.isPlaying,
                                progress = uiState.playbackProgress,
                                currentPositionMs = uiState.currentPositionMs,
                                sleepTimerRemainingSeconds = uiState.sleepTimerRemainingSeconds,
                                reduceTransparency = uiState.reduceTransparency,
                                canSkipPrevious = canMiniSkipPrev,
                                canSkipNext = canMiniSkipNext,
                                onTogglePlay = { viewModel.togglePlayRecord(record) },
                                onSkipPrevious = { viewModel.skipToPrevious() },
                                onSkipNext = { viewModel.skipToNext() },
                                onOpenQueue = { viewModel.setQueueSheetVisible(true) },
                                onOpenEqualizer = { viewModel.setEqualizerSheetVisible(true) },
                                onOpenSleepTimer = { viewModel.setSleepTimerDialogVisible(true) },
                                onOpenDetail = { viewModel.openDetailRecord(record) },
                                onClose = { viewModel.stopPlayback() }
                            )
                        } else {
                            FloatingMiniPlayerPill(
                                record = record,
                                isPlaying = uiState.isPlaying,
                                progress = uiState.playbackProgress,
                                spectrumBands = uiState.spectrumBands,
                                sleepTimerRemainingSeconds = uiState.sleepTimerRemainingSeconds,
                                reduceTransparency = uiState.reduceTransparency,
                                canSkipPrevious = canMiniSkipPrev,
                                canSkipNext = canMiniSkipNext,
                                onTogglePlay = { viewModel.togglePlayRecord(record) },
                                onSkipPrevious = { viewModel.skipToPrevious() },
                                onSkipNext = { viewModel.skipToNext() },
                                onOpenQueue = { viewModel.setQueueSheetVisible(true) },
                                onOpenDetail = { viewModel.openDetailRecord(record) },
                                onOpenZenPlayer = { showZenPlayer = true },
                                onOpenSleepTimer = { viewModel.setSleepTimerDialogVisible(true) },
                                onClose = { viewModel.stopPlayback() }
                            )
                        }
                    }
                }
            }

            Scaffold(
                modifier = Modifier.fillMaxSize(),
                containerColor = Color.Transparent,
                contentWindowInsets = WindowInsets.safeDrawing,
                snackbarHost = {
                    SnackbarHost(snackbarHostState) { data ->
                        Snackbar(
                            snackbarData = data,
                            containerColor = if (uiState.reduceTransparency) c.surfaceElevated else c.glassHighlight,
                            contentColor = c.label,
                            actionColor = c.accent,
                            shape = Studio.cardShape
                        )
                    }
                },
                bottomBar = {
                    if (!showStandaloneDetail) {
                        val showBottomMini = showMiniPlayerGlobal && !miniPlayerAtTop
                        if (!isMediumOrExpanded || showBottomMini) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .navigationBarsPadding(),
                                contentAlignment = Alignment.Center
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .widthIn(
                                            max = when {
                                                isExpandedTwoPane -> 1140.dp
                                                isMediumOrExpanded -> 760.dp
                                                else -> 680.dp
                                            }
                                        )
                                ) {
                                    if (!miniPlayerAtTop) {
                                        miniPlayerSlot()
                                    }
                                    if (!isMediumOrExpanded) {
                                        FloatingTabBar(
                                            selected = uiState.activeTab,
                                            onSelect = { viewModel.setActiveTab(it) },
                                            reduceTransparency = uiState.reduceTransparency,
                                            queueBadgeCount = uniqueQueueCount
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
                                queueBadgeCount = uniqueQueueCount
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
                        val navKey = when {
                            showStandaloneDetail -> "detail:${selectedDetailRecord?.id}"
                            uiState.activeTab == Tab.LIBRARY && isExpandedTwoPane -> "tab:LIBRARY_WIDE"
                            else -> "tab:${uiState.activeTab.name}"
                        }
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .widthIn(max = contentMaxWidth)
                        ) {
                            if (miniPlayerAtTop && showMiniPlayerGlobal) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(top = 6.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    miniPlayerSlot()
                                }
                            }
                            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                            AnimatedContent(
                                targetState = navKey,
                                transitionSpec = {
                                    if (reduceMotion) {
                                        fadeIn(tween(0)) togetherWith fadeOut(tween(0))
                                    } else {
                                        (fadeIn(tween(180)) + slideInVertically(tween(180)) { it / 32 }) togetherWith
                                            fadeOut(tween(120))
                                    }
                                },
                                label = "studio_main_nav"
                            ) { destination ->
                                when {
                                    destination.startsWith("detail:") && selectedDetailRecord != null -> {
                                        StudioAudioDetailPane(
                                            record = selectedDetailRecord,
                                            uiState = uiState,
                                            libraryRecords = libraryRecords,
                                            showBackButton = true,
                                            bottomClearance = bottomClearance,
                                            textActions = launchDetailCallbacks(selectedDetailRecord),
                                            viewModel = viewModel,
                                            onSafeStartChooser = safeStartChooser,
                                            onOpenZenPlayer = { showZenPlayer = true }
                                        )
                                    }

                                    destination == "tab:CONVERT" -> {
                                    com.example.ui.theme.ScreenAccentScope("CONVERT") {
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
                                            safeLaunchPicker("Video gallery picker is unavailable on this device.") {
                                                photoPickerLauncher.launch(
                                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)
                                                )
                                            }
                                        },
                                        onBrowseFiles = {
                                            safeLaunchPicker("Document file browser is unavailable on this device.") {
                                                documentPickerLauncher.launch(arrayOf("video/*", "audio/*"))
                                            }
                                        },
                                        onLoadSampleVideo = { viewModel.loadSampleVideo() },
                                        onQuickFormatSelect = { viewModel.setQuickFormat(it) },
                                        onOpenOptions = { viewModel.setOptionsSheetVisible(true) },
                                        onOpenItemEdit = { viewModel.openItemEdit(it) },
                                        onRemoveProbe = { viewModel.removeProbe(it) },
                                        onRemoveInvalid = { viewModel.removeInvalidProbes() },
                                        onClearAll = { viewModel.requestConfirmation(ConfirmationAction.ClearQueue) },
                                        onMergeQueue = { viewModel.openMergeSheetForQueue() },
                                        onMoveQueueItem = { from, to -> viewModel.moveConvertQueueItem(from, to) },
                                        onOpenRecorder = { openRecorderWithPermissionCheck() },
                                        onOpenVoiceoverDuck = { viewModel.setVoiceoverDuckSheetVisible(true) },
                                        onOpenMultiTrackMixer = { viewModel.setMultiTrackMixerSheetVisible(true) },
                                        onApplyCleanPodcastPreset = { viewModel.applyCleanPodcastPreset() },
                                        onStartConversion = { viewModel.setReviewSheetVisible(true) },
                                        onRetryFailed = { startConversionWithPermissionCheck(true) },
                                        onCancelConversion = { viewModel.cancelConversion() },
                                        onDismissErrorBanner = { viewModel.dismissErrorBanner() },
                                        lastConvertedLoudness = uiState.lastConvertedLoudness,
                                        lastConvertedTitle = uiState.lastConvertedTitle,
                                        onDismissLastConvertedLoudness = { viewModel.dismissLastConvertedLoudness() },
                                        resumeRecord = uiState.currentlyPlayingRecord ?: libraryRecords.maxByOrNull { it.timestamp },
                                        isResumePlaying = uiState.currentlyPlayingRecord != null && uiState.isPlaying,
                                        resumeProgress = if (uiState.currentlyPlayingRecord != null) uiState.playbackProgress else 0f,
                                        onOpenResumeRecord = { rec -> viewModel.openDetailRecord(rec) },
                                        onTogglePlayResumeRecord = { rec -> viewModel.togglePlayRecord(rec) },
                                        onOpenCommandPalette = { showCommandPalette = true },
                                        onApplyWorkflowRecipe = { recipe -> viewModel.applyWorkflowRecipe(recipe) },
                                        pinnedTools = uiState.pinnedTools,
                                        onPinnedToolClick = { tool ->
                                            when (tool) {
                                                com.example.domain.PinnedToolKey.RECORD -> openRecorderWithPermissionCheck()
                                                com.example.domain.PinnedToolKey.SOUNDSCAPE -> viewModel.setAmbientSheetVisible(true)
                                                com.example.domain.PinnedToolKey.TUNER -> viewModel.setToneTunerSheetVisible(true)
                                                com.example.domain.PinnedToolKey.MIXER -> viewModel.setMultiTrackMixerSheetVisible(true)
                                                com.example.domain.PinnedToolKey.DUCK -> viewModel.setVoiceoverDuckSheetVisible(true)
                                                com.example.domain.PinnedToolKey.SAMPLE -> viewModel.loadSampleVideo()
                                            }
                                        },
                                        onEditPinnedTools = { viewModel.setQuickPinsEditorSheetVisible(true) }
                                    )
                                    }
                                }

                                destination == "tab:LIBRARY_WIDE" -> {
                                    com.example.ui.theme.ScreenAccentScope("LIBRARY") {
                                    val activeDetail = uiState.selectedDetailRecord
                                    Row(
                                        modifier = Modifier.fillMaxSize(),
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        StudioLibraryPane(
                                            records = libraryRecords,
                                            playlists = playlists,
                                            libraryStats = libraryStats,
                                            uiState = uiState,
                                            bottomClearance = bottomClearance,
                                            selectedRecordId = activeDetail?.id,
                                            viewModel = viewModel,
                                            onSafeStartChooser = safeStartChooser,
                                            onOpenZenPlayerForRecord = { rec ->
                                                viewModel.openDetailRecord(rec)
                                                showZenPlayer = true
                                            },
                                            modifier = Modifier.weight(0.45f)
                                        )
                                        Box(
                                            modifier = Modifier
                                                .weight(0.55f)
                                                .fillMaxHeight()
                                        ) {
                                            if (activeDetail != null) {
                                                StudioAudioDetailPane(
                                                    record = activeDetail,
                                                    uiState = uiState,
                                                    libraryRecords = libraryRecords,
                                                    showBackButton = false,
                                                    bottomClearance = bottomClearance,
                                                    textActions = launchDetailCallbacks(activeDetail),
                                                    viewModel = viewModel,
                                                    onSafeStartChooser = safeStartChooser,
                                                    onOpenZenPlayer = { showZenPlayer = true }
                                                )
                                            } else {
                                                EmptyDetailPanePlaceholder(
                                                    libraryCount = libraryRecords.size,
                                                    totalDurationMs = libraryRecords.sumOf { it.durationMs },
                                                    modifier = Modifier
                                                        .fillMaxSize()
                                                        .padding(
                                                            end = Studio.screenPadding,
                                                            top = Studio.topHeaderSpacing,
                                                            bottom = bottomClearance + 20.dp
                                                        )
                                                )
                                            }
                                        }
                                    }
                                    }
                                }

                                destination == "tab:LIBRARY" -> {
                                    com.example.ui.theme.ScreenAccentScope("LIBRARY") {
                                    StudioLibraryPane(
                                        records = libraryRecords,
                                        playlists = playlists,
                                        libraryStats = libraryStats,
                                        uiState = uiState,
                                        bottomClearance = bottomClearance,
                                        viewModel = viewModel,
                                        onSafeStartChooser = safeStartChooser,
                                        onOpenZenPlayerForRecord = { rec ->
                                            viewModel.openDetailRecord(rec)
                                            showZenPlayer = true
                                        }
                                    )
                                    }
                                }

                                else -> {
                                    com.example.ui.theme.ScreenAccentScope("SETTINGS") {
                                    SettingsScreen(
                                        appearanceMode = uiState.appearanceMode,
                                        accentPalette = uiState.accentPalette,
                                        dynamicArtworkTint = uiState.dynamicArtworkTint,
                                        lastCloudSyncMs = uiState.lastCloudSyncMs,
                                        backupProgress = uiState.backupProgress,
                                        audioRepository = viewModel.audioRepository,
                                        settingsRepository = viewModel.settingsRepository,
                                        reduceTransparency = uiState.reduceTransparency,
                                        reduceMotion = uiState.reduceMotion,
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
                                        onReduceMotionChange = { viewModel.setReduceMotion(it) },
                                        onDefaultPresetChange = { viewModel.setDefaultPreset(it) },
                                        onDefaultFormatChange = { viewModel.setDefaultFormat(it) },
                                        onNamingTemplateChange = { viewModel.setNamingTemplate(it) },
                                        onCaptureWorkflowChange = { viewModel.setCaptureWorkflowMode(it) },
                                        onShareWorkflowChange = { viewModel.setShareWorkflowMode(it) },
                                        onDiagnosticsNonFatalChange = { viewModel.setDiagnosticsNonFatalEnabled(it) },
                                        onOpenErrorLog = { viewModel.setErrorLogSheetVisible(true) },
                                        onExportFullBackup = {
                                            val dateTag = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
                                            safeLaunchPicker("No document picker available to save backup ZIP.") {
                                                exportBackupLauncher.launch("VideoToAudio_Backup_$dateTag.zip")
                                            }
                                        },
                                        onRestoreFullBackup = {
                                            safeLaunchPicker("No file picker available to restore backup ZIP.") {
                                                restoreBackupLauncher.launch(arrayOf("application/zip", "application/x-zip-compressed", "*/*"))
                                            }
                                        },
                                        onToastMessage = { msg -> viewModel.showToast(msg) },
                                        onClearTempCache = { viewModel.requestConfirmation(ConfirmationAction.ClearCache) },
                                        customizationConfig = uiState.customizationConfig,
                                        onUpdateCustomization = viewModel::updateCustomization,
                                        onSetCustomAccentHex = viewModel::setCustomAccentHex,
                                        onSaveExportFolders = viewModel::saveExportFolderTemplates,
                                        libraryRecords = libraryRecords,
                                        exportHistory = uiState.exportHistory,
                                        onReShareExport = { entry ->
                                            val matchingRecord = libraryRecords.firstOrNull { it.id == entry.recordId }
                                            when {
                                                entry.uriString.isNotBlank() -> {
                                                    runCatching {
                                                        val uri = android.net.Uri.parse(entry.uriString)
                                                        val mimeType = when {
                                                            entry.formatLabel.equals("PNG", ignoreCase = true) -> "image/png"
                                                            entry.kind == com.example.domain.ExportHistoryKind.AUDIOGRAM -> "video/mp4"
                                                            else -> "*/*"
                                                        }
                                                        val share = Intent(Intent.ACTION_SEND).apply {
                                                            type = mimeType
                                                            putExtra(Intent.EXTRA_STREAM, uri)
                                                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                                        }
                                                        safeStartChooser(share, "Re-share ${entry.title}")
                                                    }.onFailure {
                                                        viewModel.showToast("Export file is no longer available.")
                                                    }
                                                }
                                                matchingRecord != null -> {
                                                    viewModel.createShareIntentSafe(matchingRecord).onSuccess { intent ->
                                                        safeStartChooser(intent, "Share ${matchingRecord.title}")
                                                    }.onFailure {
                                                        viewModel.showToast("Track file is no longer available.")
                                                    }
                                                }
                                                else -> viewModel.showToast("Export file is no longer available.")
                                            }
                                        },
                                        onClearExportHistory = { viewModel.clearExportHistory() },
                                        pinnedTools = uiState.pinnedTools,
                                        onCustomizeQuickPins = { viewModel.setQuickPinsEditorSheetVisible(true) },
                                        workspaceProfiles = uiState.workspaceProfiles,
                                        onSetSecondaryAccentHex = viewModel::setSecondaryAccentHex,
                                        onResetCustomizationSection = viewModel::resetCustomizationSection,
                                        onResetAllCustomizations = viewModel::resetAllCustomizations,
                                        onApplyWorkspaceProfile = viewModel::applyWorkspaceProfile,
                                        onSaveWorkspaceProfile = viewModel::saveWorkspaceProfile,
                                        onRenameWorkspaceProfile = viewModel::renameWorkspaceProfile,
                                        onDuplicateWorkspaceProfile = viewModel::duplicateWorkspaceProfile,
                                        onDeleteWorkspaceProfile = viewModel::deleteWorkspaceProfile,
                                        onExportPresetJsonFile = {
                                            val dateTag = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
                                            safeLaunchPicker("No document picker available to export preset JSON.") {
                                                exportPresetJsonLauncher.launch("AuraExtract_Preset_$dateTag.json")
                                            }
                                        },
                                        onImportPresetJsonFile = {
                                            safeLaunchPicker("No document picker available to import preset JSON.") {
                                                importPresetJsonLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                                            }
                                        },
                                        onImportPresetJsonText = { raw -> viewModel.importCustomizationJson(raw) }
                                    )
                                    }
                                }
                            }
                            }

                            StudioModalSheetsHost(
                                uiState = uiState,
                                libraryRecords = libraryRecords,
                                errorLogs = errorLogs,
                                viewModel = viewModel,
                                onStartConversionWithPermissionCheck = startConversionWithPermissionCheck,
                                onSafeStartChooser = safeStartChooser,
                                onExportErrorLogsToFile = { entries, format ->
                                    pendingErrorExportEntries = entries
                                    val fileName = ErrorLogExporter.defaultExportFileName(
                                        format = format,
                                        singleEntry = entries.size == 1
                                    )
                                    safeLaunchPicker("No document picker available to save diagnostic logs.") {
                                        when (format) {
                                            ErrorExportFormat.JSON -> exportErrorJsonLauncher.launch(fileName)
                                            ErrorExportFormat.TEXT -> exportErrorTextLauncher.launch(fileName)
                                            ErrorExportFormat.ZIP -> exportErrorZipLauncher.launch(fileName)
                                        }
                                    }
                                }
                            )

                            StudioDialogsHost(
                                uiState = uiState,
                                viewModel = viewModel
                            )

                            val exportedMp4 = uiState.audiogramExportedFile
                            LaunchedEffect(exportedMp4?.absolutePath) {
                                val file = exportedMp4 ?: return@LaunchedEffect
                                val target = uiState.audiogramTargetRecord ?: uiState.selectedDetailRecord
                                val uriStr = runCatching {
                                    androidx.core.content.FileProvider.getUriForFile(
                                        context,
                                        "${context.packageName}.fileprovider",
                                        file
                                    ).toString()
                                }.getOrDefault("")
                                viewModel.appendExportHistory(
                                    com.example.domain.ExportHistoryEntry(
                                        id = "aud_${file.name}_${file.lastModified()}",
                                        recordId = target?.id ?: -1L,
                                        title = target?.title ?: file.nameWithoutExtension,
                                        kind = com.example.domain.ExportHistoryKind.AUDIOGRAM,
                                        formatLabel = "MP4",
                                        fileSizeBytes = file.length().coerceAtLeast(0L),
                                        timestampMs = System.currentTimeMillis(),
                                        uriString = uriStr
                                    )
                                )
                            }

                            val zenRecord = uiState.selectedDetailRecord ?: uiState.currentlyPlayingRecord
                            androidx.compose.animation.AnimatedVisibility(
                                visible = showZenPlayer && zenRecord != null,
                                enter = if (reduceMotion) fadeIn(tween(0)) else fadeIn(tween(220)) + slideInVertically(tween(240)) { it / 6 },
                                exit = if (reduceMotion) fadeOut(tween(0)) else fadeOut(tween(180)) + slideOutVertically(tween(200)) { it / 6 }
                            ) {
                                zenRecord?.let { rec ->
                                    val isCurrentZen = uiState.currentlyPlayingRecord?.id == rec.id
                                    val queueIds = if (uiState.playbackQueueIds.isNotEmpty()) uiState.playbackQueueIds else libraryRecords.map { it.id }
                                    val idx = queueIds.indexOf(rec.id)
                                    val canPrev = idx > 0 || (uiState.repeatMode == RepeatMode.ALL && queueIds.size > 1) || (isCurrentZen && uiState.currentPositionMs > 3000L)
                                    val canNext = (idx in 0 until queueIds.lastIndex) || (uiState.repeatMode == RepeatMode.ALL && queueIds.size > 1)
                                    com.example.ui.library.ZenTurntablePlayerOverlay(
                                        record = rec,
                                        isPlaying = isCurrentZen && uiState.isPlaying,
                                        playbackProgress = if (isCurrentZen) uiState.playbackProgress else 0f,
                                        currentPositionMs = if (isCurrentZen) uiState.currentPositionMs else 0L,
                                        spectrumBands = uiState.spectrumBands,
                                        bookmarks = uiState.activeRecordBookmarks.filter { it.recordId == rec.id },
                                        canSkipPrevious = canPrev,
                                        canSkipNext = canNext,
                                        onTogglePlay = { viewModel.togglePlayRecord(rec) },
                                        onSeek = { frac ->
                                            if (isCurrentZen) viewModel.seekPlayback(frac)
                                            else viewModel.togglePlayRecord(rec)
                                        },
                                        onSkip = { delta -> viewModel.skipPlayback(delta) },
                                        onSkipPrevious = { viewModel.skipToPrevious() },
                                        onSkipNext = { viewModel.skipToNext() },
                                        onSelectDeckStyle = { deck ->
                                            viewModel.updateCustomization { it.copy(zenDeckStyle = deck) }
                                        },
                                        onOpenAmbientSoundscapes = { viewModel.setAmbientSheetVisible(true) },
                                        onDismiss = { showZenPlayer = false }
                                    )
                                }
                            }

                            if (showCommandPalette) {
                                com.example.ui.components.StudioCommandPaletteSheet(
                                    records = libraryRecords,
                                    playlists = playlists,
                                    simpleMode = uiState.customizationConfig.simpleMode,
                                    isGridView = uiState.customizationConfig.libraryViewMode == com.example.domain.LibraryViewMode.GRID,
                                    onDismiss = { showCommandPalette = false },
                                    onExecuteAction = { key ->
                                        when (key) {
                                            com.example.domain.SpotlightIndex.ACTION_RECORD_VOICE -> openRecorderWithPermissionCheck()
                                            com.example.domain.SpotlightIndex.ACTION_VOICEOVER_DUCK -> viewModel.setVoiceoverDuckSheetVisible(true)
                                            com.example.domain.SpotlightIndex.ACTION_MULTI_TRACK_MIXER -> viewModel.setMultiTrackMixerSheetVisible(true)
                                            com.example.domain.SpotlightIndex.ACTION_SAMPLE_CLIP -> viewModel.loadSampleVideo()
                                            com.example.domain.SpotlightIndex.ACTION_OPEN_OPTIONS -> viewModel.setOptionsSheetVisible(true)
                                            com.example.domain.SpotlightIndex.ACTION_OPEN_EQUALIZER -> viewModel.setEqualizerSheetVisible(true)
                                            com.example.domain.SpotlightIndex.ACTION_TOGGLE_SIMPLE_MODE ->
                                                viewModel.updateCustomization { it.copy(simpleMode = !it.simpleMode) }
                                            com.example.domain.SpotlightIndex.ACTION_TOGGLE_LIBRARY_VIEW ->
                                                viewModel.updateCustomization {
                                                    it.copy(
                                                        libraryViewMode = if (it.libraryViewMode == com.example.domain.LibraryViewMode.GRID) {
                                                            com.example.domain.LibraryViewMode.LIST
                                                        } else com.example.domain.LibraryViewMode.GRID
                                                    )
                                                }
                                            com.example.domain.SpotlightIndex.ACTION_OPEN_LIBRARY -> viewModel.setActiveTab(Tab.LIBRARY)
                                            com.example.domain.SpotlightIndex.ACTION_OPEN_SETTINGS -> viewModel.setActiveTab(Tab.SETTINGS)
                                            com.example.domain.SpotlightIndex.ACTION_OPEN_SOUNDSCAPE -> viewModel.setAmbientSheetVisible(true)
                                            com.example.domain.SpotlightIndex.ACTION_OPEN_TONE_TUNER -> viewModel.setToneTunerSheetVisible(true)
                                            com.example.domain.SpotlightIndex.ACTION_OPEN_CROSSFADE_DECK -> viewModel.setCrossfadeDeckSheetVisible(true)
                                        }
                                    },
                                    onSelectTrack = { rec -> viewModel.openDetailRecord(rec) },
                                    onSelectPlaylist = { pl ->
                                        viewModel.playTracks(pl.tracks, false)
                                        viewModel.setActiveTab(Tab.LIBRARY)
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
