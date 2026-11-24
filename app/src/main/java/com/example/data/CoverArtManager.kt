package com.example.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.util.LruCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import kotlin.math.max
import kotlin.math.roundToInt

object CoverArtManager {

    private const val COVERS_DIR = "covers"
    private const val MAX_DIM_PX = 512

    private val sessionBitmapCache = object : LruCache<String, Bitmap>(8 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.allocationByteCount.coerceAtLeast(1)
    }

    fun extractVideoThumbnail(
        context: Context,
        retriever: MediaMetadataRetriever,
        durationMs: Long?,
        seedName: String
    ): String? {
        return try {
            val targetTimeUs = when {
                durationMs != null && durationMs > 4_000L -> (durationMs / 4L) * 1000L
                durationMs != null && durationMs > 0L -> (durationMs / 2L) * 1000L
                else -> 0L
            }
            val rawBitmap = retriever.getFrameAtTime(targetTimeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                ?: retriever.getFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                ?: return null

            val scaled = scaleBitmap(rawBitmap)
            if (scaled !== rawBitmap) rawBitmap.recycle()

            val coversDir = File(context.filesDir, COVERS_DIR).apply { if (!exists()) mkdirs() }
            val safeSeed = seedName.replace(Regex("""[^\w.-]"""), "_").take(24)
            val outFile = File(coversDir, "thumb_${safeSeed}_${UUID.randomUUID().toString().take(8)}.jpg")
            FileOutputStream(outFile).use { fos ->
                scaled.compress(Bitmap.CompressFormat.JPEG, 86, fos)
            }
            scaled.recycle()
            Uri.fromFile(outFile).toString()
        } catch (_: Exception) {
            null
        }
    }

    suspend fun persistPickedCover(
        context: Context,
        pickedUri: Uri,
        recordId: Long
    ): String? = withContext(Dispatchers.IO) {
        try {
            val decoded = context.contentResolver.openInputStream(pickedUri)?.use { stream ->
                BitmapFactory.decodeStream(stream)
            } ?: return@withContext null

            val scaled = scaleBitmap(decoded)
            if (scaled !== decoded) decoded.recycle()

            val coversDir = File(context.filesDir, COVERS_DIR).apply { if (!exists()) mkdirs() }
            val outFile = File(coversDir, "cover_${recordId}_${System.currentTimeMillis()}.jpg")
            FileOutputStream(outFile).use { fos ->
                scaled.compress(Bitmap.CompressFormat.JPEG, 88, fos)
            }
            scaled.recycle()
            Uri.fromFile(outFile).toString()
        } catch (_: Exception) {
            null
        }
    }

    fun deleteCoverIfInternal(context: Context, uriString: String?) {
        if (uriString.isNullOrBlank()) return
        sessionBitmapCache.remove(uriString)
        try {
            val uri = Uri.parse(uriString)
            if (uri.scheme == "file") {
                val path = uri.path ?: return
                val coversRoot = File(context.filesDir, COVERS_DIR).canonicalPath
                val target = File(path)
                if (target.canonicalPath.startsWith(coversRoot) && target.exists()) {
                    target.delete()
                }
            }
        } catch (_: Exception) {}
    }

    fun loadBitmapForSession(context: Context, uriString: String?): Bitmap? {
        if (uriString.isNullOrBlank()) return null
        sessionBitmapCache.get(uriString)?.let { cached ->
            if (!cached.isRecycled) return cached
            sessionBitmapCache.remove(uriString)
        }
        return try {
            val uri = Uri.parse(uriString)
            val decoded = if (uri.scheme == "file") {
                val path = uri.path ?: return null
                BitmapFactory.decodeFile(path)
            } else {
                context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) }
            }
            if (decoded != null) {
                sessionBitmapCache.put(uriString, decoded)
            }
            decoded
        } catch (_: Exception) {
            null
        }
    }

    private fun scaleBitmap(source: Bitmap): Bitmap {
        val longest = max(source.width, source.height)
        if (longest <= MAX_DIM_PX || longest <= 0) return source
        val ratio = MAX_DIM_PX.toFloat() / longest.toFloat()
        val w = (source.width * ratio).roundToInt().coerceAtLeast(1)
        val h = (source.height * ratio).roundToInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(source, w, h, true)
    }
}
