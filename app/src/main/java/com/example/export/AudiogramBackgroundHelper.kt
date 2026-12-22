package com.example.export

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Rect
import android.graphics.RectF
import android.net.Uri
import com.example.R
import com.example.data.AudioEntity
import com.example.data.CoverArtManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

object AudiogramBackgroundHelper {

    private const val CACHE_DIR_NAME = "audiogram_bg"
    private const val MAX_CACHED_FILES = 6

    suspend fun copyPhotoToCache(context: Context, uri: Uri): String? = withContext(Dispatchers.IO) {
        runCatching {
            val dir = File(context.cacheDir, CACHE_DIR_NAME).apply { if (!exists()) mkdirs() }
            val existing = dir.listFiles()?.sortedByDescending { it.lastModified() }.orEmpty()
            existing.drop(MAX_CACHED_FILES - 1).forEach { runCatching { it.delete() } }

            val outFile = File(dir, "bg_${System.currentTimeMillis()}.jpg")
            context.contentResolver.openInputStream(uri)?.use { input ->
                val rawBytes = input.readBytes()
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, bounds)
                val maxDim = maxOf(bounds.outWidth, bounds.outHeight).coerceAtLeast(1)
                var sample = 1
                while (maxDim / sample > 1280) {
                    sample *= 2
                }
                val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sample }
                val bmp = BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, decodeOpts)
                    ?: error("Unable to decode selected image.")
                FileOutputStream(outFile).use { out ->
                    bmp.compress(Bitmap.CompressFormat.JPEG, 88, out)
                }
                bmp.recycle()
            } ?: return@runCatching null
            outFile.absolutePath
        }.getOrNull()
    }

    fun loadBackgroundBitmap(
        context: Context,
        record: AudioEntity,
        styleConfig: AudiogramStyleConfig,
        targetWidth: Int,
        targetHeight: Int
    ): Bitmap? {
        val raw = when (styleConfig.backgroundMode) {
            AudiogramBackgroundMode.THEME -> return null
            AudiogramBackgroundMode.COVER_BLUR -> {
                CoverArtManager.loadBitmapForSession(context, record.albumArtUri)
                    ?: runCatching {
                        CoverArtManager.decodeSampledResource(context, R.drawable.img_studio_cover, 512)
                    }.getOrNull()
            }
            AudiogramBackgroundMode.CUSTOM_PHOTO -> {
                val path = styleConfig.backgroundImagePath
                if (path != null && File(path).exists()) {
                    decodeSampledFile(path, maxOf(targetWidth, targetHeight).coerceIn(256, 1280))
                } else {
                    null
                }
            }
        } ?: return null

        val radius = styleConfig.clampedBlurRadius
        return if (radius >= 1f) {
            val blurred = blurBitmapCompat(raw, radius, targetWidth, targetHeight)
            if (blurred !== raw && !raw.isRecycled && styleConfig.backgroundMode == AudiogramBackgroundMode.CUSTOM_PHOTO) {
                raw.recycle()
            }
            blurred
        } else {
            centerCropBitmap(raw, targetWidth, targetHeight)
        }
    }

    /**
     * API-safe soft blur using progressive bilinear downscale-then-upscale.
     * Avoids deprecated RenderScript and works cleanly from API 24+.
     */
    fun blurBitmapCompat(
        source: Bitmap,
        radius: Float,
        targetWidth: Int = source.width,
        targetHeight: Int = source.height
    ): Bitmap {
        val clamped = radius.coerceIn(0f, AudiogramStyleConfig.MAX_BLUR_RADIUS)
        if (clamped < 1f) return centerCropBitmap(source, targetWidth, targetHeight)

        val scaleFactor = (1f / (1f + clamped * 0.55f)).coerceIn(0.04f, 0.5f)
        val tinyW = (targetWidth * scaleFactor).toInt().coerceIn(16, 180)
        val tinyH = (targetHeight * scaleFactor).toInt().coerceIn(16, 180)

        val cropped = centerCropBitmap(source, targetWidth, targetHeight)
        val mid = Bitmap.createScaledBitmap(cropped, (tinyW * 2).coerceAtMost(targetWidth), (tinyH * 2).coerceAtMost(targetHeight), true)
        val tiny = Bitmap.createScaledBitmap(mid, tinyW, tinyH, true)
        val upscaled = Bitmap.createScaledBitmap(tiny, targetWidth.coerceAtLeast(1), targetHeight.coerceAtLeast(1), true)

        if (mid !== tiny && !mid.isRecycled) mid.recycle()
        if (tiny !== upscaled && !tiny.isRecycled) tiny.recycle()
        if (cropped !== source && cropped !== upscaled && !cropped.isRecycled) cropped.recycle()
        return upscaled
    }

    fun centerCropBitmap(source: Bitmap, targetWidth: Int, targetHeight: Int): Bitmap {
        val outW = targetWidth.coerceAtLeast(1)
        val outH = targetHeight.coerceAtLeast(1)
        val srcRatio = source.width.toFloat() / source.height.coerceAtLeast(1).toFloat()
        val dstRatio = outW.toFloat() / outH.toFloat()

        val srcRect = if (srcRatio > dstRatio) {
            val cropW = (source.height * dstRatio).toInt().coerceIn(1, source.width)
            val left = (source.width - cropW) / 2
            Rect(left, 0, left + cropW, source.height)
        } else {
            val cropH = (source.width / dstRatio).toInt().coerceIn(1, source.height)
            val top = (source.height - cropH) / 2
            Rect(0, top, source.width, top + cropH)
        }

        val out = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        canvas.drawBitmap(source, srcRect, RectF(0f, 0f, outW.toFloat(), outH.toFloat()), null)
        return out
    }

    private fun decodeSampledFile(path: String, maxDimension: Int): Bitmap? = runCatching {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(path, bounds)
        val maxSide = maxOf(bounds.outWidth, bounds.outHeight).coerceAtLeast(1)
        var sample = 1
        while (maxSide / sample > maxDimension) {
            sample *= 2
        }
        BitmapFactory.decodeFile(path, BitmapFactory.Options().apply { inSampleSize = sample })
    }.getOrNull()
}
