package com.example.work

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.example.data.AppDatabase
import com.example.export.AudiogramAspect
import com.example.export.AudiogramStyleConfig
import com.example.export.AudiogramVideoExporter
import kotlin.math.roundToInt

class BatchAudiogramWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val recordIds = inputData.getLongArray(KEY_RECORD_IDS) ?: return Result.failure(
            workDataOf(KEY_ERROR_MESSAGE to "No tracks selected for batch audiograms.")
        )
        if (recordIds.isEmpty()) {
            return Result.failure(workDataOf(KEY_ERROR_MESSAGE to "No tracks selected for batch audiograms."))
        }

        val aspectName = inputData.getString(AudiogramExportWorker.KEY_ASPECT_NAME) ?: AudiogramAspect.SQUARE_1_1.name
        val aspect = runCatching { AudiogramAspect.valueOf(aspectName) }
            .getOrDefault(AudiogramAspect.SQUARE_1_1)
        val accentColorInt = inputData.getInt(AudiogramExportWorker.KEY_ACCENT_COLOR, 0xFF007AFF.toInt())
        val includeCaptions = inputData.getBoolean(AudiogramExportWorker.KEY_INCLUDE_CAPTIONS, true)
        val styleConfig = AudiogramStyleConfig.fromNames(
            themeName = inputData.getString(AudiogramExportWorker.KEY_THEME_NAME),
            waveStyleName = inputData.getString(AudiogramExportWorker.KEY_WAVE_STYLE_NAME),
            captionPositionName = inputData.getString(AudiogramExportWorker.KEY_CAPTION_POS_NAME),
            captionScaleName = inputData.getString(AudiogramExportWorker.KEY_CAPTION_SCALE_NAME),
            fontStyleName = inputData.getString(AudiogramExportWorker.KEY_FONT_STYLE_NAME),
            showWatermark = inputData.getBoolean(AudiogramExportWorker.KEY_SHOW_WATERMARK, false),
            watermarkText = inputData.getString(AudiogramExportWorker.KEY_WATERMARK_TEXT),
            watermarkPositionName = inputData.getString(AudiogramExportWorker.KEY_WATERMARK_POS_NAME),
            backgroundModeName = inputData.getString(AudiogramExportWorker.KEY_BG_MODE),
            backgroundImagePath = inputData.getString(AudiogramExportWorker.KEY_BG_IMAGE_PATH),
            backgroundBlurRadius = inputData.getFloat(AudiogramExportWorker.KEY_BG_BLUR, AudiogramStyleConfig.DEFAULT_BLUR_RADIUS),
            backgroundDimAlpha = inputData.getFloat(AudiogramExportWorker.KEY_BG_DIM, AudiogramStyleConfig.DEFAULT_DIM_ALPHA)
        )

        val db = AppDatabase.getInstance(applicationContext)
        val dao = db.audioRecordDao()
        val cancelIntent = WorkManager.getInstance(applicationContext).createCancelPendingIntent(id)

        val total = recordIds.size
        var completedCount = 0
        var failedCount = 0
        var lastPct = -1

        fun pushProgress(index: Int, itemFrac: Float, title: String) {
            if (isStopped) return
            val overall = ((index + itemFrac.coerceIn(0f, 1f)) / total.toFloat()).coerceIn(0f, 1f)
            val pct = (overall * 100f).roundToInt()
            if (lastPct >= 0 && pct - lastPct < 3 && pct < 100) return
            lastPct = pct
            setProgressAsync(
                workDataOf(
                    KEY_PROGRESS to overall,
                    KEY_COMPLETED_COUNT to completedCount,
                    KEY_TOTAL_COUNT to total
                )
            )
            runCatching {
                setForegroundAsync(
                    StudioWorkChannels.buildForegroundInfo(
                        context = applicationContext,
                        notificationId = NOTIFICATION_ID,
                        title = "Batch Audiograms · ${index + 1}/$total",
                        subtitle = "$title · $pct%",
                        progressFraction = overall,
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
                    title = "Batch Audiograms · 0/$total",
                    subtitle = "Preparing queue…",
                    progressFraction = 0.01f,
                    cancelPendingIntent = cancelIntent
                )
            )
        }

        for ((index, recordId) in recordIds.withIndex()) {
            if (isStopped) {
                return Result.failure(workDataOf(KEY_ERROR_MESSAGE to "Batch audiogram render cancelled."))
            }
            val record = dao.getRecordById(recordId)
            if (record == null) {
                failedCount++
                continue
            }
            pushProgress(index, 0.02f, record.title)
            val res = AudiogramVideoExporter.exportMp4(
                context = applicationContext,
                record = record,
                aspect = aspect,
                accentColorInt = accentColorInt,
                includeCaptions = includeCaptions && record.transcriptText.isNotBlank(),
                styleConfig = styleConfig,
                onProgress = { frac -> pushProgress(index, frac, record.title) }
            )
            res.fold(
                onSuccess = { outFile ->
                    if (isStopped) {
                        outFile.delete()
                        return Result.failure(workDataOf(KEY_ERROR_MESSAGE to "Batch audiogram render cancelled."))
                    }
                    AudiogramVideoExporter.saveToMovies(applicationContext, outFile, record.title)
                    completedCount++
                },
                onFailure = {
                    failedCount++
                }
            )
        }

        val summary = if (failedCount == 0) {
            "Saved $completedCount audiogram${if (completedCount == 1) "" else "s"} to Movies/VideoToAudio."
        } else {
            "Saved $completedCount of $total ($failedCount skipped)."
        }

        StudioWorkChannels.postCompletionNotification(
            context = applicationContext,
            notificationId = NOTIFICATION_ID,
            title = "Batch Audiograms complete",
            subtitle = summary
        )

        return if (completedCount > 0) {
            Result.success(
                workDataOf(
                    KEY_COMPLETED_COUNT to completedCount,
                    KEY_FAILED_COUNT to failedCount,
                    KEY_TOTAL_COUNT to total
                )
            )
        } else {
            Result.failure(workDataOf(KEY_ERROR_MESSAGE to "No audiograms could be rendered."))
        }
    }

    companion object {
        const val UNIQUE_WORK_NAME = "studio_batch_audiogram_work"
        const val NOTIFICATION_ID = 3104
        const val KEY_RECORD_IDS = "record_ids"
        const val KEY_PROGRESS = "progress"
        const val KEY_COMPLETED_COUNT = "completed_count"
        const val KEY_FAILED_COUNT = "failed_count"
        const val KEY_TOTAL_COUNT = "total_count"
        const val KEY_ERROR_MESSAGE = "error_message"
    }
}
