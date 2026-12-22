package com.example.ui.theme

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.core.graphics.ColorUtils
import androidx.core.net.toUri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

object ArtworkPaletteExtractor {

    suspend fun extractAccent(
        context: Context,
        artUri: String?,
        isDarkTheme: Boolean
    ): Color? = withContext(Dispatchers.IO) {
        if (artUri.isNullOrBlank()) return@withContext null
        runCatching {
            val bitmap = decodeSampledBitmap(context, artUri) ?: return@runCatching null
            try {
                pickVibrantAccent(bitmap, isDarkTheme)
            } finally {
                bitmap.recycle()
            }
        }.getOrNull()
    }

    private fun decodeSampledBitmap(context: Context, artUri: String): Bitmap? {
        val uri = artUri.toUri()
        val optsBounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        openStreamForUri(context, uri)?.use { BitmapFactory.decodeStream(it, null, optsBounds) }
        val maxDim = maxOf(optsBounds.outWidth, optsBounds.outHeight)
        if (maxDim <= 0) return null
        var sampleSize = 1
        while (maxDim / sampleSize > 96) {
            sampleSize *= 2
        }
        val optsDecode = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        return openStreamForUri(context, uri)?.use {
            BitmapFactory.decodeStream(it, null, optsDecode)
        }
    }

    private fun openStreamForUri(context: Context, uri: Uri) =
        if (uri.scheme == "file") {
            uri.path?.let { path ->
                val f = File(path)
                if (f.exists()) f.inputStream() else null
            }
        } else {
            context.contentResolver.openInputStream(uri)
        }

    private fun pickVibrantAccent(bitmap: Bitmap, isDarkTheme: Boolean): Color? {
        val w = bitmap.width
        val h = bitmap.height
        if (w <= 0 || h <= 0) return null
        val pixels = IntArray(w * h)
        bitmap.getPixels(pixels, 0, w, 0, 0, w, h)

        val hsl = FloatArray(3)
        val bucketScores = FloatArray(36)
        val bucketSumR = FloatArray(36)
        val bucketSumG = FloatArray(36)
        val bucketSumB = FloatArray(36)
        val bucketCount = IntArray(36)

        val step = maxOf(1, pixels.size / 1024)
        for (i in pixels.indices step step) {
            val px = pixels[i]
            val alpha = (px ushr 24) and 0xFF
            if (alpha < 180) continue
            ColorUtils.colorToHSL(px, hsl)
            val sat = hsl[1]
            val light = hsl[2]
            if (sat < 0.22f || light < 0.14f || light > 0.88f) continue
            val bucket = ((hsl[0] / 10f).toInt()).coerceIn(0, 35)
            val weight = sat * (1f - kotlin.math.abs(light - 0.52f))
            bucketScores[bucket] += weight
            bucketSumR[bucket] += ((px ushr 16) and 0xFF)
            bucketSumG[bucket] += ((px ushr 8) and 0xFF)
            bucketSumB[bucket] += (px and 0xFF)
            bucketCount[bucket] += 1
        }

        var bestBucket = -1
        var bestScore = 0f
        for (b in 0 until 36) {
            if (bucketScores[b] > bestScore && bucketCount[b] > 0) {
                bestScore = bucketScores[b]
                bestBucket = b
            }
        }
        if (bestBucket < 0) return null

        val count = bucketCount[bestBucket].toFloat()
        val avgR = (bucketSumR[bestBucket] / count).toInt().coerceIn(0, 255)
        val avgG = (bucketSumG[bestBucket] / count).toInt().coerceIn(0, 255)
        val avgB = (bucketSumB[bestBucket] / count).toInt().coerceIn(0, 255)
        val rawColor = android.graphics.Color.rgb(avgR, avgG, avgB)

        // Ensure high contrast on Pure White or OLED Black surfaces
        ColorUtils.colorToHSL(rawColor, hsl)
        hsl[1] = hsl[1].coerceIn(0.60f, 0.92f)
        hsl[2] = if (isDarkTheme) hsl[2].coerceIn(0.56f, 0.68f) else hsl[2].coerceIn(0.36f, 0.48f)
        val tuned = ColorUtils.HSLToColor(hsl)
        return Color(tuned).copy(alpha = 1f).also { it.toArgb() }
    }
}
