package com.example.work

import android.content.Context
import androidx.core.net.toUri
import androidx.work.CoroutineWorker
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.example.data.AppDatabase
import com.example.data.AudioRepository
import com.example.data.SettingsRepository
import com.example.export.StudioBackupManager
import kotlin.math.roundToInt

class BackupExportWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val uriRaw = inputData.getString(KEY_URI)
            ?: return Result.failure(workDataOf(KEY_ERROR_MESSAGE to "Missing backup destination URI."))
        val mode = inputData.getString(KEY_MODE) ?: MODE_EXPORT
        val uri = uriRaw.toUri()

        val baseTitle = if (mode == MODE_RESTORE) "Restoring Studio Backup" else "Exporting Studio Backup"
        val cancelIntent = WorkManager.getInstance(applicationContext).createCancelPendingIntent(id)
        var lastReportedPct = -1

        fun pushProgress(frac: Float) {
            if (isStopped) return
            val clamped = frac.coerceIn(0f, 1f)
            val pct = (clamped * 100f).roundToInt()
            if (lastReportedPct >= 0 && pct - lastReportedPct < 4 && pct < 100) return
            lastReportedPct = pct
            val stage = if (mode == MODE_RESTORE) {
                when {
                    pct < 25 -> "Reading archive"
                    pct < 85 -> "Importing tracks & metadata"
                    else -> "Finalizing library"
                }
            } else {
                when {
                    pct < 25 -> "Collecting library items"
                    pct < 85 -> "Packaging audio & covers"
                    else -> "Writing ZIP archive"
                }
            }
            setProgressAsync(workDataOf(KEY_PROGRESS to clamped, KEY_MODE to mode))
            runCatching {
                setForegroundAsync(
                    StudioWorkChannels.buildForegroundInfo(
                        context = applicationContext,
                        notificationId = NOTIFICATION_ID,
                        title = "$baseTitle · $pct%",
                        subtitle = stage,
                        progressFraction = clamped,
                        cancelPendingIntent = cancelIntent
                    )
                )
            }
        }

        runCatching {
            setForeground(
                StudioWorkChannels.buildForegroundInfo(
                    context = applicationContext,
                    notificationId = NOTIFICATION_ID,
                    title = baseTitle,
                    subtitle = "Preparing ZIP archive...",
                    progressFraction = 0.05f,
                    cancelPendingIntent = cancelIntent
                )
            )
        }

        val db = AppDatabase.getInstance(applicationContext)
        val audioRepository = AudioRepository(applicationContext, db.audioRecordDao())
        val settingsRepository = SettingsRepository(applicationContext)

        return if (mode == MODE_RESTORE) {
            val res = StudioBackupManager.restoreFullBackup(
                context = applicationContext,
                sourceUri = uri,
                db = db,
                settingsRepository = settingsRepository,
                onProgress = { frac -> pushProgress(frac) }
            )
            res.fold(
                onSuccess = { summary ->
                    if (isStopped) {
                        return@fold Result.failure(workDataOf(KEY_MODE to mode, KEY_ERROR_MESSAGE to "Backup restore cancelled."))
                    }
                    StudioWorkChannels.postCompletionNotification(
                        context = applicationContext,
                        notificationId = NOTIFICATION_ID,
                        title = "Backup restored",
                        subtitle = "${summary.tracksImported} tracks, ${summary.playlistsImported} playlists imported"
                    )
                    Result.success(
                        workDataOf(
                            KEY_MODE to mode,
                            KEY_TRACKS_COUNT to summary.tracksImported,
                            KEY_PLAYLISTS_COUNT to summary.playlistsImported,
                            KEY_BOOKMARKS_COUNT to summary.bookmarksImported
                        )
                    )
                },
                onFailure = { err ->
                    Result.failure(
                        workDataOf(
                            KEY_MODE to mode,
                            KEY_ERROR_MESSAGE to (err.localizedMessage ?: "Invalid backup archive")
                        )
                    )
                }
            )
        } else {
            val res = StudioBackupManager.exportFullBackup(
                context = applicationContext,
                targetUri = uri,
                audioRepository = audioRepository,
                settingsRepository = settingsRepository,
                onProgress = { frac -> pushProgress(frac) }
            )
            res.fold(
                onSuccess = { count ->
                    if (isStopped) {
                        return@fold Result.failure(workDataOf(KEY_MODE to mode, KEY_ERROR_MESSAGE to "Backup export cancelled."))
                    }
                    StudioWorkChannels.postCompletionNotification(
                        context = applicationContext,
                        notificationId = NOTIFICATION_ID,
                        title = "Studio backup saved",
                        subtitle = "$count tracks archived to ZIP"
                    )
                    Result.success(
                        workDataOf(
                            KEY_MODE to mode,
                            KEY_TRACKS_COUNT to count
                        )
                    )
                },
                onFailure = { err ->
                    Result.failure(
                        workDataOf(
                            KEY_MODE to mode,
                            KEY_ERROR_MESSAGE to (err.localizedMessage ?: "Write error")
                        )
                    )
                }
            )
        }
    }

    companion object {
        const val UNIQUE_WORK_NAME = "studio_backup_archive_work"
        const val NOTIFICATION_ID = 3101
        const val KEY_URI = "uri"
        const val KEY_MODE = "mode"
        const val MODE_EXPORT = "export"
        const val MODE_RESTORE = "restore"
        const val KEY_PROGRESS = "progress"
        const val KEY_TRACKS_COUNT = "tracks_count"
        const val KEY_PLAYLISTS_COUNT = "playlists_count"
        const val KEY_BOOKMARKS_COUNT = "bookmarks_count"
        const val KEY_ERROR_MESSAGE = "error_message"
    }
}
