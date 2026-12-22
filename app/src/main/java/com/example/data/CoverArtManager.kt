package com.example.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.util.LruCache
import androidx.core.net.toUri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import kotlin.math.max
import kotlin.math.roundToInt

data class CoverHistoryEntry(
    val uriString: String,
    val styleLabel: String,
    val isAiGenerated: Boolean,
    val createdAtMs: Long
)

object CoverArtManager {

    private const val COVERS_DIR = "covers"
    private const val HISTORY_DIR = "history"
    const val MAX_HISTORY_PER_TRACK = 8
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
            val decoded = decodeSampledFromUri(context, pickedUri, MAX_DIM_PX)
                ?: return@withContext null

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

    suspend fun persistGeneratedCover(
        context: Context,
        bitmap: Bitmap,
        recordId: Long
    ): String? = withContext(Dispatchers.IO) {
        try {
            val scaled = scaleBitmap(bitmap, maxDimPx = 768)
            val coversDir = File(context.filesDir, COVERS_DIR).apply { if (!exists()) mkdirs() }
            val outFile = File(coversDir, "ai_cover_${recordId}_${System.currentTimeMillis()}.jpg")
            FileOutputStream(outFile).use { fos ->
                scaled.compress(Bitmap.CompressFormat.JPEG, 90, fos)
            }
            if (scaled !== bitmap) scaled.recycle()
            Uri.fromFile(outFile).toString()
        } catch (_: Exception) {
            null
        }
    }

    fun historyDirForRecord(context: Context, recordId: Long): File =
        File(File(File(context.filesDir, COVERS_DIR), HISTORY_DIR), recordId.toString())

    fun isInsideCoverHistory(context: Context, recordId: Long, uriString: String?): Boolean {
        if (uriString.isNullOrBlank() || recordId <= 0L) return false
        return runCatching {
            val uri = uriString.toUri()
            if (uri.scheme != "file") return false
            val path = uri.path ?: return false
            val historyRoot = historyDirForRecord(context, recordId).canonicalPath
            File(path).canonicalPath.startsWith(historyRoot)
        }.getOrDefault(false)
    }

    fun saveToCoverHistory(
        context: Context,
        recordId: Long,
        sourceUriString: String?,
        styleLabel: String,
        isAiGenerated: Boolean
    ): String? {
        if (recordId <= 0L || sourceUriString.isNullOrBlank()) return null
        return runCatching {
            val historyDir = historyDirForRecord(context, recordId).apply { if (!exists()) mkdirs() }
            val existingUri = sourceUriString.toUri()
            if (existingUri.scheme == "file") {
                val path = existingUri.path
                if (path != null) {
                    val existingFile = File(path)
                    if (existingFile.exists() && existingFile.canonicalPath.startsWith(historyDir.canonicalPath)) {
                        return@runCatching sourceUriString
                    }
                }
            }

            val safeLabel = styleLabel.trim()
                .ifEmpty { if (isAiGenerated) "AI Cover" else "Cover" }
                .replace(Regex("[^A-Za-z0-9]+"), "-")
                .trim('-')
                .ifEmpty { "Cover" }
                .take(24)
            val kindTag = if (isAiGenerated) "ai" else "cov"
            val ts = System.currentTimeMillis()
            val rand = UUID.randomUUID().toString().take(4)
            val destFile = File(historyDir, "${ts}_${kindTag}_${safeLabel}_$rand.jpg")

            val srcFile = if (existingUri.scheme == "file") existingUri.path?.let { File(it) } else null
            if (srcFile != null && srcFile.exists() && srcFile.length() > 0L) {
                srcFile.copyTo(destFile, overwrite = true)
            } else {
                val decoded = decodeSampledFromUri(context, existingUri, 768) ?: return@runCatching null
                val scaled = scaleBitmap(decoded, maxDimPx = 768)
                if (scaled !== decoded) decoded.recycle()
                FileOutputStream(destFile).use { fos ->
                    scaled.compress(Bitmap.CompressFormat.JPEG, 90, fos)
                }
                scaled.recycle()
            }

            pruneHistoryDir(context, historyDir)
            Uri.fromFile(destFile).toString()
        }.getOrNull()
    }

