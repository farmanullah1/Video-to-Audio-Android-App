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
import com.example.data.MediaProber
import com.example.data.OutputRepository
import com.example.data.SettingsRepository
import com.example.domain.AppError
import com.example.domain.Effects
import com.example.domain.EngineEvent
import com.example.domain.JobSpec
import com.example.domain.MediaProbe
import com.example.domain.OutputFormat
import com.example.domain.Preset
import com.example.domain.StorageStats
import com.example.domain.Trim
import com.example.dsp.AudioEqualizerHelper
import com.example.dsp.EqualizerState
import com.example.engine.EngineRouter
import com.example.export.LocalWifiServer
import com.example.export.RingtoneAssigner
import com.example.export.ZipPackager
import com.example.naming.NamingEngine
import com.example.ui.components.Tab
import com.example.ui.convert.GlobalConversionOptions
import com.example.ui.convert.ItemCustomSettings
import com.example.ui.theme.AppearanceMode
import com.example.util.SampleVideoGenerator
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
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

sealed interface ConfirmationAction {
    data object ClearQueue : ConfirmationAction
    data class DeleteRecord(val record: AudioEntity) : ConfirmationAction
    data class BatchDelete(val ids: Set<Long>) : ConfirmationAction
    data object ClearCache : ConfirmationAction
}

