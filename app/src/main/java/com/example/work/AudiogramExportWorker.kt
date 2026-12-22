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

class AudiogramExportWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val recordId = inputData.getLong(KEY_RECORD_ID, -1L)
        if (recordId <= 0L) {
            return Result.failure(workDataOf(KEY_ERROR_MESSAGE to "Invalid track selected for audiogram."))
        }
        val aspectName = inputData.getString(KEY_ASPECT_NAME) ?: AudiogramAspect.PORTRAIT_9_16.name
        val aspect = runCatching { AudiogramAspect.valueOf(aspectName) }
            .getOrDefault(AudiogramAspect.PORTRAIT_9_16)
        val accentColorInt = inputData.getInt(KEY_ACCENT_COLOR, 0xFF007AFF.toInt())
        val includeCaptions = inputData.getBoolean(KEY_INCLUDE_CAPTIONS, true)
        val styleConfig = AudiogramStyleConfig.fromNames(
            themeName = inputData.getString(KEY_THEME_NAME),
            waveStyleName = inputData.getString(KEY_WAVE_STYLE_NAME),
            captionPositionName = inputData.getString(KEY_CAPTION_POS_NAME),
            captionScaleName = inputData.getString(KEY_CAPTION_SCALE_NAME),
            fontStyleName = inputData.getString(KEY_FONT_STYLE_NAME),
            showWatermark = inputData.getBoolean(KEY_SHOW_WATERMARK, false),
            watermarkText = inputData.getString(KEY_WATERMARK_TEXT),
            watermarkPositionName = inputData.getString(KEY_WATERMARK_POS_NAME),
            backgroundModeName = inputData.getString(KEY_BG_MODE),
            backgroundImagePath = inputData.getString(KEY_BG_IMAGE_PATH),
            backgroundBlurRadius = inputData.getFloat(KEY_BG_BLUR, AudiogramStyleConfig.DEFAULT_BLUR_RADIUS),
            backgroundDimAlpha = inputData.getFloat(KEY_BG_DIM, AudiogramStyleConfig.DEFAULT_DIM_ALPHA)
        )

        val db = AppDatabase.getInstance(applicationContext)
        val record = db.audioRecordDao().getRecordById(recordId)
            ?: return Result.failure(workDataOf(KEY_ERROR_MESSAGE to "Track not found in Library."))

        val cancelIntent = WorkManager.getInstance(applicationContext).createCancelPendingIntent(id)
        var lastReportedPct = -1

        fun pushProgress(frac: Float) {
            if (isStopped) return
            val clamped = frac.coerceIn(0f, 1f)
            val pct = (clamped * 100f).roundToInt()
            if (lastReportedPct >= 0 && pct - lastReportedPct < 4 && pct < 100) return
            lastReportedPct = pct
            val stage = when {
                pct < 10 -> "Preparing frames"
                pct < 90 -> "Rendering frames"
                else -> "Muxing audio & MP4"
            }
            setProgressAsync(workDataOf(KEY_PROGRESS to clamped))
            runCatching {
                setForegroundAsync(
                    StudioWorkChannels.buildForegroundInfo(
                        context = applicationContext,
                        notificationId = NOTIFICATION_ID,
                        title = "Rendering Audiogram · $pct%",
                        subtitle = "$stage · ${record.title}",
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
                    title = "Rendering Audiogram",
                    subtitle = "Preparing frames · ${record.title} (${aspect.label})",
                    progressFraction = 0.02f,
                    cancelPendingIntent = cancelIntent
                )
            )
        }

        val res = AudiogramVideoExporter.exportMp4(
            context = applicationContext,
            record = record,
            aspect = aspect,
            accentColorInt = accentColorInt,
            includeCaptions = includeCaptions,
            styleConfig = styleConfig,
            onProgress = { frac -> pushProgress(frac) }
        )

        return res.fold(
            onSuccess = { outFile ->
                if (isStopped) {
                    outFile.delete()
                    return@fold Result.failure(workDataOf(KEY_ERROR_MESSAGE to "Audiogram export cancelled."))
                }
                StudioWorkChannels.postCompletionNotification(
                    context = applicationContext,
                    notificationId = NOTIFICATION_ID,
                    title = "Audiogram ready",
                    subtitle = "${record.title} · ${aspect.label}",
                    shareFile = outFile,
                    shareMimeType = "video/mp4"
                )
                Result.success(workDataOf(KEY_OUTPUT_PATH to outFile.absolutePath))
            },
            onFailure = { err ->
                Result.failure(
                    workDataOf(KEY_ERROR_MESSAGE to (err.localizedMessage ?: "Encoder unavailable"))
                )
            }
        )
    }

    companion object {
        const val UNIQUE_WORK_NAME = "studio_audiogram_export_work"
        const val NOTIFICATION_ID = 3102
        const val KEY_RECORD_ID = "record_id"
        const val KEY_ASPECT_NAME = "aspect_name"
        const val KEY_ACCENT_COLOR = "accent_color"
        const val KEY_INCLUDE_CAPTIONS = "include_captions"
        const val KEY_THEME_NAME = "theme_name"
        const val KEY_WAVE_STYLE_NAME = "wave_style_name"
        const val KEY_CAPTION_POS_NAME = "caption_pos_name"
        const val KEY_CAPTION_SCALE_NAME = "caption_scale_name"
        const val KEY_FONT_STYLE_NAME = "font_style_name"
        const val KEY_SHOW_WATERMARK = "show_watermark"
        const val KEY_WATERMARK_TEXT = "watermark_text"
        const val KEY_WATERMARK_POS_NAME = "watermark_pos_name"
        const val KEY_BG_MODE = "bg_mode"
        const val KEY_BG_IMAGE_PATH = "bg_image_path"
        const val KEY_BG_BLUR = "bg_blur"
        const val KEY_BG_DIM = "bg_dim"
        const val KEY_PROGRESS = "progress"
        const val KEY_OUTPUT_PATH = "output_path"
        const val KEY_ERROR_MESSAGE = "error_message"
    }
}