    fun listCoverHistory(context: Context, recordId: Long): List<CoverHistoryEntry> {
        if (recordId <= 0L) return emptyList()
        val historyDir = historyDirForRecord(context, recordId)
        if (!historyDir.exists() || !historyDir.isDirectory) return emptyList()
        val files = historyDir.listFiles { f -> f.isFile && f.extension.equals("jpg", ignoreCase = true) }
            ?: return emptyList()
        return files.mapNotNull { file ->
            parseHistoryEntry(file)
        }
            .sortedByDescending { it.createdAtMs }
            .take(MAX_HISTORY_PER_TRACK)
    }

    fun deleteCoverHistoryEntry(context: Context, recordId: Long, uriString: String): Boolean {
        if (recordId <= 0L || uriString.isBlank()) return false
        evictFromCache(uriString)
        return runCatching {
            val uri = uriString.toUri()
            if (uri.scheme != "file") return false
            val path = uri.path ?: return false
            val historyRoot = historyDirForRecord(context, recordId).canonicalPath
            val target = File(path)
            if (target.canonicalPath.startsWith(historyRoot) && target.exists()) {
                target.delete()
            } else {
                false
            }
        }.getOrDefault(false)
    }

    fun deleteCoverHistory(context: Context, recordId: Long) {
        if (recordId <= 0L) return
        val historyDir = historyDirForRecord(context, recordId)
        if (historyDir.exists()) {
            historyDir.listFiles()?.forEach { file ->
                evictFromCache(Uri.fromFile(file).toString())
            }
            runCatching { historyDir.deleteRecursively() }
        }
    }

    private fun pruneHistoryDir(context: Context, historyDir: File) {
        val files = historyDir.listFiles { f -> f.isFile && f.extension.equals("jpg", ignoreCase = true) }
            ?.sortedByDescending { parseHistoryEntry(it)?.createdAtMs ?: it.lastModified() }
            ?: return
        if (files.size > MAX_HISTORY_PER_TRACK) {
            files.drop(MAX_HISTORY_PER_TRACK).forEach { stale ->
                evictFromCache(Uri.fromFile(stale).toString())
                runCatching { stale.delete() }
            }
        }
    }

    private fun parseHistoryEntry(file: File): CoverHistoryEntry? {
        if (!file.exists() || file.length() <= 0L) return null
        val parts = file.nameWithoutExtension.split('_')
        val ts = parts.getOrNull(0)?.toLongOrNull() ?: file.lastModified()
        val isAi = parts.getOrNull(1) == "ai"
        val rawStyle = parts.getOrNull(2)?.replace('-', ' ')?.trim().orEmpty()
        val label = rawStyle.ifEmpty { if (isAi) "AI Cover" else "Cover" }
        return CoverHistoryEntry(
            uriString = Uri.fromFile(file).toString(),
            styleLabel = label,
            isAiGenerated = isAi,
            createdAtMs = ts
        )
    }

    private fun evictFromCache(uriString: String) {
        sessionBitmapCache.snapshot().keys
            .filter { it == uriString || it.startsWith("${uriString}_") }
            .forEach { sessionBitmapCache.remove(it) }
    }

    fun deleteCoverIfInternal(context: Context, uriString: String?) {
        if (uriString.isNullOrBlank()) return
        evictFromCache(uriString)
        try {
            val uri = uriString.toUri()
            if (uri.scheme == "file") {
                val path = uri.path ?: return
                val coversRoot = File(context.filesDir, COVERS_DIR).canonicalPath
                val historyRoot = File(File(context.filesDir, COVERS_DIR), HISTORY_DIR).canonicalPath
                val target = File(path)
                val targetCanonical = target.canonicalPath
                if (targetCanonical.startsWith(coversRoot) &&
                    !targetCanonical.startsWith(historyRoot) &&
                    target.exists()
                ) {
                    target.delete()
                }
            }
        } catch (_: Exception) {}
    }

