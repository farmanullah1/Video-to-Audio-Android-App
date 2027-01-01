package com.example.ui

import android.app.Application
import android.content.Intent
import android.net.Uri
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.AiAudioAssistant
import com.example.ai.AiTrackInsights
import com.example.ai.CoverArtStyle
import com.example.data.AppDatabase
import com.example.data.AudioEntity
import com.example.data.AudioRepository
import com.example.data.BookmarkEntity
import com.example.data.CaptureWorkflowMode
import com.example.data.CoverArtManager
import com.example.data.CoverHistoryEntry
import com.example.data.ErrorLogEntity
import com.example.data.OutputRepository
import com.example.data.PlaylistEntity
import com.example.data.PlaylistWithTracks
import com.example.data.SettingsRepository
import com.example.data.ShareWorkflowMode
import com.example.diagnostics.ErrorExportFormat
import com.example.diagnostics.ErrorLogExporter
import com.example.diagnostics.ErrorLogManager
import com.example.diagnostics.ErrorSeverity
import com.example.diagnostics.ErrorStatus
import com.example.domain.AudiogramBrandTemplate
import com.example.domain.CustomEqPreset
import com.example.domain.CustomStudioPreset
import com.example.domain.ExportFolderSanitizer
import com.example.domain.MediaProbe
import com.example.domain.OutputFormat
import com.example.domain.Preset
import com.example.domain.StartupTabMode
import com.example.domain.StorageStats
import com.example.domain.StudioCustomizationConfig
import com.example.dsp.AudioRecorderController
import com.example.dsp.ChapterMarker
import com.example.dsp.EqFilterType
import com.example.dsp.EqualizerState
import com.example.dsp.FftCalibration
import com.example.dsp.PlaybackSpectrumFeed
import com.example.dsp.RecorderState
import com.example.engine.CapabilityProber
import com.example.engine.EngineRouter
import com.example.export.AudioTagger
import com.example.export.AudiogramAspect
import com.example.export.AudiogramStyleConfig
import com.example.export.LocalWifiServer
import com.example.naming.NamingEngine
import com.example.service.AudioExtractionService
import com.example.ui.components.RecorderPostAction
import com.example.ui.components.Tab
import com.example.ui.controllers.AiController
import com.example.ui.controllers.ConversionController
import com.example.ui.controllers.CustomPresetDelegate
import com.example.ui.controllers.ExportController
import com.example.ui.controllers.LibraryAndBookmarkDelegate
import com.example.ui.controllers.PlaybackController
import com.example.ui.controllers.PlaylistAndDiagnosticsDelegate
import com.example.ui.controllers.RecorderDelegate
import com.example.ui.controllers.SettingsAndPrefsDelegate
import com.example.ui.convert.GlobalConversionOptions
import com.example.ui.convert.ItemCustomSettings
import com.example.ui.convert.MergeCandidateItem
import com.example.ui.library.LibraryComputedStats
import com.example.ui.theme.AppearanceMode
import com.example.ui.theme.StudioAccentPalette
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

class ExtractionViewModel(application: Application) : AndroidViewModel(application) {

    private val db = AppDatabase.getInstance(application)
    val audioRepository = AudioRepository(application, db.audioRecordDao())
    val settingsRepository = SettingsRepository(application)
    val diagnosticsRepository = ErrorLogManager.getRepository(application)
    val outputRepository = OutputRepository(application)
    val engineRouter = EngineRouter()
    private val wifiServer = LocalWifiServer(application)
    private val aiAssistant = AiAudioAssistant()

