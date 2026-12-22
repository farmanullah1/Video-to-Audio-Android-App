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
import com.example.domain.PresetBundleCodec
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
import com.example.ui.components.Tab
import com.example.ui.controllers.AiController
import com.example.ui.controllers.ConversionController
import com.example.ui.controllers.ExportController
import com.example.ui.controllers.PlaybackController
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
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

data class ErrorBannerState(
    val title: String,
    val message: String,
    val detail: String? = null,
    val canRetry: Boolean = false
)

enum class TextImportTarget { TRANSCRIPT, LYRICS }

enum class RepeatMode { OFF, ALL, ONE }

object PlaybackQueueHelper {
    fun buildShuffledQueue(allIds: List<Long>, activeId: Long?): List<Long> {
        if (allIds.isEmpty()) return emptyList()
        if (activeId == null || activeId !in allIds) return allIds.shuffled()
        val rest = allIds.filter { it != activeId }.shuffled()
        return listOf(activeId) + rest
    }

    fun moveItem(list: List<Long>, fromIndex: Int, toIndex: Int): List<Long> {
        if (fromIndex !in list.indices || toIndex !in list.indices || fromIndex == toIndex) return list
        val mutable = list.toMutableList()
        val item = mutable.removeAt(fromIndex)
        mutable.add(toIndex, item)
        return mutable
    }
}

sealed interface ConfirmationAction {
    data object ClearQueue : ConfirmationAction
    data class DeleteRecord(val record: AudioEntity) : ConfirmationAction
    data class BatchDelete(val ids: Set<Long>) : ConfirmationAction
    data class CleanDuplicates(val count: Int, val bytesToFree: Long) : ConfirmationAction
    data object ClearCache : ConfirmationAction
}

sealed interface UndoSnapshot {
    data class QueueRemoval(
        val probe: MediaProbe,
        val customSettings: ItemCustomSettings?,
        val error: String?,
        val index: Int
    ) : UndoSnapshot

    data class TrackDeletion(val record: AudioEntity) : UndoSnapshot
}

sealed interface PendingWorkflowPrompt {
    data class CapturedRecording(val record: AudioEntity) : PendingWorkflowPrompt
    data class SharedMedia(val uris: List<Uri>, val mimeType: String) : PendingWorkflowPrompt
}

enum class WorkflowResolution {
    SAVE_TO_LIBRARY,
    OPEN_EDITOR,
    ADD_TO_QUEUE
}

