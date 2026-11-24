package com.example.ui

import android.app.Application
import android.content.ContentValues
import android.content.Intent
import android.media.MediaPlayer
import android.media.PlaybackParams
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AppDatabase
import com.example.data.AudioEntity
import com.example.data.AudioRepository
import com.example.data.CoverArtManager
import com.example.data.DuplicateDetector
import com.example.data.MediaProber
import com.example.data.OutputRepository
import com.example.data.SettingsRepository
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
import com.example.dsp.ChapterMarker
import com.example.dsp.EqualizerState
import com.example.dsp.SilenceDetector
import com.example.engine.AudioMergeEngine
import com.example.engine.EngineRouter
import com.example.engine.MergeSource
import com.example.engine.MergeSpec
import com.example.export.AudioTagger
import com.example.export.LocalWifiServer
import com.example.export.RingtoneAssigner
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
import com.example.util.SampleVideoGenerator
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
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

data class StudioUiState(
    val appearanceMode: AppearanceMode = AppearanceMode.SYSTEM,
    val reduceTransparency: Boolean = false,
    val defaultPreset: Preset = Preset.MUSIC,
    val defaultFormat: OutputFormat = OutputFormat.M4A,
    val namingTemplate: String = NamingEngine.DEFAULT_TEMPLATE,
    val activeTab: Tab = Tab.CONVERT,
    val probes: List<MediaProbe> = emptyList(),
    val customSettings: Map<String, ItemCustomSettings> = emptyMap(),
    val conversionErrors: Map<String, String> = emptyMap(),
    val globalOptions: GlobalConversionOptions = GlobalConversionOptions(),
    val isProbing: Boolean = false,
    val isLoadingSample: Boolean = false,
    val isConverting: Boolean = false,
    val isDetailBusy: Boolean = false,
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
    val equalizerState: EqualizerState = EqualizerState(),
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
    val playbackSpeed: Float = 1.0f,
    val playbackPitch: Float = 1.0f,
    val abLoopStartMs: Long? = null,
    val abLoopEndMs: Long? = null,
    val isAbLoopEnabled: Boolean = false,
    val manualSplitMarkersMs: Map<Long, List<Long>> = emptyMap(),
    val trimPreviewActive: Boolean = false,
    val trimPreviewStartMs: Long = 0L,
    val trimPreviewEndMs: Long = 0L,
    val toastMessage: String? = null,
    val toastCanUndo: Boolean = false,
    val toastId: Long = 0L
)

class ExtractionViewModel(application: Application) : AndroidViewModel(application) {

    private val db = AppDatabase.getInstance(application)
    val audioRepository = AudioRepository(application, db.audioRecordDao())
    val settingsRepository = SettingsRepository(application)
    val outputRepository = OutputRepository(application)
    val engineRouter = EngineRouter()
    private val wifiServer = LocalWifiServer(application)

    val libraryRecords: StateFlow<List<AudioEntity>> = audioRepository.allRecords
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    private val _uiState = MutableStateFlow(StudioUiState())
    val uiState: StateFlow<StudioUiState> = _uiState.asStateFlow()

    private var mediaPlayer: MediaPlayer? = null
    private var playbackTickerJob: Job? = null
    private var sleepTimerJob: Job? = null
    private var conversionJob: Job? = null
    private var hasUserEditedGlobalOptions = false
    private var pendingUndo: UndoSnapshot? = null
    private var nextToastId = 1L