    val libraryRecords: StateFlow<List<AudioEntity>> = audioRepository.allRecords
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    val playlistsWithTracks: StateFlow<List<PlaylistWithTracks>> = audioRepository.playlistsWithTracks
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    val allBookmarks: StateFlow<List<BookmarkEntity>> = audioRepository.allBookmarks
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    val libraryStats: StateFlow<LibraryComputedStats> = combine(libraryRecords, playlistsWithTracks) { records, playlists ->
        LibraryComputedStats.compute(records, playlists)
    }
        .flowOn(Dispatchers.Default)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = LibraryComputedStats()
        )

    val errorLogs: StateFlow<List<ErrorLogEntity>> = diagnosticsRepository.allLogs
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    val openErrorCount: StateFlow<Int> = diagnosticsRepository.openCount
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = 0
        )

    private val _uiState = MutableStateFlow(StudioUiState())
    val uiState: StateFlow<StudioUiState> = _uiState.asStateFlow()

    private val recorderController = AudioRecorderController()
    private var bookmarksJob: Job? = null
    private var hasUserEditedGlobalOptions = false
    private var pendingUndo: UndoSnapshot? = null
    private var nextToastId = 1L
    private var hasAppliedStartupTab = false
    private val cleanupScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val playbackController = PlaybackController(
        application = application,
        scope = viewModelScope,
        uiState = _uiState,
        libraryRecords = libraryRecords,
        audioRepository = audioRepository,
        settingsRepository = settingsRepository,
        emitToast = ::emitToast
    )

    private val exportController = ExportController(
        application = application,
        scope = viewModelScope,
        uiState = _uiState,
        libraryRecords = libraryRecords,
        db = db,
        audioRepository = audioRepository,
        settingsRepository = settingsRepository,
        outputRepository = outputRepository,
        engineRouter = engineRouter,
        wifiServer = wifiServer,
        resolveIsDarkTheme = playbackController::resolveIsDarkTheme,
        refreshStorageStats = ::refreshStorageStats,
        refreshDynamicArtworkAccent = playbackController::refreshDynamicArtworkAccent,
        syncPlaybackNotification = playbackController::syncPlaybackNotification,
        emitToast = ::emitToast
    )

    private val aiController = AiController(
        application = application,
        scope = viewModelScope,
        uiState = _uiState,
        db = db,
        audioRepository = audioRepository,
        aiAssistant = aiAssistant,
        applyPersistedCoverArt = exportController::applyPersistedCoverArt,
        updateMetadata = exportController::updateMetadata,
        emitToast = ::emitToast
    )

    private val conversionController = ConversionController(
        application = application,
        scope = viewModelScope,
        uiState = _uiState,
        libraryRecords = libraryRecords,
        audioRepository = audioRepository,
        outputRepository = outputRepository,
        engineRouter = engineRouter,
        readCoverBytes = exportController::readCoverBytes,
        stopPlayback = { playbackController.stopPlayback() },
        refreshStorageStats = ::refreshStorageStats,
        openDetailRecord = ::openDetailRecord,
        requestConfirmation = ::requestConfirmation,
        enqueueBatchAiEnrichment = aiController::enqueueBatchAiEnrichment,
        emitToast = ::emitToast
    )

    private val recorderDelegate = RecorderDelegate(
        application = application,
        scope = viewModelScope,
        uiState = _uiState,
        recorderController = recorderController,
        audioRepository = audioRepository,
        outputRepository = outputRepository,
        pausePlaybackIfPlaying = { playbackController.pausePlayback() },
        refreshStorageStats = ::refreshStorageStats,
        openDetailRecord = ::openDetailRecord,
        masterCleanPodcast = { exportController.masterCleanPodcast(it) },
        openMixerSheet = { preload -> setMultiTrackMixerSheetVisible(true, preload) },
        emitToast = ::emitToast
    )

    private val playlistAndDiagnosticsDelegate = PlaylistAndDiagnosticsDelegate(
        application = application,
        scope = viewModelScope,
        uiState = _uiState,
        audioRepository = audioRepository,
        settingsRepository = settingsRepository,
        diagnosticsRepository = diagnosticsRepository,
        emitToast = ::emitToast
    )

    private val settingsAndPrefsDelegate = SettingsAndPrefsDelegate(
        scope = viewModelScope,
        uiState = _uiState,
        settingsRepository = settingsRepository,
        refreshDynamicArtworkAccent = playbackController::refreshDynamicArtworkAccent,
        updateEqualizerState = playbackController::updateEqualizerState,
        emitToast = ::emitToast
    )

    private val libraryDelegate = LibraryAndBookmarkDelegate(
        application = application,
        scope = viewModelScope,
        uiState = _uiState,
        libraryRecords = libraryRecords,
        audioRepository = audioRepository,
        settingsRepository = settingsRepository,
        refreshStorageStats = ::refreshStorageStats,
        stopPlayback = { stopPlayback() },
        replacePendingUndo = ::replacePendingUndo,
        emitToast = ::emitToast
    )

    private val customPresetDelegate = CustomPresetDelegate(
        scope = viewModelScope,
        uiState = _uiState,
        settingsRepository = settingsRepository,
        onUserEditedGlobalOptions = { hasUserEditedGlobalOptions = true },
        updateEqualizerState = playbackController::updateEqualizerState
    )

    init {
        collectSettingsAndLibraryFlows()
        playbackController.bindPlaybackBridge()
    }

    private fun collectSettingsAndLibraryFlows() {
        viewModelScope.launch {
            recorderController.state.collect { rs ->
                _uiState.update { it.copy(recorderState = rs) }
            }
        }
        viewModelScope.launch {
            settingsRepository.appearance.collect { mode ->
                _uiState.update { it.copy(appearanceMode = mode) }
                playbackController.refreshDynamicArtworkAccent()
            }
        }
        viewModelScope.launch {
            settingsRepository.accentPalette.collect { palette ->
                _uiState.update { it.copy(accentPalette = palette) }
            }
        }
        viewModelScope.launch {
            settingsRepository.dynamicArtworkTint.collect { enabled ->
                _uiState.update { it.copy(dynamicArtworkTint = enabled) }
                playbackController.refreshDynamicArtworkAccent()
            }
        }
        viewModelScope.launch {
            settingsRepository.customizationConfig.collect { cfg ->
                _uiState.update { state ->
                    val resolvedTab = if (!hasAppliedStartupTab) {
                        hasAppliedStartupTab = true
                        if (state.activeTab == Tab.CONVERT && !state.pendingOpenRecorderShortcut && state.selectedDetailRecord == null) {
                            when (cfg.startupTabMode) {
                                StartupTabMode.CONVERT -> Tab.CONVERT
                                StartupTabMode.LIBRARY -> Tab.LIBRARY
                                StartupTabMode.LAST_USED -> Tab.entries.firstOrNull { it.name == cfg.lastActiveTab } ?: Tab.CONVERT
                            }
                        } else state.activeTab
                    } else state.activeTab
                    state.copy(customizationConfig = cfg, activeTab = resolvedTab)
                }
            }
        }
        viewModelScope.launch {
            settingsRepository.audiogramTemplates.collect { list ->
                _uiState.update { it.copy(audiogramTemplates = list) }
            }
        }
        viewModelScope.launch {
            settingsRepository.customEqPresets.collect { list ->
                _uiState.update { it.copy(customEqPresets = list) }
            }
        }
        viewModelScope.launch {
            settingsRepository.workspaceProfiles.collect { list ->
                _uiState.update { it.copy(workspaceProfiles = list) }
            }
        }
        viewModelScope.launch {
            settingsRepository.onboardingDismissed.collect { dismissed ->
                _uiState.update { it.copy(onboardingDismissed = dismissed) }
            }
        }
        viewModelScope.launch {
            settingsRepository.lastCloudSyncMs.collect { ts ->
                _uiState.update { it.copy(lastCloudSyncMs = ts) }
            }
        }
        viewModelScope.launch {
            settingsRepository.migrateReducePreferencesIfNeeded()
        }
        viewModelScope.launch {
            settingsRepository.reduceTransparency.collect { rt ->
                _uiState.update { it.copy(reduceTransparency = rt) }
            }
        }
        viewModelScope.launch {
            settingsRepository.reduceMotion.collect { rm ->
                _uiState.update { it.copy(reduceMotion = rm) }
            }
        }
        viewModelScope.launch {
            settingsRepository.namingTemplate.collect { tmpl ->
                _uiState.update { state ->
                    state.copy(
                        namingTemplate = tmpl,
                        globalOptions = state.globalOptions.copy(namingTemplate = tmpl)
                    )
                }
            }
        }
        viewModelScope.launch {
            settingsRepository.defaultPreset.collect { pName ->
                val p = runCatching { Preset.valueOf(pName) }.getOrDefault(Preset.MUSIC)
                _uiState.update { state ->
                    state.copy(
                        defaultPreset = p,
                        globalOptions = if (!hasUserEditedGlobalOptions) {
                            state.globalOptions.copy(preset = p)
                        } else state.globalOptions
                    )
                }
            }
        }
        viewModelScope.launch {
            settingsRepository.defaultFormat.collect { fmt ->
                _uiState.update { state ->
                    state.copy(
                        defaultFormat = fmt,
                        globalOptions = if (!hasUserEditedGlobalOptions) {
                            state.globalOptions.copy(format = fmt)
                        } else state.globalOptions
                    )
                }
            }
        }
        viewModelScope.launch {
            settingsRepository.equalizerState.collect { eq ->
                playbackController.onEqualizerStateCollected(eq)
            }
        }
        viewModelScope.launch {
            settingsRepository.fftCalibration.collect { cal ->
                playbackController.onFftCalibrationCollected(cal)
            }
        }
        viewModelScope.launch {
            settingsRepository.clarityDynamics.collect { clarity ->
                _uiState.update { it.copy(clarityDynamics = clarity) }
            }
        }
        viewModelScope.launch {
            settingsRepository.gainEnvelopes.collect { envelopes ->
                _uiState.update { it.copy(gainEnvelopes = envelopes) }
            }
        }
        viewModelScope.launch {
            settingsRepository.trackPositionsMs.collect { positions ->
                _uiState.update { it.copy(trackPositionsMs = positions) }
            }
        }
        viewModelScope.launch {
            settingsRepository.chapterTitlesByTrack.collect { titles ->
                _uiState.update { it.copy(chapterTitlesByTrack = titles) }
            }
        }
        viewModelScope.launch {
            settingsRepository.spatialReverb.collect { sr ->
                _uiState.update { it.copy(spatialReverb = sr) }
            }
        }
        viewModelScope.launch {
            settingsRepository.customSmartRules.collect { rules ->
                _uiState.update { it.copy(customSmartRules = rules) }
            }
        }
        viewModelScope.launch {
            settingsRepository.savedPhraseLoops.collect { loops ->
                _uiState.update { it.copy(savedPhraseLoops = loops) }
            }
        }
        viewModelScope.launch {
            settingsRepository.exportHistory.collect { history ->
                _uiState.update { it.copy(exportHistory = history) }
            }
        }
        viewModelScope.launch {
            settingsRepository.pinnedTools.collect { pins ->
                _uiState.update { it.copy(pinnedTools = pins) }
            }
        }
        // Automatically fade down and silence ambient soundscape as sleep timer ends
        viewModelScope.launch {
            _uiState
                .map { Triple(it.ambientSoundscape, it.ambientMixLevel, it.sleepTimerRemainingSeconds) }
                .distinctUntilChanged()
                .collect { (active, mixLevel, rem) ->
                    if (active != com.example.domain.AmbientSoundscape.OFF) {
                        val fade = when {
                            rem == null -> 1f
                            rem <= 0L -> 0f
                            rem <= 15L -> (rem.toFloat() / 15f).coerceIn(0f, 1f)
                            else -> 1f
                        }
                        if (fade <= 0f) {
                            com.example.dsp.AmbientSoundscapePlayer.stop()
                        } else {
                            com.example.dsp.AmbientSoundscapePlayer.update(active, mixLevel * fade)
                        }
                    }
                }
        }
        viewModelScope.launch {
            settingsRepository.trackNotes.collect { notes ->
                _uiState.update { it.copy(trackNotes = notes) }
            }
        }
        viewModelScope.launch {
            settingsRepository.trackVersionTags.collect { tags ->
                _uiState.update { it.copy(trackVersionTags = tags) }
            }
        }
        viewModelScope.launch {
            settingsRepository.customPresets.collect { list ->
                _uiState.update { it.copy(customPresets = list) }
            }
        }
        viewModelScope.launch {
            settingsRepository.isShuffleEnabled.collect { shuffle ->
                _uiState.update { it.copy(isShuffleEnabled = shuffle) }
            }
        }
        viewModelScope.launch {
            settingsRepository.repeatMode.collect { repeat ->
                _uiState.update { it.copy(repeatMode = repeat) }
            }
        }
        viewModelScope.launch {
            settingsRepository.autoPlayNext.collect { auto ->
                _uiState.update { it.copy(autoPlayNext = auto) }
            }
        }
        viewModelScope.launch {
            settingsRepository.scrubAuditionEnabled.collect { enabled ->
                _uiState.update { it.copy(scrubAuditionEnabled = enabled) }
            }
        }
        viewModelScope.launch {
            settingsRepository.captureWorkflowMode.collect { mode ->
                _uiState.update { it.copy(captureWorkflowMode = mode) }
            }
        }
        viewModelScope.launch {
            settingsRepository.shareWorkflowMode.collect { mode ->
                _uiState.update { it.copy(shareWorkflowMode = mode) }
            }
        }
        viewModelScope.launch {
            settingsRepository.diagnosticsNonFatalEnabled.collect { enabled ->
                ErrorLogManager.setNonFatalCaptureEnabled(enabled)
                _uiState.update { it.copy(diagnosticsNonFatalEnabled = enabled) }
            }
        }
        viewModelScope.launch {
            settingsRepository.lastPlayedTrackId.collect { trackId ->
                playbackController.onLastPlayedTrackIdChanged(trackId)
            }
        }
        viewModelScope.launch {
            libraryRecords.collect { records ->
                refreshStorageStats(records.size)
                playbackController.onLibraryRecordsChanged(records)
            }
        }
    }

    fun showToast(message: String) {
        emitToast(message)
    }

    private fun emitToast(message: String, canUndo: Boolean = false) {
        val id = nextToastId++
        _uiState.update {
            it.copy(
                toastMessage = message,
                toastCanUndo = canUndo,
                toastId = id
            )
        }
    }

    private fun replacePendingUndo(next: UndoSnapshot?) {
        val prev = pendingUndo
        pendingUndo = next
        if (prev is UndoSnapshot.TrackDeletion) {
            cleanupScope.launch {
                runCatching { audioRepository.deleteRecordFiles(prev.record) }
            }
        }
    }

    fun refreshStorageStats(trackCount: Int = libraryRecords.value.size) {
        viewModelScope.launch(Dispatchers.IO) {
            val stats = outputRepository.getStorageStats(trackCount)
            _uiState.update { it.copy(storageStats = stats) }
        }
    }

    fun setActiveTab(tab: Tab) {
        hasAppliedStartupTab = true
        _uiState.update { it.copy(activeTab = tab) }
        viewModelScope.launch {
            settingsRepository.setLastActiveTab(tab.name)
        }
        val screenLabel = when (tab) {
            Tab.CONVERT -> "Convert"
            Tab.LIBRARY -> "Library"
            Tab.SETTINGS -> "Settings"
        }
        ErrorLogManager.setCurrentScreen(screenLabel)
        ErrorLogManager.recordBreadcrumb(screenLabel, "Switched to $screenLabel tab")
        if (tab == Tab.SETTINGS) {
            refreshStorageStats()
        }
    }

    fun openDetailRecord(record: AudioEntity?) {
        if (_uiState.value.trimPreviewActive && record?.id != _uiState.value.selectedDetailRecord?.id) {
            playbackController.stopTrimPreview()
        }
        if (record != null) {
            ErrorLogManager.setCurrentScreen("TrackDetail")
            ErrorLogManager.recordBreadcrumb("TrackDetail", "Opened track detail (${record.format.uppercase()})")
        } else {
            ErrorLogManager.setCurrentScreen("Library")
        }
        _uiState.update {
            it.copy(
                selectedDetailRecord = record,
                aiErrorMessage = null,
                aiCoverErrorMessage = null,
                activeCoverHistory = emptyList()
            )
        }
        playbackController.applyTrackPrefsOnOpen(record)
        observeBookmarksFor(record?.id)
        if (record != null) {
            val targetId = record.id
            viewModelScope.launch {
                val history = withContext(Dispatchers.IO) {
                    CoverArtManager.listCoverHistory(getApplication(), targetId)
                }
                _uiState.update { state ->
                    if (state.selectedDetailRecord?.id == targetId) {
                        state.copy(activeCoverHistory = history)
                    } else state
                }
            }
        }
        playbackController.refreshDynamicArtworkAccent()
    }

    private fun observeBookmarksFor(recordId: Long?) {
        bookmarksJob?.cancel()
        if (recordId == null || recordId <= 0L) {
            _uiState.update { it.copy(activeRecordBookmarks = emptyList()) }
            return
        }
        bookmarksJob = viewModelScope.launch {
            audioRepository.observeBookmarks(recordId).collect { list ->
                _uiState.update { it.copy(activeRecordBookmarks = list) }
            }
        }
    }

    fun addBookmarkAtCurrentPosition(record: AudioEntity, customLabel: String = "") {
        val state = _uiState.value
        val posMs = if (state.currentlyPlayingRecord?.id == record.id) {
            state.currentPositionMs.coerceIn(0L, record.durationMs.coerceAtLeast(0L))
        } else {
            0L
        }
        viewModelScope.launch {
            val label = customLabel.trim().ifEmpty { "Pin @ ${AudioRepository.formatDuration(posMs)}" }
            audioRepository.addBookmark(record.id, posMs, label)
            emitToast("Bookmark added @ ${AudioRepository.formatDuration(posMs)}")
        }
    }

    fun deleteBookmark(bookmarkId: Long) {
        viewModelScope.launch {
            audioRepository.deleteBookmark(bookmarkId)
            emitToast("Bookmark removed.")
        }
    }

    // Settings & Preferences (delegated to SettingsAndPrefsDelegate)
    fun setAppearanceMode(mode: AppearanceMode) = settingsAndPrefsDelegate.setAppearanceMode(mode)
    fun setReduceTransparency(enabled: Boolean) = settingsAndPrefsDelegate.setReduceTransparency(enabled)
    fun setReduceMotion(enabled: Boolean) = settingsAndPrefsDelegate.setReduceMotion(enabled)
    fun setAccentPalette(palette: StudioAccentPalette) = settingsAndPrefsDelegate.setAccentPalette(palette)
    fun setDynamicArtworkTint(enabled: Boolean) = settingsAndPrefsDelegate.setDynamicArtworkTint(enabled)
    fun updateCustomization(transform: (StudioCustomizationConfig) -> StudioCustomizationConfig) =
        settingsAndPrefsDelegate.updateCustomization(transform)
    fun setCustomAccentHex(argb: Long?) = settingsAndPrefsDelegate.setCustomAccentHex(argb)
    fun setSecondaryAccentHex(argb: Long?) = settingsAndPrefsDelegate.setSecondaryAccentHex(argb)
    fun resetCustomizationSection(section: com.example.domain.CustomizationSection) =
        settingsAndPrefsDelegate.resetCustomizationSection(section)
    fun resetAllCustomizations() = settingsAndPrefsDelegate.resetAllCustomizations()
    fun applyWorkspaceProfile(profile: com.example.domain.WorkspaceProfile) =
        settingsAndPrefsDelegate.applyWorkspaceProfile(profile)
    fun saveWorkspaceProfile(name: String, description: String = "Custom workspace setup") =
        settingsAndPrefsDelegate.saveWorkspaceProfile(name, description)
    fun renameWorkspaceProfile(id: String, newName: String) =
        settingsAndPrefsDelegate.renameWorkspaceProfile(id, newName)
    fun duplicateWorkspaceProfile(profile: com.example.domain.WorkspaceProfile) =
        settingsAndPrefsDelegate.duplicateWorkspaceProfile(profile)
    fun deleteWorkspaceProfile(id: String) = settingsAndPrefsDelegate.deleteWorkspaceProfile(id)
    fun importCustomizationJson(rawJson: String) =
        settingsAndPrefsDelegate.importCustomizationJson(rawJson)
    fun saveExportFolderTemplates(musicTemplate: String, moviesTemplate: String) =
        settingsAndPrefsDelegate.saveExportFolderTemplates(musicTemplate, moviesTemplate)
    fun saveShowNotesTemplate(template: String) = settingsAndPrefsDelegate.saveShowNotesTemplate(template)
    fun saveAudiogramBrandTemplate(
        name: String,
        aspect: AudiogramAspect,
        includeCaptions: Boolean,
        styleConfig: AudiogramStyleConfig
    ) = settingsAndPrefsDelegate.saveAudiogramBrandTemplate(name, aspect, includeCaptions, styleConfig)
    fun deleteAudiogramBrandTemplate(id: String) = settingsAndPrefsDelegate.deleteAudiogramBrandTemplate(id)
    fun saveCustomEqPreset(name: String, state: EqualizerState = _uiState.value.equalizerState) =
        settingsAndPrefsDelegate.saveCustomEqPreset(name, state)
    fun deleteCustomEqPreset(id: String) = settingsAndPrefsDelegate.deleteCustomEqPreset(id)
    fun applyCustomEqPreset(preset: CustomEqPreset) = settingsAndPrefsDelegate.applyCustomEqPreset(preset)
    fun dismissOnboarding() = settingsAndPrefsDelegate.dismissOnboarding()
    fun requestOpenRecorderFromShortcut() = settingsAndPrefsDelegate.requestOpenRecorderFromShortcut()
    fun consumeOpenRecorderShortcut() = settingsAndPrefsDelegate.consumeOpenRecorderShortcut()
    fun requestWidgetPlaybackAction(advanceNext: Boolean) =
        playbackController.requestWidgetPlaybackAction(advanceNext)
    fun requestWidgetPreviousAction() =
        playbackController.requestWidgetPreviousAction()
    fun setDefaultPreset(preset: Preset) = settingsAndPrefsDelegate.setDefaultPreset(preset)
    fun setDefaultFormat(format: OutputFormat) = settingsAndPrefsDelegate.setDefaultFormat(format)
    fun setNamingTemplate(template: String) = settingsAndPrefsDelegate.setNamingTemplate(template)
    fun setCaptureWorkflowMode(mode: CaptureWorkflowMode) = settingsAndPrefsDelegate.setCaptureWorkflowMode(mode)
    fun setShareWorkflowMode(mode: ShareWorkflowMode) = settingsAndPrefsDelegate.setShareWorkflowMode(mode)

    fun setMasteringCompress(enabled: Boolean) = playbackController.setMasteringCompress(enabled)
    fun setMasteringVocalRemover(enabled: Boolean) = playbackController.setMasteringVocalRemover(enabled)

    // In-App Audio Recorder & Share-Sheet Workflow Routing (delegated to RecorderDelegate)
    fun setRecorderSheetVisible(visible: Boolean) = recorderDelegate.setRecorderSheetVisible(visible)
    fun startRecording() = recorderDelegate.startRecording()
    fun togglePauseRecording() = recorderDelegate.togglePauseRecording()
    fun dropRecordingMarker() = recorderDelegate.dropMarker()
    fun setRecorderInputGainDb(db: Float) = recorderController.setInputGainDb(db)
    fun cancelRecording() = recorderDelegate.cancelRecording()
    fun stopAndSaveRecording(
        titleInput: String,
        targetFormat: OutputFormat,
        postAction: RecorderPostAction = RecorderPostAction.SAVE
    ) = recorderDelegate.stopAndSaveRecording(titleInput, targetFormat, postAction)

    fun setChapterTitleForTrack(recordId: Long, markerMs: Long, title: String) {
        viewModelScope.launch {
            settingsRepository.setChapterTitleForTrack(recordId, markerMs, title)
        }
    }

    fun dismissLastConvertedLoudness() {
        _uiState.update { it.copy(lastConvertedLoudness = null, lastConvertedTitle = null) }
    }

    fun handleSharedMedia(uris: List<Uri>, mimeType: String) =
        conversionController.handleSharedMedia(uris, mimeType)

    fun dismissWorkflowPrompt() {
        _uiState.update { it.copy(pendingWorkflowPrompt = null) }
    }

    fun resolvePendingWorkflow(resolution: WorkflowResolution) =
        conversionController.resolvePendingWorkflow(resolution)

    fun requestConfirmation(action: ConfirmationAction) {
        _uiState.update { it.copy(pendingConfirmation = action) }
    }

    fun dismissConfirmation() {
        _uiState.update { it.copy(pendingConfirmation = null) }
    }

    fun confirmPendingAction() {
        val action = _uiState.value.pendingConfirmation ?: return
        _uiState.update { it.copy(pendingConfirmation = null) }
        when (action) {
            ConfirmationAction.ClearQueue -> clearQueue()
            is ConfirmationAction.DeleteRecord -> deleteRecord(action.record)
            is ConfirmationAction.BatchDelete -> batchDeleteRecords(action.ids)
            is ConfirmationAction.CleanDuplicates -> cleanDuplicateTracks()
            ConfirmationAction.ClearCache -> clearTempCache()
        }
    }

    fun requestCleanDuplicates() = conversionController.requestCleanDuplicates()
    fun cleanDuplicateTracks() = conversionController.cleanDuplicateTracks()

    fun clearTempCache() {
        outputRepository.clearTempFiles()
        refreshStorageStats()
        _uiState.update { it.copy(toastMessage = "Temporary audio cache cleared.") }
    }

    // Queue & Conversion Delegation
    fun loadSampleVideo() = conversionController.loadSampleVideo()
    fun addVideos(uris: List<Uri>) = conversionController.addVideos(uris)

    fun removeProbe(probe: MediaProbe) {
        val key = probe.uri.toString()
        val stateBefore = _uiState.value
        val index = stateBefore.probes.indexOfFirst { it.uri == probe.uri }
        if (index < 0) return

        replacePendingUndo(
            UndoSnapshot.QueueRemoval(
                probe = probe,
                customSettings = stateBefore.customSettings[key],
                error = stateBefore.conversionErrors[key],
                index = index
            )
        )
        val toastId = nextToastId++
        _uiState.update { state ->
            val updatedErrors = state.conversionErrors - key
            val updatedCustom = state.customSettings - key
            state.copy(
                probes = state.probes.filterNot { it.uri == probe.uri },
                conversionErrors = updatedErrors,
                customSettings = updatedCustom,
                errorBanner = if (updatedErrors.isEmpty()) null else state.errorBanner,
                toastMessage = "Removed \"${probe.displayName}\"",
                toastCanUndo = true,
                toastId = toastId
            )
        }
    }

    fun undoLastAction() {
        val snap = pendingUndo ?: return
        pendingUndo = null
        when (snap) {
            is UndoSnapshot.QueueRemoval -> {
                val key = snap.probe.uri.toString()
                val toastId = nextToastId++
                _uiState.update { state ->
                    val current = state.probes.toMutableList()
                    if (current.none { it.uri == snap.probe.uri }) {
                        val insertAt = snap.index.coerceIn(0, current.size)
                        current.add(insertAt, snap.probe)
                    }
                    val nextCustom = state.customSettings.toMutableMap().apply {
                        if (snap.customSettings != null) put(key, snap.customSettings)
                    }
                    val nextErr = state.conversionErrors.toMutableMap().apply {
                        if (snap.error != null) put(key, snap.error)
                    }
                    state.copy(
                        probes = current,
                        customSettings = nextCustom,
                        conversionErrors = nextErr,
                        toastMessage = "Restored \"${snap.probe.displayName}\"",
                        toastCanUndo = false,
                        toastId = toastId
                    )
                }
            }
            is UndoSnapshot.TrackDeletion -> {
                viewModelScope.launch {
                    audioRepository.insertRecord(snap.record)
                    refreshStorageStats()
                    emitToast("Restored \"${snap.record.title}\"")
                }
            }
        }
    }

    fun finalizePendingUndo() {
        val snap = pendingUndo ?: return
        pendingUndo = null
        if (snap is UndoSnapshot.TrackDeletion) {
            cleanupScope.launch {
                runCatching {
                    audioRepository.deleteRecordFiles(snap.record)
                    refreshStorageStats()
                }
            }
        }
    }

    fun removeInvalidProbes() = conversionController.removeInvalidProbes()
    fun clearQueue() = conversionController.clearQueue()

    fun dismissErrorBanner() {
        _uiState.update { it.copy(errorBanner = null) }
    }

    fun setQuickFormat(format: OutputFormat) {
        hasUserEditedGlobalOptions = true
        _uiState.update { state ->
            state.copy(globalOptions = state.globalOptions.copy(format = format))
        }
    }

    fun setOptionsSheetVisible(visible: Boolean) {
        _uiState.update { it.copy(showOptionsSheet = visible) }
    }

    fun updateGlobalOptions(options: GlobalConversionOptions) {
        hasUserEditedGlobalOptions = true
        _uiState.update { it.copy(globalOptions = options) }
    }

    fun applyCleanPodcastPreset() {
        hasUserEditedGlobalOptions = true
        val caps = CapabilityProber.probe()
        _uiState.update { state ->
            state.copy(
                globalOptions = state.globalOptions.copy(
                    preset = Preset.CLEAN_PODCAST,
                    format = if (caps.hasMp3) OutputFormat.MP3 else OutputFormat.M4A,
                    bitrateKbps = 96,
                    sampleRateHz = 44100,
                    channels = 1,
                    normalizeLoudness = true,
                    noiseReduction = true,
                    trimSilence = true
                )
            )
        }
        emitToast("Clean Podcast preset applied (Mono, Noise Gate, -16 LUFS).")
    }

    fun applyWorkflowRecipe(recipe: com.example.domain.StudioWorkflowRecipe) {
        hasUserEditedGlobalOptions = true
        val caps = CapabilityProber.probe()
        val resolvedFormat = when (recipe.format) {
            OutputFormat.MP3 -> if (caps.hasMp3) OutputFormat.MP3 else OutputFormat.M4A
            OutputFormat.FLAC -> if (caps.hasFlac) OutputFormat.FLAC else OutputFormat.WAV
            else -> recipe.format
        }
        data class RecipeAudioParams(
            val bitrateKbps: Int,
            val sampleRateHz: Int,
            val channels: Int,
            val normalizeLoudness: Boolean,
            val noiseReduction: Boolean,
            val trimSilence: Boolean
        )
        val params = when (recipe.preset) {
            Preset.CLEAN_PODCAST -> RecipeAudioParams(96, 44100, 1, normalizeLoudness = true, noiseReduction = true, trimSilence = true)
            Preset.RINGTONE -> RecipeAudioParams(128, 44100, 2, normalizeLoudness = true, noiseReduction = false, trimSilence = false)
            Preset.LOSSLESS -> RecipeAudioParams(0, 48000, 2, normalizeLoudness = false, noiseReduction = false, trimSilence = false)
            Preset.VOICE -> RecipeAudioParams(64, 44100, 1, normalizeLoudness = true, noiseReduction = true, trimSilence = false)
            else -> RecipeAudioParams(192, 44100, 2, normalizeLoudness = false, noiseReduction = false, trimSilence = false)
        }
        _uiState.update { state ->
            state.copy(
                globalOptions = state.globalOptions.copy(
                    preset = recipe.preset,
                    format = resolvedFormat,
                    bitrateKbps = params.bitrateKbps,
                    sampleRateHz = params.sampleRateHz,
                    channels = params.channels,
                    normalizeLoudness = params.normalizeLoudness,
                    noiseReduction = params.noiseReduction,
                    trimSilence = params.trimSilence
                )
            )
        }
        setNamingTemplate(recipe.namingTemplate)
        emitToast("${recipe.title} ready (${resolvedFormat.label}).")
    }

    fun savePhraseLoop(loop: com.example.domain.SavedPhraseLoop) {
        viewModelScope.launch {
            settingsRepository.savePhraseLoop(loop)
            emitToast("Saved loop \"${loop.label}\".")
        }
    }

    fun deletePhraseLoop(loopId: String) {
        viewModelScope.launch {
            settingsRepository.deletePhraseLoop(loopId)
        }
    }

    fun applyPracticeLoop(startMs: Long, endMs: Long, speed: Float) {
        val safeStart = startMs.coerceAtLeast(0L)
        val safeEnd = endMs.coerceAtLeast(safeStart + 500L)
        _uiState.update {
            it.copy(
                abLoopStartMs = safeStart,
                abLoopEndMs = safeEnd,
                isAbLoopEnabled = true
            )
        }
        setPlaybackSpeed(speed)
        val rec = _uiState.value.selectedDetailRecord ?: _uiState.value.currentlyPlayingRecord
        if (rec != null && rec.durationMs > 0L) {
            seekPlayback((safeStart.toFloat() / rec.durationMs.toFloat()).coerceIn(0f, 1f))
        }
    }

    fun appendExportHistory(entry: com.example.domain.ExportHistoryEntry) {
        viewModelScope.launch {
            settingsRepository.appendExportHistory(entry)
        }
    }

    fun clearExportHistory() {
        viewModelScope.launch {
            settingsRepository.clearExportHistory()
            emitToast("Export history cleared.")
        }
    }

    // v23 Quick Pin Bar, Ambient Soundscapes, Reference Tone Tuner, Crossfade Deck & Quote Card
    fun setPinnedTools(pins: List<com.example.domain.PinnedToolKey>) {
        viewModelScope.launch {
            settingsRepository.setPinnedTools(pins)
        }
    }

    fun setQuickPinsEditorSheetVisible(visible: Boolean) {
        _uiState.update { it.copy(showQuickPinsEditorSheet = visible) }
    }

    fun setAmbientSheetVisible(visible: Boolean) {
        _uiState.update { it.copy(showAmbientSheet = visible) }
    }

    fun setAmbientSoundscape(soundscape: com.example.domain.AmbientSoundscape) {
        _uiState.update { it.copy(ambientSoundscape = soundscape) }
        if (soundscape == com.example.domain.AmbientSoundscape.OFF) {
            com.example.dsp.AmbientSoundscapePlayer.stop()
        } else {
            com.example.dsp.AmbientSoundscapePlayer.update(soundscape, _uiState.value.ambientMixLevel)
        }
    }

    fun setAmbientMixLevel(level: Float) {
        val clamped = level.coerceIn(0f, 1f)
        _uiState.update { it.copy(ambientMixLevel = clamped) }
        val active = _uiState.value.ambientSoundscape
        if (active != com.example.domain.AmbientSoundscape.OFF) {
            com.example.dsp.AmbientSoundscapePlayer.update(active, clamped)
        }
    }

    fun setToneTunerSheetVisible(visible: Boolean) {
        _uiState.update { it.copy(showToneTunerSheet = visible) }
        if (!visible) com.example.dsp.ReferenceTonePlayer.stop()
    }

    fun setCrossfadeDeckSheetVisible(visible: Boolean) {
        _uiState.update { it.copy(showCrossfadeDeckSheet = visible) }
    }

    fun openQuoteCardSheet(record: AudioEntity) {
        _uiState.update { it.copy(quoteCardTargetRecord = record) }
    }

    fun closeQuoteCardSheet() {
        _uiState.update { it.copy(quoteCardTargetRecord = null) }
    }

    fun setReviewSheetVisible(visible: Boolean) {
        _uiState.update { it.copy(showReviewSheet = visible) }
    }

    fun openItemEdit(probe: MediaProbe) {
        _uiState.update { it.copy(editingProbe = probe) }
    }

    fun closeItemEdit() {
        _uiState.update { it.copy(editingProbe = null) }
    }

    fun saveItemSettings(probeUri: String, settings: ItemCustomSettings) {
        _uiState.update { state ->
            val updated = state.customSettings.toMutableMap()
            updated[probeUri] = settings
            state.copy(customSettings = updated, editingProbe = null)
        }
    }

    fun retryFailedConversions() = startConversion(onlyFailed = true)
    fun startConversion(onlyFailed: Boolean = false) = conversionController.startConversion(onlyFailed)
    fun cancelConversion() = conversionController.cancelConversion()
    fun openMergeSheetForQueue() = conversionController.openMergeSheetForQueue()
    fun openMergeSheetForLibrary(ids: Set<Long>) = conversionController.openMergeSheetForLibrary(ids)
    fun dismissMergeSheet() = conversionController.dismissMergeSheet()
    fun executeMerge(
        orderedItems: List<MergeCandidateItem>,
        outputTitle: String,
        format: OutputFormat,
        gapMs: Long,
        crossfadeMs: Long = 0L,
        compressDynamics: Boolean = false,
        vocalRemover: Boolean = false
    ) = conversionController.executeMerge(
        orderedItems = orderedItems,
        outputTitle = outputTitle,
        format = format,
        gapMs = gapMs,
        crossfadeMs = crossfadeMs,
        compressDynamics = compressDynamics,
        vocalRemover = vocalRemover
    )

    // Playback Delegation
    fun setEqualizerSheetVisible(visible: Boolean) = playbackController.setEqualizerSheetVisible(visible)
    fun updateEqualizerState(state: EqualizerState) = playbackController.updateEqualizerState(state)
    fun updateFftCalibration(calibration: FftCalibration) = playbackController.updateFftCalibration(calibration)
    fun updateClarityDynamics(state: com.example.dsp.ClarityDynamicsState) {
        _uiState.update { it.copy(clarityDynamics = state) }
        viewModelScope.launch { settingsRepository.setClarityDynamics(state) }
    }
    fun updateGainEnvelopeForTrack(recordId: Long, config: com.example.dsp.GainEnvelopeConfig) {
        _uiState.update { current ->
            val next = current.gainEnvelopes.toMutableMap()
            if (config.hasActiveEnvelope) next[recordId] = config else next.remove(recordId)
            current.copy(gainEnvelopes = next)
        }
        viewModelScope.launch { settingsRepository.setGainEnvelopeForTrack(recordId, config) }
    }
    fun updateSpatialReverb(state: com.example.dsp.SpatialReverbState) {
        val clamped = state.clamped()
        _uiState.update { it.copy(spatialReverb = clamped) }
        viewModelScope.launch { settingsRepository.setSpatialReverb(clamped) }
    }
    fun addCustomSmartRule(rule: com.example.data.CustomSmartRule) = libraryDelegate.addCustomSmartRule(rule)
    fun deleteCustomSmartRule(ruleId: String) = libraryDelegate.deleteCustomSmartRule(ruleId)
    fun openBatchTranscodeSheet(ids: Set<Long>) = libraryDelegate.openBatchTranscodeSheet(ids)
    fun dismissBatchTranscodeSheet() = libraryDelegate.dismissBatchTranscodeSheet()
    fun runBatchTranscode(
        targets: List<AudioEntity>,
        format: OutputFormat,
        normalizeLufs: Boolean,
        nameTemplate: String = "{title} ({format})"
    ) = exportController.runBatchTranscode(targets, format, normalizeLufs, nameTemplate)
    fun updateTrackNoteAndTag(recordId: Long, note: String, versionTag: String) =
        libraryDelegate.updateTrackNoteAndTag(recordId, note, versionTag)
    fun openTrackCompare(ids: Set<Long>) = libraryDelegate.openTrackCompare(ids)
    fun openTrackComparePair(trackA: AudioEntity, trackB: AudioEntity) =
        libraryDelegate.openTrackComparePair(trackA, trackB)
    fun dismissTrackCompare() = libraryDelegate.dismissTrackCompare()
    fun openRssDialog(feedTitle: String, episodes: List<AudioEntity>) =
        libraryDelegate.openRssDialog(feedTitle, episodes)
    fun dismissRssDialog() = libraryDelegate.dismissRssDialog()
    fun setMasteringVocalRemoverStrength(strength: Float) =
        playbackController.setMasteringVocalRemoverStrength(strength)
    fun setHumNotchPreset(preset: com.example.dsp.HumNotchPreset) =
        playbackController.setHumNotchPreset(preset)
    fun snapAbLoopToBpm(bpm: Int) = playbackController.snapAbLoopToBpm(bpm)
    fun toggleMasteringBypass() = playbackController.toggleMasteringBypass()
    fun togglePlayRecord(record: AudioEntity) = playbackController.togglePlayRecord(record)
    fun setQueueSheetVisible(visible: Boolean) = playbackController.setQueueSheetVisible(visible)
    fun playFromQueue(record: AudioEntity) = playbackController.playFromQueue(record)
    fun moveQueueItem(fromIndex: Int, toIndex: Int) = playbackController.moveQueueItem(fromIndex, toIndex)
    fun removeFromQueue(recordId: Long) = playbackController.removeFromQueue(recordId)
    fun playNext(record: AudioEntity) = playbackController.playNext(record)
    fun addToPlaybackQueue(record: AudioEntity) = playbackController.addToPlaybackQueue(record)
    fun toggleShuffle() = playbackController.toggleShuffle()
    fun cycleRepeatMode() = playbackController.cycleRepeatMode()
    fun toggleAutoPlayNext() = playbackController.toggleAutoPlayNext()
    fun setAbLoopStart() = playbackController.setAbLoopStart()
    fun setAbLoopEnd() = playbackController.setAbLoopEnd()
    fun toggleAbLoop() = playbackController.toggleAbLoop()
    fun clearAbLoop() = playbackController.clearAbLoop()
    fun toggleTrimPreview(record: AudioEntity, startMs: Long, endMs: Long) =
        playbackController.toggleTrimPreview(record, startMs, endMs)
    fun stopTrimPreview() = playbackController.stopTrimPreview()
    fun skipToNext() = playbackController.skipToNext()
    fun skipToPrevious() = playbackController.skipToPrevious()
    fun seekPlayback(fraction: Float) = playbackController.seekPlayback(fraction)
    fun skipPlayback(deltaMs: Long) = playbackController.skipPlayback(deltaMs)
    fun setPlaybackSpeed(speed: Float) = playbackController.setPlaybackSpeed(speed)
    fun setPlaybackPitch(pitch: Float) = playbackController.setPlaybackPitch(pitch)
    fun stopPlayback(clearTrimPreview: Boolean = true) = playbackController.stopPlayback(clearTrimPreview)
    fun setSleepTimerDialogVisible(visible: Boolean) = playbackController.setSleepTimerDialogVisible(visible)
    fun startSleepTimer(minutes: Int) = playbackController.startSleepTimer(minutes)
    fun cancelSleepTimer() = playbackController.cancelSleepTimer()
    fun moveConvertQueueItem(fromIndex: Int, toIndex: Int) = conversionController.moveQueueItem(fromIndex, toIndex)
    fun bumpLibrarySearchFocus() {
        _uiState.update { it.copy(activeTab = Tab.LIBRARY, searchFocusSignal = it.searchFocusSignal + 1) }
    }
    fun setScrubAuditionEnabled(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepository.setScrubAuditionEnabled(enabled)
            _uiState.update { it.copy(scrubAuditionEnabled = enabled) }
        }
    }
    fun scrubAudition(fraction: Float) = playbackController.scrubAudition(fraction)
    fun endScrubAudition() = playbackController.endScrubAudition()
    fun playTracks(tracks: List<AudioEntity>, shuffle: Boolean) = playbackController.playTracks(tracks, shuffle)
    fun batchCleanPodcast(ids: Set<Long>) =
        exportController.batchMasterCleanPodcast(libraryRecords.value.filter { it.id in ids })
    fun openBatchSplitSheet(ids: Set<Long>) {
        val targets = libraryRecords.value.filter { it.id in ids }
        if (targets.isNotEmpty()) {
            _uiState.update { it.copy(batchSplitTargets = targets) }
        }
    }
    fun dismissBatchSplitSheet() {
        _uiState.update { it.copy(batchSplitTargets = null) }
    }
    fun batchSilenceSplit(targets: List<AudioEntity>, thresholdDb: Double, minSilenceMs: Long) =
        exportController.batchSilenceSplit(targets, thresholdDb, minSilenceMs)
    fun playPlaylist(playlistWithTracks: PlaylistWithTracks) = playbackController.playPlaylist(playlistWithTracks)

    fun openRecordAtTimestamp(record: AudioEntity, timestampMs: Long?) {
        openDetailRecord(record)
        _uiState.update { it.copy(activeTab = Tab.LIBRARY) }
        if (timestampMs != null && timestampMs >= 0L && record.durationMs > 0L) {
            val fraction = (timestampMs.toFloat() / record.durationMs.toFloat()).coerceIn(0f, 1f)
            if (_uiState.value.currentlyPlayingRecord?.id != record.id) {
                playbackController.togglePlayRecord(record)
            }
            playbackController.seekPlayback(fraction)
        }
    }

    fun setCustomPresetsSheetVisible(visible: Boolean) =
        customPresetDelegate.setCustomPresetsSheetVisible(visible)
    fun saveCurrentAsCustomPreset(name: String) =
        customPresetDelegate.saveCurrentAsCustomPreset(name)
    fun deleteCustomPreset(presetId: String) =
        customPresetDelegate.deleteCustomPreset(presetId)
    fun applyCustomPreset(preset: CustomStudioPreset) =
        customPresetDelegate.applyCustomPreset(preset)
    fun mergeImportedPresets(incoming: List<CustomStudioPreset>) =
        customPresetDelegate.mergeImportedPresets(incoming)

    // Library Operations & Batch Actions
    fun toggleFavorite(record: AudioEntity, isFav: Boolean) = libraryDelegate.toggleFavorite(record, isFav)
    fun batchSetFavorite(ids: Set<Long>, favorite: Boolean) = libraryDelegate.batchSetFavorite(ids, favorite)
    fun deleteRecordWithUndo(record: AudioEntity) = libraryDelegate.deleteRecordWithUndo(record)
    fun deleteRecord(record: AudioEntity) = libraryDelegate.deleteRecord(record)
    fun batchDeleteRecords(ids: Set<Long>) = libraryDelegate.batchDeleteRecords(ids)
    fun updateTranscript(id: Long, text: String) = libraryDelegate.updateTranscript(id, text)
    fun updateLyrics(id: Long, text: String) = libraryDelegate.updateLyrics(id, text)
    fun importTextFromUri(recordId: Long, target: TextImportTarget, uri: Uri) =
        libraryDelegate.importTextFromUri(recordId, target, uri)
    fun exportTextToUri(content: String, uri: Uri, label: String) =
        libraryDelegate.exportTextToUri(content, uri, label)
    fun addSplitMarker(recordId: Long, posMs: Long, totalDurationMs: Long) =
        libraryDelegate.addSplitMarker(recordId, posMs, totalDurationMs)
    fun removeSplitMarker(recordId: Long, markerMs: Long) =
        libraryDelegate.removeSplitMarker(recordId, markerMs)
    fun clearSplitMarkers(recordId: Long) = libraryDelegate.clearSplitMarkers(recordId)

    fun clearToast() {
        _uiState.update { it.copy(toastMessage = null, toastCanUndo = false) }
    }

    // Export, Tagging, Transform, Wi-Fi Share, Ducking, Audiogram & Backup Delegation
    fun startWifiShare(record: AudioEntity) = exportController.startWifiShare(record)
    fun stopWifiShare() = exportController.stopWifiShare()
    fun getZipBundleIntent(
        record: AudioEntity,
        chapters: List<ChapterMarker> = emptyList(),
        onReady: (Intent) -> Unit
    ) = exportController.getZipBundleIntent(record, chapters, onReady)
    fun getBatchZipBundleIntent(ids: Set<Long>, onReady: (Intent) -> Unit) =
        exportController.getBatchZipBundleIntent(ids, onReady)
    fun updateMetadata(
        id: Long,
        title: String,
        artist: String,
        album: String,
        genre: String,
        collectionName: String = ""
    ) = exportController.updateMetadata(id, title, artist, album, genre, collectionName)
    fun batchUpdateCollectionAndTags(
        ids: Set<Long>,
        collectionName: String,
        artist: String,
        album: String,
        genre: String
    ) = exportController.batchUpdateCollectionAndTags(ids, collectionName, artist, album, genre)
    fun batchSetVersionTags(ids: Set<Long>, versionTag: String) =
        libraryDelegate.batchSetVersionTags(ids, versionTag)
    fun batchApplyMetadataCleanup(items: List<com.example.domain.BatchCleanupPreviewItem>) =
        exportController.batchApplyMetadataCleanup(items)
    fun setMultiTrackMixerSheetVisible(visible: Boolean, preloadRecord: AudioEntity? = null) =
        exportController.setMultiTrackMixerSheetVisible(visible, preloadRecord)
    fun saveMultiTrackMixResult(title: String, result: com.example.dsp.VoiceoverDuckingResult) =
        exportController.saveMultiTrackMixResult(title, result)
    fun updateCoverArt(recordId: Long, pickedUri: Uri?) = exportController.updateCoverArt(recordId, pickedUri)
    fun selectCoverFromHistory(record: AudioEntity, entry: CoverHistoryEntry) =
        exportController.selectCoverFromHistory(record, entry)
    fun deleteCoverHistoryEntry(record: AudioEntity, entry: CoverHistoryEntry) =
        exportController.deleteCoverHistoryEntry(record, entry)
    fun splitTrackIntoChapters(record: AudioEntity, chapters: List<ChapterMarker>) =
        exportController.splitTrackIntoChapters(record, chapters)
    fun generateSpeechCues(record: AudioEntity) = exportController.generateSpeechCues(record)
    fun bakePlaybackEffects(record: AudioEntity) = exportController.bakePlaybackEffects(record)
    fun masterCleanPodcast(record: AudioEntity) = exportController.masterCleanPodcast(record)
    fun runQuickMaster(record: AudioEntity, preset: com.example.domain.QuickMasterPreset) =
        exportController.runQuickMaster(record, preset)
    fun createRingtoneClip(
        record: AudioEntity,
        startMs: Long,
        endMs: Long,
        applyFade: Boolean,
        setAsRingtone: Boolean
    ) = exportController.createRingtoneClip(record, startMs, endMs, applyFade, setAsRingtone)
    fun removeDeadAirAndSave(record: AudioEntity) = exportController.removeDeadAirAndSave(record)
    fun trimAndSaveRecord(record: AudioEntity, startMs: Long, endMs: Long) =
        exportController.trimAndSaveRecord(record, startMs, endMs)
    fun transcodeRecord(record: AudioEntity, targetFormat: OutputFormat) =
        exportController.transcodeRecord(record, targetFormat)
    fun batchExportToMusic(ids: Set<Long>) = exportController.batchExportToMusic(ids)
    fun exportToMusic(record: AudioEntity) = exportController.exportToMusic(record)
    fun exportToRingtone(record: AudioEntity) = exportController.exportToRingtone(record)
    fun setRingtone(record: AudioEntity) = exportController.setRingtone(record)
    fun createShareIntentSafe(record: AudioEntity): Result<Intent> =
        exportController.createShareIntentSafe(record)
    fun setVoiceoverDuckSheetVisible(visible: Boolean) = exportController.setVoiceoverDuckSheetVisible(visible)
    fun runVoiceoverDucking(
        voiceoverRecord: AudioEntity,
        musicBedRecord: AudioEntity,
        outputTitle: String,
        outputFormat: OutputFormat,
        duckDepthDb: Float,
        bedBaseGain: Float,
        threshold: Float,
        loopBed: Boolean
    ) = exportController.runVoiceoverDucking(
        voiceoverRecord = voiceoverRecord,
        musicBedRecord = musicBedRecord,
        outputTitle = outputTitle,
        outputFormat = outputFormat,
        duckDepthDb = duckDepthDb,
        bedBaseGain = bedBaseGain,
        threshold = threshold,
        loopBed = loopBed
    )
    fun openAudiogramSheet(record: AudioEntity) = exportController.openAudiogramSheet(record)
    fun openAudiogramSheetWithRange(record: AudioEntity, startMs: Long, endMs: Long) {
        val safeStart = startMs.coerceAtLeast(0L)
        val safeEnd = endMs.coerceAtLeast(safeStart)
        _uiState.update { it.copy(audiogramHighlightRangeMs = safeStart to safeEnd) }
        exportController.openAudiogramSheet(record)
        if (record.durationMs > 0L) {
            emitToast(
                "Clip ready: ${AudioRepository.formatDuration(safeStart)} – ${AudioRepository.formatDuration(safeEnd)}",
                false
            )
        }
    }
    fun closeAudiogramSheet() {
        _uiState.update { it.copy(audiogramHighlightRangeMs = null) }
        exportController.closeAudiogramSheet()
    }
    fun exportAudiogram(
        record: AudioEntity,
        aspect: AudiogramAspect,
        includeCaptions: Boolean,
        styleConfig: AudiogramStyleConfig = AudiogramStyleConfig()
    ) = exportController.exportAudiogram(record, aspect, includeCaptions, styleConfig)
    fun enqueueBatchAudiograms(ids: Set<Long>) = exportController.enqueueBatchAudiograms(ids)
    fun saveAudiogramToMovies(file: File, title: String) = exportController.saveAudiogramToMovies(file, title)
    fun createAudiogramShareIntent(file: File, title: String): Intent =
        exportController.createAudiogramShareIntent(file, title)
    fun exportFullBackupToUri(uri: Uri) = exportController.exportFullBackupToUri(uri)
    fun restoreFullBackupFromUri(uri: Uri) = exportController.restoreFullBackupFromUri(uri)

    // AI Delegation
    fun startAiTranscription(record: AudioEntity) = aiController.startAiTranscription(record)
    fun generateAiSyncedLrc(record: AudioEntity) = aiController.generateAiSyncedLrc(record)
    fun analyzeAiInsights(record: AudioEntity) = aiController.analyzeAiInsights(record)
    fun applyAiMetadataAndChapters(record: AudioEntity, insights: AiTrackInsights) =
        aiController.applyAiMetadataAndChapters(record, insights)
    fun cancelAiJob() = aiController.cancelAiJob()
    fun generateAiCoverArt(
        record: AudioEntity,
        style: CoverArtStyle,
        customPrompt: String,
        useProModel: Boolean = true,
        remixExistingCover: Boolean = false
    ) = aiController.generateAiCoverArt(record, style, customPrompt, useProModel, remixExistingCover)
    fun cancelAiCoverJob() = aiController.cancelAiCoverJob()
    fun clearAiCoverError() = aiController.clearAiCoverError()

    // Playlists & Diagnostics (delegated)
    fun createPlaylist(name: String, description: String = "", initialTrackIds: List<Long> = emptyList()) =
        playlistAndDiagnosticsDelegate.createPlaylist(name, description, initialTrackIds)
    fun renamePlaylist(playlist: PlaylistEntity, name: String, description: String) =
        playlistAndDiagnosticsDelegate.renamePlaylist(playlist, name, description)
    fun deletePlaylist(playlistId: Long) =
        playlistAndDiagnosticsDelegate.deletePlaylist(playlistId)
    fun addTracksToPlaylist(playlistId: Long, recordIds: List<Long>) =
        playlistAndDiagnosticsDelegate.addTracksToPlaylist(playlistId, recordIds)
    fun removeTrackFromPlaylist(playlistId: Long, recordId: Long) =
        playlistAndDiagnosticsDelegate.removeTrackFromPlaylist(playlistId, recordId)
    fun moveTrackInPlaylist(playlistId: Long, fromIndex: Int, toIndex: Int) =
        playlistAndDiagnosticsDelegate.moveTrackInPlaylist(playlistId, fromIndex, toIndex)
    fun setDiagnosticsNonFatalEnabled(enabled: Boolean) =
        playlistAndDiagnosticsDelegate.setDiagnosticsNonFatalEnabled(enabled)
    fun setErrorLogSheetVisible(visible: Boolean) =
        playlistAndDiagnosticsDelegate.setErrorLogSheetVisible(visible)
    fun updateErrorLogStatus(id: Long, status: ErrorStatus) =
        playlistAndDiagnosticsDelegate.updateErrorLogStatus(id, status)
    fun markAllOpenErrorLogsAcknowledged() =
        playlistAndDiagnosticsDelegate.markAllOpenErrorLogsAcknowledged()
    fun updateErrorLogUserNote(id: Long, note: String) =
        playlistAndDiagnosticsDelegate.updateErrorLogUserNote(id, note)
    fun deleteErrorLogEntry(id: Long) =
        playlistAndDiagnosticsDelegate.deleteErrorLogEntry(id)
    fun clearResolvedErrorLogs() =
        playlistAndDiagnosticsDelegate.clearResolvedErrorLogs()
    fun clearAllErrorLogs() =
        playlistAndDiagnosticsDelegate.clearAllErrorLogs()
    fun exportErrorLogsToUri(entries: List<ErrorLogEntity>, format: ErrorExportFormat, uri: Uri) =
        playlistAndDiagnosticsDelegate.exportErrorLogsToUri(entries, format, uri)
    fun shareErrorLogs(entries: List<ErrorLogEntity>, format: ErrorExportFormat, onReady: (Intent) -> Unit) =
        playlistAndDiagnosticsDelegate.shareErrorLogs(entries, format, onReady)

    override fun onCleared() {
        super.onCleared()
        finalizePendingUndo()
        AudioExtractionService.stop(getApplication())
        bookmarksJob?.cancel()
        conversionController.release()
        aiController.release()
        exportController.release()
        playbackController.release()
        com.example.dsp.AmbientSoundscapePlayer.stop()
        com.example.dsp.ReferenceTonePlayer.stop()
    }
}