data class StudioUiState(
    val appearanceMode: AppearanceMode = AppearanceMode.SYSTEM,
    val accentPalette: StudioAccentPalette = StudioAccentPalette.AZURE,
    val dynamicArtworkTint: Boolean = true,
    val dynamicArtworkAccent: Color? = null,
    val customizationConfig: StudioCustomizationConfig = StudioCustomizationConfig(),
    val audiogramTemplates: List<AudiogramBrandTemplate> = emptyList(),
    val customEqPresets: List<CustomEqPreset> = emptyList(),
    val onboardingDismissed: Boolean = false,
    val lastCloudSyncMs: Long = 0L,
    val reduceTransparency: Boolean = false,
    val reduceMotion: Boolean = false,
    val defaultPreset: Preset = Preset.MUSIC,
    val defaultFormat: OutputFormat = OutputFormat.M4A,
    val namingTemplate: String = NamingEngine.DEFAULT_TEMPLATE,
    val captureWorkflowMode: CaptureWorkflowMode = CaptureWorkflowMode.ASK_EACH_TIME,
    val shareWorkflowMode: ShareWorkflowMode = ShareWorkflowMode.ASK_EACH_TIME,
    val pendingWorkflowPrompt: PendingWorkflowPrompt? = null,
    val pendingOpenRecorderShortcut: Boolean = false,
    val activeTab: Tab = Tab.CONVERT,
    val probes: List<MediaProbe> = emptyList(),
    val customSettings: Map<String, ItemCustomSettings> = emptyMap(),
    val conversionErrors: Map<String, String> = emptyMap(),
    val globalOptions: GlobalConversionOptions = GlobalConversionOptions(),
    val isProbing: Boolean = false,
    val isLoadingSample: Boolean = false,
    val isConverting: Boolean = false,
    val isDetailBusy: Boolean = false,
    val showRecorderSheet: Boolean = false,
    val recorderState: RecorderState = RecorderState(),
    val progressFraction: Float? = null,
    val currentStage: String? = null,
    val errorBanner: ErrorBannerState? = null,
    val pendingConfirmation: ConfirmationAction? = null,
    val storageStats: StorageStats = StorageStats(),
    val editingProbe: MediaProbe? = null,
    val showOptionsSheet: Boolean = false,
    val showReviewSheet: Boolean = false,
    val mergeCandidates: List<MergeCandidateItem>? = null,
    val selectedDetailRecord: AudioEntity? = null,
    val activeRecordBookmarks: List<BookmarkEntity> = emptyList(),
    val equalizerState: EqualizerState = EqualizerState(),
    val fftCalibration: FftCalibration = FftCalibration(),
    val customPresets: List<CustomStudioPreset> = emptyList(),
    val showCustomPresetsSheet: Boolean = false,
    val batchSplitTargets: List<AudioEntity>? = null,
    val masteringCompress: Boolean = false,
    val masteringVocalRemover: Boolean = false,
    val showEqualizerSheet: Boolean = false,
    val showQueueSheet: Boolean = false,
    val wifiShareUrl: String? = null,
    val wifiShareQrUrl: String? = null,
    val wifiSharePin: String? = null,
    val wifiSharingRecord: AudioEntity? = null,
    val sleepTimerRemainingSeconds: Long? = null,
    val showSleepTimerDialog: Boolean = false,
    val currentlyPlayingRecord: AudioEntity? = null,
    val playbackQueueIds: List<Long> = emptyList(),
    val baseQueueIds: List<Long> = emptyList(),
    val isShuffleEnabled: Boolean = false,
    val repeatMode: RepeatMode = RepeatMode.OFF,
    val autoPlayNext: Boolean = true,
    val isPlaying: Boolean = false,
    val playbackProgress: Float = 0f,
    val currentPositionMs: Long = 0L,
    val spectrumBands: List<Float> = List(PlaybackSpectrumFeed.DEFAULT_BAND_COUNT) { 0.08f },
    val playbackSpeed: Float = 1.0f,
    val playbackPitch: Float = 1.0f,
    val scrubAuditionEnabled: Boolean = false,
    val searchFocusSignal: Int = 0,
    val abLoopStartMs: Long? = null,
    val abLoopEndMs: Long? = null,
    val isAbLoopEnabled: Boolean = false,
    val manualSplitMarkersMs: Map<Long, List<Long>> = emptyMap(),
    val trimPreviewActive: Boolean = false,
    val trimPreviewStartMs: Long = 0L,
    val trimPreviewEndMs: Long = 0L,
    val aiBusyTrackId: Long? = null,
    val aiQueuedTrackIds: Set<Long> = emptySet(),
    val aiStreamingTranscript: String? = null,
    val aiStatusMessage: String? = null,
    val aiErrorMessage: String? = null,
    val aiInsightsByTrack: Map<Long, AiTrackInsights> = emptyMap(),
    val aiCoverBusyTrackId: Long? = null,
    val aiCoverErrorMessage: String? = null,
    val activeCoverHistory: List<CoverHistoryEntry> = emptyList(),
    val showVoiceoverDuckSheet: Boolean = false,
    val duckingProgress: Float? = null,
    val duckingStage: String? = null,
    val audiogramTargetRecord: AudioEntity? = null,
    val audiogramProgress: Float? = null,
    val audiogramExportedFile: File? = null,
    val backupProgress: Float? = null,
    val diagnosticsNonFatalEnabled: Boolean = true,
    val showErrorLogSheet: Boolean = false,
    val toastMessage: String? = null,
    val toastCanUndo: Boolean = false,
    val toastId: Long = 0L
)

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
    private var isFinalizingRecording = false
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

    // Settings
    fun setAppearanceMode(mode: AppearanceMode) {
        viewModelScope.launch {
            settingsRepository.setAppearance(mode)
            _uiState.update { it.copy(appearanceMode = mode) }
        }
    }

    fun setReduceTransparency(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepository.setReduceTransparency(enabled)
            _uiState.update { it.copy(reduceTransparency = enabled) }
        }
    }

    fun setReduceMotion(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepository.setReduceMotion(enabled)
            _uiState.update { it.copy(reduceMotion = enabled) }
        }
    }

    fun setAccentPalette(palette: StudioAccentPalette) {
        viewModelScope.launch {
            settingsRepository.setAccentPalette(palette)
            _uiState.update { it.copy(accentPalette = palette) }
        }
    }

    fun setDynamicArtworkTint(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepository.setDynamicArtworkTint(enabled)
            _uiState.update { it.copy(dynamicArtworkTint = enabled) }
            playbackController.refreshDynamicArtworkAccent()
        }
    }

    fun updateCustomization(transform: (StudioCustomizationConfig) -> StudioCustomizationConfig) {
        val next = transform(_uiState.value.customizationConfig).let { cfg ->
            cfg.copy(
                exportMusicFolderTemplate = cfg.exportMusicFolderTemplate,
                exportMoviesFolderTemplate = cfg.exportMoviesFolderTemplate
            )
        }
        _uiState.update { it.copy(customizationConfig = next) }
        viewModelScope.launch {
            settingsRepository.updateCustomization { next }
        }
    }

    fun setCustomAccentHex(argb: Long?) {
        _uiState.update { it.copy(customizationConfig = it.customizationConfig.copy(customAccentHex = argb)) }
        viewModelScope.launch {
            settingsRepository.setCustomAccentHex(argb)
        }
    }

    fun saveExportFolderTemplates(musicTemplate: String, moviesTemplate: String) {
        val safeMusic = ExportFolderSanitizer.sanitizeTemplate(musicTemplate, StudioCustomizationConfig.DEFAULT_MUSIC_FOLDER)
        val safeMovies = ExportFolderSanitizer.sanitizeTemplate(moviesTemplate, StudioCustomizationConfig.DEFAULT_MOVIES_FOLDER)
        updateCustomization {
            it.copy(
                exportMusicFolderTemplate = safeMusic,
                exportMoviesFolderTemplate = safeMovies
            )
        }
        emitToast("Export folders saved.")
    }

    fun saveShowNotesTemplate(template: String) {
        updateCustomization { it.copy(showNotesTemplate = template) }
        emitToast("Show Notes template saved.")
    }

    fun saveAudiogramBrandTemplate(
        name: String,
        aspect: AudiogramAspect,
        includeCaptions: Boolean,
        styleConfig: AudiogramStyleConfig
    ) {
        val cleanName = name.trim().take(48)
        if (cleanName.isEmpty()) return
        val newTpl = AudiogramBrandTemplate(
            name = cleanName,
            aspect = aspect,
            includeCaptions = includeCaptions,
            styleConfig = styleConfig.copy(backgroundImagePath = null)
        )
        val updated = listOf(newTpl) + _uiState.value.audiogramTemplates.filterNot {
            it.name.equals(cleanName, ignoreCase = true)
        }
        _uiState.update { it.copy(audiogramTemplates = updated) }
        viewModelScope.launch { settingsRepository.setAudiogramTemplates(updated) }
        emitToast("Saved brand template \"$cleanName\".")
    }

    fun deleteAudiogramBrandTemplate(id: String) {
        val updated = _uiState.value.audiogramTemplates.filterNot { it.id == id }
        _uiState.update { it.copy(audiogramTemplates = updated) }
        viewModelScope.launch { settingsRepository.setAudiogramTemplates(updated) }
        emitToast("Brand template removed.")
    }

    fun saveCustomEqPreset(name: String, state: EqualizerState = _uiState.value.equalizerState) {
        val cleanName = name.trim().take(40)
        if (cleanName.isEmpty()) return
        val preset = CustomEqPreset(
            name = cleanName,
            bandLevels = state.bandLevels,
            bandQFactors = state.bandQFactors,
            bandFilterTypes = state.bandFilterTypes,
            bassBoostStrength = state.bassBoostStrength,
            vocalEnhancer = state.vocalEnhancer
        )
        val updated = listOf(preset) + _uiState.value.customEqPresets.filterNot {
            it.name.equals(cleanName, ignoreCase = true)
        }
        _uiState.update { it.copy(customEqPresets = updated) }
        viewModelScope.launch { settingsRepository.setCustomEqPresets(updated) }
        emitToast("Saved EQ preset \"$cleanName\".")
    }

    fun deleteCustomEqPreset(id: String) {
        val updated = _uiState.value.customEqPresets.filterNot { it.id == id }
        _uiState.update { it.copy(customEqPresets = updated) }
        viewModelScope.launch { settingsRepository.setCustomEqPresets(updated) }
        emitToast("EQ preset deleted.")
    }

    fun applyCustomEqPreset(preset: CustomEqPreset) {
        playbackController.updateEqualizerState(preset.toEqualizerState(enabled = true))
        emitToast("Applied EQ preset \"${preset.name}\".")
    }

    fun dismissOnboarding() {
        viewModelScope.launch {
            settingsRepository.setOnboardingDismissed(true)
            _uiState.update { it.copy(onboardingDismissed = true) }
        }
    }

    fun requestOpenRecorderFromShortcut() {
        _uiState.update { it.copy(pendingOpenRecorderShortcut = true, activeTab = Tab.CONVERT) }
    }

    fun consumeOpenRecorderShortcut() {
        _uiState.update { it.copy(pendingOpenRecorderShortcut = false) }
    }

    fun requestWidgetPlaybackAction(advanceNext: Boolean) =
        playbackController.requestWidgetPlaybackAction(advanceNext)

    fun setDefaultPreset(preset: Preset) {
        viewModelScope.launch {
            settingsRepository.setDefaultPreset(preset.name)
            _uiState.update { state ->
                state.copy(
                    defaultPreset = preset,
                    globalOptions = state.globalOptions.copy(preset = preset)
                )
            }
        }
    }

    fun setDefaultFormat(format: OutputFormat) {
        viewModelScope.launch {
            settingsRepository.setDefaultFormat(format)
            _uiState.update { state ->
                state.copy(
                    defaultFormat = format,
                    globalOptions = state.globalOptions.copy(format = format)
                )
            }
        }
    }

    fun setNamingTemplate(template: String) {
        viewModelScope.launch {
            settingsRepository.setNamingTemplate(template)
            _uiState.update { state ->
                state.copy(
                    namingTemplate = template,
                    globalOptions = state.globalOptions.copy(namingTemplate = template)
                )
            }
        }
    }

    fun setCaptureWorkflowMode(mode: CaptureWorkflowMode) {
        viewModelScope.launch {
            settingsRepository.setCaptureWorkflowMode(mode)
            _uiState.update { it.copy(captureWorkflowMode = mode) }
        }
    }

    fun setShareWorkflowMode(mode: ShareWorkflowMode) {
        viewModelScope.launch {
            settingsRepository.setShareWorkflowMode(mode)
            _uiState.update { it.copy(shareWorkflowMode = mode) }
        }
    }

    fun setMasteringCompress(enabled: Boolean) = playbackController.setMasteringCompress(enabled)
    fun setMasteringVocalRemover(enabled: Boolean) = playbackController.setMasteringVocalRemover(enabled)

    // In-App Audio Recorder & Share-Sheet Workflow Routing
    fun setRecorderSheetVisible(visible: Boolean) {
        _uiState.update { it.copy(showRecorderSheet = visible) }
    }

    fun startRecording() {
        ErrorLogManager.recordBreadcrumb("Recorder", "Started microphone recording")
        if (_uiState.value.isPlaying) {
            playbackController.pausePlayback()
        }
        recorderController.start(getApplication(), viewModelScope) { err ->
            ErrorLogManager.recordNonFatal(
                tag = "audio_recorder_start",
                title = "Microphone Recording Error",
                message = err,
                severity = ErrorSeverity.ERROR
            )
            emitToast(err)
        }
    }

    fun togglePauseRecording() {
        recorderController.togglePause()
    }

    fun cancelRecording() {
        viewModelScope.launch {
            recorderController.cancel()
            _uiState.update { it.copy(showRecorderSheet = false) }
        }
    }

    fun stopAndSaveRecording(titleInput: String, targetFormat: OutputFormat) {
        if (isFinalizingRecording) return
        isFinalizingRecording = true
        viewModelScope.launch {
            try {
                val safeFormat = if (targetFormat == OutputFormat.WAV) OutputFormat.WAV else OutputFormat.M4A
                val jobId = UUID.randomUUID().toString()
                val tempFile = outputRepository.jobTempFile(jobId, safeFormat.ext)
                val result = recorderController.stopAndFinalize(safeFormat, tempFile)
                result.onSuccess { res ->
                    val cleanTitle = titleInput.trim().ifEmpty {
                        val sdf = java.text.SimpleDateFormat("MMM d, HH:mm", java.util.Locale.US)
                        "Voice Memo ${sdf.format(java.util.Date())}"
                    }
                    val artist = "Voice Memo"
                    val album = "Studio Recordings"
                    withContext(Dispatchers.IO) {
                        AudioTagger.writeTags(
                            file = tempFile,
                            formatExt = res.formatExt,
                            title = cleanTitle,
                            artist = artist,
                            album = album,
                            genre = "Voice Memo",
                            year = "",
                            coverBytes = null
                        )
                    }
                    val safeBase = cleanTitle.replace(Regex("""[^\w.-]"""), "_").ifBlank { "voice_memo" }
                    val finalName = "${safeBase}_${System.currentTimeMillis()}.${res.formatExt}"
                    val published = outputRepository.publish(
                        tempFile = tempFile,
                        finalName = finalName,
                        mimeType = res.mimeType,
                        artist = artist,
                        album = album
                    ).getOrElse { err ->
                        tempFile.delete()
                        ErrorLogManager.recordNonFatal(
                            tag = "audio_recorder_publish",
                            throwable = err,
                            title = "Failed to Save Voice Recording",
                            severity = ErrorSeverity.ERROR,
                            contextMap = mapOf("format" to safeFormat.name)
                        )
                        _uiState.update { it.copy(showRecorderSheet = false) }
                        emitToast("Failed to save recording: ${err.localizedMessage ?: "Write error"}")
                        return@launch
                    }

                    val entity = AudioEntity(
                        title = cleanTitle,
                        artist = artist,
                        album = album,
                        genre = "Voice Memo",
                        originalFileName = finalName,
                        outputFileName = published.file.name,
                        filePath = published.file.absolutePath,
                        uriString = published.uri.toString(),
                        format = res.formatExt,
                        bitrateKbps = res.bitrateKbps,
                        sampleRateHz = res.sampleRate,
                        channels = res.channels,
                        durationMs = res.durationMs,
                        fileSizeBytes = published.file.length(),
                        waveformPoints = res.waveformPoints,
                        collectionName = "Voice Memos"
                    )
                    val insertedId = audioRepository.insertRecord(entity)
                    val savedRecord = entity.copy(id = insertedId)
                    refreshStorageStats()

                    when (_uiState.value.captureWorkflowMode) {
                        CaptureWorkflowMode.SAVE_TO_LIBRARY -> {
                            _uiState.update { it.copy(showRecorderSheet = false) }
                            emitToast("Saved \"$cleanTitle\" to Voice Memos.")
                        }
                        CaptureWorkflowMode.OPEN_EDITOR -> {
                            _uiState.update {
                                it.copy(showRecorderSheet = false, activeTab = Tab.LIBRARY)
                            }
                            openDetailRecord(savedRecord)
                            emitToast("Recording ready in editor.")
                        }
                        CaptureWorkflowMode.ASK_EACH_TIME -> {
                            _uiState.update {
                                it.copy(
                                    showRecorderSheet = false,
                                    pendingWorkflowPrompt = PendingWorkflowPrompt.CapturedRecording(savedRecord)
                                )
                            }
                        }
                    }
                }.onFailure { err ->
                    tempFile.delete()
                    ErrorLogManager.recordNonFatal(
                        tag = "audio_recorder_finalize",
                        throwable = err,
                        title = "Recording Finalization Failed",
                        severity = ErrorSeverity.ERROR,
                        contextMap = mapOf("format" to safeFormat.name)
                    )
                    _uiState.update { it.copy(showRecorderSheet = false) }
                    emitToast(err.localizedMessage ?: "Recording was not saved.")
                }
            } finally {
                isFinalizingRecording = false
            }
        }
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

    fun setCustomPresetsSheetVisible(visible: Boolean) {
        _uiState.update { it.copy(showCustomPresetsSheet = visible) }
    }

    fun saveCurrentAsCustomPreset(name: String) {
        val trimmed = name.trim().take(60)
        if (trimmed.isEmpty()) return
        val s = _uiState.value
        val opt = s.globalOptions
        val eq = s.equalizerState
        val newPreset = CustomStudioPreset(
            name = trimmed,
            format = opt.format,
            bitrateKbps = opt.bitrateKbps,
            sampleRateHz = opt.sampleRateHz,
            channels = opt.channels,
            normalizeLoudness = opt.normalizeLoudness,
            targetLufs = if (opt.preset == Preset.CLEAN_PODCAST) -16.0 else -14.0,
            noiseReduction = opt.noiseReduction,
            trimSilence = opt.trimSilence,
            compressDynamics = s.masteringCompress,
            vocalRemover = s.masteringVocalRemover,
            eqEnabled = eq.isEnabled,
            eqBands = eq.bandLevels,
            eqQFactors = eq.bandQFactors,
            eqFilterTypes = eq.bandFilterTypes,
            bassBoostStrength = eq.bassBoostStrength,
            vocalEnhancer = eq.vocalEnhancer
        )
        val updated = listOf(newPreset) + s.customPresets
        _uiState.update { it.copy(customPresets = updated, toastMessage = "Saved preset '$trimmed'.") }
        viewModelScope.launch { settingsRepository.setCustomPresets(updated) }
    }

    fun deleteCustomPreset(presetId: String) {
        val updated = _uiState.value.customPresets.filterNot { it.id == presetId }
        _uiState.update { it.copy(customPresets = updated, toastMessage = "Preset deleted.") }
        viewModelScope.launch { settingsRepository.setCustomPresets(updated) }
    }

    fun applyCustomPreset(preset: CustomStudioPreset) {
        hasUserEditedGlobalOptions = true
        val newEq = EqualizerState(
            isEnabled = preset.eqEnabled,
            presetName = preset.name,
            bandLevels = preset.eqBands,
            bassBoostStrength = preset.bassBoostStrength,
            vocalEnhancer = preset.vocalEnhancer,
            bandQFactors = preset.eqQFactors,
            bandFilterTypes = preset.eqFilterTypes
        )
        _uiState.update { state ->
            state.copy(
                globalOptions = state.globalOptions.copy(
                    format = preset.format,
                    bitrateKbps = preset.bitrateKbps,
                    sampleRateHz = preset.sampleRateHz,
                    channels = preset.channels,
                    normalizeLoudness = preset.normalizeLoudness,
                    noiseReduction = preset.noiseReduction,
                    trimSilence = preset.trimSilence
                ),
                masteringCompress = preset.compressDynamics,
                masteringVocalRemover = preset.vocalRemover,
                toastMessage = "Applied preset '${preset.name}'."
            )
        }
        playbackController.updateEqualizerState(newEq)
    }

    fun mergeImportedPresets(incoming: List<CustomStudioPreset>) {
        if (incoming.isEmpty()) return
        val merged = PresetBundleCodec.mergePresets(_uiState.value.customPresets, incoming)
        _uiState.update {
            it.copy(customPresets = merged, toastMessage = "Imported ${incoming.size} preset(s).")
        }
        viewModelScope.launch { settingsRepository.setCustomPresets(merged) }
    }

    // Library Operations & Batch Actions
    fun toggleFavorite(record: AudioEntity, isFav: Boolean) {
        viewModelScope.launch {
            audioRepository.toggleFavorite(record.id, isFav)
            if (_uiState.value.selectedDetailRecord?.id == record.id) {
                _uiState.update { it.copy(selectedDetailRecord = record.copy(favorite = isFav)) }
            }
        }
    }

    fun batchSetFavorite(ids: Set<Long>, favorite: Boolean) {
        if (ids.isEmpty()) return
        viewModelScope.launch {
            ids.forEach { id -> audioRepository.toggleFavorite(id, favorite) }
            _uiState.update {
                it.copy(
                    toastMessage = if (favorite) "Marked ${ids.size} track(s) as favorites."
                    else "Removed ${ids.size} track(s) from favorites."
                )
            }
        }
    }

    fun deleteRecordWithUndo(record: AudioEntity) {
        viewModelScope.launch {
            if (_uiState.value.currentlyPlayingRecord?.id == record.id) {
                stopPlayback()
            }
            if (_uiState.value.selectedDetailRecord?.id == record.id) {
                _uiState.update { it.copy(selectedDetailRecord = null) }
            }
            replacePendingUndo(UndoSnapshot.TrackDeletion(record))
            audioRepository.deleteRecordDbOnly(record)
            refreshStorageStats()
            emitToast("Deleted \"${record.title}\"", canUndo = true)
        }
    }

    fun deleteRecord(record: AudioEntity) {
        viewModelScope.launch {
            if (_uiState.value.currentlyPlayingRecord?.id == record.id) {
                stopPlayback()
            }
            if (_uiState.value.selectedDetailRecord?.id == record.id) {
                _uiState.update { it.copy(selectedDetailRecord = null) }
            }
            audioRepository.deleteRecord(record)
            refreshStorageStats()
            emitToast("Deleted \"${record.title}\".")
        }
    }

    fun batchDeleteRecords(ids: Set<Long>) {
        if (ids.isEmpty()) return
        viewModelScope.launch {
            val targets = libraryRecords.value.filter { it.id in ids }
            targets.forEach { record ->
                if (_uiState.value.currentlyPlayingRecord?.id == record.id) {
                    stopPlayback()
                }
                if (_uiState.value.selectedDetailRecord?.id == record.id) {
                    _uiState.update { it.copy(selectedDetailRecord = null) }
                }
                audioRepository.deleteRecord(record)
            }
            refreshStorageStats()
            _uiState.update { it.copy(toastMessage = "Deleted ${targets.size} track(s).") }
        }
    }

    fun updateTranscript(id: Long, text: String) {
        viewModelScope.launch {
            audioRepository.updateTranscript(id, text)
            if (_uiState.value.selectedDetailRecord?.id == id) {
                _uiState.update { state ->
                    state.copy(selectedDetailRecord = state.selectedDetailRecord?.copy(transcriptText = text))
                }
            }
            _uiState.update { it.copy(toastMessage = "Transcript updated.") }
        }
    }

    fun updateLyrics(id: Long, text: String) {
        viewModelScope.launch {
            audioRepository.updateLyrics(id, text)
            if (_uiState.value.selectedDetailRecord?.id == id) {
                _uiState.update { state ->
                    state.copy(selectedDetailRecord = state.selectedDetailRecord?.copy(lyricsText = text))
                }
            }
            _uiState.update { it.copy(toastMessage = "Synced lyrics saved.") }
        }
    }

    fun importTextFromUri(recordId: Long, target: TextImportTarget, uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            val res = runCatching {
                getApplication<Application>().contentResolver.openInputStream(uri)?.use { stream ->
                    val bytes = stream.readBytes()
                    if (bytes.size > 512 * 1024) error("File exceeds 512 KB text limit.")
                    bytes.toString(Charsets.UTF_8)
                } ?: error("Cannot read selected file.")
            }
            withContext(Dispatchers.Main) {
                res.onSuccess { text ->
                    when (target) {
                        TextImportTarget.TRANSCRIPT -> updateTranscript(recordId, text)
                        TextImportTarget.LYRICS -> updateLyrics(recordId, text)
                    }
                }.onFailure { err ->
                    _uiState.update {
                        it.copy(toastMessage = "Import failed: ${err.localizedMessage ?: "Unsupported file"}")
                    }
                }
            }
        }
    }

    fun exportTextToUri(content: String, uri: Uri, label: String) {
        if (content.isBlank()) {
            _uiState.update { it.copy(toastMessage = "Nothing to export yet.") }
            return
        }
        viewModelScope.launch(Dispatchers.IO) {
            val res = runCatching {
                getApplication<Application>().contentResolver.openOutputStream(uri)?.use { os ->
                    os.write(content.toByteArray(Charsets.UTF_8))
                } ?: error("Cannot write destination file.")
            }
            withContext(Dispatchers.Main) {
                _uiState.update {
                    it.copy(
                        toastMessage = res.fold(
                            onSuccess = { "$label exported successfully." },
                            onFailure = { err -> "Export failed: ${err.localizedMessage ?: "Write error"}" }
                        )
                    )
                }
            }
        }
    }

    fun addSplitMarker(recordId: Long, posMs: Long, totalDurationMs: Long) {
        if (posMs < 500L || posMs > totalDurationMs - 500L) {
            emitToast("Place split markers at least 0.5s inside the track.")
            return
        }
        _uiState.update { state ->
            val current = state.manualSplitMarkersMs[recordId].orEmpty()
            if (current.any { kotlin.math.abs(it - posMs) < 500L }) {
                return@update state
            }
            val updated = (current + posMs).sorted()
            state.copy(manualSplitMarkersMs = state.manualSplitMarkersMs + (recordId to updated))
        }
    }

    fun removeSplitMarker(recordId: Long, markerMs: Long) {
        _uiState.update { state ->
            val updated = state.manualSplitMarkersMs[recordId].orEmpty().filterNot { it == markerMs }
            state.copy(
                manualSplitMarkersMs = if (updated.isEmpty()) {
                    state.manualSplitMarkersMs - recordId
                } else {
                    state.manualSplitMarkersMs + (recordId to updated)
                }
            )
        }
    }

    fun clearSplitMarkers(recordId: Long) {
        _uiState.update { state ->
            state.copy(manualSplitMarkersMs = state.manualSplitMarkersMs - recordId)
        }
    }

    fun clearToast() {
        _uiState.update { it.copy(toastMessage = null, toastCanUndo = false) }
    }

    // Export, Tagging, Transform, Wi-Fi Share, Ducking, Audiogram & Backup Delegation
    fun startWifiShare(record: AudioEntity) = exportController.startWifiShare(record)
    fun stopWifiShare() = exportController.stopWifiShare()
    fun getZipBundleIntent(record: AudioEntity, onReady: (Intent) -> Unit) =
        exportController.getZipBundleIntent(record, onReady)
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
    fun closeAudiogramSheet() = exportController.closeAudiogramSheet()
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

    // Playlists
    fun createPlaylist(name: String, description: String = "", initialTrackIds: List<Long> = emptyList()) {
        viewModelScope.launch {
            audioRepository.createPlaylist(name = name, description = description, initialTrackIds = initialTrackIds)
            emitToast("Created playlist \"${name.trim().ifEmpty { "Untitled Playlist" }}\".")
        }
    }

    fun renamePlaylist(playlist: PlaylistEntity, name: String, description: String) {
        viewModelScope.launch {
            audioRepository.renamePlaylist(playlist, name, description)
            emitToast("Playlist updated.")
        }
    }

    fun deletePlaylist(playlistId: Long) {
        viewModelScope.launch {
            audioRepository.deletePlaylist(playlistId)
            emitToast("Playlist deleted.")
        }
    }

    fun addTracksToPlaylist(playlistId: Long, recordIds: List<Long>) {
        viewModelScope.launch {
            audioRepository.addTracksToPlaylist(playlistId, recordIds)
            emitToast("Added ${recordIds.size} track${if (recordIds.size == 1) "" else "s"} to playlist.")
        }
    }

    fun removeTrackFromPlaylist(playlistId: Long, recordId: Long) {
        viewModelScope.launch {
            audioRepository.removeTrackFromPlaylist(playlistId, recordId)
        }
    }

    fun moveTrackInPlaylist(playlistId: Long, fromIndex: Int, toIndex: Int) {
        viewModelScope.launch {
            audioRepository.moveTrackInPlaylist(playlistId, fromIndex, toIndex)
        }
    }

    // Diagnostics & Error Log
    fun setDiagnosticsNonFatalEnabled(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepository.setDiagnosticsNonFatalEnabled(enabled)
            ErrorLogManager.setNonFatalCaptureEnabled(enabled)
        }
    }

    fun setErrorLogSheetVisible(visible: Boolean) {
        _uiState.update { it.copy(showErrorLogSheet = visible) }
        if (visible) {
            ErrorLogManager.recordBreadcrumb("Settings", "Opened Error Log inspector")
        }
    }

    fun updateErrorLogStatus(id: Long, status: ErrorStatus) {
        viewModelScope.launch { diagnosticsRepository.updateStatus(id, status) }
    }

    fun markAllOpenErrorLogsAcknowledged() {
        viewModelScope.launch {
            diagnosticsRepository.markAllOpenAs(ErrorStatus.ACKNOWLEDGED)
            emitToast("Marked all open errors as Acknowledged.")
        }
    }

    fun updateErrorLogUserNote(id: Long, note: String) {
        viewModelScope.launch {
            diagnosticsRepository.updateUserNote(id, note)
            emitToast("Diagnostic note saved.")
        }
    }

    fun deleteErrorLogEntry(id: Long) {
        viewModelScope.launch {
            diagnosticsRepository.deleteById(id)
            emitToast("Error log entry deleted.")
        }
    }

    fun clearResolvedErrorLogs() {
        viewModelScope.launch {
            diagnosticsRepository.clearResolved()
            emitToast("Resolved error logs cleared.")
        }
    }

    fun clearAllErrorLogs() {
        viewModelScope.launch {
            diagnosticsRepository.clearAll()
            emitToast("All local error logs cleared.")
        }
    }

    fun exportErrorLogsToUri(entries: List<ErrorLogEntity>, format: ErrorExportFormat, uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            val res = ErrorLogExporter.writeToUri(getApplication(), uri, entries, format)
            withContext(Dispatchers.Main) {
                res.onSuccess {
                    emitToast("Saved ${entries.size} redacted log entr${if (entries.size == 1) "y" else "ies"} (${format.extension.uppercase()}).")
                }.onFailure { err ->
                    ErrorLogManager.recordNonFatal(
                        tag = "error_log_export",
                        throwable = err,
                        title = "Error Log Export Failed",
                        severity = ErrorSeverity.WARNING
                    )
                    emitToast("Failed to save log export: ${err.localizedMessage ?: "Write error"}")
                }
            }
        }
    }

    fun shareErrorLogs(entries: List<ErrorLogEntity>, format: ErrorExportFormat, onReady: (Intent) -> Unit) {
        viewModelScope.launch(Dispatchers.IO) {
            val res = ErrorLogExporter.createShareIntent(getApplication(), entries, format)
            withContext(Dispatchers.Main) {
                res.onSuccess { intent -> onReady(intent) }
                    .onFailure { err ->
                        emitToast("Unable to prepare log share: ${err.localizedMessage ?: "Cache write failed"}")
                    }
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        finalizePendingUndo()
        AudioExtractionService.stop(getApplication())
        bookmarksJob?.cancel()
        conversionController.release()
        aiController.release()
        exportController.release()
        playbackController.release()
    }
}
