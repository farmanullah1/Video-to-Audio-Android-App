package com.example.ui.controllers

import android.app.Application
import android.content.Intent
import android.net.Uri
import androidx.compose.ui.graphics.toArgb
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.example.data.AppDatabase
import com.example.data.AudioEntity
import com.example.data.AudioRepository
import com.example.data.SettingsRepository
import com.example.diagnostics.ErrorLogManager
import com.example.diagnostics.ErrorSeverity
import com.example.export.AudiogramAspect
import com.example.export.AudiogramStyleConfig
import com.example.export.AudiogramVideoExporter
import com.example.export.StudioBackupManager
import com.example.ui.StudioUiState
import com.example.ui.theme.AppearanceMode
import com.example.work.AudiogramExportWorker
import com.example.work.BackupExportWorker
import com.example.work.BatchAudiogramWorker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

internal class ExportBackgroundWorkDelegate(
    private val application: Application,
    private val scope: CoroutineScope,
    private val uiState: MutableStateFlow<StudioUiState>,
    private val db: AppDatabase,
    private val audioRepository: AudioRepository,
    private val settingsRepository: SettingsRepository,
    private val resolveIsDarkTheme: (AppearanceMode) -> Boolean,
    private val refreshStorageStats: () -> Unit,
    private val emitToast: (String, Boolean) -> Unit
) {
    private var audiogramJob: Job? = null
    private var audiogramWorkId: UUID? = null
    private var backupJob: Job? = null
    private var backupWorkId: UUID? = null

    private fun workManagerOrNull(): WorkManager? =
        runCatching { WorkManager.getInstance(application) }.getOrNull()

    fun openAudiogramSheet(record: AudioEntity) {
        audiogramJob?.cancel()
        uiState.update {
            it.copy(
                audiogramTargetRecord = record,
                audiogramProgress = null,
                audiogramExportedFile = null
            )
        }
    }

    fun closeAudiogramSheet() {
        audiogramWorkId?.let { id -> workManagerOrNull()?.cancelWorkById(id) }
        audiogramWorkId = null
        audiogramJob?.cancel()
        audiogramJob = null
        uiState.update {
            it.copy(
                audiogramTargetRecord = null,
                audiogramProgress = null,
                audiogramExportedFile = null
            )
        }
    }

    fun exportAudiogram(
        record: AudioEntity,
        aspect: AudiogramAspect,
        includeCaptions: Boolean,
        styleConfig: AudiogramStyleConfig = AudiogramStyleConfig()
    ) {
        if (audiogramJob?.isActive == true || uiState.value.audiogramProgress != null) return
        ErrorLogManager.recordBreadcrumb("Audiogram", "Started audiogram export (${aspect.name}, ${styleConfig.theme.name})")
        val isDark = resolveIsDarkTheme(uiState.value.appearanceMode)
        val accentInt = (uiState.value.dynamicArtworkAccent ?: uiState.value.accentPalette.resolveColor(isDark)).toArgb()
        val wm = workManagerOrNull()
        if (wm != null) {
            val req = OneTimeWorkRequestBuilder<AudiogramExportWorker>()
                .setInputData(
                    workDataOf(
                        AudiogramExportWorker.KEY_RECORD_ID to record.id,
                        AudiogramExportWorker.KEY_ASPECT_NAME to aspect.name,
                        AudiogramExportWorker.KEY_ACCENT_COLOR to accentInt,
                        AudiogramExportWorker.KEY_INCLUDE_CAPTIONS to includeCaptions,
                        AudiogramExportWorker.KEY_THEME_NAME to styleConfig.theme.name,
                        AudiogramExportWorker.KEY_WAVE_STYLE_NAME to styleConfig.waveStyle.name,
                        AudiogramExportWorker.KEY_CAPTION_POS_NAME to styleConfig.captionPosition.name,
                        AudiogramExportWorker.KEY_CAPTION_SCALE_NAME to styleConfig.captionScale.name,
                        AudiogramExportWorker.KEY_FONT_STYLE_NAME to styleConfig.fontStyle.name,
                        AudiogramExportWorker.KEY_SHOW_WATERMARK to styleConfig.showWatermark,
                        AudiogramExportWorker.KEY_WATERMARK_TEXT to styleConfig.sanitizedWatermark,
                        AudiogramExportWorker.KEY_WATERMARK_POS_NAME to styleConfig.watermarkPosition.name,
                        AudiogramExportWorker.KEY_BG_MODE to styleConfig.backgroundMode.name,
                        AudiogramExportWorker.KEY_BG_IMAGE_PATH to styleConfig.backgroundImagePath,
                        AudiogramExportWorker.KEY_BG_BLUR to styleConfig.clampedBlurRadius,
                        AudiogramExportWorker.KEY_BG_DIM to styleConfig.clampedDimAlpha
                    )
                )
                .build()
            audiogramWorkId = req.id
            uiState.update { it.copy(audiogramProgress = 0.02f, audiogramExportedFile = null) }
            wm.enqueueUniqueWork(AudiogramExportWorker.UNIQUE_WORK_NAME, ExistingWorkPolicy.REPLACE, req)
            audiogramJob = scope.launch {
                wm.getWorkInfoByIdFlow(req.id).collect { info ->
                    when (info?.state) {
                        WorkInfo.State.RUNNING -> {
                            val frac = info.progress.getFloat(AudiogramExportWorker.KEY_PROGRESS, -1f)
                            if (frac >= 0f) {
                                uiState.update { it.copy(audiogramProgress = frac) }
                            }
                        }
                        WorkInfo.State.SUCCEEDED -> {
                            audiogramWorkId = null
                            val outPath = info.outputData.getString(AudiogramExportWorker.KEY_OUTPUT_PATH)
                            val outFile = outPath?.let { File(it) }?.takeIf { it.exists() }
                            uiState.update { it.copy(audiogramProgress = null, audiogramExportedFile = outFile) }
                            if (outFile != null) {
                                emitToast("Audiogram MP4 ready to save or share.", false)
                            }
                            return@collect
                        }
                        WorkInfo.State.FAILED -> {
                            audiogramWorkId = null
                            val errMsg = info.outputData.getString(AudiogramExportWorker.KEY_ERROR_MESSAGE)
                                ?: "Encoder unavailable"
                            ErrorLogManager.recordNonFatal(
                                tag = "audiogram_export",
                                title = "Audiogram Video Export Failed",
                                message = errMsg,
                                severity = ErrorSeverity.ERROR,
                                contextMap = mapOf("aspect" to aspect.name, "captions" to includeCaptions.toString())
                            )
                            uiState.update { it.copy(audiogramProgress = null, audiogramExportedFile = null) }
                            emitToast("Audiogram export failed: $errMsg", false)
                            return@collect
                        }
                        WorkInfo.State.CANCELLED -> {
                            audiogramWorkId = null
                            uiState.update { it.copy(audiogramProgress = null, audiogramExportedFile = null) }
                            return@collect
                        }
                        else -> Unit
                    }
                }
            }
            return
        }

        audiogramJob = scope.launch {
            uiState.update { it.copy(audiogramProgress = 0.02f, audiogramExportedFile = null) }
            val res = AudiogramVideoExporter.exportMp4(
                context = application,
                record = record,
                aspect = aspect,
                accentColorInt = accentInt,
                includeCaptions = includeCaptions,
                styleConfig = styleConfig,
                onProgress = { frac ->
                    uiState.update { it.copy(audiogramProgress = frac) }
                }
            )
            res.onSuccess { file ->
                uiState.update { it.copy(audiogramProgress = null, audiogramExportedFile = file) }
                emitToast("Audiogram MP4 ready to save or share.", false)
            }.onFailure { err ->
                ErrorLogManager.recordNonFatal(
                    tag = "audiogram_export",
                    throwable = err,
                    title = "Audiogram Video Export Failed",
                    severity = ErrorSeverity.ERROR,
                    contextMap = mapOf("aspect" to aspect.name, "captions" to includeCaptions.toString())
                )
                uiState.update { it.copy(audiogramProgress = null, audiogramExportedFile = null) }
                emitToast("Audiogram export failed: ${err.localizedMessage ?: "Encoder unavailable"}", false)
            }
        }
    }

    fun saveAudiogramToMovies(file: File, title: String) {
        val moviesTpl = uiState.value.customizationConfig.exportMoviesFolderTemplate
        val targetRec = uiState.value.audiogramTargetRecord
        val resolvedLabel = com.example.domain.ExportFolderSanitizer.resolveRelativeSubfolder(
            baseDirectory = "Movies",
            template = moviesTpl,
            artist = targetRec?.artist.orEmpty(),
            album = targetRec?.album.orEmpty(),
            genre = targetRec?.genre.orEmpty(),
            format = "MP4"
        )
        scope.launch(Dispatchers.IO) {
            val res = AudiogramVideoExporter.saveToMovies(
                context = application,
                mp4File = file,
                title = title,
                folderTemplate = moviesTpl,
                artist = targetRec?.artist.orEmpty(),
                album = targetRec?.album.orEmpty(),
                genre = targetRec?.genre.orEmpty(),
                format = "MP4"
            )
            withContext(Dispatchers.Main) {
                res.onSuccess {
                    emitToast("Saved audiogram to $resolvedLabel.", false)
                }.onFailure { err ->
                    ErrorLogManager.recordNonFatal(
                        tag = "audiogram_save",
                        throwable = err,
                        title = "Save Audiogram to Movies Failed",
                        severity = ErrorSeverity.ERROR
                    )
                    emitToast("Save failed: ${err.localizedMessage ?: "Permission denied"}", false)
                }
            }
        }
    }

    fun createAudiogramShareIntent(file: File, title: String): Intent =
        AudiogramVideoExporter.createShareIntent(application, file, title)

    fun enqueueBatchAudiograms(
        ids: Set<Long>,
        aspect: AudiogramAspect = AudiogramAspect.SQUARE_1_1,
        includeCaptions: Boolean = true,
        styleConfig: AudiogramStyleConfig = AudiogramStyleConfig(
            backgroundMode = com.example.export.AudiogramBackgroundMode.COVER_BLUR
        )
    ) {
        if (ids.isEmpty()) {
            emitToast("Select at least one track for batch audiograms.", false)
            return
        }
        val wm = workManagerOrNull()
        if (wm == null) {
            emitToast("Background renderer unavailable.", false)
            return
        }
        val isDark = resolveIsDarkTheme(uiState.value.appearanceMode)
        val accentInt = (uiState.value.dynamicArtworkAccent ?: uiState.value.accentPalette.resolveColor(isDark)).toArgb()
        val req = OneTimeWorkRequestBuilder<BatchAudiogramWorker>()
            .setInputData(
                workDataOf(
                    BatchAudiogramWorker.KEY_RECORD_IDS to ids.toLongArray(),
                    AudiogramExportWorker.KEY_ASPECT_NAME to aspect.name,
                    AudiogramExportWorker.KEY_ACCENT_COLOR to accentInt,
                    AudiogramExportWorker.KEY_INCLUDE_CAPTIONS to includeCaptions,
                    AudiogramExportWorker.KEY_THEME_NAME to styleConfig.theme.name,
                    AudiogramExportWorker.KEY_WAVE_STYLE_NAME to styleConfig.waveStyle.name,
                    AudiogramExportWorker.KEY_CAPTION_POS_NAME to styleConfig.captionPosition.name,
                    AudiogramExportWorker.KEY_CAPTION_SCALE_NAME to styleConfig.captionScale.name,
                    AudiogramExportWorker.KEY_FONT_STYLE_NAME to styleConfig.fontStyle.name,
                    AudiogramExportWorker.KEY_SHOW_WATERMARK to styleConfig.showWatermark,
                    AudiogramExportWorker.KEY_WATERMARK_TEXT to styleConfig.sanitizedWatermark,
                    AudiogramExportWorker.KEY_WATERMARK_POS_NAME to styleConfig.watermarkPosition.name,
                    AudiogramExportWorker.KEY_BG_MODE to styleConfig.backgroundMode.name,
                    AudiogramExportWorker.KEY_BG_IMAGE_PATH to styleConfig.backgroundImagePath,
                    AudiogramExportWorker.KEY_BG_BLUR to styleConfig.clampedBlurRadius,
                    AudiogramExportWorker.KEY_BG_DIM to styleConfig.clampedDimAlpha
                )
            )
            .build()
        ErrorLogManager.recordBreadcrumb("Audiogram", "Enqueued batch audiograms (${ids.size} tracks)")
        wm.enqueueUniqueWork(BatchAudiogramWorker.UNIQUE_WORK_NAME, ExistingWorkPolicy.REPLACE, req)
        emitToast("Queued ${ids.size} audiogram${if (ids.size == 1) "" else "s"} to render in background.", false)
        scope.launch {
            wm.getWorkInfoByIdFlow(req.id).collect { info ->
                when (info?.state) {
                    WorkInfo.State.SUCCEEDED -> {
                        val done = info.outputData.getInt(BatchAudiogramWorker.KEY_COMPLETED_COUNT, 0)
                        val failed = info.outputData.getInt(BatchAudiogramWorker.KEY_FAILED_COUNT, 0)
                        val suffix = if (failed > 0) " ($failed skipped)" else ""
                        emitToast("Saved $done audiogram${if (done == 1) "" else "s"} to Movies$suffix.", false)
                        return@collect
                    }
                    WorkInfo.State.FAILED -> {
                        val msg = info.outputData.getString(BatchAudiogramWorker.KEY_ERROR_MESSAGE)
                            ?: "Render failed"
                        emitToast("Batch audiograms failed: $msg", false)
                        return@collect
                    }
                    WorkInfo.State.CANCELLED -> {
                        emitToast("Batch audiograms cancelled.", false)
                        return@collect
                    }
                    else -> Unit
                }
            }
        }
    }

    fun exportFullBackupToUri(uri: Uri) {
        if (uiState.value.backupProgress != null) return
        ErrorLogManager.recordBreadcrumb("Settings", "Started full studio backup export")
        val wm = workManagerOrNull()
        if (wm != null) {
            val req = OneTimeWorkRequestBuilder<BackupExportWorker>()
                .setInputData(
                    workDataOf(
                        BackupExportWorker.KEY_URI to uri.toString(),
                        BackupExportWorker.KEY_MODE to BackupExportWorker.MODE_EXPORT
                    )
                )
                .build()
            backupWorkId = req.id
            uiState.update { it.copy(backupProgress = 0.05f) }
            wm.enqueueUniqueWork(BackupExportWorker.UNIQUE_WORK_NAME, ExistingWorkPolicy.KEEP, req)
            backupJob?.cancel()
            backupJob = scope.launch {
                wm.getWorkInfoByIdFlow(req.id).collect { info ->
                    when (info?.state) {
                        WorkInfo.State.RUNNING -> {
                            val frac = info.progress.getFloat(BackupExportWorker.KEY_PROGRESS, -1f)
                            if (frac >= 0f) uiState.update { it.copy(backupProgress = frac) }
                        }
                        WorkInfo.State.SUCCEEDED -> {
                            backupWorkId = null
                            val count = info.outputData.getInt(BackupExportWorker.KEY_TRACKS_COUNT, 0)
                            uiState.update { it.copy(backupProgress = null) }
                            emitToast("Backed up $count track${if (count == 1) "" else "s"} & playlists to ZIP.", false)
                            return@collect
                        }
                        WorkInfo.State.FAILED -> {
                            backupWorkId = null
                            val errMsg = info.outputData.getString(BackupExportWorker.KEY_ERROR_MESSAGE) ?: "Write error"
                            ErrorLogManager.recordNonFatal(
                                tag = "backup_export",
                                title = "Studio Backup Export Failed",
                                message = errMsg,
                                severity = ErrorSeverity.ERROR
                            )
                            uiState.update { it.copy(backupProgress = null) }
                            emitToast("Backup failed: $errMsg", false)
                            return@collect
                        }
                        WorkInfo.State.CANCELLED -> {
                            backupWorkId = null
                            uiState.update { it.copy(backupProgress = null) }
                            return@collect
                        }
                        else -> Unit
                    }
                }
            }
            return
        }

        scope.launch {
            uiState.update { it.copy(backupProgress = 0.05f) }
            val res = StudioBackupManager.exportFullBackup(
                context = application,
                targetUri = uri,
                audioRepository = audioRepository,
                settingsRepository = settingsRepository,
                onProgress = { frac ->
                    uiState.update { it.copy(backupProgress = frac) }
                }
            )
            uiState.update { it.copy(backupProgress = null) }
            res.onSuccess { count ->
                emitToast("Backed up $count track${if (count == 1) "" else "s"} & playlists to ZIP.", false)
            }.onFailure { err ->
                ErrorLogManager.recordNonFatal(
                    tag = "backup_export",
                    throwable = err,
                    title = "Studio Backup Export Failed",
                    severity = ErrorSeverity.ERROR
                )
                emitToast("Backup failed: ${err.localizedMessage ?: "Write error"}", false)
            }
        }
    }

    fun restoreFullBackupFromUri(uri: Uri) {
        if (uiState.value.backupProgress != null) return
        ErrorLogManager.recordBreadcrumb("Settings", "Started full studio backup restore")
        val wm = workManagerOrNull()
        if (wm != null) {
            val req = OneTimeWorkRequestBuilder<BackupExportWorker>()
                .setInputData(
                    workDataOf(
                        BackupExportWorker.KEY_URI to uri.toString(),
                        BackupExportWorker.KEY_MODE to BackupExportWorker.MODE_RESTORE
                    )
                )
                .build()
            backupWorkId = req.id
            uiState.update { it.copy(backupProgress = 0.05f) }
            wm.enqueueUniqueWork(BackupExportWorker.UNIQUE_WORK_NAME, ExistingWorkPolicy.KEEP, req)
            backupJob?.cancel()
            backupJob = scope.launch {
                wm.getWorkInfoByIdFlow(req.id).collect { info ->
                    when (info?.state) {
                        WorkInfo.State.RUNNING -> {
                            val frac = info.progress.getFloat(BackupExportWorker.KEY_PROGRESS, -1f)
                            if (frac >= 0f) uiState.update { it.copy(backupProgress = frac) }
                        }
                        WorkInfo.State.SUCCEEDED -> {
                            backupWorkId = null
                            val tracks = info.outputData.getInt(BackupExportWorker.KEY_TRACKS_COUNT, 0)
                            val playlists = info.outputData.getInt(BackupExportWorker.KEY_PLAYLISTS_COUNT, 0)
                            uiState.update { it.copy(backupProgress = null) }
                            refreshStorageStats()
                            emitToast("Restored $tracks tracks & $playlists playlists.", false)
                            return@collect
                        }
                        WorkInfo.State.FAILED -> {
                            backupWorkId = null
                            val errMsg = info.outputData.getString(BackupExportWorker.KEY_ERROR_MESSAGE)
                                ?: "Invalid backup archive"
                            ErrorLogManager.recordNonFatal(
                                tag = "backup_restore",
                                title = "Studio Backup Restore Failed",
                                message = errMsg,
                                severity = ErrorSeverity.ERROR
                            )
                            uiState.update { it.copy(backupProgress = null) }
                            refreshStorageStats()
                            emitToast("Restore failed: $errMsg", false)
                            return@collect
                        }
                        WorkInfo.State.CANCELLED -> {
                            backupWorkId = null
                            uiState.update { it.copy(backupProgress = null) }
                            refreshStorageStats()
                            return@collect
                        }
                        else -> Unit
                    }
                }
            }
            return
        }

        scope.launch {
            uiState.update { it.copy(backupProgress = 0.05f) }
            val res = StudioBackupManager.restoreFullBackup(
                context = application,
                sourceUri = uri,
                db = db,
                settingsRepository = settingsRepository,
                onProgress = { frac ->
                    uiState.update { it.copy(backupProgress = frac) }
                }
            )
            uiState.update { it.copy(backupProgress = null) }
            refreshStorageStats()
            res.onSuccess { summary ->
                emitToast("Restored ${summary.tracksImported} tracks & ${summary.playlistsImported} playlists.", false)
            }.onFailure { err ->
                ErrorLogManager.recordNonFatal(
                    tag = "backup_restore",
                    throwable = err,
                    title = "Studio Backup Restore Failed",
                    severity = ErrorSeverity.ERROR
                )
                emitToast("Restore failed: ${err.localizedMessage ?: "Invalid backup archive"}", false)
            }
        }
    }

    fun release() {
        audiogramJob?.cancel()
        audiogramJob = null
        backupJob?.cancel()
        backupJob = null
    }
}
