package com.example.cloud

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.security.MessageDigest
import kotlin.math.min
import kotlin.math.roundToInt

data class EncodedCoverThumbnail(
    val mimeType: String,
    val width: Int,
    val height: Int,
    val base64: String,
    val sourceHash: String
)

object CoverThumbnailCodec {
    const val MAX_BASE64_LENGTH = 131_072
    const val MAX_DIMENSION_PX = 256
    private const val COVERS_DIR_NAME = "covers"

    fun computeSha256Hex(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        return buildString(digest.size * 2) {
            for (b in digest) {
                append(((b.toInt() ushr 4) and 0xF).toString(16))
                append((b.toInt() and 0xF).toString(16))
            }
        }
    }

    fun isBase64WithinLimit(base64: String): Boolean =
        base64.isNotEmpty() && base64.length <= MAX_BASE64_LENGTH

    suspend fun encodeLocalCover(context: Context, albumArtUri: String): EncodedCoverThumbnail? =
        withContext(Dispatchers.IO) {
            if (albumArtUri.isBlank()) return@withContext null
            val rawBytes = readCoverBytes(context, albumArtUri) ?: return@withContext null
            if (rawBytes.isEmpty()) return@withContext null
            val sourceHash = computeSha256Hex(rawBytes)
            encodeBytes(rawBytes, sourceHash)
        }

    fun encodeBytes(rawBytes: ByteArray, sourceHash: String = computeSha256Hex(rawBytes)): EncodedCoverThumbnail? {
        if (rawBytes.isEmpty()) return null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        var sampleSize = 1
        while (bounds.outWidth / (sampleSize * 2) >= MAX_DIMENSION_PX &&
            bounds.outHeight / (sampleSize * 2) >= MAX_DIMENSION_PX
        ) {
            sampleSize *= 2
        }
        val decoded = BitmapFactory.decodeByteArray(
            rawBytes,
            0,
            rawBytes.size,
            BitmapFactory.Options().apply { inSampleSize = sampleSize }
        ) ?: return null

        val squared = centerCropSquareAndScale(decoded, MAX_DIMENSION_PX)
        if (squared !== decoded) decoded.recycle()

        val useWebp = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R
        val format = if (useWebp) Bitmap.CompressFormat.WEBP_LOSSY else Bitmap.CompressFormat.JPEG
        val mimeType = if (useWebp) "image/webp" else "image/jpeg"

        return try {
            var encodedBase64: String? = null
            for (quality in listOf(80, 66, 52, 38, 26)) {
                val out = ByteArrayOutputStream()
                squared.compress(format, quality, out)
                val b64 = Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
                if (b64.length <= MAX_BASE64_LENGTH) {
                    encodedBase64 = b64
                    break
                }
            }
            encodedBase64?.let {
                EncodedCoverThumbnail(
                    mimeType = mimeType,
                    width = squared.width.coerceIn(1, 512),
                    height = squared.height.coerceIn(1, 512),
                    base64 = it,
                    sourceHash = sourceHash
                )
            }
        } finally {
            squared.recycle()
        }
    }

    suspend fun restoreCoverIfMissing(
        context: Context,
        trackSyncId: String,
        cover: CloudCoverThumbnail
    ): String? = withContext(Dispatchers.IO) {
        if (!isBase64WithinLimit(cover.thumbnailBase64)) return@withContext null
        val safeId = sanitizeFirestoreId(trackSyncId)
        val ext = if (cover.mimeType == "image/webp") "webp" else "jpg"
        val dir = File(context.filesDir, COVERS_DIR_NAME).apply { mkdirs() }
        val target = File(dir, "cloud_${safeId}.$ext")
        if (target.exists() && target.length() > 0L) return@withContext target.absolutePath
        runCatching {
            val bytes = Base64.decode(cover.thumbnailBase64, Base64.DEFAULT)
            if (bytes.isEmpty()) return@withContext null
            target.writeBytes(bytes)
            target.absolutePath
        }.getOrNull()
    }

    fun localCoverExists(albumArtUri: String): Boolean {
        if (albumArtUri.isBlank()) return false
        return if (albumArtUri.startsWith("content://")) {
            true
        } else {
            val path = albumArtUri.removePrefix("file://")
            File(path).exists() && File(path).length() > 0L
        }
    }

    private fun readCoverBytes(context: Context, rawUri: String): ByteArray? = runCatching {
        val stream: InputStream? = if (rawUri.startsWith("content://")) {
            context.contentResolver.openInputStream(Uri.parse(rawUri))
        } else {
            val file = File(rawUri.removePrefix("file://"))
            if (file.exists() && file.canRead()) file.inputStream() else null
        }
        stream?.use { it.readBytes() }
    }.getOrNull()

    private fun centerCropSquareAndScale(src: Bitmap, maxDim: Int): Bitmap {
        val side = min(src.width, src.height)
        val startX = ((src.width - side) / 2f).roundToInt().coerceAtLeast(0)
        val startY = ((src.height - side) / 2f).roundToInt().coerceAtLeast(0)
        val cropped = if (src.width == src.height) src else Bitmap.createBitmap(src, startX, startY, side, side)
        val targetSide = min(cropped.width, maxDim).coerceAtLeast(1)
        val scaled = if (cropped.width == targetSide && cropped.height == targetSide) {
            cropped
        } else {
            Bitmap.createScaledBitmap(cropped, targetSide, targetSide, true)
        }
        if (cropped !== src && cropped !== scaled) cropped.recycle()
        return scaled
    }
}
