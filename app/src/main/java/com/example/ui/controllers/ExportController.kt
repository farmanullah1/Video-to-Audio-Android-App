package com.example.ui.controllers

import android.app.Application
import android.content.Intent
import android.net.Uri
import com.example.data.AppDatabase
import com.example.data.AudioEntity
import com.example.data.AudioRepository
import com.example.data.CoverHistoryEntry
import com.example.data.OutputRepository
import com.example.data.SettingsRepository
import com.example.domain.BatchCleanupPreviewItem
import com.example.domain.OutputFormat
import com.example.dsp.ChapterMarker
import com.example.dsp.VoiceoverDuckingResult
import com.example.engine.EngineRouter
import com.example.export.AudiogramAspect
import com.example.export.AudiogramStyleConfig
import com.example.export.LocalWifiServer
import com.example.ui.StudioUiState
import com.example.ui.theme.AppearanceMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import java.io.File

class ExportController(
    application: Application,
    scope: CoroutineScope,
    private val uiState: MutableStateFlow<StudioUiState>,
    libraryRecords: StateFlow<List<AudioEntity>>,
    db: AppDatabase,
    audioRepository: AudioRepository,
    settingsRepository: SettingsRepository,
    outputRepository: OutputRepository,
    engineRouter: EngineRouter,
    private val wifiServer: LocalWifiServer,
    resolveIsDarkTheme: (AppearanceMode) -> Boolean,
    refreshStorageStats: () -> Unit,
    refreshDynamicArtworkAccent: () -> Unit,
    syncPlaybackNotification: () -> Unit,
    private val emitToast: (String, Boolean) -> Unit
) {
    private val shareAndCoverDelegate = ExportShareAndCoverDelegate(
        application = application,
        scope = scope,
        uiState = uiState,
        libraryRecords = libraryRecords,
        db = db,
        audioRepository = audioRepository,
        wifiServer = wifiServer,
        refreshDynamicArtworkAccent = refreshDynamicArtworkAccent,
        syncPlaybackNotification = syncPlaybackNotification,
        emitToast = emitToast
    )

    private val transformDelegate = ExportTransformDelegate(
        application = application,
        scope = scope,
        uiState = uiState,
        audioRepository = audioRepository,
        outputRepository = outputRepository,
        engineRouter = engineRouter,
        readCoverBytes = shareAndCoverDelegate::readCoverBytes,
        refreshStorageStats = refreshStorageStats,
        emitToast = emitToast
    )

    private val batchJobsDelegate = ExportBatchJobsDelegate(
        application = application,
        scope = scope,
        uiState = uiState,
        transformDelegate = transformDelegate,
        refreshStorageStats = refreshStorageStats,
        emitToast = emitToast
    )

    private val workDelegate = ExportBackgroundWorkDelegate(
        application = application,
        scope = scope,
        uiState = uiState,
        db = db,
        audioRepository = audioRepository,
        settingsRepository = settingsRepository,
        resolveIsDarkTheme = resolveIsDarkTheme,
        refreshStorageStats = refreshStorageStats,
        emitToast = emitToast
    )

    fun readCoverBytes(artUri: String?): ByteArray? = shareAndCoverDelegate.readCoverBytes(artUri)
    fun startWifiShare(record: AudioEntity) = shareAndCoverDelegate.startWifiShare(record)
    fun stopWifiShare() = shareAndCoverDelegate.stopWifiShare()
    fun getZipBundleIntent(
        record: AudioEntity,
        chapters: List<com.example.dsp.ChapterMarker> = emptyList(),
        onReady: (Intent) -> Unit
    ) = shareAndCoverDelegate.getZipBundleIntent(record, chapters, onReady)
    fun getBatchZipBundleIntent(ids: Set<Long>, onReady: (Intent) -> Unit) =
        shareAndCoverDelegate.getBatchZipBundleIntent(ids, onReady)
    fun updateMetadata(
        id: Long,
        title: String,
        artist: String,
        album: String,
        genre: String,
        collectionName: String = ""
    ) = shareAndCoverDelegate.updateMetadata(id, title, artist, album, genre, collectionName)
    fun batchUpdateCollectionAndTags(
        ids: Set<Long>,
        collectionName: String,
        artist: String,
        album: String,
        genre: String
    ) = shareAndCoverDelegate.batchUpdateCollectionAndTags(ids, collectionName, artist, album, genre)
    fun batchApplyMetadataCleanup(items: List<BatchCleanupPreviewItem>) =
        shareAndCoverDelegate.batchApplyMetadataCleanup(items)
    fun setMultiTrackMixerSheetVisible(visible: Boolean, preloadRecord: AudioEntity? = null) {
        uiState.update {
            it.copy(
                showMultiTrackMixerSheet = visible,
                pendingMixerPreloadRecord = if (visible) preloadRecord ?: it.pendingMixerPreloadRecord else null
            )
        }
    }
    fun saveMultiTrackMixResult(title: String, result: VoiceoverDuckingResult) =
        transformDelegate.saveMultiTrackMixResult(title, result)
    fun runBatchTranscode(
        targets: List<AudioEntity>,
        format: OutputFormat,
        normalizeLufs: Boolean,
        nameTemplate: String = "{title} ({format})"
    ) = transformDelegate.runBatchTranscode(targets, format, normalizeLufs, nameTemplate)

    fun updateCoverArt(recordId: Long, pickedUri: Uri?) = shareAndCoverDelegate.updateCoverArt(recordId, pickedUri)
    fun selectCoverFromHistory(record: AudioEntity, entry: CoverHistoryEntry) =
        shareAndCoverDelegate.selectCoverFromHistory(record, entry)
    fun deleteCoverHistoryEntry(record: AudioEntity, entry: CoverHistoryEntry) =
        shareAndCoverDelegate.deleteCoverHistoryEntry(record, entry)
    suspend fun applyPersistedCoverArt(
        record: AudioEntity,
        newArtUri: String?,
        toastMessage: String,
        styleLabel: String = "Cover",
        isAiGenerated: Boolean = false
    ) = shareAndCoverDelegate.applyPersistedCoverArt(record, newArtUri, toastMessage, styleLabel, isAiGenerated)
    fun batchExportToMusic(ids: Set<Long>) = shareAndCoverDelegate.batchExportToMusic(ids)
    fun exportToMusic(record: AudioEntity) = shareAndCoverDelegate.exportToMusic(record)
    fun exportToRingtone(record: AudioEntity) = shareAndCoverDelegate.exportToRingtone(record)
    fun setRingtone(record: AudioEntity) = shareAndCoverDelegate.setRingtone(record)
    fun createShareIntentSafe(record: AudioEntity): Result<Intent> =
        shareAndCoverDelegate.createShareIntentSafe(record)

    fun splitTrackIntoChapters(record: AudioEntity, chapters: List<ChapterMarker>) =
        batchJobsDelegate.splitTrackIntoChapters(record, chapters)
    fun generateSpeechCues(record: AudioEntity) = transformDelegate.generateSpeechCues(record)
    fun bakePlaybackEffects(record: AudioEntity) = transformDelegate.bakePlaybackEffects(record)
    fun masterCleanPodcast(record: AudioEntity) = transformDelegate.masterCleanPodcast(record)
    fun runQuickMaster(record: AudioEntity, preset: com.example.domain.QuickMasterPreset) =
        transformDelegate.runQuickMaster(record, preset)
    fun createRingtoneClip(
        record: AudioEntity,
        startMs: Long,
        endMs: Long,
        applyFade: Boolean,
        setAsRingtone: Boolean
    ) = transformDelegate.createRingtoneClip(record, startMs, endMs, applyFade, setAsRingtone)
    fun removeDeadAirAndSave(record: AudioEntity) = transformDelegate.removeDeadAirAndSave(record)
    fun batchMasterCleanPodcast(records: List<AudioEntity>) =
        batchJobsDelegate.batchMasterCleanPodcast(records)
    fun batchSilenceSplit(records: List<AudioEntity>, thresholdDb: Double, minSilenceMs: Long) =
        batchJobsDelegate.batchSilenceSplit(records, thresholdDb, minSilenceMs)
    fun trimAndSaveRecord(record: AudioEntity, startMs: Long, endMs: Long) =
        transformDelegate.trimAndSaveRecord(record, startMs, endMs)
    fun transcodeRecord(record: AudioEntity, targetFormat: OutputFormat) =
        transformDelegate.transcodeRecord(record, targetFormat)

    fun setVoiceoverDuckSheetVisible(visible: Boolean) {
        uiState.update {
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
    ) = transformDelegate.runVoiceoverDucking(
        voiceoverRecord = voiceoverRecord,
        musicBedRecord = musicBedRecord,
        outputTitle = outputTitle,
        outputFormat = outputFormat,
        duckDepthDb = duckDepthDb,
        bedBaseGain = bedBaseGain,
        threshold = threshold,
        loopBed = loopBed
    )

    fun openAudiogramSheet(record: AudioEntity) = workDelegate.openAudiogramSheet(record)
    fun closeAudiogramSheet() = workDelegate.closeAudiogramSheet()
    fun exportAudiogram(
        record: AudioEntity,
        aspect: AudiogramAspect,
        includeCaptions: Boolean,
        styleConfig: AudiogramStyleConfig = AudiogramStyleConfig()
    ) = workDelegate.exportAudiogram(record, aspect, includeCaptions, styleConfig)
    fun enqueueBatchAudiograms(
        ids: Set<Long>,
        aspect: AudiogramAspect = AudiogramAspect.SQUARE_1_1,
        includeCaptions: Boolean = true,
        styleConfig: AudiogramStyleConfig = AudiogramStyleConfig(
            backgroundMode = com.example.export.AudiogramBackgroundMode.COVER_BLUR
        )
    ) = workDelegate.enqueueBatchAudiograms(ids, aspect, includeCaptions, styleConfig)
    fun saveAudiogramToMovies(file: File, title: String) = workDelegate.saveAudiogramToMovies(file, title)
    fun createAudiogramShareIntent(file: File, title: String): Intent =
        workDelegate.createAudiogramShareIntent(file, title)
    fun exportFullBackupToUri(uri: Uri) = workDelegate.exportFullBackupToUri(uri)
    fun restoreFullBackupFromUri(uri: Uri) = workDelegate.restoreFullBackupFromUri(uri)

    fun release() {
        workDelegate.release()
        wifiServer.stop()
    }
}
