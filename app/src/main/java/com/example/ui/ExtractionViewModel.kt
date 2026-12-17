package com.example.ui

import android.app.Application
import android.content.ContentValues
import android.content.Intent
import android.content.res.Configuration
import android.media.MediaPlayer
import android.media.PlaybackParams
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.AiAudioAssistant
import com.example.ai.AiStreamEvent
import com.example.ai.AiTrackInsights
import com.example.ai.CoverArtStyle
import com.example.data.AppDatabase
import com.example.data.AudioEntity
import com.example.data.AudioRepository
import com.example.data.BookmarkEntity
import com.example.data.CaptureWorkflowMode
import com.example.data.CoverArtManager
import com.example.data.DuplicateDetector
import com.example.data.ErrorLogEntity
import com.example.data.MediaProber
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
import com.example.domain.AppError
import com.example.domain.ConversionEstimator
import com.example.domain.Effects
import com.example.domain.EngineEvent
import com.example.domain.JobSpec
import com.example.domain.MediaProbe
import com.example.domain.OutputFormat
import com.example.domain.Preset
import com.example.domain.StorageStats
import com.example.domain.Trim
import com.example.dsp.AudioEqualizerHelper
import com.example.dsp.AudioRecorderController
import com.example.dsp.ChapterMarker
import com.example.dsp.EqualizerState
import com.example.dsp.PlaybackSpectrumFeed
import com.example.dsp.RecorderState
import com.example.dsp.SilenceDetector
import com.example.dsp.VoiceoverDuckingEngine
import com.example.dsp.VoiceoverDuckingSpec
import com.example.engine.AudioMergeEngine
import com.example.engine.EngineRouter
import com.example.engine.MergeSource
import com.example.engine.MergeSpec
import com.example.export.AudioTagger
import com.example.export.AudiogramAspect
import com.example.export.AudiogramVideoExporter
import com.example.export.LocalWifiServer
import com.example.export.RingtoneAssigner
import com.example.export.StudioBackupManager
import com.example.export.ZipPackager
import com.example.naming.NamingEngine
import com.example.service.AudioExtractionService
import com.example.service.AudioPlaybackService
import com.example.service.PlaybackBridge
import com.example.text.SrtCodec
import com.example.text.SubtitleExtractor
import com.example.ui.components.Tab
import com.example.ui.convert.GlobalConversionOptions
import com.example.ui.convert.ItemCustomSettings
import com.example.ui.convert.MergeCandidateItem
import com.example.ui.theme.AppearanceMode
import com.example.ui.theme.ArtworkPaletteExtractor
import com.example.ui.theme.StudioAccentPalette
import com.example.util.SampleVideoGenerator
import com.example.widget.StudioWidgetProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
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
    val onboardingDismissed: Boolean = false,
    val lastCloudSyncMs: Long = 0L,
    val reduceTransparency: Boolean = false,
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
    val masteringCompress: Boolean = false,
    val masteringVocalRemover: Boolean = false,
    val showEqualizerSheet: Boolean = false,
    val showQueueSheet: Boolean = false,
    val wifiShareUrl: String? = null,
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
    private val spectrumFeed = PlaybackSpectrumFeed()

    @Volatile
    private var mediaPlayer: MediaPlayer? = null
    @Volatile
    private var isPlayerPrepared: Boolean = false
    @Volatile
    private var playbackGeneration: Long = 0L
    private var playbackTickerJob: Job? = null
    private var bookmarksJob: Job? = null
    private var sleepTimerJob: Job? = null
    private var conversionJob: Job? = null
    private var aiJob: Job? = null
    private var aiCoverJob: Job? = null
    private var dynamicTintJob: Job? = null
    private var audiogramJob: Job? = null
    private var hasUserEditedGlobalOptions = false
    private var pendingUndo: UndoSnapshot? = null
    private var nextToastId = 1L
    private var tickerPhaseRad = 0.0
    private var lastPlayedTrackId: Long = -1L
    private var pendingWidgetPlaybackAction: Boolean? = null
    private var isFinalizingRecording = false
    private val cleanupScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    init {
        viewModelScope.launch {
            recorderController.state.collect { rs ->
                _uiState.update { it.copy(recorderState = rs) }
            }
        }
        viewModelScope.launch {
            settingsRepository.appearance.collect { mode ->
                _uiState.update { it.copy(appearanceMode = mode) }
                refreshDynamicArtworkAccent()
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
                refreshDynamicArtworkAccent()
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
            settingsRepository.reduceMotion.collect { rm ->
                _uiState.update { it.copy(reduceTransparency = rm) }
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
                        } else {
                            state.globalOptions
                        }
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
                        } else {
                            state.globalOptions
                        }
                    )
                }
            }
        }
        viewModelScope.launch {
            settingsRepository.equalizerState.collect { eq ->
                _uiState.update { it.copy(equalizerState = eq) }
                val player = mediaPlayer
                if (player != null && isPlayerPrepared) {
                    runCatching { AudioEqualizerHelper.attach(player, eq, _uiState.value.masteringCompress) }
                }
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
                lastPlayedTrackId = trackId
                val records = libraryRecords.value
                if (records.isNotEmpty() && _uiState.value.currentlyPlayingRecord == null) {
                    updateIdleWidgetState(records)
                }
            }
        }
        viewModelScope.launch {
            libraryRecords.collect { records ->
                refreshStorageStats(records.size)
                val playing = _uiState.value.currentlyPlayingRecord
                val widgetTrack = playing
                    ?: records.firstOrNull { it.id == lastPlayedTrackId }
                    ?: records.firstOrNull()
                StudioWidgetProvider.updateWidgetState(
                    context = getApplication(),
                    title = widgetTrack?.title,
                    subtitle = widgetTrack?.let { "${it.format.uppercase()} • ${it.artist}" },
                    isPlaying = _uiState.value.isPlaying && playing != null,
                    trackCount = records.size
                )
                val pendingAction = pendingWidgetPlaybackAction
                if (pendingAction != null && records.isNotEmpty()) {
                    pendingWidgetPlaybackAction = null
                    fulfillWidgetPlaybackAction(advanceNext = pendingAction, records = records)
                }
            }
        }
        PlaybackBridge.onPlayPause = {
            viewModelScope.launch {
                val active = _uiState.value.currentlyPlayingRecord
                if (active != null) {
                    togglePlayRecord(active)
                } else {
                    val records = libraryRecords.value
                    if (records.isNotEmpty()) {
                        fulfillWidgetPlaybackAction(advanceNext = false, records = records)
                    }
                }
            }
        }
        PlaybackBridge.onNext = {
            viewModelScope.launch {
                val active = _uiState.value.currentlyPlayingRecord
                if (active != null) {
                    skipToNext()
                } else {
                    val records = libraryRecords.value
                    if (records.isNotEmpty()) {
                        fulfillWidgetPlaybackAction(advanceNext = true, records = records)
                    }
                }
            }
        }
        PlaybackBridge.onPrevious = {
            viewModelScope.launch { skipToPrevious() }
        }
        PlaybackBridge.onSeekTo = { posMs ->
            viewModelScope.launch { seekToMs(posMs) }
        }
        PlaybackBridge.onStop = {
            viewModelScope.launch { stopPlayback() }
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

    private fun readCoverBytes(artUri: String?): ByteArray? {
        if (artUri.isNullOrBlank()) return null
        val maxBytes = 1_500_000
        return runCatching {
            val uri = Uri.parse(artUri)
            if (uri.scheme == "file") {
                val path = uri.path ?: return null
                val f = File(path)
                if (f.exists() && f.length() in 1L..maxBytes.toLong()) f.readBytes() else null
            } else {
                getApplication<Application>().contentResolver.openInputStream(uri)?.use { stream ->
                    val buffer = ByteArray(8192)
                    val out = java.io.ByteArrayOutputStream()
                    var total = 0
                    while (true) {
                        val read = stream.read(buffer)
                        if (read <= 0) break
                        total += read
                        if (total > maxBytes) return@use null
                        out.write(buffer, 0, read)
                    }
                    out.toByteArray().takeIf { it.isNotEmpty() }
                }
            }
        }.getOrNull()
    }

    fun refreshStorageStats(trackCount: Int = libraryRecords.value.size) {
        viewModelScope.launch(Dispatchers.IO) {
            val stats = outputRepository.getStorageStats(trackCount)
            _uiState.update { it.copy(storageStats = stats) }
        }
    }

    fun setActiveTab(tab: Tab) {
        _uiState.update { it.copy(activeTab = tab) }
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
            stopTrimPreview()
        }
        if (record != null) {
            ErrorLogManager.setCurrentScreen("TrackDetail")
            ErrorLogManager.recordBreadcrumb("TrackDetail", "Opened track detail (${record.format.uppercase()})")
        } else {
            ErrorLogManager.setCurrentScreen("Library")
        }
        _uiState.update { it.copy(selectedDetailRecord = record, aiErrorMessage = null, aiCoverErrorMessage = null) }
        observeBookmarksFor(record?.id)
        refreshDynamicArtworkAccent()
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
            settingsRepository.setReduceMotion(enabled)
            _uiState.update { it.copy(reduceTransparency = enabled) }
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
            refreshDynamicArtworkAccent()
        }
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

    fun requestWidgetPlaybackAction(advanceNext: Boolean) {
        val records = libraryRecords.value
        if (records.isNotEmpty()) {
            viewModelScope.launch {
                fulfillWidgetPlaybackAction(advanceNext = advanceNext, records = records)
            }
        } else {
            pendingWidgetPlaybackAction = advanceNext
            _uiState.update { it.copy(activeTab = Tab.LIBRARY) }
        }
    }

    private suspend fun fulfillWidgetPlaybackAction(advanceNext: Boolean, records: List<AudioEntity>) {
        if (records.isEmpty()) return
        val resolvedLastId = if (lastPlayedTrackId >= 0L) {
            lastPlayedTrackId
        } else {
            settingsRepository.lastPlayedTrackId.first().also { lastPlayedTrackId = it }
        }
        val lastTrack = records.firstOrNull { it.id == resolvedLastId }
        val target = if (advanceNext) {
            if (lastTrack != null) {
                val idx = records.indexOfFirst { it.id == lastTrack.id }
                records.getOrNull((idx + 1) % records.size) ?: records.first()
            } else {
                records.first()
            }
        } else {
            lastTrack ?: records.first()
        }
        _uiState.update {
            it.copy(
                activeTab = Tab.LIBRARY,
                selectedDetailRecord = target
            )
        }
        startPlayRecord(target)
    }

    private fun refreshDynamicArtworkAccent() {
        val state = _uiState.value
        if (!state.dynamicArtworkTint) {
            dynamicTintJob?.cancel()
            _uiState.update { it.copy(dynamicArtworkAccent = null) }
            return
        }
        val activeArt = state.selectedDetailRecord?.albumArtUri
            ?: state.currentlyPlayingRecord?.albumArtUri
        if (activeArt.isNullOrBlank()) {
            dynamicTintJob?.cancel()
            _uiState.update { it.copy(dynamicArtworkAccent = null) }
            return
        }
        val isDark = resolveIsDarkTheme(state.appearanceMode)
        dynamicTintJob?.cancel()
        dynamicTintJob = viewModelScope.launch {
            val extracted = ArtworkPaletteExtractor.extractAccent(getApplication(), activeArt, isDark)
            _uiState.update { it.copy(dynamicArtworkAccent = extracted) }
        }
    }

    private fun resolveIsDarkTheme(mode: AppearanceMode): Boolean = when (mode) {
        AppearanceMode.DARK -> true
        AppearanceMode.LIGHT -> false
        AppearanceMode.SYSTEM -> {
            val nightMask = getApplication<Application>().resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
            nightMask == Configuration.UI_MODE_NIGHT_YES
        }
    }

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

    fun setMasteringCompress(enabled: Boolean) {
        _uiState.update { it.copy(masteringCompress = enabled) }
        val eq = _uiState.value.equalizerState
        val player = mediaPlayer
        if (player != null && isPlayerPrepared) {
            runCatching { AudioEqualizerHelper.attach(player, eq, enabled) }
        }
    }

    fun setMasteringVocalRemover(enabled: Boolean) {
        _uiState.update { it.copy(masteringVocalRemover = enabled) }
    }

    // In-App Audio Recorder & Share-Sheet Workflow Routing
    fun setRecorderSheetVisible(visible: Boolean) {
        _uiState.update { it.copy(showRecorderSheet = visible) }
    }

    fun startRecording() {
        ErrorLogManager.recordBreadcrumb("Recorder", "Started microphone recording")
        if (_uiState.value.isPlaying) {
            pausePlayback()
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
                                it.copy(
                                    showRecorderSheet = false,
                                    activeTab = Tab.LIBRARY
                                )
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

    fun handleSharedMedia(uris: List<Uri>, mimeType: String) {
        if (uris.isEmpty()) return
        val isAudioShare = mimeType.startsWith("audio/")
        when (_uiState.value.shareWorkflowMode) {
            ShareWorkflowMode.ADD_TO_QUEUE -> {
                addVideos(uris)
            }
            ShareWorkflowMode.AUTO_OPEN_AUDIO -> {
                if (isAudioShare) {
                    importSharedAudioDirectly(uris, openFirstInEditor = true)
                } else {
                    addVideos(uris)
                }
            }
            ShareWorkflowMode.ASK_EACH_TIME -> {
                if (isAudioShare) {
                    _uiState.update {
                        it.copy(pendingWorkflowPrompt = PendingWorkflowPrompt.SharedMedia(uris, mimeType))
                    }
                } else {
                    addVideos(uris)
                }
            }
        }
    }

    fun dismissWorkflowPrompt() {
        _uiState.update { it.copy(pendingWorkflowPrompt = null) }
    }

    fun resolvePendingWorkflow(resolution: WorkflowResolution) {
        val prompt = _uiState.value.pendingWorkflowPrompt ?: return
        _uiState.update { it.copy(pendingWorkflowPrompt = null) }
        when (prompt) {
            is PendingWorkflowPrompt.CapturedRecording -> {
                when (resolution) {
                    WorkflowResolution.SAVE_TO_LIBRARY -> {
                        emitToast("Saved \"${prompt.record.title}\" to Voice Memos.")
                    }
                    WorkflowResolution.OPEN_EDITOR -> {
                        _uiState.update { it.copy(activeTab = Tab.LIBRARY) }
                        openDetailRecord(prompt.record)
                    }
                    WorkflowResolution.ADD_TO_QUEUE -> {
                        val file = File(prompt.record.filePath)
                        if (file.exists()) {
                            val uri = FileProvider.getUriForFile(
                                getApplication(),
                                "${getApplication<Application>().packageName}.provider",
                                file
                            )
                            addVideos(listOf(uri))
                        } else {
                            emitToast("Recorded file missing.")
                        }
                    }
                }
            }
            is PendingWorkflowPrompt.SharedMedia -> {
                when (resolution) {
                    WorkflowResolution.OPEN_EDITOR -> {
                        importSharedAudioDirectly(prompt.uris, openFirstInEditor = true)
                    }
                    WorkflowResolution.SAVE_TO_LIBRARY -> {
                        importSharedAudioDirectly(prompt.uris, openFirstInEditor = false)
                    }
                    WorkflowResolution.ADD_TO_QUEUE -> {
                        addVideos(prompt.uris)
                    }
                }
            }
        }
    }

    private fun importSharedAudioDirectly(uris: List<Uri>, openFirstInEditor: Boolean) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            _uiState.update { it.copy(isProbing = true, currentStage = "Importing shared audio...") }
            var firstSaved: AudioEntity? = null
            var importedCount = 0
            try {
                for (uri in uris) {
                    val probe = MediaProber.probe(getApplication(), uri)
                    if (!probe.isConvertible) continue
                    val track = probe.audioTracks.firstOrNull()
                    val ext = probe.displayName.substringAfterLast(".", "").lowercase()
                        .takeIf { it in setOf("mp3", "m4a", "wav", "flac", "ogg", "aac", "opus") }
                        ?: OutputFormat.ORIGINAL.resolvedExt(track?.codec)
                    val mime = EngineRouter.mimeForExtension(ext)
                    val tempFile = outputRepository.jobTempFile(UUID.randomUUID().toString(), ext)
                    val copied = withContext(Dispatchers.IO) {
                        runCatching {
                            getApplication<Application>().contentResolver.openInputStream(uri)?.use { input ->
                                tempFile.outputStream().use { out -> input.copyTo(out) }
                            } ?: error("Cannot read shared audio.")
                            tempFile.length() > 128L
                        }.getOrDefault(false)
                    }
                    if (!copied) {
                        tempFile.delete()
                        continue
                    }
                    val title = probe.displayName.substringBeforeLast(".").ifBlank { "Shared Audio" }
                    val published = outputRepository.publish(
                        tempFile = tempFile,
                        finalName = "${title.replace(Regex("""[^\w.-]"""), "_")}_${System.currentTimeMillis()}.$ext",
                        mimeType = mime,
                        artist = "Shared Audio",
                        album = "Imported"
                    ).getOrNull()
                    if (published == null) {
                        tempFile.delete()
                        continue
                    }
                    val entity = AudioEntity(
                        title = title,
                        artist = "Shared Audio",
                        album = "Imported",
                        genre = "Imported",
                        originalFileName = probe.displayName,
                        outputFileName = published.file.name,
                        filePath = published.file.absolutePath,
                        uriString = published.uri.toString(),
                        format = ext,
                        bitrateKbps = ((track?.bitrate ?: 192_000L) / 1000L).toInt().coerceAtLeast(64),
                        sampleRateHz = track?.sampleRate ?: 44100,
                        channels = track?.channels?.coerceIn(1, 2) ?: 2,
                        durationMs = probe.durationMs ?: 0L,
                        fileSizeBytes = published.file.length(),
                        collectionName = "Imported"
                    )
                    val insertedId = audioRepository.insertRecord(entity)
                    val saved = entity.copy(id = insertedId)
                    if (firstSaved == null) firstSaved = saved
                    importedCount++
                }
                refreshStorageStats()
                _uiState.update { state ->
                    state.copy(
                        isProbing = false,
                        currentStage = null,
                        activeTab = if (importedCount > 0) Tab.LIBRARY else state.activeTab
                    )
                }
                if (firstSaved != null && openFirstInEditor) {
                    openDetailRecord(firstSaved)
                }
                emitToast(
                    if (importedCount > 0) "Imported $importedCount shared audio track${if (importedCount == 1) "" else "s"}."
                    else "Could not import shared audio."
                )
            } catch (e: Exception) {
                _uiState.update { it.copy(isProbing = false, currentStage = null) }
                emitToast("Share import failed: ${e.localizedMessage ?: "Unsupported file"}")
            }
        }
    }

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

    fun requestCleanDuplicates() {
        val groups = DuplicateDetector.findDuplicates(libraryRecords.value)
        val count = groups.sumOf { it.duplicates.size }
        if (count == 0) {
            _uiState.update { it.copy(toastMessage = "No duplicate tracks detected.") }
            return
        }
        val bytes = DuplicateDetector.reclaimableBytes(groups)
        requestConfirmation(ConfirmationAction.CleanDuplicates(count, bytes))
    }

    fun cleanDuplicateTracks() {
        viewModelScope.launch {
            val groups = DuplicateDetector.findDuplicates(libraryRecords.value)
            val targets = groups.flatMap { it.duplicates }
            if (targets.isEmpty()) return@launch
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
            _uiState.update {
                it.copy(toastMessage = "Cleaned ${targets.size} duplicate track${if (targets.size == 1) "" else "s"}.")
            }
        }
    }

    fun clearTempCache() {
        outputRepository.clearTempFiles()
        refreshStorageStats()
        _uiState.update { it.copy(toastMessage = "Temporary audio cache cleared.") }
    }

    // Queue, Sample Video Loader & Probing
    fun loadSampleVideo() {
        if (_uiState.value.isLoadingSample || _uiState.value.isConverting) return
        ErrorLogManager.recordBreadcrumb("Convert", "Requested built-in sample video")
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingSample = true, errorBanner = null) }
            try {
                val sampleUri = SampleVideoGenerator.createSampleVideo(getApplication())
                val probe = MediaProber.probe(getApplication(), sampleUri)
                _uiState.update { state ->
                    val nextProbes = if (state.probes.any { it.uri == probe.uri }) {
                        state.probes
                    } else {
                        state.probes + probe
                    }
                    state.copy(
                        isLoadingSample = false,
                        probes = nextProbes,
                        activeTab = Tab.CONVERT,
                        toastMessage = "Sample video added to queue."
                    )
                }
            } catch (e: Exception) {
                ErrorLogManager.recordNonFatal(
                    tag = "sample_video_generator",
                    throwable = e,
                    title = "Sample Video Generation Failed",
                    severity = ErrorSeverity.ERROR
                )
                _uiState.update {
                    it.copy(
                        isLoadingSample = false,
                        errorBanner = ErrorBannerState(
                            title = "Could not create sample video",
                            message = e.localizedMessage ?: "Audio encoder unavailable on this device.",
                            detail = "${e::class.java.simpleName}: ${e.message ?: "No detail"}"
                        )
                    )
                }
            }
        }
    }

    fun addVideos(uris: List<Uri>) {
        if (uris.isEmpty()) return
        ErrorLogManager.recordBreadcrumb("Convert", "Queued ${uris.size} media item(s) for probing")
        viewModelScope.launch {
            _uiState.update { it.copy(isProbing = true, currentStage = "Analyzing selected videos...", errorBanner = null) }
            try {
                val existingUris = _uiState.value.probes.map { it.uri.toString() }.toSet()
                val uniqueUris = uris.filterNot { it.toString() in existingUris }
                val newProbes = coroutineScope {
                    val semaphore = Semaphore(4)
                    uniqueUris.map { uri ->
                        async(Dispatchers.IO) {
                            semaphore.withPermit {
                                MediaProber.probe(getApplication(), uri)
                            }
                        }
                    }.awaitAll()
                }
                val issueItems = newProbes.filter { !it.isConvertible }
                val issueCount = issueItems.size
                val skippedDuplicateCount = uris.size - uniqueUris.size
                if (issueCount > 0) {
                    ErrorLogManager.recordNonFatal(
                        tag = "media_probe",
                        title = "Unconvertible Media Detected",
                        message = issueItems.joinToString("; ") { it.probeError ?: "Missing audio track" },
                        severity = ErrorSeverity.WARNING,
                        contextMap = mapOf("issueCount" to issueCount.toString(), "totalAdded" to newProbes.size.toString())
                    )
                }

                _uiState.update { state ->
                    state.copy(
                        probes = state.probes + newProbes,
                        activeTab = Tab.CONVERT,
                        isProbing = false,
                        currentStage = null,
                        errorBanner = if (issueCount > 0) {
                            ErrorBannerState(
                                title = "$issueCount video(s) cannot be converted",
                                message = "Some selected items lack an audio track or could not be read. Check the items marked in red.",
                                detail = issueItems.joinToString("\n") { p ->
                                    "• ${p.displayName}: ${p.probeError ?: "No audio stream"}"
                                }
                            )
                        } else null,
                        toastMessage = if (skippedDuplicateCount > 0 && newProbes.isEmpty()) {
                            "Selected video(s) are already in the queue."
                        } else null
                    )
                }
            } catch (e: Exception) {
                ErrorLogManager.recordNonFatal(
                    tag = "media_probe",
                    throwable = e,
                    title = "Media Queue Inspection Failed",
                    severity = ErrorSeverity.ERROR,
                    contextMap = mapOf("itemCount" to uris.size.toString())
                )
                _uiState.update {
                    it.copy(
                        isProbing = false,
                        currentStage = null,
                        errorBanner = ErrorBannerState(
                            title = "Failed to inspect videos",
                            message = e.localizedMessage ?: "Unable to read selected files.",
                            detail = "${e::class.java.simpleName}: ${e.message ?: "No detail"}"
                        )
                    )
                }
            }
        }
    }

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

    fun removeInvalidProbes() {
        _uiState.update { state ->
            val validProbes = state.probes.filter { it.isConvertible }
            val validKeys = validProbes.map { it.uri.toString() }.toSet()
            state.copy(
                probes = validProbes,
                customSettings = state.customSettings.filterKeys { it in validKeys },
                conversionErrors = state.conversionErrors.filterKeys { it in validKeys },
                errorBanner = null,
                toastMessage = "Removed unconvertible items from queue."
            )
        }
    }

    fun clearQueue() {
        _uiState.update {
            it.copy(
                probes = emptyList(),
                customSettings = emptyMap(),
                conversionErrors = emptyMap(),
                errorBanner = null
            )
        }
    }

    fun dismissErrorBanner() {
        _uiState.update { it.copy(errorBanner = null) }
    }

    // Quick Format & Modal Sheets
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

    // Equalizer
    fun setEqualizerSheetVisible(visible: Boolean) {
        _uiState.update { it.copy(showEqualizerSheet = visible) }
    }

    fun updateEqualizerState(state: EqualizerState) {
        _uiState.update { it.copy(equalizerState = state) }
        val player = mediaPlayer
        if (player != null && isPlayerPrepared) {
            runCatching { AudioEqualizerHelper.attach(player, state, _uiState.value.masteringCompress) }
        }
        viewModelScope.launch {
            settingsRepository.setEqualizerState(state)
        }
    }

    // Wi-Fi Share
    fun startWifiShare(record: AudioEntity) {
        ErrorLogManager.recordBreadcrumb("TrackDetail", "Started local Wi-Fi share")
        val file = File(record.filePath)
        if (!file.exists()) {
            ErrorLogManager.recordNonFatal(
                tag = "wifi_share",
                title = "Wi-Fi Share Source Missing",
                message = "Audio file missing on device.",
                severity = ErrorSeverity.WARNING,
                contextMap = mapOf("format" to record.format)
            )
            _uiState.update { it.copy(toastMessage = "Audio file missing on device.") }
            return
        }
        wifiServer.start(
            record = record,
            onStarted = { url ->
                _uiState.update {
                    it.copy(wifiShareUrl = url, wifiSharingRecord = record)
                }
            },
            onError = { err ->
                ErrorLogManager.recordNonFatal(
                    tag = "wifi_share",
                    title = "Wi-Fi Share Server Error",
                    message = err,
                    severity = ErrorSeverity.ERROR
                )
                _uiState.update {
                    it.copy(
                        errorBanner = ErrorBannerState("Wi-Fi Share Unavailable", err),
                        toastMessage = "Wi-Fi Share unavailable: $err"
                    )
                }
            }
        )
    }

    fun stopWifiShare() {
        wifiServer.stop()
        _uiState.update { it.copy(wifiShareUrl = null, wifiSharingRecord = null) }
    }

    // ZIP Bundle
    fun getZipBundleIntent(record: AudioEntity, onReady: (Intent) -> Unit) {
        viewModelScope.launch {
            val result = ZipPackager.createBundle(getApplication(), record)
            result.onSuccess { uri ->
                val intent = Intent(Intent.ACTION_SEND).apply {
                    type = "application/zip"
                    putExtra(Intent.EXTRA_STREAM, uri)
                    putExtra(Intent.EXTRA_SUBJECT, "${record.title} (Complete Audio Bundle)")
                    putExtra(Intent.EXTRA_TEXT, "Audio + Lyrics + Transcript archive from Video to Audio Tool")
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                onReady(intent)
            }.onFailure { err ->
                ErrorLogManager.recordNonFatal(
                    tag = "zip_bundle",
                    throwable = err,
                    title = "ZIP Bundle Creation Failed",
                    severity = ErrorSeverity.ERROR,
                    contextMap = mapOf("format" to record.format)
                )
                _uiState.update {
                    it.copy(toastMessage = "Failed to create ZIP: ${err.localizedMessage ?: "Unknown error"}")
                }
            }
        }
    }

    fun getBatchZipBundleIntent(ids: Set<Long>, onReady: (Intent) -> Unit) {
        if (ids.isEmpty()) return
        val targets = libraryRecords.value.filter { it.id in ids }
        viewModelScope.launch {
            val result = ZipPackager.createBatchBundle(getApplication(), targets)
            result.onSuccess { uri ->
                val intent = Intent(Intent.ACTION_SEND).apply {
                    type = "application/zip"
                    putExtra(Intent.EXTRA_STREAM, uri)
                    putExtra(Intent.EXTRA_SUBJECT, "Video to Audio Tool (${targets.size} tracks)")
                    putExtra(Intent.EXTRA_TEXT, "Batch audio archive from Video to Audio Tool")
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                onReady(intent)
            }.onFailure { err ->
                ErrorLogManager.recordNonFatal(
                    tag = "zip_batch_bundle",
                    throwable = err,
                    title = "Batch ZIP Creation Failed",
                    severity = ErrorSeverity.ERROR,
                    contextMap = mapOf("trackCount" to targets.size.toString())
                )
                _uiState.update {
                    it.copy(toastMessage = "Batch ZIP failed: ${err.localizedMessage ?: "Unknown error"}")
                }
            }
        }
    }

    // Conversion Execution with Recovery & Per-Item Error Tracking
    fun retryFailedConversions() {
        startConversion(onlyFailed = true)
    }

    fun startConversion(onlyFailed: Boolean = false) {
        if (_uiState.value.isConverting) return
        val currentProbes = _uiState.value.probes
        val currentErrors = _uiState.value.conversionErrors
        val probesToConvert = if (onlyFailed) {
            currentProbes.filter { it.uri.toString() in currentErrors && it.isConvertible }
        } else {
            currentProbes.filter { it.isConvertible }
        }

        if (probesToConvert.isEmpty()) {
            _uiState.update {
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
            customSettings = _uiState.value.customSettings,
            global = _uiState.value.globalOptions
        ).coerceAtLeast(256 * 1024L)
        if (!outputRepository.hasSpace(estimatedRequiredBytes)) {
            ErrorLogManager.recordNonFatal(
                tag = "conversion_storage",
                title = "Insufficient Storage for Conversion",
                message = AppError.InsufficientStorage.message,
                severity = ErrorSeverity.WARNING,
                contextMap = mapOf("requiredBytes" to estimatedRequiredBytes.toString())
            )
            _uiState.update {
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
            "Started ${if (onlyFailed) "retry" else "batch"} conversion (${probesToConvert.size} item(s), ${_uiState.value.globalOptions.format.name})"
        )

        conversionJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isConverting = true,
                    progressFraction = 0f,
                    currentStage = "Preparing on-device conversion...",
                    errorBanner = null
                )
            }
            AudioExtractionService.start(
                getApplication(),
                "${probesToConvert.size} track${if (probesToConvert.size == 1) "" else "s"}"
            )

            var completedCount = 0
            val succeededUris = mutableSetOf<String>()
            val failedErrors = mutableMapOf<String, String>()
            val pendingBatchAi = mutableListOf<Triple<AudioEntity, Boolean, Boolean>>()
            val total = probesToConvert.size

            try {
            for ((index, probe) in probesToConvert.withIndex()) {
                val uriKey = probe.uri.toString()
                val custom = _uiState.value.customSettings[uriKey]
                val global = _uiState.value.globalOptions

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
                        getApplication(),
                        Uri.parse(rawArtUri),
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
                        trimSilence = custom?.trimSilence ?: global.trimSilence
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
                        context = getApplication(),
                        spec = jobSpec,
                        probe = probe,
                        tempFile = tempFile
                    ).collect { event ->
                        when (event) {
                            is EngineEvent.Stage -> {
                                _uiState.update {
                                    it.copy(currentStage = "[${index + 1}/$total] ${event.stage}")
                                }
                            }
                            is EngineEvent.Progress -> {
                                val overall = (index + event.fraction) / total.toFloat()
                                _uiState.update { it.copy(progressFraction = overall) }
                                AudioExtractionService.update(
                                    getApplication(),
                                    title,
                                    (overall * 100).toInt()
                                )
                            }
                            is EngineEvent.Finished -> {
                                _uiState.update {
                                    it.copy(currentStage = "[${index + 1}/$total] Verifying audio integrity...")
                                }
                                val isValid = outputRepository.verifyTemp(tempFile, event.durationMs)
                                if (!isValid) {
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

                                val finalName = "$sanitizedBase.$resolvedExt"
                                val publishResult = outputRepository.publish(
                                    tempFile = tempFile,
                                    finalName = finalName,
                                    mimeType = resolvedMime,
                                    artist = artist,
                                    album = album
                                )

                                val published = publishResult.getOrElse { err ->
                                    tempFile.delete()
                                    throw IllegalStateException(err.localizedMessage ?: AppError.OutputWriteFailed.message)
                                }

                                val extractedSubs = if (probe.hasSubtitles) {
                                    SubtitleExtractor.extractSubtitles(
                                        context = getApplication(),
                                        uri = probe.uri,
                                        trimStartMs = startMs,
                                        trimEndMs = if (endMs > startMs) endMs else Long.MAX_VALUE
                                    )
                                } else {
                                    emptyList()
                                }
                                val hasEmbeddedSubs = extractedSubs.isNotEmpty()
                                val resolvedTranscript = if (hasEmbeddedSubs) SrtCodec.formatSrt(extractedSubs) else ""
                                val resolvedLyrics = if (hasEmbeddedSubs) SubtitleExtractor.segmentsToLrc(extractedSubs) else ""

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
                                    transcriptText = resolvedTranscript,
                                    lyricsText = resolvedLyrics
                                )

                                val insertedId = audioRepository.insertRecord(record)
                                val needAiTranscript = !hasEmbeddedSubs && jobSpec.transcribe
                                val needAiLyrics = !hasEmbeddedSubs && jobSpec.lyrics
                                if (needAiTranscript || needAiLyrics) {
                                    pendingBatchAi.add(
                                        Triple(
                                            record.copy(id = insertedId),
                                            needAiTranscript,
                                            needAiLyrics
                                        )
                                    )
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
                            "format" to _uiState.value.globalOptions.format.name,
                            "preset" to _uiState.value.globalOptions.preset.name
                        )
                    )
                    failedErrors[uriKey] = e.localizedMessage ?: AppError.Failed("Unexpected codec error").message
                }
            }

            _uiState.update { state ->
                val remainingProbes = state.probes.filterNot { it.uri.toString() in succeededUris }
                val remainingCustom = state.customSettings.filterKeys { it !in succeededUris }
                val mergedErrors = (state.conversionErrors - succeededUris) + failedErrors

                val banner = if (mergedErrors.isNotEmpty()) {
                    val detailLines = remainingProbes.mapNotNull { p ->
                        val err = mergedErrors[p.uri.toString()]
                        if (err != null) "• ${p.displayName}: $err" else null
                    }.joinToString("\n")
                    ErrorBannerState(
                        title = if (completedCount > 0) {
                            "$completedCount converted, ${mergedErrors.size} failed"
                        } else {
                            "Conversion failed for ${mergedErrors.size} video(s)"
                        },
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
                    activeTab = if (mergedErrors.isEmpty() && completedCount > 0) Tab.LIBRARY else state.activeTab,
                    toastMessage = if (mergedErrors.isEmpty() && completedCount > 0) {
                        "Saved $completedCount audio track${if (completedCount == 1) "" else "s"} to Library."
                    } else null
                )
            }
            refreshStorageStats()
            if (pendingBatchAi.isNotEmpty()) {
                enqueueBatchAiEnrichment(pendingBatchAi)
            }
            } finally {
                AudioExtractionService.stop(getApplication())
            }
        }
    }

    private fun enqueueBatchAiEnrichment(tasks: List<Triple<AudioEntity, Boolean, Boolean>>) {
        if (_uiState.value.aiBusyTrackId != null) return
        aiJob?.cancel()
        val initialQueuedIds = tasks.map { it.first.id }.toSet()
        _uiState.update {
            it.copy(
                aiQueuedTrackIds = initialQueuedIds,
                aiStatusMessage = "Queued ${initialQueuedIds.size} track${if (initialQueuedIds.size == 1) "" else "s"} for Gemini AI..."
            )
        }
        aiJob = viewModelScope.launch {
            var completedAi = 0
            var lastError: String? = null
            try {
                for ((rec, wantSrt, wantLrc) in tasks) {
                    var currentRecord = rec
                    if (wantSrt) {
                        _uiState.update {
                            it.copy(
                                aiBusyTrackId = rec.id,
                                aiQueuedTrackIds = it.aiQueuedTrackIds - rec.id,
                                aiStreamingTranscript = "",
                                aiStatusMessage = "Transcribing \"${rec.title}\" with Gemini AI...",
                                aiErrorMessage = null
                            )
                        }
                        aiAssistant.transcribeSrtStream(getApplication(), currentRecord).collect { ev ->
                            when (ev) {
                                AiStreamEvent.Preparing -> Unit
                                is AiStreamEvent.Streaming -> {
                                    _uiState.update { it.copy(aiStreamingTranscript = ev.partialText) }
                                }
                                is AiStreamEvent.Completed -> {
                                    audioRepository.updateTranscript(rec.id, ev.text)
                                    currentRecord = currentRecord.copy(transcriptText = ev.text)
                                    completedAi++
                                    _uiState.update { state ->
                                        state.copy(
                                            aiStreamingTranscript = null,
                                            selectedDetailRecord = if (state.selectedDetailRecord?.id == rec.id) {
                                                state.selectedDetailRecord.copy(transcriptText = ev.text)
                                            } else state.selectedDetailRecord
                                        )
                                    }
                                }
                                is AiStreamEvent.Error -> {
                                    lastError = ev.message
                                }
                            }
                        }
                    }
                    if (wantLrc) {
                        _uiState.update {
                            it.copy(
                                aiBusyTrackId = rec.id,
                                aiQueuedTrackIds = it.aiQueuedTrackIds - rec.id,
                                aiStreamingTranscript = null,
                                aiStatusMessage = "Syncing LRC lyrics for \"${rec.title}\" with Gemini AI...",
                                aiErrorMessage = null
                            )
                        }
                        aiAssistant.generateSyncedLrc(getApplication(), currentRecord)
                            .onSuccess { lrc ->
                                audioRepository.updateLyrics(rec.id, lrc)
                                completedAi++
                                _uiState.update { state ->
                                    state.copy(
                                        selectedDetailRecord = if (state.selectedDetailRecord?.id == rec.id) {
                                            state.selectedDetailRecord.copy(lyricsText = lrc)
                                        } else state.selectedDetailRecord
                                    )
                                }
                            }
                            .onFailure { err ->
                                lastError = err.localizedMessage ?: "AI LRC sync failed."
                            }
                    }
                }
                if (completedAi > 0) {
                    emitToast("Gemini AI finished captions/lyrics for converted tracks.")
                } else if (lastError != null) {
                    emitToast("AI enrichment failed: $lastError")
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                lastError = t.localizedMessage ?: "AI enrichment failed."
                emitToast("AI enrichment failed: $lastError")
            } finally {
                _uiState.update {
                    it.copy(
                        aiBusyTrackId = null,
                        aiQueuedTrackIds = emptySet(),
                        aiStreamingTranscript = null,
                        aiStatusMessage = null,
                        aiErrorMessage = lastError
                    )
                }
            }
        }
    }

    fun cancelConversion() {
        conversionJob?.cancel()
        conversionJob = null
        AudioExtractionService.stop(getApplication())
        outputRepository.clearTempFiles()
        _uiState.update {
            it.copy(
                isConverting = false,
                progressFraction = null,
                currentStage = null,
                toastMessage = "Conversion cancelled."
            )
        }
    }

    // Multi-Track Merging
    fun openMergeSheetForQueue() {
        val candidates = _uiState.value.probes.filter { it.isConvertible }.map { probe ->
            val custom = _uiState.value.customSettings[probe.uri.toString()]
            MergeCandidateItem(
                key = probe.uri.toString(),
                uri = probe.uri,
                title = custom?.title?.ifBlank { null } ?: probe.displayName.substringBeforeLast("."),
                durationMs = probe.durationMs ?: 0L,
                albumArtUri = custom?.albumArtUri ?: probe.thumbnailUri,
                artist = custom?.artist?.ifBlank { null } ?: "Video to Audio Tool",
                trimStartMs = custom?.startMs ?: 0L,
                trimEndMs = custom?.endMs?.takeIf { it > (custom.startMs) }
            )
        }
        if (candidates.size < 2) {
            _uiState.update { it.copy(toastMessage = "Add at least 2 convertible items to merge.") }
            return
        }
        _uiState.update { it.copy(mergeCandidates = candidates) }
    }

    fun openMergeSheetForLibrary(ids: Set<Long>) {
        val records = libraryRecords.value.filter { it.id in ids }
        val authority = "${getApplication<Application>().packageName}.provider"
        val candidates = records.mapNotNull { rec ->
            val file = File(rec.filePath)
            if (!file.exists()) null
            else {
                val uri = FileProvider.getUriForFile(getApplication(), authority, file)
                MergeCandidateItem(
                    key = "rec_${rec.id}",
                    uri = uri,
                    title = rec.title,
                    durationMs = rec.durationMs,
                    albumArtUri = rec.albumArtUri,
                    artist = rec.artist
                )
            }
        }
        if (candidates.size < 2) {
            _uiState.update { it.copy(toastMessage = "Select at least 2 existing tracks to merge.") }
            return
        }
        _uiState.update { it.copy(mergeCandidates = candidates) }
    }

    fun dismissMergeSheet() {
        _uiState.update { it.copy(mergeCandidates = null) }
    }

    fun executeMerge(
        orderedItems: List<MergeCandidateItem>,
        outputTitle: String,
        format: OutputFormat,
        gapMs: Long,
        crossfadeMs: Long = 0L,
        compressDynamics: Boolean = false,
        vocalRemover: Boolean = false
    ) {
        if (_uiState.value.isConverting || orderedItems.size < 2) return
        val global = _uiState.value.globalOptions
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
            _uiState.update {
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

        conversionJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isConverting = true,
                    progressFraction = 0f,
                    currentStage = "Preparing track merge...",
                    errorBanner = null
                )
            }
            AudioExtractionService.start(getApplication(), outputTitle)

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
                AudioMergeEngine.run(getApplication(), mergeSpec, tempFile).collect { event ->
                    when (event) {
                        is EngineEvent.Stage -> {
                            _uiState.update { it.copy(currentStage = event.stage) }
                        }
                        is EngineEvent.Progress -> {
                            _uiState.update { it.copy(progressFraction = event.fraction) }
                            AudioExtractionService.update(
                                getApplication(),
                                outputTitle,
                                (event.fraction * 100).toInt()
                            )
                        }
                        is EngineEvent.Finished -> {
                            finishedEvent = event
                        }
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
                    artist = orderedItems.firstOrNull()?.artist ?: "Video to Audio Tool",
                    album = "Merged Mix",
                    genre = "Mix",
                    albumArtUri = orderedItems.firstOrNull()?.albumArtUri,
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
                _uiState.update {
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
                _uiState.update {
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
                AudioExtractionService.stop(getApplication())
            }
        }
    }

    // Playback Engine with Queue Auto-Next, Shuffle, Repeat, Pitch, Trim Preview & MediaSession Controls
    fun togglePlayRecord(record: AudioEntity) {
        if (_uiState.value.currentlyPlayingRecord?.id == record.id) {
            if (_uiState.value.isPlaying) {
                pausePlayback()
            } else {
                resumePlayback()
            }
        } else {
            startPlayRecord(record)
        }
    }

    fun setQueueSheetVisible(visible: Boolean) {
        if (visible && _uiState.value.playbackQueueIds.isEmpty() && libraryRecords.value.isNotEmpty()) {
            val allIds = libraryRecords.value.map { it.id }
            val activeId = _uiState.value.currentlyPlayingRecord?.id
            val nextQueue = if (_uiState.value.isShuffleEnabled) {
                PlaybackQueueHelper.buildShuffledQueue(allIds, activeId)
            } else {
                allIds
            }
            _uiState.update {
                it.copy(
                    baseQueueIds = allIds,
                    playbackQueueIds = nextQueue,
                    showQueueSheet = true
                )
            }
        } else {
            _uiState.update { it.copy(showQueueSheet = visible) }
        }
    }

    fun playFromQueue(record: AudioEntity) {
        val shouldUpdateDetail = _uiState.value.selectedDetailRecord != null
        startPlayRecord(record)
        if (shouldUpdateDetail) {
            _uiState.update { it.copy(selectedDetailRecord = record) }
        }
    }

    fun moveQueueItem(fromIndex: Int, toIndex: Int) {
        _uiState.update { state ->
            val moved = PlaybackQueueHelper.moveItem(state.playbackQueueIds, fromIndex, toIndex)
            state.copy(
                playbackQueueIds = moved,
                baseQueueIds = if (!state.isShuffleEnabled) moved else state.baseQueueIds
            )
        }
        syncPlaybackNotification()
    }

    fun removeFromQueue(recordId: Long) {
        _uiState.update { state ->
            if (state.currentlyPlayingRecord?.id == recordId || state.playbackQueueIds.size <= 1) {
                state
            } else {
                state.copy(
                    playbackQueueIds = state.playbackQueueIds.filterNot { it == recordId },
                    baseQueueIds = state.baseQueueIds.filterNot { it == recordId }
                )
            }
        }
        syncPlaybackNotification()
    }

    fun playNext(record: AudioEntity) {
        val current = _uiState.value.currentlyPlayingRecord
        if (current == null) {
            startPlayRecord(record)
            return
        }
        if (current.id == record.id) {
            showToast("\"${record.title}\" is already playing.")
            return
        }
        _uiState.update { state ->
            val currentQueue = state.playbackQueueIds.ifEmpty {
                libraryRecords.value.map { it.id }
            }.toMutableList()
            currentQueue.removeAll { it == record.id }
            val activeIdx = currentQueue.indexOf(current.id)
            val insertIdx = if (activeIdx >= 0) activeIdx + 1 else 0
            currentQueue.add(insertIdx.coerceIn(0, currentQueue.size), record.id)
            val nextBase = state.baseQueueIds.ifEmpty { currentQueue }.toMutableList().apply {
                if (record.id !in this) add(record.id)
            }
            state.copy(playbackQueueIds = currentQueue, baseQueueIds = nextBase)
        }
        syncPlaybackNotification()
        showToast("Playing next: ${record.title}")
    }

    fun addToPlaybackQueue(record: AudioEntity) {
        val current = _uiState.value.currentlyPlayingRecord
        if (current == null) {
            startPlayRecord(record)
            return
        }
        _uiState.update { state ->
            val currentQueue = state.playbackQueueIds.ifEmpty {
                libraryRecords.value.map { it.id }
            }.toMutableList()
            if (record.id !in currentQueue) {
                currentQueue.add(record.id)
            }
            val nextBase = state.baseQueueIds.ifEmpty { currentQueue }.toMutableList().apply {
                if (record.id !in this) add(record.id)
            }
            state.copy(playbackQueueIds = currentQueue, baseQueueIds = nextBase)
        }
        syncPlaybackNotification()
        showToast("Added to queue: ${record.title}")
    }

    fun toggleShuffle() {
        var nextEnabled = false
        _uiState.update { state ->
            val records = libraryRecords.value
            val currentBase = state.baseQueueIds.ifEmpty {
                state.playbackQueueIds.ifEmpty { records.map { it.id } }
            }
            val enable = !state.isShuffleEnabled
            nextEnabled = enable
            val nextQueue = if (enable) {
                PlaybackQueueHelper.buildShuffledQueue(
                    allIds = currentBase,
                    activeId = state.currentlyPlayingRecord?.id ?: state.selectedDetailRecord?.id
                )
            } else {
                val validIds = records.map { it.id }.toSet()
                currentBase.filter { it in validIds }.ifEmpty { records.map { it.id } }
            }
            state.copy(
                isShuffleEnabled = enable,
                baseQueueIds = currentBase,
                playbackQueueIds = nextQueue,
                toastMessage = if (enable) "Shuffle enabled." else "Shuffle off."
            )
        }
        viewModelScope.launch { settingsRepository.setShuffleEnabled(nextEnabled) }
        syncPlaybackNotification()
    }

    fun cycleRepeatMode() {
        var chosenMode = RepeatMode.OFF
        _uiState.update { state ->
            val nextMode = when (state.repeatMode) {
                RepeatMode.OFF -> RepeatMode.ALL
                RepeatMode.ALL -> RepeatMode.ONE
                RepeatMode.ONE -> RepeatMode.OFF
            }
            chosenMode = nextMode
            val label = when (nextMode) {
                RepeatMode.OFF -> "Repeat off."
                RepeatMode.ALL -> "Repeat all tracks."
                RepeatMode.ONE -> "Repeat current track."
            }
            state.copy(repeatMode = nextMode, toastMessage = label)
        }
        viewModelScope.launch { settingsRepository.setRepeatMode(chosenMode) }
        syncPlaybackNotification()
    }

    fun toggleAutoPlayNext() {
        var nextAuto = true
        _uiState.update { state ->
            val nextVal = !state.autoPlayNext
            nextAuto = nextVal
            state.copy(
                autoPlayNext = nextVal,
                toastMessage = if (nextVal) "Auto-play next enabled." else "Auto-play next paused."
            )
        }
        viewModelScope.launch { settingsRepository.setAutoPlayNext(nextAuto) }
    }

    // A-B Loop Controls
    fun setAbLoopStart() {
        val active = _uiState.value.currentlyPlayingRecord ?: _uiState.value.selectedDetailRecord ?: return
        val pos = _uiState.value.currentPositionMs.coerceIn(0L, active.durationMs.coerceAtLeast(0L))
        _uiState.update { state ->
            val end = state.abLoopEndMs
            val shouldEnable = end != null && end > pos + 200L
            state.copy(
                abLoopStartMs = pos,
                isAbLoopEnabled = if (end != null && end <= pos + 200L) false else shouldEnable || state.isAbLoopEnabled,
                toastMessage = "Loop Point A set @ ${AudioRepository.formatDuration(pos)}"
            )
        }
    }

    fun setAbLoopEnd() {
        val active = _uiState.value.currentlyPlayingRecord ?: _uiState.value.selectedDetailRecord ?: return
        val pos = _uiState.value.currentPositionMs.coerceIn(0L, active.durationMs.coerceAtLeast(0L))
        val start = _uiState.value.abLoopStartMs ?: 0L
        if (pos <= start + 200L) {
            emitToast("Point B must be after Point A.")
            return
        }
        _uiState.update {
            it.copy(
                abLoopStartMs = it.abLoopStartMs ?: 0L,
                abLoopEndMs = pos,
                isAbLoopEnabled = true,
                toastMessage = "A–B Loop active: ${AudioRepository.formatDuration(start)} – ${AudioRepository.formatDuration(pos)}"
            )
        }
    }

    fun toggleAbLoop() {
        val state = _uiState.value
        val start = state.abLoopStartMs
        val end = state.abLoopEndMs
        if (start == null || end == null || end <= start + 200L) {
            emitToast("Set both A and B points to loop.")
            return
        }
        val next = !state.isAbLoopEnabled
        _uiState.update {
            it.copy(
                isAbLoopEnabled = next,
                toastMessage = if (next) "A–B Loop enabled." else "A–B Loop paused."
            )
        }
    }

    fun clearAbLoop() {
        _uiState.update {
            it.copy(
                abLoopStartMs = null,
                abLoopEndMs = null,
                isAbLoopEnabled = false
            )
        }
    }

    fun toggleTrimPreview(record: AudioEntity, startMs: Long, endMs: Long) {
        val state = _uiState.value
        if (state.trimPreviewActive && state.currentlyPlayingRecord?.id == record.id && state.isPlaying) {
            stopTrimPreview()
            return
        }
        val clampedStart = startMs.coerceIn(0L, record.durationMs.coerceAtLeast(0L))
        val clampedEnd = endMs.coerceIn(clampedStart + 300L, record.durationMs.coerceAtLeast(clampedStart + 300L))
        _uiState.update {
            it.copy(
                trimPreviewActive = true,
                trimPreviewStartMs = clampedStart,
                trimPreviewEndMs = clampedEnd
            )
        }
        startPlayRecord(record, initialPositionMs = clampedStart, keepTrimPreview = true)
    }

    fun stopTrimPreview() {
        if (_uiState.value.trimPreviewActive) {
            _uiState.update { it.copy(trimPreviewActive = false) }
            pausePlayback()
        }
    }

    fun skipToNext() {
        val records = libraryRecords.value
        if (records.isEmpty()) return
        val state = _uiState.value
        val activeId = state.currentlyPlayingRecord?.id
            ?: state.selectedDetailRecord?.id
            ?: records.firstOrNull { it.id == lastPlayedTrackId }?.id
            ?: records.first().id
        val queueIds = state.playbackQueueIds.ifEmpty { records.map { it.id } }
        val idx = queueIds.indexOf(activeId)
        val nextId = when {
            state.currentlyPlayingRecord == null && state.selectedDetailRecord == null && idx < 0 -> queueIds.first()
            idx in 0 until queueIds.lastIndex -> queueIds[idx + 1]
            state.repeatMode == RepeatMode.ALL && queueIds.isNotEmpty() -> queueIds.first()
            else -> return
        }
        val nextRecord = records.firstOrNull { it.id == nextId } ?: return
        val shouldUpdateDetail = state.selectedDetailRecord?.id == activeId
        startPlayRecord(nextRecord)
        if (shouldUpdateDetail) {
            _uiState.update { it.copy(selectedDetailRecord = nextRecord) }
        }
    }

    fun skipToPrevious() {
        val state = _uiState.value
        if (state.currentlyPlayingRecord != null && state.currentPositionMs > 3000L) {
            seekPlayback(0f)
            return
        }
        val records = libraryRecords.value
        if (records.isEmpty()) return
        val activeId = state.currentlyPlayingRecord?.id ?: state.selectedDetailRecord?.id ?: return
        val queueIds = state.playbackQueueIds.ifEmpty { records.map { it.id } }
        val idx = queueIds.indexOf(activeId)
        val prevId = when {
            idx > 0 -> queueIds[idx - 1]
            state.repeatMode == RepeatMode.ALL && queueIds.isNotEmpty() -> queueIds.last()
            else -> return
        }
        val prevRecord = records.firstOrNull { it.id == prevId } ?: return
        val shouldUpdateDetail = state.selectedDetailRecord?.id == activeId
        startPlayRecord(prevRecord)
        if (shouldUpdateDetail) {
            _uiState.update { it.copy(selectedDetailRecord = prevRecord) }
        }
    }

    private fun applySpeedAndPitch(player: MediaPlayer, speed: Float, pitch: Float) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            runCatching {
                player.playbackParams = PlaybackParams().setSpeed(speed).setPitch(pitch)
            }
        }
    }

    private fun startPlayRecord(
        record: AudioEntity,
        initialPositionMs: Long = 0L,
        keepTrimPreview: Boolean = false
    ) {
        val isSwitchingTrack = _uiState.value.currentlyPlayingRecord?.id != record.id
        stopPlayback(clearTrimPreview = !keepTrimPreview)
        val gen = ++playbackGeneration
        val file = File(record.filePath)
        if (!file.exists()) {
            _uiState.update {
                it.copy(
                    trimPreviewActive = false,
                    toastMessage = "Audio file is missing on device storage."
                )
            }
            return
        }

        val records = libraryRecords.value
        val stateBefore = _uiState.value
        if (isSwitchingTrack && (stateBefore.abLoopStartMs != null || stateBefore.abLoopEndMs != null)) {
            _uiState.update {
                it.copy(abLoopStartMs = null, abLoopEndMs = null, isAbLoopEnabled = false)
            }
        }
        val baseQueue = stateBefore.baseQueueIds.ifEmpty { records.map { it.id }.ifEmpty { listOf(record.id) } }
        val activeQueue = if (stateBefore.playbackQueueIds.contains(record.id)) {
            stateBefore.playbackQueueIds
        } else if (stateBefore.isShuffleEnabled) {
            PlaybackQueueHelper.buildShuffledQueue(baseQueue, record.id)
        } else {
            baseQueue
        }

        val clampedInitial = initialPositionMs.coerceIn(0L, record.durationMs.coerceAtLeast(0L))
        val initialProgress = if (record.durationMs > 0L) {
            (clampedInitial.toFloat() / record.durationMs.toFloat()).coerceIn(0f, 1f)
        } else 0f

        _uiState.update {
            it.copy(
                currentlyPlayingRecord = record,
                baseQueueIds = baseQueue,
                playbackQueueIds = activeQueue,
                isPlaying = false,
                playbackProgress = initialProgress,
                currentPositionMs = clampedInitial,
                trimPreviewActive = keepTrimPreview && it.trimPreviewActive
            )
        }

        try {
            val player = MediaPlayer()
            mediaPlayer = player
            player.setDataSource(record.filePath)
            player.setOnErrorListener { mp, what, extra ->
                if (gen != playbackGeneration) {
                    runCatching { mp.release() }
                    return@setOnErrorListener true
                }
                _uiState.update {
                    it.copy(
                        isPlaying = false,
                        trimPreviewActive = false,
                        toastMessage = "Playback error ($what/$extra). File may use an unsupported codec."
                    )
                }
                stopPlayback()
                true
            }
            player.setOnCompletionListener { mp ->
                if (gen != playbackGeneration) return@setOnCompletionListener
                val currentState = _uiState.value
                if (currentState.trimPreviewActive) {
                    runCatching {
                        mp.seekTo(currentState.trimPreviewStartMs.toInt())
                        mp.start()
                    }
                    return@setOnCompletionListener
                }

                if (currentState.repeatMode == RepeatMode.ONE) {
                    runCatching {
                        mp.seekTo(0)
                        mp.start()
                    }
                    syncPlaybackNotification()
                    return@setOnCompletionListener
                }

                val queue = currentState.playbackQueueIds
                val currentIdx = queue.indexOf(record.id)
                val nextId = if (currentState.autoPlayNext) {
                    when {
                        currentIdx in 0 until queue.lastIndex -> queue[currentIdx + 1]
                        currentState.repeatMode == RepeatMode.ALL && queue.isNotEmpty() -> queue.first()
                        else -> null
                    }
                } else null
                val nextRecord = nextId?.let { id -> libraryRecords.value.firstOrNull { it.id == id } }

                if (nextRecord != null) {
                    val updateDetail = currentState.selectedDetailRecord?.id == record.id
                    viewModelScope.launch {
                        if (gen != playbackGeneration) return@launch
                        startPlayRecord(nextRecord)
                        if (updateDetail) {
                            _uiState.update { it.copy(selectedDetailRecord = nextRecord) }
                        }
                    }
                } else {
                    _uiState.update {
                        it.copy(
                            isPlaying = false,
                            playbackProgress = 0f,
                            currentPositionMs = 0L
                        )
                    }
                    syncPlaybackNotification()
                }
            }
            player.setOnPreparedListener { mp ->
                if (gen != playbackGeneration || mediaPlayer !== mp) {
                    runCatching { mp.release() }
                    return@setOnPreparedListener
                }
                try {
                    val seekTarget = initialPositionMs.coerceIn(0L, record.durationMs.coerceAtLeast(0L))
                    if (seekTarget > 0L) {
                        mp.seekTo(seekTarget.toInt())
                    }
                    val latest = _uiState.value
                    if (latest.playbackSpeed != 1.0f || latest.playbackPitch != 1.0f) {
                        applySpeedAndPitch(mp, latest.playbackSpeed, latest.playbackPitch)
                    }
                    runCatching {
                        AudioEqualizerHelper.attach(
                            player = mp,
                            state = latest.equalizerState,
                            compressDynamics = latest.masteringCompress
                        )
                    }
                    spectrumFeed.attach(getApplication(), mp.audioSessionId) { bands ->
                        if (gen == playbackGeneration) {
                            _uiState.update { it.copy(spectrumBands = bands) }
                        }
                    }
                    isPlayerPrepared = true
                    mp.start()
                    _uiState.update { it.copy(isPlaying = true) }
                    lastPlayedTrackId = record.id
                    viewModelScope.launch { settingsRepository.setLastPlayedTrackId(record.id) }
                    syncPlaybackNotification()
                    startProgressTicker(record.durationMs)
                } catch (e: Exception) {
                    ErrorLogManager.recordNonFatal(
                        tag = "audio_playback_prepared",
                        throwable = e,
                        title = "Audio Playback Start Failed",
                        severity = ErrorSeverity.ERROR,
                        contextMap = mapOf("format" to record.format)
                    )
                    stopPlayback()
                    _uiState.update {
                        it.copy(toastMessage = "Unable to play audio: ${e.localizedMessage ?: "Unsupported format"}")
                    }
                }
            }
            player.prepareAsync()
        } catch (e: Exception) {
            ErrorLogManager.recordNonFatal(
                tag = "audio_playback_start",
                throwable = e,
                title = "Audio Playback Start Failed",
                severity = ErrorSeverity.ERROR,
                contextMap = mapOf("format" to record.format)
            )
            stopPlayback()
            _uiState.update {
                it.copy(toastMessage = "Unable to play audio: ${e.localizedMessage ?: "Unsupported format"}")
            }
        }
    }

    private fun pausePlayback() {
        if (isPlayerPrepared) {
            runCatching { if (mediaPlayer?.isPlaying == true) mediaPlayer?.pause() }
        }
        _uiState.update {
            it.copy(
                isPlaying = false,
                trimPreviewActive = false,
                spectrumBands = List(PlaybackSpectrumFeed.DEFAULT_BAND_COUNT) { 0.08f }
            )
        }
        syncPlaybackNotification()
    }

    private fun resumePlayback() {
        val player = mediaPlayer
        if (player == null || !isPlayerPrepared) {
            _uiState.value.currentlyPlayingRecord?.let { startPlayRecord(it) }
            return
        }
        try {
            player.start()
            val st = _uiState.value
            if (st.playbackSpeed != 1.0f || st.playbackPitch != 1.0f) {
                applySpeedAndPitch(player, st.playbackSpeed, st.playbackPitch)
            }
            _uiState.update { it.copy(isPlaying = true) }
            syncPlaybackNotification()
            _uiState.value.currentlyPlayingRecord?.let { startProgressTicker(it.durationMs) }
        } catch (e: Exception) {
            ErrorLogManager.recordNonFatal(
                tag = "audio_playback_resume",
                throwable = e,
                title = "Playback Resume Failed",
                severity = ErrorSeverity.WARNING
            )
            stopPlayback()
            _uiState.update { it.copy(toastMessage = "Could not resume playback.") }
        }
    }

    fun seekPlayback(fraction: Float) {
        val clamped = fraction.coerceIn(0f, 1f)
        val player = mediaPlayer
        val activeRecord = _uiState.value.currentlyPlayingRecord
        if (player == null || activeRecord == null || !isPlayerPrepared) {
            val detailRecord = activeRecord ?: _uiState.value.selectedDetailRecord ?: return
            val targetMs = (detailRecord.durationMs * clamped).toLong()
            startPlayRecord(detailRecord, initialPositionMs = targetMs)
            return
        }
        val targetPos = (activeRecord.durationMs * clamped).toInt()
        runCatching {
            player.seekTo(targetPos)
            _uiState.update {
                it.copy(playbackProgress = clamped, currentPositionMs = targetPos.toLong())
            }
            syncPlaybackNotification()
        }.onFailure {
            _uiState.update { it.copy(toastMessage = "Unable to seek to selected position.") }
        }
    }

    private fun seekToMs(posMs: Long) {
        val activeRecord = _uiState.value.currentlyPlayingRecord ?: return
        val fraction = if (activeRecord.durationMs > 0L) {
            (posMs.toFloat() / activeRecord.durationMs.toFloat()).coerceIn(0f, 1f)
        } else 0f
        seekPlayback(fraction)
    }

    fun skipPlayback(deltaMs: Long) {
        val player = mediaPlayer ?: return
        if (!isPlayerPrepared) return
        val record = _uiState.value.currentlyPlayingRecord ?: return
        runCatching {
            val current = player.currentPosition.toLong()
            val target = (current + deltaMs).coerceIn(0L, record.durationMs)
            player.seekTo(target.toInt())
            val fraction = if (record.durationMs > 0) target.toFloat() / record.durationMs.toFloat() else 0f
            _uiState.update {
                it.copy(currentPositionMs = target, playbackProgress = fraction)
            }
            syncPlaybackNotification()
        }
    }

    fun setPlaybackSpeed(speed: Float) {
        _uiState.update { it.copy(playbackSpeed = speed) }
        if (isPlayerPrepared) {
            mediaPlayer?.let { player ->
                if (runCatching { player.isPlaying }.getOrDefault(false)) {
                    applySpeedAndPitch(player, speed, _uiState.value.playbackPitch)
                }
            }
        }
        syncPlaybackNotification()
    }

    fun setPlaybackPitch(pitch: Float) {
        _uiState.update { it.copy(playbackPitch = pitch) }
        if (isPlayerPrepared) {
            mediaPlayer?.let { player ->
                if (runCatching { player.isPlaying }.getOrDefault(false)) {
                    applySpeedAndPitch(player, _uiState.value.playbackSpeed, pitch)
                }
            }
        }
    }

    fun stopPlayback(clearTrimPreview: Boolean = true) {
        playbackGeneration++
        isPlayerPrepared = false
        playbackTickerJob?.cancel()
        playbackTickerJob = null
        spectrumFeed.release()
        runCatching { AudioEqualizerHelper.release() }
        val player = mediaPlayer
        mediaPlayer = null
        if (player != null) {
            runCatching { player.setOnPreparedListener(null) }
            runCatching { player.setOnCompletionListener(null) }
            runCatching { player.setOnErrorListener(null) }
            runCatching { if (player.isPlaying) player.stop() }
            runCatching { player.release() }
        }
        _uiState.update {
            it.copy(
                currentlyPlayingRecord = null,
                isPlaying = false,
                playbackProgress = 0f,
                currentPositionMs = 0L,
                spectrumBands = List(PlaybackSpectrumFeed.DEFAULT_BAND_COUNT) { 0.08f },
                trimPreviewActive = if (clearTrimPreview) false else it.trimPreviewActive
            )
        }
        AudioPlaybackService.stop(getApplication())
        updateIdleWidgetState()
        refreshDynamicArtworkAccent()
    }

    private fun updateIdleWidgetState(records: List<AudioEntity> = libraryRecords.value) {
        val lastTrack = records.firstOrNull { it.id == lastPlayedTrackId } ?: records.firstOrNull()
        StudioWidgetProvider.updateWidgetState(
            context = getApplication(),
            title = lastTrack?.title,
            subtitle = lastTrack?.let { "${it.format.uppercase()} • ${it.artist}" },
            isPlaying = false,
            trackCount = records.size
        )
    }

    private fun syncPlaybackNotification() {
        val state = _uiState.value
        val record = state.currentlyPlayingRecord
        if (record == null) {
            AudioPlaybackService.stop(getApplication())
            updateIdleWidgetState()
            refreshDynamicArtworkAccent()
            return
        }
        val queue = state.playbackQueueIds
        val idx = queue.indexOf(record.id)
        val canPrev = idx > 0 || (state.repeatMode == RepeatMode.ALL && queue.size > 1)
        val canNext = idx in 0 until queue.lastIndex || (state.repeatMode == RepeatMode.ALL && queue.size > 1)
        AudioPlaybackService.updatePlayback(
            context = getApplication(),
            title = record.title,
            artist = record.artist,
            album = record.album,
            albumArtUri = record.albumArtUri,
            durationMs = record.durationMs,
            positionMs = state.currentPositionMs,
            isPlaying = state.isPlaying,
            canPrev = canPrev,
            canNext = canNext,
            playbackSpeed = state.playbackSpeed
        )
        StudioWidgetProvider.updateWidgetState(
            context = getApplication(),
            title = record.title,
            subtitle = "${record.format.uppercase()} • ${record.artist}",
            isPlaying = state.isPlaying,
            trackCount = libraryRecords.value.size
        )
        refreshDynamicArtworkAccent()
    }

    private fun startProgressTicker(totalDurationMs: Long) {
        playbackTickerJob?.cancel()
        playbackTickerJob = viewModelScope.launch {
            while (_uiState.value.isPlaying && mediaPlayer != null) {
                tickerPhaseRad = (tickerPhaseRad + 0.45) % (2.0 * Math.PI)
                val current = runCatching { mediaPlayer?.currentPosition?.toLong() ?: 0L }.getOrDefault(0L)
                val state = _uiState.value
                val activeWaveform = state.currentlyPlayingRecord?.waveformList.orEmpty()
                val abStart = state.abLoopStartMs
                val abEnd = state.abLoopEndMs
                if (state.trimPreviewActive && current >= state.trimPreviewEndMs) {
                    val loopStart = state.trimPreviewStartMs.coerceIn(0L, totalDurationMs)
                    runCatching { mediaPlayer?.seekTo(loopStart.toInt()) }
                    val loopProgress = if (totalDurationMs > 0) {
                        (loopStart.toFloat() / totalDurationMs.toFloat()).coerceIn(0f, 1f)
                    } else 0f
                    val nextBands = if (spectrumFeed.isLiveFftActive) state.spectrumBands else {
                        PlaybackSpectrumFeed.sampleWaveformBands(activeWaveform, loopProgress, true, tickerPhaseRad)
                    }
                    _uiState.update {
                        it.copy(playbackProgress = loopProgress, currentPositionMs = loopStart, spectrumBands = nextBands)
                    }
                } else if (state.isAbLoopEnabled && abStart != null && abEnd != null && abEnd > abStart + 200L && current >= abEnd) {
                    val loopStart = abStart.coerceIn(0L, totalDurationMs)
                    runCatching { mediaPlayer?.seekTo(loopStart.toInt()) }
                    val loopProgress = if (totalDurationMs > 0) {
                        (loopStart.toFloat() / totalDurationMs.toFloat()).coerceIn(0f, 1f)
                    } else 0f
                    val nextBands = if (spectrumFeed.isLiveFftActive) state.spectrumBands else {
                        PlaybackSpectrumFeed.sampleWaveformBands(activeWaveform, loopProgress, true, tickerPhaseRad)
                    }
                    _uiState.update {
                        it.copy(playbackProgress = loopProgress, currentPositionMs = loopStart, spectrumBands = nextBands)
                    }
                } else {
                    val progress = if (totalDurationMs > 0) {
                        (current.toFloat() / totalDurationMs.toFloat()).coerceIn(0f, 1f)
                    } else 0f
                    val nextBands = if (spectrumFeed.isLiveFftActive) state.spectrumBands else {
                        PlaybackSpectrumFeed.sampleWaveformBands(activeWaveform, progress, true, tickerPhaseRad)
                    }
                    _uiState.update {
                        it.copy(playbackProgress = progress, currentPositionMs = current, spectrumBands = nextBands)
                    }
                }
                delay(100)
            }
        }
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
                it.copy(toastMessage = if (favorite) "Marked ${ids.size} track(s) as favorites." else "Removed ${ids.size} track(s) from favorites.")
            }
        }
    }

    fun batchExportToMusic(ids: Set<Long>) {
        if (ids.isEmpty()) return
        val targets = libraryRecords.value.filter { it.id in ids }
        viewModelScope.launch(Dispatchers.IO) {
            var exported = 0
            var missing = 0
            for (record in targets) {
                val result = exportToMusicInternal(record)
                if (result.isSuccess) exported++ else missing++
            }
            withContext(Dispatchers.Main) {
                _uiState.update {
                    it.copy(
                        toastMessage = if (missing == 0) {
                            "Exported $exported track(s) to Music/VideoToAudio."
                        } else {
                            "Exported $exported track(s), $missing failed."
                        }
                    )
                }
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

    fun updateMetadata(
        id: Long,
        title: String,
        artist: String,
        album: String,
        genre: String,
        collectionName: String = ""
    ) {
        val cleanTitle = title.trim()
        if (cleanTitle.isEmpty()) {
            emitToast("Title cannot be empty.")
            return
        }
        viewModelScope.launch {
            val record = db.audioRecordDao().getRecordById(id) ?: return@launch
            val cleanArtist = artist.trim().ifEmpty { "Video to Audio Tool" }
            val cleanAlbum = album.trim()
            val cleanGenre = genre.trim().ifEmpty { "General" }
            val cleanCollection = collectionName.trim()
            val coverBytes = withContext(Dispatchers.IO) { readCoverBytes(record.albumArtUri) }
            val audioFile = File(record.filePath)
            withContext(Dispatchers.IO) {
                AudioTagger.writeTags(
                    file = audioFile,
                    formatExt = record.format,
                    title = cleanTitle,
                    artist = cleanArtist,
                    album = cleanAlbum,
                    genre = cleanGenre,
                    year = record.year,
                    coverBytes = coverBytes
                )
            }
            val updatedSize = if (audioFile.exists()) audioFile.length() else record.fileSizeBytes
            val updated = record.copy(
                title = cleanTitle,
                artist = cleanArtist,
                album = cleanAlbum,
                genre = cleanGenre,
                collectionName = cleanCollection,
                fileSizeBytes = updatedSize
            )
            audioRepository.updateRecord(updated)
            _uiState.update { state ->
                state.copy(
                    selectedDetailRecord = if (state.selectedDetailRecord?.id == id) updated else state.selectedDetailRecord,
                    currentlyPlayingRecord = if (state.currentlyPlayingRecord?.id == id) updated else state.currentlyPlayingRecord
                )
            }
            if (_uiState.value.currentlyPlayingRecord?.id == id) {
                syncPlaybackNotification()
            }
            emitToast("Metadata tags embedded & saved.")
        }
    }

    fun batchUpdateCollectionAndTags(
        ids: Set<Long>,
        collectionName: String,
        artist: String,
        album: String,
        genre: String
    ) {
        if (ids.isEmpty()) return
        viewModelScope.launch {
            val cleanCollection = collectionName.trim()
            val cleanArtist = artist.trim()
            val cleanAlbum = album.trim()
            val cleanGenre = genre.trim()

            if (cleanCollection.isNotEmpty()) {
                audioRepository.updateCollectionBatch(ids, cleanCollection)
            }
            val targets = libraryRecords.value.filter { it.id in ids }
            withContext(Dispatchers.IO) {
                targets.forEach { record ->
                    val nextArtist = cleanArtist.ifEmpty { record.artist }
                    val nextAlbum = cleanAlbum.ifEmpty { record.album }
                    val nextGenre = cleanGenre.ifEmpty { record.genre }
                    val nextCollection = cleanCollection.ifEmpty { record.collectionName }
                    val coverBytes = readCoverBytes(record.albumArtUri)
                    val file = File(record.filePath)
                    if (cleanArtist.isNotEmpty() || cleanAlbum.isNotEmpty() || cleanGenre.isNotEmpty()) {
                        AudioTagger.writeTags(
                            file = file,
                            formatExt = record.format,
                            title = record.title,
                            artist = nextArtist,
                            album = nextAlbum,
                            genre = nextGenre,
                            year = record.year,
                            coverBytes = coverBytes
                        )
                    }
                    audioRepository.updateRecord(
                        record.copy(
                            artist = nextArtist,
                            album = nextAlbum,
                            genre = nextGenre,
                            collectionName = nextCollection,
                            fileSizeBytes = if (file.exists()) file.length() else record.fileSizeBytes
                        )
                    )
                }
            }
            emitToast("Updated ${targets.size} track${if (targets.size == 1) "" else "s"}.")
        }
    }

    fun updateCoverArt(recordId: Long, pickedUri: Uri?) {
        viewModelScope.launch {
            val record = db.audioRecordDao().getRecordById(recordId) ?: return@launch
            val newArtUri = if (pickedUri != null) {
                val persisted = CoverArtManager.persistPickedCover(getApplication(), pickedUri, recordId)
                if (persisted == null) {
                    emitToast("Unable to decode selected cover image.")
                    return@launch
                }
                persisted
            } else {
                null
            }

            applyPersistedCoverArt(
                record = record,
                newArtUri = newArtUri,
                toastMessage = if (newArtUri != null) "Cover artwork updated." else "Cover artwork reset."
            )
        }
    }

    private suspend fun applyPersistedCoverArt(
        record: AudioEntity,
        newArtUri: String?,
        toastMessage: String
    ) {
        if (record.albumArtUri != null && record.albumArtUri != newArtUri) {
            CoverArtManager.deleteCoverIfInternal(getApplication(), record.albumArtUri)
        }

        val audioFile = File(record.filePath)
        withContext(Dispatchers.IO) {
            val coverBytes = readCoverBytes(newArtUri)
            AudioTagger.writeTags(
                file = audioFile,
                formatExt = record.format,
                title = record.title,
                artist = record.artist,
                album = record.album,
                genre = record.genre,
                year = record.year,
                coverBytes = coverBytes
            )
        }
        val updated = record.copy(
            albumArtUri = newArtUri,
            fileSizeBytes = if (audioFile.exists()) audioFile.length() else record.fileSizeBytes
        )
        audioRepository.updateRecord(updated)
        _uiState.update { state ->
            state.copy(
                aiCoverBusyTrackId = null,
                aiCoverErrorMessage = null,
                selectedDetailRecord = if (state.selectedDetailRecord?.id == record.id) updated else state.selectedDetailRecord,
                currentlyPlayingRecord = if (state.currentlyPlayingRecord?.id == record.id) updated else state.currentlyPlayingRecord,
                toastMessage = toastMessage,
                toastCanUndo = false,
                toastId = nextToastId++
            )
        }
        if (_uiState.value.currentlyPlayingRecord?.id == record.id) {
            syncPlaybackNotification()
        }
        refreshDynamicArtworkAccent()
    }

    // Manual Split Markers, Batch Chapter Splitting & Offline Speech Cues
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

    fun splitTrackIntoChapters(record: AudioEntity, chapters: List<ChapterMarker>) {
        val validChapters = chapters.filter { it.endMs - it.startMs >= 500L }
        if (validChapters.size < 2) {
            emitToast("Need at least 2 sections (0.5s+ each) to split.")
            return
        }
        val sourceFile = File(record.filePath)
        if (!sourceFile.exists()) {
            emitToast("Source audio file missing.")
            return
        }
        if (_uiState.value.isDetailBusy) return

        viewModelScope.launch {
            _uiState.update { it.copy(isDetailBusy = true) }
            AudioExtractionService.start(getApplication(), "Splitting ${record.title}")
            val targetFormat = OutputFormat.entries.firstOrNull {
                it.ext.equals(record.format, ignoreCase = true)
            } ?: OutputFormat.M4A
            val collectionTitle = record.collectionName.ifBlank { record.title }
            var savedCount = 0

            try {
                for ((idx, ch) in validChapters.withIndex()) {
                    AudioExtractionService.update(
                        getApplication(),
                        "${record.title} (${idx + 1}/${validChapters.size})",
                        ((idx * 100) / validChapters.size)
                    )
                    val chapterTitle = "${record.title} - ${ch.title}"
                    val ok = runAudioTransform(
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
                emitToast("Split into $savedCount chapter tracks in \"$collectionTitle\".")
            } finally {
                _uiState.update { it.copy(isDetailBusy = false) }
                AudioExtractionService.stop(getApplication())
            }
        }
    }

    fun generateSpeechCues(record: AudioEntity) {
        val file = File(record.filePath)
        if (!file.exists()) {
            emitToast("Audio file missing on device.")
            return
        }
        if (_uiState.value.isDetailBusy) return
        viewModelScope.launch {
            _uiState.update { it.copy(isDetailBusy = true) }
            try {
                val segments = SilenceDetector.detectSpeechCues(file, record.durationMs)
                if (segments.isEmpty()) {
                    emitToast("No distinct speech pauses detected.")
                    return@launch
                }
                val srtText = SrtCodec.formatSrt(segments)
                audioRepository.updateTranscript(record.id, srtText)
                _uiState.update { state ->
                    state.copy(
                        selectedDetailRecord = if (state.selectedDetailRecord?.id == record.id) {
                            state.selectedDetailRecord.copy(transcriptText = srtText)
                        } else state.selectedDetailRecord
                    )
                }
                emitToast("Generated ${segments.size} timed speech cues.")
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                emitToast("Could not detect speech cues: ${e.localizedMessage ?: "Decode error"}")
            } finally {
                _uiState.update { it.copy(isDetailBusy = false) }
            }
        }
    }

    fun bakePlaybackEffects(record: AudioEntity) {
        val state = _uiState.value
        if (state.isDetailBusy) return
        val fx = Effects(
            eqBands = if (state.equalizerState.isEnabled) state.equalizerState.bandLevels else emptyList(),
            bassBoostStrength = if (state.equalizerState.isEnabled) state.equalizerState.bassBoostStrength else 0,
            vocalEnhancer = state.equalizerState.isEnabled && state.equalizerState.vocalEnhancer,
            bakeSpeed = state.playbackSpeed,
            bakePitch = state.playbackPitch,
            compressDynamics = state.masteringCompress,
            vocalRemover = state.masteringVocalRemover && record.channels >= 2
        )
        if (!fx.hasBakedEq() && !fx.hasBakedSpeedOrPitch() && !fx.hasMasteringFx()) {
            emitToast("Enable Speed, Pitch, Equalizer, or Mastering FX before rendering.")
            return
        }
        val sourceFile = File(record.filePath)
        if (!sourceFile.exists()) {
            emitToast("Source audio file missing.")
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isDetailBusy = true) }
            emitToast("Rendering audio with Mastering & FX...")
            val targetFormat = OutputFormat.entries.firstOrNull {
                it.ext.equals(record.format, ignoreCase = true) && it != OutputFormat.ORIGINAL
            } ?: OutputFormat.M4A
            runAudioTransform(
                record = record,
                sourceFile = sourceFile,
                targetFormat = targetFormat,
                newTitle = "${record.title} (Studio FX)",
                trim = null,
                effects = fx,
                successMessage = "Rendered Studio FX copy saved to Library."
            )
        }
    }

    // Real Audio Trimming routed through Audio Engines
    fun trimAndSaveRecord(record: AudioEntity, startMs: Long, endMs: Long) {
        if (_uiState.value.isDetailBusy) return
        if (endMs - startMs < 500L) {
            emitToast("Trim selection must be at least 0.5 seconds.")
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isDetailBusy = true, toastMessage = "Trimming audio segment...", toastCanUndo = false) }
            val sourceFile = File(record.filePath)
            if (!sourceFile.exists()) {
                _uiState.update { it.copy(isDetailBusy = false, toastMessage = "Source audio file missing.") }
                return@launch
            }

            val targetFormat = OutputFormat.entries.firstOrNull { it.ext.equals(record.format, ignoreCase = true) }
                ?: OutputFormat.M4A
            runAudioTransform(
                record = record,
                sourceFile = sourceFile,
                targetFormat = targetFormat,
                newTitle = "${record.title} (Trimmed)",
                trim = Trim(startMs, endMs),
                successMessage = "Trimmed clip saved to Library."
            )
        }
    }

    // Real Format Transcoding routed through Audio Engines
    fun transcodeRecord(record: AudioEntity, targetFormat: OutputFormat) {
        if (_uiState.value.isDetailBusy) return
        viewModelScope.launch {
            _uiState.update { it.copy(isDetailBusy = true, toastMessage = "Transcoding to ${targetFormat.label}...", toastCanUndo = false) }
            val sourceFile = File(record.filePath)
            if (!sourceFile.exists()) {
                _uiState.update { it.copy(isDetailBusy = false, toastMessage = "Source audio file missing.") }
                return@launch
            }

            runAudioTransform(
                record = record,
                sourceFile = sourceFile,
                targetFormat = targetFormat,
                newTitle = "${record.title} (${targetFormat.name})",
                trim = null,
                successMessage = "Saved ${targetFormat.label} copy to Library."
            )
        }
    }

    private suspend fun runAudioTransform(
        record: AudioEntity,
        sourceFile: File,
        targetFormat: OutputFormat,
        newTitle: String,
        trim: Trim?,
        effects: Effects = Effects(),
        collectionOverride: String? = null,
        suppressUiFinish: Boolean = false,
        successMessage: String
    ): Boolean {
        val jobId = UUID.randomUUID().toString()
        var tempFile: File? = null
        try {
            val sourceUri = FileProvider.getUriForFile(
                getApplication(),
                "${getApplication<Application>().packageName}.provider",
                sourceFile
            )
            val probe = MediaProber.probe(getApplication(), sourceUri)
            if (!probe.isConvertible) {
                throw IllegalStateException(probe.probeError ?: "Audio stream could not be decoded.")
            }

            val baseName = newTitle.replace(Regex("""[^\w.-]"""), "_")
            val jobSpec = JobSpec(
                jobId = jobId,
                sourceId = sourceUri.toString(),
                format = targetFormat,
                bitrateKbps = if (targetFormat.hasBitrate) record.bitrateKbps.coerceAtLeast(128) else null,
                sampleRateHz = record.sampleRateHz,
                channels = record.channels,
                selectedAudioTrackIndex = 0,
                trim = trim,
                effects = effects,
                outputBaseName = baseName,
                artist = record.artist,
                album = record.album
            )

            val engine = engineRouter.select(jobSpec, probe)
            val resolvedExt = engineRouter.resolveExtension(jobSpec, probe)
            val resolvedMime = engineRouter.resolveMime(jobSpec, probe)
            val resolvedTempFile = outputRepository.jobTempFile(jobId, resolvedExt)
            tempFile = resolvedTempFile

            var finishedEvent: EngineEvent.Finished? = null
            engine.run(getApplication(), jobSpec, probe, resolvedTempFile).collect { event ->
                if (event is EngineEvent.Finished) {
                    finishedEvent = event
                }
            }

            val finished = finishedEvent ?: throw IllegalStateException("Audio processing did not complete.")
            if (!outputRepository.verifyTemp(resolvedTempFile, finished.durationMs)) {
                throw IllegalStateException("Generated audio file failed verification.")
            }

            val coverBytes = withContext(Dispatchers.IO) { readCoverBytes(record.albumArtUri) }
            withContext(Dispatchers.IO) {
                AudioTagger.writeTags(
                    file = resolvedTempFile,
                    formatExt = resolvedExt,
                    title = newTitle,
                    artist = record.artist,
                    album = record.album,
                    genre = record.genre,
                    year = record.year,
                    coverBytes = coverBytes
                )
            }

            val published = outputRepository.publish(
                tempFile = resolvedTempFile,
                finalName = "${baseName}_${System.currentTimeMillis()}.$resolvedExt",
                mimeType = resolvedMime,
                artist = record.artist,
                album = record.album
            ).getOrThrow()

            val newRecord = AudioEntity(
                title = newTitle,
                artist = record.artist,
                album = record.album,
                genre = record.genre,
                year = record.year,
                albumArtUri = record.albumArtUri,
                originalFileName = record.originalFileName,
                outputFileName = published.file.name,
                filePath = published.file.absolutePath,
                uriString = published.uri.toString(),
                format = resolvedExt,
                bitrateKbps = finished.bitrateKbps,
                sampleRateHz = finished.sampleRate,
                channels = finished.channels,
                durationMs = finished.durationMs,
                fileSizeBytes = published.file.length(),
                waveformPoints = finished.waveformPoints,
                transcriptText = if (trim == null) record.transcriptText else "",
                lyricsText = if (trim == null) record.lyricsText else "",
                collectionName = collectionOverride ?: record.collectionName
            )

            audioRepository.insertRecord(newRecord)
            if (!suppressUiFinish) {
                refreshStorageStats()
                if (successMessage.isNotBlank()) emitToast(successMessage)
            }
            return true
        } catch (ce: CancellationException) {
            tempFile?.delete()
            throw ce
        } catch (e: Exception) {
            tempFile?.delete()
            ErrorLogManager.recordNonFatal(
                tag = "audio_transform",
                throwable = e,
                title = "Audio Transform Failed",
                severity = ErrorSeverity.ERROR,
                contextMap = mapOf("targetFormat" to targetFormat.name, "hasTrim" to (trim != null).toString())
            )
            if (!suppressUiFinish) {
                emitToast("Processing failed: ${e.localizedMessage ?: "Unsupported operation"}")
            }
            return false
        } finally {
            if (!suppressUiFinish) {
                _uiState.update { it.copy(isDetailBusy = false) }
            }
        }
    }

    fun exportToMusic(record: AudioEntity) {
        viewModelScope.launch(Dispatchers.IO) {
            val res = exportToMusicInternal(record)
            res.onFailure { err ->
                ErrorLogManager.recordNonFatal(
                    tag = "export_music_mediastore",
                    throwable = err,
                    title = "Export to Music Failed",
                    severity = ErrorSeverity.ERROR,
                    contextMap = mapOf("format" to record.format)
                )
            }
            withContext(Dispatchers.Main) {
                _uiState.update {
                    it.copy(
                        toastMessage = res.getOrElse { err ->
                            "Export failed: ${err.localizedMessage ?: "File missing"}"
                        }
                    )
                }
            }
        }
    }

    private fun exportToMusicInternal(record: AudioEntity): Result<String> = runCatching {
        val file = File(record.filePath)
        if (!file.exists()) throw IllegalStateException("Audio file missing on device.")

        val mimeType = when (record.format.lowercase()) {
            "wav" -> "audio/wav"
            "mp3" -> "audio/mpeg"
            "m4a", "aac" -> "audio/mp4"
            "flac" -> "audio/flac"
            "ogg" -> "audio/ogg"
            else -> "audio/*"
        }

        val cleanArtist = if (record.artist.isNotBlank() && record.artist != "Unknown Artist") {
            record.artist.replace(Regex("""[^\w.-]"""), "_")
        } else null

        val cleanAlbum = if (record.album.isNotBlank()) {
            record.album.replace(Regex("""[^\w.-]"""), "_")
        } else null

        val subfolder = when {
            cleanArtist != null && cleanAlbum != null ->
                "${Environment.DIRECTORY_MUSIC}/VideoToAudio/$cleanArtist/$cleanAlbum"
            cleanArtist != null ->
                "${Environment.DIRECTORY_MUSIC}/VideoToAudio/$cleanArtist"
            else ->
                "${Environment.DIRECTORY_MUSIC}/VideoToAudio"
        }

        val values = ContentValues().apply {
            put(MediaStore.Audio.Media.DISPLAY_NAME, record.outputFileName)
            put(MediaStore.Audio.Media.MIME_TYPE, mimeType)
            put(MediaStore.Audio.Media.IS_MUSIC, 1)
            if (record.artist.isNotBlank()) put(MediaStore.Audio.Media.ARTIST, record.artist)
            if (record.album.isNotBlank()) put(MediaStore.Audio.Media.ALBUM, record.album)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.Audio.Media.RELATIVE_PATH, subfolder)
            }
        }
        val collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        } else {
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        }
        val uri = getApplication<Application>().contentResolver.insert(collection, values)
            ?: throw IllegalStateException("Could not create MediaStore entry.")
        getApplication<Application>().contentResolver.openOutputStream(uri)?.use { os ->
            FileInputStream(file).use { it.copyTo(os) }
        } ?: throw IllegalStateException("Could not open MediaStore stream.")

        "Saved to $subfolder/${record.outputFileName}"
    }

    fun exportToRingtone(record: AudioEntity) {
        viewModelScope.launch(Dispatchers.IO) {
            val file = File(record.filePath)
            if (!file.exists()) {
                withContext(Dispatchers.Main) {
                    _uiState.update { it.copy(toastMessage = "Audio file missing on device.") }
                }
                return@launch
            }

            val mimeType = when (record.format.lowercase()) {
                "wav" -> "audio/wav"
                "mp3" -> "audio/mpeg"
                "m4a", "aac" -> "audio/mp4"
                else -> "audio/*"
            }

            try {
                val values = ContentValues().apply {
                    put(MediaStore.Audio.Media.DISPLAY_NAME, record.outputFileName)
                    put(MediaStore.Audio.Media.MIME_TYPE, mimeType)
                    put(MediaStore.Audio.Media.IS_RINGTONE, 1)
                    put(MediaStore.Audio.Media.IS_NOTIFICATION, 1)
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        put(MediaStore.Audio.Media.RELATIVE_PATH, Environment.DIRECTORY_RINGTONES)
                    }
                }
                val collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
                } else {
                    MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
                }
                getApplication<Application>().contentResolver.insert(collection, values)?.let { uri ->
                    getApplication<Application>().contentResolver.openOutputStream(uri)?.use { os ->
                        FileInputStream(file).use { it.copyTo(os) }
                    }
                }
                withContext(Dispatchers.Main) {
                    _uiState.update { it.copy(toastMessage = "Saved to Ringtones: ${record.outputFileName}") }
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    _uiState.update {
                        it.copy(toastMessage = "Export failed: ${e.localizedMessage ?: "Permission denied"}")
                    }
                }
            }
        }
    }

    // Sleep Timer
    fun setSleepTimerDialogVisible(visible: Boolean) {
        _uiState.update { it.copy(showSleepTimerDialog = visible) }
    }

    fun startSleepTimer(minutes: Int) {
        sleepTimerJob?.cancel()
        val totalSeconds = minutes * 60L
        _uiState.update {
            it.copy(
                sleepTimerRemainingSeconds = totalSeconds,
                showSleepTimerDialog = false,
                toastMessage = "Sleep timer set for $minutes min."
            )
        }

        sleepTimerJob = viewModelScope.launch {
            var remaining = totalSeconds
            while (remaining > 0) {
                delay(1000L)
                remaining--
                _uiState.update { it.copy(sleepTimerRemainingSeconds = remaining) }

                if (remaining in 1..30) {
                    val fadeFraction = (remaining.toFloat() / 30f).coerceIn(0f, 1f)
                    runCatching { mediaPlayer?.setVolume(fadeFraction, fadeFraction) }
                }
            }

            pausePlayback()
            runCatching { mediaPlayer?.setVolume(1.0f, 1.0f) }

            _uiState.update {
                it.copy(
                    sleepTimerRemainingSeconds = null,
                    toastMessage = "Sleep timer expired. Playback paused."
                )
            }
        }
    }

    fun cancelSleepTimer() {
        sleepTimerJob?.cancel()
        sleepTimerJob = null
        runCatching { mediaPlayer?.setVolume(1.0f, 1.0f) }
        _uiState.update {
            it.copy(
                sleepTimerRemainingSeconds = null,
                showSleepTimerDialog = false,
                toastMessage = "Sleep timer cancelled."
            )
        }
    }

    fun setRingtone(record: AudioEntity) {
        viewModelScope.launch {
            val res = RingtoneAssigner.assignAsRingtone(getApplication(), record)
            res.onFailure { err ->
                ErrorLogManager.recordNonFatal(
                    tag = "ringtone_assign",
                    throwable = err,
                    title = "Ringtone Assignment Failed",
                    severity = ErrorSeverity.WARNING
                )
            }
            _uiState.update {
                it.copy(toastMessage = res.getOrElse { err -> "Failed to set ringtone: ${err.localizedMessage}" })
            }
        }
    }

    fun createShareIntentSafe(record: AudioEntity): Result<Intent> {
        return runCatching { audioRepository.createShareIntent(record) }
            .onFailure { err ->
                ErrorLogManager.recordNonFatal(
                    tag = "audio_share_intent",
                    throwable = err,
                    title = "Audio Share Failed",
                    severity = ErrorSeverity.WARNING,
                    contextMap = mapOf("format" to record.format)
                )
                _uiState.update {
                    it.copy(toastMessage = err.localizedMessage ?: "Cannot share missing audio file.")
                }
            }
    }

    fun clearToast() {
        _uiState.update { it.copy(toastMessage = null, toastCanUndo = false) }
    }

    // ==================== AI Studio Intelligence (Firebase AI Logic) ====================

    fun startAiTranscription(record: AudioEntity) {
        if (_uiState.value.aiBusyTrackId != null) return
        aiJob?.cancel()
        aiJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    aiBusyTrackId = record.id,
                    aiStreamingTranscript = "",
                    aiStatusMessage = "Preparing audio for Gemini AI...",
                    aiErrorMessage = null
                )
            }
            aiAssistant.transcribeSrtStream(getApplication(), record).collect { ev ->
                when (ev) {
                    AiStreamEvent.Preparing -> {
                        _uiState.update { it.copy(aiStatusMessage = "Uploading audio to Gemini...") }
                    }
                    is AiStreamEvent.Streaming -> {
                        _uiState.update {
                            it.copy(
                                aiStatusMessage = "Streaming timed captions...",
                                aiStreamingTranscript = ev.partialText
                            )
                        }
                    }
                    is AiStreamEvent.Completed -> {
                        audioRepository.updateTranscript(record.id, ev.text)
                        _uiState.update { state ->
                            state.copy(
                                aiBusyTrackId = null,
                                aiStreamingTranscript = null,
                                aiStatusMessage = null,
                                selectedDetailRecord = if (state.selectedDetailRecord?.id == record.id) {
                                    state.selectedDetailRecord.copy(transcriptText = ev.text)
                                } else state.selectedDetailRecord
                            )
                        }
                        emitToast(
                            if (ev.usedCompressedPreview) {
                                "AI transcript saved (optimized preview audio)."
                            } else {
                                "AI SRT transcript generated & saved."
                            }
                        )
                    }
                    is AiStreamEvent.Error -> {
                        _uiState.update {
                            it.copy(
                                aiBusyTrackId = null,
                                aiStreamingTranscript = null,
                                aiStatusMessage = null,
                                aiErrorMessage = ev.message
                            )
                        }
                    }
                }
            }
        }
    }

    fun generateAiSyncedLrc(record: AudioEntity) {
        if (_uiState.value.aiBusyTrackId != null) return
        aiJob?.cancel()
        aiJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    aiBusyTrackId = record.id,
                    aiStatusMessage = "Generating synced LRC lyrics with Gemini...",
                    aiErrorMessage = null
                )
            }
            val res = aiAssistant.generateSyncedLrc(getApplication(), record)
            res.onSuccess { lrc ->
                audioRepository.updateLyrics(record.id, lrc)
                _uiState.update { state ->
                    state.copy(
                        aiBusyTrackId = null,
                        aiStatusMessage = null,
                        selectedDetailRecord = if (state.selectedDetailRecord?.id == record.id) {
                            state.selectedDetailRecord.copy(lyricsText = lrc)
                        } else state.selectedDetailRecord
                    )
                }
                emitToast("AI synced LRC lyrics saved.")
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        aiBusyTrackId = null,
                        aiStatusMessage = null,
                        aiErrorMessage = err.localizedMessage ?: "AI LRC sync failed."
                    )
                }
            }
        }
    }

    fun analyzeAiInsights(record: AudioEntity) {
        if (_uiState.value.aiBusyTrackId != null) return
        aiJob?.cancel()
        aiJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    aiBusyTrackId = record.id,
                    aiStatusMessage = "Analyzing chapters, summary & smart tags...",
                    aiErrorMessage = null
                )
            }
            val res = aiAssistant.analyzeTrackInsights(getApplication(), record)
            res.onSuccess { insights ->
                audioRepository.updateAiInsights(record.id, insights.smartTags, insights.summary)
                val joinedTags = insights.smartTags.joinToString(", ")
                _uiState.update { state ->
                    state.copy(
                        aiBusyTrackId = null,
                        aiStatusMessage = null,
                        aiInsightsByTrack = state.aiInsightsByTrack + (record.id to insights),
                        selectedDetailRecord = if (state.selectedDetailRecord?.id == record.id) {
                            state.selectedDetailRecord.copy(
                                smartTags = joinedTags,
                                aiSummary = insights.summary
                            )
                        } else state.selectedDetailRecord
                    )
                }
                emitToast("AI summary, tags & ${insights.chapters.size} chapters ready.")
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        aiBusyTrackId = null,
                        aiStatusMessage = null,
                        aiErrorMessage = err.localizedMessage ?: "AI analysis failed."
                    )
                }
            }
        }
    }

    fun applyAiMetadataAndChapters(record: AudioEntity, insights: AiTrackInsights) {
        val nextArtist = insights.suggestedArtist.ifBlank { record.artist }
        val nextGenre = insights.suggestedGenre.ifBlank { record.genre }
        updateMetadata(
            id = record.id,
            title = insights.suggestedTitle.ifBlank { record.title },
            artist = nextArtist,
            album = record.album,
            genre = nextGenre,
            collectionName = record.collectionName
        )
        if (insights.chapters.size >= 2 && record.durationMs > 0L) {
            val splitPoints = insights.chapters.drop(1).map { it.startMs }.filter { it in 500L until record.durationMs }
            if (splitPoints.isNotEmpty()) {
                _uiState.update { state ->
                    state.copy(manualSplitMarkersMs = state.manualSplitMarkersMs + (record.id to splitPoints))
                }
            }
        }
        emitToast("Applied AI title, tags & chapter markers.")
    }

    fun cancelAiJob() {
        aiJob?.cancel()
        aiJob = null
        _uiState.update {
            it.copy(
                aiBusyTrackId = null,
                aiQueuedTrackIds = emptySet(),
                aiStreamingTranscript = null,
                aiStatusMessage = null
            )
        }
    }

    fun generateAiCoverArt(
        record: AudioEntity,
        style: CoverArtStyle,
        customPrompt: String,
        useProModel: Boolean = true,
        remixExistingCover: Boolean = false
    ) {
        if (_uiState.value.aiCoverBusyTrackId != null) return
        aiCoverJob?.cancel()
        aiCoverJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    aiCoverBusyTrackId = record.id,
                    aiCoverErrorMessage = null
                )
            }
            val remixBitmap = if (remixExistingCover && !record.albumArtUri.isNullOrBlank()) {
                withContext(Dispatchers.IO) {
                    CoverArtManager.loadBitmapForSession(getApplication(), record.albumArtUri, 768)
                }
            } else null

            if (remixExistingCover && remixBitmap == null) {
                _uiState.update {
                    it.copy(
                        aiCoverBusyTrackId = null,
                        aiCoverErrorMessage = "Unable to load the current cover image for remixing."
                    )
                }
                return@launch
            }

            val result = aiAssistant.generateAlbumCoverArt(
                context = getApplication(),
                record = record,
                style = style,
                customPrompt = customPrompt,
                useProModel = useProModel,
                remixSourceBitmap = remixBitmap
            )
            result.onSuccess { generatedBitmap ->
                val latestRecord = db.audioRecordDao().getRecordById(record.id) ?: record
                val persistedUri = CoverArtManager.persistGeneratedCover(
                    context = getApplication(),
                    bitmap = generatedBitmap,
                    recordId = record.id
                )
                if (!generatedBitmap.isRecycled) {
                    generatedBitmap.recycle()
                }
                if (persistedUri == null) {
                    _uiState.update {
                        it.copy(
                            aiCoverBusyTrackId = null,
                            aiCoverErrorMessage = "Generated artwork could not be saved to device storage."
                        )
                    }
                    return@onSuccess
                }
                applyPersistedCoverArt(
                    record = latestRecord,
                    newArtUri = persistedUri,
                    toastMessage = if (remixExistingCover) "Remixed cover art applied." else "Nano Banana cover art applied."
                )
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        aiCoverBusyTrackId = null,
                        aiCoverErrorMessage = err.localizedMessage ?: "AI cover generation failed."
                    )
                }
            }
        }
    }

    fun cancelAiCoverJob() {
        aiCoverJob?.cancel()
        aiCoverJob = null
        _uiState.update { it.copy(aiCoverBusyTrackId = null) }
    }

    fun clearAiCoverError() {
        _uiState.update { it.copy(aiCoverErrorMessage = null) }
    }

    // ==================== Voiceover Auto-Ducking Mixer ====================

    fun setVoiceoverDuckSheetVisible(visible: Boolean) {
        _uiState.update {
            it.copy(
                showVoiceoverDuckSheet = visible,
                duckingProgress = if (visible) null else it.duckingProgress,
                duckingStage = if (visible) null else it.duckingStage
            )
        }
    }

    fun runVoiceoverDucking(
        voiceoverRecord: AudioEntity,
        musicBedRecord: AudioEntity,
        outputTitle: String,
        outputFormat: OutputFormat,
        duckDepthDb: Float,
        bedBaseGain: Float,
        threshold: Float,
        loopBed: Boolean
    ) {
        if (_uiState.value.duckingProgress != null) return
        ErrorLogManager.recordBreadcrumb("Ducking", "Started voiceover ducking mix (${outputFormat.name})")
        viewModelScope.launch {
            val cleanTitle = outputTitle.trim().ifEmpty { "${voiceoverRecord.title} (Ducked Mix)" }
            val ext = if (outputFormat == OutputFormat.WAV) "wav" else "m4a"
            val tempOut = File(getApplication<Application>().cacheDir, "duck_out_${System.currentTimeMillis()}.$ext")
            _uiState.update { it.copy(duckingProgress = 0.05f, duckingStage = "Starting sidechain mixer...") }

            val res = VoiceoverDuckingEngine.mix(
                context = getApplication(),
                spec = VoiceoverDuckingSpec(
                    voiceoverFile = File(voiceoverRecord.filePath),
                    musicBedFile = File(musicBedRecord.filePath),
                    outFile = tempOut,
                    outputFormat = outputFormat,
                    duckDepthDb = duckDepthDb,
                    threshold = threshold,
                    bedBaseGain = bedBaseGain,
                    loopBedToMatchVoice = loopBed
                ),
                onProgress = { frac, stage ->
                    _uiState.update { it.copy(duckingProgress = frac, duckingStage = stage) }
                }
            )

            res.onSuccess { mixed ->
                val coverBytes = withContext(Dispatchers.IO) { readCoverBytes(voiceoverRecord.albumArtUri) }
                withContext(Dispatchers.IO) {
                    AudioTagger.writeTags(
                        file = mixed.file,
                        formatExt = mixed.formatExt,
                        title = cleanTitle,
                        artist = voiceoverRecord.artist,
                        album = "Voiceover Studio",
                        genre = "Podcast",
                        year = "",
                        coverBytes = coverBytes
                    )
                }
                val safeName = cleanTitle.replace(Regex("""[^\w.-]"""), "_")
                val published = withContext(Dispatchers.IO) {
                    outputRepository.publish(
                        tempFile = mixed.file,
                        finalName = "${safeName}_${System.currentTimeMillis()}.${mixed.formatExt}",
                        mimeType = mixed.mimeType,
                        artist = voiceoverRecord.artist,
                        album = "Voiceover Studio"
                    )
                }.getOrNull()

                if (published != null) {
                    audioRepository.insertRecord(
                        AudioEntity(
                            title = cleanTitle,
                            artist = voiceoverRecord.artist,
                            album = "Voiceover Studio",
                            genre = "Podcast",
                            albumArtUri = voiceoverRecord.albumArtUri,
                            originalFileName = "${voiceoverRecord.title} + ${musicBedRecord.title}",
                            outputFileName = published.file.name,
                            filePath = published.file.absolutePath,
                            uriString = published.uri.toString(),
                            format = mixed.formatExt,
                            bitrateKbps = mixed.bitrateKbps,
                            sampleRateHz = mixed.sampleRateHz,
                            channels = mixed.channels,
                            durationMs = mixed.durationMs,
                            fileSizeBytes = published.file.length(),
                            waveformPoints = mixed.waveformPoints,
                            collectionName = "Voiceover Studio"
                        )
                    )
                    refreshStorageStats()
                    _uiState.update {
                        it.copy(
                            showVoiceoverDuckSheet = false,
                            duckingProgress = null,
                            duckingStage = null,
                            activeTab = Tab.LIBRARY
                        )
                    }
                    emitToast("Voiceover ducked mix saved to Library.")
                } else {
                    tempOut.delete()
                    ErrorLogManager.recordNonFatal(
                        tag = "voiceover_duck_publish",
                        title = "Voiceover Mix Publish Failed",
                        message = "Failed to publish mixed audio.",
                        severity = ErrorSeverity.ERROR
                    )
                    _uiState.update { it.copy(duckingProgress = null, duckingStage = null) }
                    emitToast("Failed to publish mixed audio.")
                }
            }.onFailure { err ->
                tempOut.delete()
                ErrorLogManager.recordNonFatal(
                    tag = "voiceover_duck",
                    throwable = err,
                    title = "Voiceover Ducking Mix Failed",
                    severity = ErrorSeverity.ERROR,
                    contextMap = mapOf("format" to outputFormat.name)
                )
                _uiState.update { it.copy(duckingProgress = null, duckingStage = null) }
                emitToast("Ducking mix failed: ${err.localizedMessage ?: "Unsupported input"}")
            }
        }
    }

    // ==================== Audiogram MP4 Video Export ====================

    fun openAudiogramSheet(record: AudioEntity) {
        audiogramJob?.cancel()
        _uiState.update {
            it.copy(
                audiogramTargetRecord = record,
                audiogramProgress = null,
                audiogramExportedFile = null
            )
        }
    }

    fun closeAudiogramSheet() {
        audiogramJob?.cancel()
        audiogramJob = null
        _uiState.update {
            it.copy(
                audiogramTargetRecord = null,
                audiogramProgress = null,
                audiogramExportedFile = null
            )
        }
    }

    fun exportAudiogram(record: AudioEntity, aspect: AudiogramAspect, includeCaptions: Boolean) {
        if (audiogramJob?.isActive == true) return
        ErrorLogManager.recordBreadcrumb("Audiogram", "Started audiogram export (${aspect.name})")
        val isDark = resolveIsDarkTheme(_uiState.value.appearanceMode)
        val accentInt = (_uiState.value.dynamicArtworkAccent ?: _uiState.value.accentPalette.resolveColor(isDark)).toArgb()
        audiogramJob = viewModelScope.launch {
            _uiState.update { it.copy(audiogramProgress = 0.02f, audiogramExportedFile = null) }
            val res = AudiogramVideoExporter.exportMp4(
                context = getApplication(),
                record = record,
                aspect = aspect,
                accentColorInt = accentInt,
                includeCaptions = includeCaptions,
                onProgress = { frac ->
                    _uiState.update { it.copy(audiogramProgress = frac) }
                }
            )
            res.onSuccess { file ->
                _uiState.update { it.copy(audiogramProgress = null, audiogramExportedFile = file) }
                emitToast("Audiogram MP4 ready to save or share.")
            }.onFailure { err ->
                ErrorLogManager.recordNonFatal(
                    tag = "audiogram_export",
                    throwable = err,
                    title = "Audiogram Video Export Failed",
                    severity = ErrorSeverity.ERROR,
                    contextMap = mapOf("aspect" to aspect.name, "captions" to includeCaptions.toString())
                )
                _uiState.update { it.copy(audiogramProgress = null, audiogramExportedFile = null) }
                emitToast("Audiogram export failed: ${err.localizedMessage ?: "Encoder unavailable"}")
            }
        }
    }

    fun saveAudiogramToMovies(file: File, title: String) {
        viewModelScope.launch(Dispatchers.IO) {
            val res = AudiogramVideoExporter.saveToMovies(getApplication(), file, title)
            withContext(Dispatchers.Main) {
                res.onSuccess {
                    emitToast("Saved audiogram to Movies/VideoToAudio.")
                }.onFailure { err ->
                    ErrorLogManager.recordNonFatal(
                        tag = "audiogram_save",
                        throwable = err,
                        title = "Save Audiogram to Movies Failed",
                        severity = ErrorSeverity.ERROR
                    )
                    emitToast("Save failed: ${err.localizedMessage ?: "Permission denied"}")
                }
            }
        }
    }

    fun createAudiogramShareIntent(file: File, title: String): Intent =
        AudiogramVideoExporter.createShareIntent(getApplication(), file, title)

    // ==================== Playlists ====================

    fun createPlaylist(name: String, description: String = "", initialTrackIds: List<Long> = emptyList()) {
        viewModelScope.launch {
            audioRepository.createPlaylist(
                name = name,
                description = description,
                initialTrackIds = initialTrackIds
            )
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

    fun playPlaylist(playlistWithTracks: PlaylistWithTracks) {
        val tracks = playlistWithTracks.tracks
        if (tracks.isEmpty()) {
            emitToast("Playlist has no tracks yet.")
            return
        }
        val ids = tracks.map { it.id }
        _uiState.update {
            it.copy(
                baseQueueIds = ids,
                playbackQueueIds = if (it.isShuffleEnabled) PlaybackQueueHelper.buildShuffledQueue(ids, ids.first()) else ids
            )
        }
        togglePlayRecord(tracks.first())
    }

    // ==================== Full Studio Backup & Restore (.zip) ====================

    fun exportFullBackupToUri(uri: Uri) {
        if (_uiState.value.backupProgress != null) return
        ErrorLogManager.recordBreadcrumb("Settings", "Started full studio backup export")
        viewModelScope.launch {
            _uiState.update { it.copy(backupProgress = 0.05f) }
            val res = StudioBackupManager.exportFullBackup(
                context = getApplication(),
                targetUri = uri,
                audioRepository = audioRepository,
                settingsRepository = settingsRepository,
                onProgress = { frac ->
                    _uiState.update { it.copy(backupProgress = frac) }
                }
            )
            _uiState.update { it.copy(backupProgress = null) }
            res.onSuccess { count ->
                emitToast("Backed up $count track${if (count == 1) "" else "s"} & playlists to ZIP.")
            }.onFailure { err ->
                ErrorLogManager.recordNonFatal(
                    tag = "backup_export",
                    throwable = err,
                    title = "Studio Backup Export Failed",
                    severity = ErrorSeverity.ERROR
                )
                emitToast("Backup failed: ${err.localizedMessage ?: "Write error"}")
            }
        }
    }

    fun restoreFullBackupFromUri(uri: Uri) {
        if (_uiState.value.backupProgress != null) return
        ErrorLogManager.recordBreadcrumb("Settings", "Started full studio backup restore")
        viewModelScope.launch {
            _uiState.update { it.copy(backupProgress = 0.05f) }
            val res = StudioBackupManager.restoreFullBackup(
                context = getApplication(),
                sourceUri = uri,
                db = db,
                settingsRepository = settingsRepository,
                onProgress = { frac ->
                    _uiState.update { it.copy(backupProgress = frac) }
                }
            )
            _uiState.update { it.copy(backupProgress = null) }
            refreshStorageStats()
            res.onSuccess { summary ->
                emitToast("Restored ${summary.tracksImported} tracks & ${summary.playlistsImported} playlists.")
            }.onFailure { err ->
                ErrorLogManager.recordNonFatal(
                    tag = "backup_restore",
                    throwable = err,
                    title = "Studio Backup Restore Failed",
                    severity = ErrorSeverity.ERROR
                )
                emitToast("Restore failed: ${err.localizedMessage ?: "Invalid backup archive"}")
            }
        }
    }

    // ==================== Diagnostics & Error Log ====================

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
        viewModelScope.launch {
            diagnosticsRepository.updateStatus(id, status)
        }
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
                res.onSuccess { intent ->
                    onReady(intent)
                }.onFailure { err ->
                    emitToast("Unable to prepare log share: ${err.localizedMessage ?: "Cache write failed"}")
                }
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        finalizePendingUndo()
        PlaybackBridge.onPlayPause = null
        PlaybackBridge.onNext = null
        PlaybackBridge.onPrevious = null
        PlaybackBridge.onSeekTo = null
        PlaybackBridge.onStop = null
        AudioPlaybackService.stop(getApplication())
        AudioExtractionService.stop(getApplication())
        bookmarksJob?.cancel()
        aiJob?.cancel()
        dynamicTintJob?.cancel()
        audiogramJob?.cancel()
        spectrumFeed.release()
        stopPlayback()
        sleepTimerJob?.cancel()
        wifiServer.stop()
    }
}