    fun loadBitmapForSession(context: Context, uriString: String?, maxDimPx: Int = MAX_DIM_PX): Bitmap? {
        if (uriString.isNullOrBlank()) return null
        val cacheKey = "${uriString}_$maxDimPx"
        sessionBitmapCache.get(cacheKey)?.let { cached ->
            if (!cached.isRecycled) return cached
            sessionBitmapCache.remove(cacheKey)
        }
        return try {
            val uri = uriString.toUri()
            val decoded = decodeSampledFromUri(context, uri, maxDimPx)
            if (decoded != null) {
                val scaled = scaleBitmap(decoded, maxDimPx)
                if (scaled !== decoded) decoded.recycle()
                sessionBitmapCache.put(cacheKey, scaled)
                scaled
            } else {
                null
            }
        } catch (_: Exception) {
            null
        }
    }

    fun getCachedBitmap(uriString: String?, maxDimPx: Int = MAX_DIM_PX): Bitmap? {
        if (uriString.isNullOrBlank()) return null
        val cached = sessionBitmapCache.get("${uriString}_$maxDimPx") ?: return null
        return if (!cached.isRecycled) cached else null
    }

    fun decodeSampledResource(context: Context, resId: Int, maxDimPx: Int = 256): Bitmap? {
        val key = "res_${resId}_$maxDimPx"
        sessionBitmapCache.get(key)?.let { cached ->
            if (!cached.isRecycled) return cached
            sessionBitmapCache.remove(key)
        }
        return runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeResource(context.resources, resId, bounds)
            val sampleSize = calculateInSampleSize(bounds.outWidth, bounds.outHeight, maxDimPx, maxDimPx)
            val opts = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.RGB_565
            }
            val raw = BitmapFactory.decodeResource(context.resources, resId, opts) ?: return null
            val scaled = scaleBitmap(raw, maxDimPx)
            if (scaled !== raw) raw.recycle()
            sessionBitmapCache.put(key, scaled)
            scaled
        }.getOrNull()
    }

    private fun decodeSampledFromUri(context: Context, uri: Uri, maxDimPx: Int): Bitmap? {
        return if (uri.scheme == "file") {
            val path = uri.path ?: return null
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(path, bounds)
            val sampleSize = calculateInSampleSize(bounds.outWidth, bounds.outHeight, maxDimPx, maxDimPx)
            val opts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            BitmapFactory.decodeFile(path, opts)
        } else {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, bounds)
            }
            val sampleSize = calculateInSampleSize(bounds.outWidth, bounds.outHeight, maxDimPx, maxDimPx)
            val opts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, opts)
            }
        }
    }

    private fun calculateInSampleSize(rawWidth: Int, rawHeight: Int, reqWidth: Int, reqHeight: Int): Int {
        var inSampleSize = 1
        if (rawHeight > reqHeight || rawWidth > reqWidth) {
            val halfHeight = rawHeight / 2
            val halfWidth = rawWidth / 2
            while ((halfHeight / inSampleSize) >= reqHeight && (halfWidth / inSampleSize) >= reqWidth) {
                inSampleSize *= 2
            }
        }
        return inSampleSize.coerceAtLeast(1)
    }

    private fun scaleBitmap(source: Bitmap, maxDimPx: Int = MAX_DIM_PX): Bitmap {
        val longest = max(source.width, source.height)
        if (longest <= maxDimPx || longest <= 0) return source
        val ratio = maxDimPx.toFloat() / longest.toFloat()
        val w = (source.width * ratio).roundToInt().coerceAtLeast(1)
        val h = (source.height * ratio).roundToInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(source, w, h, true)
    }
}