    init {
        viewModelScope.launch {
            settingsRepository.appearance.collect { mode ->
                _uiState.update { it.copy(appearanceMode = mode) }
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
                mediaPlayer?.let { player ->
                    runCatching { AudioEqualizerHelper.attach(player, eq) }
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
            libraryRecords.collect { records ->
                refreshStorageStats(records.size)
            }
        }
        PlaybackBridge.onPlayPause = {
            viewModelScope.launch {
                _uiState.value.currentlyPlayingRecord?.let { togglePlayRecord(it) }
            }
        }
        PlaybackBridge.onNext = {
            viewModelScope.launch { skipToNext() }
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
            CoroutineScope(Dispatchers.IO).launch {
                audioRepository.deleteRecordFiles(prev.record)
            }
        }
    }

    private fun readCoverBytes(artUri: String?): ByteArray? {
        if (artUri.isNullOrBlank()) return null
        return runCatching {
            val uri = Uri.parse(artUri)
            if (uri.scheme == "file") {
                val path = uri.path ?: return null
                val f = File(path)
                if (f.exists() && f.length() in 1L..1_500_000L) f.readBytes() else null
            } else {
                getApplication<Application>().contentResolver.openInputStream(uri)?.use { stream ->
                    val bytes = stream.readBytes()
                    if (bytes.size in 1..1_500_000) bytes else null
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
        if (tab == Tab.SETTINGS) {
            refreshStorageStats()
        }
    }

    fun openDetailRecord(record: AudioEntity?) {
        if (_uiState.value.trimPreviewActive && record?.id != _uiState.value.selectedDetailRecord?.id) {
            stopTrimPreview()
        }
        _uiState.update { it.copy(selectedDetailRecord = record) }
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
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingSample = true, errorBanner = null) }
            try {
                val sampleUri = SampleVideoGenerator.createSampleVideo(getApplication())
                val probe = MediaProber.probe(getApplication(), sampleUri)
                _uiState.update { state ->
                    state.copy(
                        isLoadingSample = false,
                        probes = state.probes + probe,
                        activeTab = Tab.CONVERT,
                        toastMessage = "Sample video added to queue."
                    )
                }
            } catch (e: Exception) {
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
            CoroutineScope(Dispatchers.IO).launch {
                audioRepository.deleteRecordFiles(snap.record)
                refreshStorageStats()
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
        mediaPlayer?.let { player ->
            runCatching { AudioEqualizerHelper.attach(player, state) }
        }
        viewModelScope.launch {
            settingsRepository.setEqualizerState(state)
        }
    }

    // Wi-Fi Share
    fun startWifiShare(record: AudioEntity) {
        val file = File(record.filePath)
        if (!file.exists()) {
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
                                val resolvedTranscript = when {
                                    extractedSubs.isNotEmpty() -> SrtCodec.formatSrt(extractedSubs)
                                    jobSpec.transcribe -> "[00:00.00] Speech transcription ready."
                                    else -> ""
                                }
                                val resolvedLyrics = when {
                                    extractedSubs.isNotEmpty() -> SubtitleExtractor.segmentsToLrc(extractedSubs)
                                    jobSpec.lyrics -> "[00:00.00] Synced lyric ready for tap-to-sync."
                                    else -> ""
                                }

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

                                audioRepository.insertRecord(record)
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
            } finally {
                AudioExtractionService.stop(getApplication())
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
        gapMs: Long
    ) {
        if (_uiState.value.isConverting || orderedItems.size < 2) return
        val global = _uiState.value.globalOptions
        val sampleRate = if (global.sampleRateHz > 0) global.sampleRateHz else 44100
        val channels = global.channels
        val totalDurationMs = orderedItems.sumOf {
            val end = it.trimEndMs ?: it.durationMs
            (end - it.trimStartMs).coerceAtLeast(0L)
        }
        val estimatedBytes = ConversionEstimator.estimateMergeBytes(
            totalDurationMs = totalDurationMs,
            format = format,
            bitrateKbps = global.bitrateKbps,
            sampleRateHz = sampleRate,
            channels = channels
        ).coerceAtLeast(256 * 1024L)

        if (!outputRepository.hasSpace(estimatedBytes)) {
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
                    normalizeLoudness = global.normalizeLoudness,
                    noiseReduction = global.noiseReduction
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
        val activeId = state.currentlyPlayingRecord?.id ?: state.selectedDetailRecord?.id ?: return
        val queueIds = state.playbackQueueIds.ifEmpty { records.map { it.id } }
        val idx = queueIds.indexOf(activeId)
        val nextId = when {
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

        try {
            mediaPlayer = MediaPlayer().apply {
                setDataSource(record.filePath)
                setOnErrorListener { _, what, extra ->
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
                prepare()
                val seekTarget = initialPositionMs.coerceIn(0L, record.durationMs.coerceAtLeast(0L))
                if (seekTarget > 0L) {
                    seekTo(seekTarget.toInt())
                }
                if (stateBefore.playbackSpeed != 1.0f || stateBefore.playbackPitch != 1.0f) {
                    applySpeedAndPitch(this, stateBefore.playbackSpeed, stateBefore.playbackPitch)
                }
                runCatching { AudioEqualizerHelper.attach(this, stateBefore.equalizerState) }
                start()
                setOnCompletionListener {
                    val currentState = _uiState.value
                    if (currentState.trimPreviewActive) {
                        runCatching {
                            seekTo(currentState.trimPreviewStartMs.toInt())
                            start()
                        }
                        return@setOnCompletionListener
                    }

                    if (currentState.repeatMode == RepeatMode.ONE) {
                        runCatching {
                            seekTo(0)
                            start()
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
                        startPlayRecord(nextRecord)
                        if (updateDetail) {
                            _uiState.update { it.copy(selectedDetailRecord = nextRecord) }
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
                    isPlaying = true,
                    playbackProgress = initialProgress,
                    currentPositionMs = clampedInitial,
                    trimPreviewActive = keepTrimPreview && it.trimPreviewActive
                )
            }

            syncPlaybackNotification()
            startProgressTicker(record.durationMs)
        } catch (e: Exception) {
            stopPlayback()
            _uiState.update {
                it.copy(toastMessage = "Unable to play audio: ${e.localizedMessage ?: "Unsupported format"}")
            }
        }
    }

    private fun pausePlayback() {
        runCatching { mediaPlayer?.pause() }
        _uiState.update { it.copy(isPlaying = false, trimPreviewActive = false) }
        syncPlaybackNotification()
    }

    private fun resumePlayback() {
        try {
            mediaPlayer?.let { player ->
                player.start()
                val st = _uiState.value
                if (st.playbackSpeed != 1.0f || st.playbackPitch != 1.0f) {
                    applySpeedAndPitch(player, st.playbackSpeed, st.playbackPitch)
                }
            }
            _uiState.update { it.copy(isPlaying = true) }
            syncPlaybackNotification()
            _uiState.value.currentlyPlayingRecord?.let { startProgressTicker(it.durationMs) }
        } catch (e: Exception) {
            stopPlayback()
            _uiState.update { it.copy(toastMessage = "Could not resume playback.") }
        }
    }

    fun seekPlayback(fraction: Float) {
        val clamped = fraction.coerceIn(0f, 1f)
        val player = mediaPlayer
        val activeRecord = _uiState.value.currentlyPlayingRecord
        if (player == null || activeRecord == null) {
            val detailRecord = _uiState.value.selectedDetailRecord ?: return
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
        mediaPlayer?.let { player ->
            if (player.isPlaying) {
                applySpeedAndPitch(player, speed, _uiState.value.playbackPitch)
            }
        }
        syncPlaybackNotification()
    }

    fun setPlaybackPitch(pitch: Float) {
        _uiState.update { it.copy(playbackPitch = pitch) }
        mediaPlayer?.let { player ->
            if (player.isPlaying) {
                applySpeedAndPitch(player, _uiState.value.playbackSpeed, pitch)
            }
        }
    }

    fun stopPlayback(clearTrimPreview: Boolean = true) {
        playbackTickerJob?.cancel()
        playbackTickerJob = null
        runCatching { AudioEqualizerHelper.release() }
        runCatching {
            if (mediaPlayer?.isPlaying == true) mediaPlayer?.stop()
        }
        runCatching { mediaPlayer?.release() }
        mediaPlayer = null
        _uiState.update {
            it.copy(
                currentlyPlayingRecord = null,
                isPlaying = false,
                playbackProgress = 0f,
                currentPositionMs = 0L,
                trimPreviewActive = if (clearTrimPreview) false else it.trimPreviewActive
            )
        }
        AudioPlaybackService.stop(getApplication())
    }

    private fun syncPlaybackNotification() {
        val state = _uiState.value
        val record = state.currentlyPlayingRecord
        if (record == null) {
            AudioPlaybackService.stop(getApplication())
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
    }

    private fun startProgressTicker(totalDurationMs: Long) {
        playbackTickerJob?.cancel()
        playbackTickerJob = viewModelScope.launch {
            while (_uiState.value.isPlaying && mediaPlayer != null) {
                val current = runCatching { mediaPlayer?.currentPosition?.toLong() ?: 0L }.getOrDefault(0L)
                val state = _uiState.value
                val abStart = state.abLoopStartMs
                val abEnd = state.abLoopEndMs
                if (state.trimPreviewActive && current >= state.trimPreviewEndMs) {
                    val loopStart = state.trimPreviewStartMs.coerceIn(0L, totalDurationMs)
                    runCatching { mediaPlayer?.seekTo(loopStart.toInt()) }
                    val loopProgress = if (totalDurationMs > 0) {
                        (loopStart.toFloat() / totalDurationMs.toFloat()).coerceIn(0f, 1f)
                    } else 0f
                    _uiState.update {
                        it.copy(playbackProgress = loopProgress, currentPositionMs = loopStart)
                    }
                } else if (state.isAbLoopEnabled && abStart != null && abEnd != null && abEnd > abStart + 200L && current >= abEnd) {
                    val loopStart = abStart.coerceIn(0L, totalDurationMs)
                    runCatching { mediaPlayer?.seekTo(loopStart.toInt()) }
                    val loopProgress = if (totalDurationMs > 0) {
                        (loopStart.toFloat() / totalDurationMs.toFloat()).coerceIn(0f, 1f)
                    } else 0f
                    _uiState.update {
                        it.copy(playbackProgress = loopProgress, currentPositionMs = loopStart)
                    }
                } else {
                    val progress = if (totalDurationMs > 0) {
                        (current.toFloat() / totalDurationMs.toFloat()).coerceIn(0f, 1f)
                    } else 0f
                    _uiState.update {
                        it.copy(playbackProgress = progress, currentPositionMs = current)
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
                    selectedDetailRecord = if (state.selectedDetailRecord?.id == recordId) updated else state.selectedDetailRecord,
                    currentlyPlayingRecord = if (state.currentlyPlayingRecord?.id == recordId) updated else state.currentlyPlayingRecord,
                    toastMessage = if (newArtUri != null) "Cover artwork updated." else "Cover artwork reset.",
                    toastCanUndo = false,
                    toastId = nextToastId++
                )
            }
            if (_uiState.value.currentlyPlayingRecord?.id == recordId) {
                syncPlaybackNotification()
            }
        }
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
                _uiState.update { it.copy(isDetailBusy = false) }
                emitToast("Split into $savedCount chapter tracks in \"$collectionTitle\".")
            } finally {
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
            val segments = SilenceDetector.detectSpeechCues(file, record.durationMs)
            if (segments.isEmpty()) {
                _uiState.update { it.copy(isDetailBusy = false) }
                emitToast("No distinct speech pauses detected.")
                return@launch
            }
            val srtText = SrtCodec.formatSrt(segments)
            audioRepository.updateTranscript(record.id, srtText)
            _uiState.update { state ->
                state.copy(
                    isDetailBusy = false,
                    selectedDetailRecord = if (state.selectedDetailRecord?.id == record.id) {
                        state.selectedDetailRecord.copy(transcriptText = srtText)
                    } else state.selectedDetailRecord
                )
            }
            emitToast("Generated ${segments.size} timed speech cues.")
        }
    }

    fun bakePlaybackEffects(record: AudioEntity) {
        val state = _uiState.value
        val fx = Effects(
            eqBands = if (state.equalizerState.isEnabled) state.equalizerState.bandLevels else emptyList(),
            bassBoostStrength = if (state.equalizerState.isEnabled) state.equalizerState.bassBoostStrength else 0,
            vocalEnhancer = state.equalizerState.isEnabled && state.equalizerState.vocalEnhancer,
            bakeSpeed = state.playbackSpeed,
            bakePitch = state.playbackPitch
        )
        if (!fx.hasBakedEq() && !fx.hasBakedSpeedOrPitch()) {
            emitToast("Enable Speed, Pitch, or Equalizer changes before rendering.")
            return
        }
        val sourceFile = File(record.filePath)
        if (!sourceFile.exists()) {
            emitToast("Source audio file missing.")
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isDetailBusy = true) }
            emitToast("Rendering audio with Speed, Pitch & EQ...")
            val targetFormat = OutputFormat.entries.firstOrNull {
                it.ext.equals(record.format, ignoreCase = true) && it != OutputFormat.ORIGINAL
            } ?: OutputFormat.M4A
            runAudioTransform(
                record = record,
                sourceFile = sourceFile,
                targetFormat = targetFormat,
                newTitle = "${record.title} (FX Mix)",
                trim = null,
                effects = fx,
                successMessage = "Rendered FX Mix saved to Library."
            )
        }
    }

    // Real Audio Trimming routed through Audio Engines
    fun trimAndSaveRecord(record: AudioEntity, startMs: Long, endMs: Long) {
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
        val tempFile = outputRepository.jobTempFile(jobId, targetFormat.ext.ifBlank { record.format })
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

            var finishedEvent: EngineEvent.Finished? = null
            engine.run(getApplication(), jobSpec, probe, tempFile).collect { event ->
                if (event is EngineEvent.Finished) {
                    finishedEvent = event
                }
            }

            val finished = finishedEvent ?: throw IllegalStateException("Audio processing did not complete.")
            if (!outputRepository.verifyTemp(tempFile, finished.durationMs)) {
                throw IllegalStateException("Generated audio file failed verification.")
            }

            val coverBytes = withContext(Dispatchers.IO) { readCoverBytes(record.albumArtUri) }
            withContext(Dispatchers.IO) {
                AudioTagger.writeTags(
                    file = tempFile,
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
                tempFile = tempFile,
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
                _uiState.update { it.copy(isDetailBusy = false) }
                if (successMessage.isNotBlank()) emitToast(successMessage)
            }
            return true
        } catch (e: Exception) {
            tempFile.delete()
            if (!suppressUiFinish) {
                _uiState.update { it.copy(isDetailBusy = false) }
                emitToast("Processing failed: ${e.localizedMessage ?: "Unsupported operation"}")
            }
            return false
        }
    }

    fun exportToMusic(record: AudioEntity) {
        viewModelScope.launch(Dispatchers.IO) {
            val res = exportToMusicInternal(record)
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
            _uiState.update {
                it.copy(toastMessage = res.getOrElse { err -> "Failed to set ringtone: ${err.localizedMessage}" })
            }
        }
    }

    fun createShareIntentSafe(record: AudioEntity): Result<Intent> {
        return runCatching { audioRepository.createShareIntent(record) }
            .onFailure { err ->
                _uiState.update {
                    it.copy(toastMessage = err.localizedMessage ?: "Cannot share missing audio file.")
                }
            }
    }

    fun clearToast() {
        _uiState.update { it.copy(toastMessage = null, toastCanUndo = false) }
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
        stopPlayback()
        sleepTimerJob?.cancel()
        wifiServer.stop()
    }
}