data class StudioUiState(
    val appearanceMode: AppearanceMode = AppearanceMode.SYSTEM,
    val reduceTransparency: Boolean = false,
    val defaultPreset: Preset = Preset.MUSIC,
    val defaultFormat: OutputFormat = OutputFormat.MP3,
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
    val selectedDetailRecord: AudioEntity? = null,
    val equalizerState: EqualizerState = EqualizerState(),
    val showEqualizerSheet: Boolean = false,
    val wifiShareUrl: String? = null,
    val wifiSharingRecord: AudioEntity? = null,
    val sleepTimerRemainingSeconds: Long? = null,
    val showSleepTimerDialog: Boolean = false,
    val currentlyPlayingRecord: AudioEntity? = null,
    val isPlaying: Boolean = false,
    val playbackProgress: Float = 0f,
    val currentPositionMs: Long = 0L,
    val playbackSpeed: Float = 1.0f,
    val toastMessage: String? = null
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
            libraryRecords.collect { records ->
                refreshStorageStats(records.size)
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
        _uiState.update { it.copy(activeTab = tab) }
        if (tab == Tab.SETTINGS) {
            refreshStorageStats()
        }
    }

    fun openDetailRecord(record: AudioEntity?) {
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
            ConfirmationAction.ClearCache -> clearTempCache()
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
                val newProbes = uniqueUris.map { uri -> MediaProber.probe(getApplication(), uri) }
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
        _uiState.update { state ->
            val updatedErrors = state.conversionErrors - key
            val updatedCustom = state.customSettings - key
            state.copy(
                probes = state.probes.filterNot { it.uri == probe.uri },
                conversionErrors = updatedErrors,
                customSettings = updatedCustom,
                errorBanner = if (updatedErrors.isEmpty()) null else state.errorBanner
            )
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

        val estimatedRequiredBytes = probesToConvert.sumOf { (it.sizeBytes ?: (4 * 1024 * 1024L)) / 3L }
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

            var completedCount = 0
            val succeededUris = mutableSetOf<String>()
            val failedErrors = mutableMapOf<String, String>()
            val total = probesToConvert.size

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
                val albumArtUri = custom?.albumArtUri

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
                    sampleRateHz = global.sampleRateHz,
                    channels = channels,
                    selectedAudioTrackIndex = custom?.selectedTrackIndex ?: 0,
                    trim = if (startMs > 0 || (probe.durationMs != null && endMs < probe.durationMs)) {
                        Trim(startMs, endMs)
                    } else null,
                    effects = Effects(
                        gainMultiplier = gain,
                        normalizeLoudness = global.normalizeLoudness,
                        fadeInMs = if (fadeInOut) 2000L else 0L,
                        fadeOutMs = if (fadeInOut) 2000L else 0L
                    ),
                    outputBaseName = sanitizedBase,
                    artist = artist,
                    album = album,
                    transcribe = custom?.transcribe ?: global.transcribe,
                    lyrics = custom?.lyrics ?: global.lyrics
                )

                val engine = engineRouter.select(jobSpec, probe)
                val resolvedExt = engineRouter.resolveExtension(jobSpec, probe)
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

                                val finalName = "$sanitizedBase.$resolvedExt"
                                val publishResult = outputRepository.publish(
                                    tempFile = tempFile,
                                    finalName = finalName,
                                    mimeType = format.resolvedMime(probe.track(jobSpec.selectedAudioTrackIndex)?.codec),
                                    artist = artist,
                                    album = album
                                )

                                val published = publishResult.getOrElse { err ->
                                    tempFile.delete()
                                    throw IllegalStateException(err.localizedMessage ?: AppError.OutputWriteFailed.message)
                                }

                                val record = AudioEntity(
                                    title = title,
                                    artist = artist,
                                    album = album,
                                    genre = genre,
                                    albumArtUri = albumArtUri,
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
                                    transcriptText = if (jobSpec.transcribe) "[00:00.00] Speech transcription ready." else "",
                                    lyricsText = if (jobSpec.lyrics) "[00:00.00] Synced lyric ready for tap-to-sync." else ""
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
        }
    }

    fun cancelConversion() {
        conversionJob?.cancel()
        conversionJob = null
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

    // Playback Engine with Hardened Error Handling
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

    private fun startPlayRecord(record: AudioEntity, initialPositionMs: Long = 0L) {
        stopPlayback()
        val file = File(record.filePath)
        if (!file.exists()) {
            _uiState.update {
                it.copy(toastMessage = "Audio file is missing on device storage.")
            }
            return
        }

        try {
            mediaPlayer = MediaPlayer().apply {
                setDataSource(record.filePath)
                setOnErrorListener { _, what, extra ->
                    _uiState.update {
                        it.copy(
                            isPlaying = false,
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
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && _uiState.value.playbackSpeed != 1.0f) {
                    runCatching { playbackParams = playbackParams.setSpeed(_uiState.value.playbackSpeed) }
                }
                runCatching { AudioEqualizerHelper.attach(this, _uiState.value.equalizerState) }
                start()
                setOnCompletionListener {
                    _uiState.update {
                        it.copy(
                            isPlaying = false,
                            playbackProgress = 0f,
                            currentPositionMs = 0L
                        )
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
                    isPlaying = true,
                    playbackProgress = initialProgress,
                    currentPositionMs = clampedInitial
                )
            }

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
        _uiState.update { it.copy(isPlaying = false) }
    }

    private fun resumePlayback() {
        try {
            mediaPlayer?.start()
            _uiState.update { it.copy(isPlaying = true) }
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
        }.onFailure {
            _uiState.update { it.copy(toastMessage = "Unable to seek to selected position.") }
        }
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
        }
    }

    fun setPlaybackSpeed(speed: Float) {
        _uiState.update { it.copy(playbackSpeed = speed) }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            runCatching {
                mediaPlayer?.let { player ->
                    if (player.isPlaying) {
                        player.playbackParams = player.playbackParams.setSpeed(speed)
                    }
                }
            }
        }
    }

    fun stopPlayback() {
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
                currentPositionMs = 0L
            )
        }
    }

    private fun startProgressTicker(totalDurationMs: Long) {
        playbackTickerJob?.cancel()
        playbackTickerJob = viewModelScope.launch {
            while (_uiState.value.isPlaying && mediaPlayer != null) {
                val current = runCatching { mediaPlayer?.currentPosition?.toLong() ?: 0L }.getOrDefault(0L)
                val progress = if (totalDurationMs > 0) {
                    (current.toFloat() / totalDurationMs.toFloat()).coerceIn(0f, 1f)
                } else 0f
                _uiState.update {
                    it.copy(playbackProgress = progress, currentPositionMs = current)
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
            _uiState.update { it.copy(toastMessage = "Deleted \"${record.title}\".") }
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

    fun updateMetadata(id: Long, title: String, artist: String, album: String, genre: String) {
        val cleanTitle = title.trim()
        if (cleanTitle.isEmpty()) {
            _uiState.update { it.copy(toastMessage = "Title cannot be empty.") }
            return
        }
        viewModelScope.launch {
            val record = db.audioRecordDao().getRecordById(id)
            if (record != null) {
                val updated = record.copy(
                    title = cleanTitle,
                    artist = artist.trim().ifEmpty { "Video to Audio Tool" },
                    album = album.trim(),
                    genre = genre.trim().ifEmpty { "General" }
                )
                audioRepository.updateRecord(updated)
                if (_uiState.value.selectedDetailRecord?.id == id) {
                    _uiState.update { it.copy(selectedDetailRecord = updated) }
                }
                _uiState.update { it.copy(toastMessage = "Metadata tags saved.") }
            }
        }
    }

    // Real Audio Trimming routed through Audio Engines
    fun trimAndSaveRecord(record: AudioEntity, startMs: Long, endMs: Long) {
        if (endMs - startMs < 500L) {
            _uiState.update { it.copy(toastMessage = "Trim selection must be at least 0.5 seconds.") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isDetailBusy = true, toastMessage = "Trimming audio segment...") }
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
            _uiState.update { it.copy(isDetailBusy = true, toastMessage = "Transcoding to ${targetFormat.label}...") }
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
        successMessage: String
    ) {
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
                outputBaseName = baseName,
                artist = record.artist,
                album = record.album
            )

            val engine = engineRouter.select(jobSpec, probe)
            val resolvedExt = engineRouter.resolveExtension(jobSpec, probe)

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

            val published = outputRepository.publish(
                tempFile = tempFile,
                finalName = "${baseName}_${System.currentTimeMillis()}.$resolvedExt",
                mimeType = targetFormat.resolvedMime(probe.audioTracks.firstOrNull()?.codec),
                artist = record.artist,
                album = record.album
            ).getOrThrow()

            val newRecord = AudioEntity(
                title = newTitle,
                artist = record.artist,
                album = record.album,
                genre = record.genre,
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
                transcriptText = record.transcriptText,
                lyricsText = record.lyricsText
            )

            audioRepository.insertRecord(newRecord)
            refreshStorageStats()
            _uiState.update { it.copy(isDetailBusy = false, toastMessage = successMessage) }
        } catch (e: Exception) {
            tempFile.delete()
            _uiState.update {
                it.copy(
                    isDetailBusy = false,
                    toastMessage = "Processing failed: ${e.localizedMessage ?: "Unsupported operation"}"
                )
            }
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
        _uiState.update { it.copy(toastMessage = null) }
    }

    override fun onCleared() {
        super.onCleared()
        stopPlayback()
        sleepTimerJob?.cancel()
        wifiServer.stop()
    }
}
