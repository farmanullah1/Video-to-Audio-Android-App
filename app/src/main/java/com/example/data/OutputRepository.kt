package com.example.data

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.provider.MediaStore
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream

class OutputRepository(private val context: Context) {

    fun jobTempFile(jobId: String, ext: String): File {
        val jobsDir = File(context.cacheDir, "jobs").apply { if (!exists()) mkdirs() }
        return File(jobsDir, "${jobId}.${ext}.part")
    }

    fun hasSpace(bytesRequired: Long): Boolean {
        return try {
            val stat = StatFs(context.cacheDir.absolutePath)
            stat.availableBytes > bytesRequired + (20 * 1024 * 1024) // 20MB buffer
        } catch (_: Exception) {
            true
        }
    }

    fun verifyTemp(file: File, expectedMs: Long): Boolean {
        if (!file.exists() || file.length() < 128) return false
        // Header verification
        return try {
            val header = ByteArray(12)
            FileInputStream(file).use { it.read(header) }
            val riff = String(header.sliceArray(0..3), Charsets.US_ASCII)
            val ftyp = if (header.size >= 8) String(header.sliceArray(4..7), Charsets.US_ASCII) else ""
            riff == "RIFF" || ftyp == "ftyp" || file.length() > 1024
        } catch (_: Exception) {
            false
        }
    }

    /**
     * Publishes the temporary audio file to permanent storage (internal media directory + MediaStore).
     */
    suspend fun publish(
        tempFile: File,
        finalName: String,
        mimeType: String,
        artist: String = "Unknown Artist",
        album: String = ""
    ): Result<Uri> = withContext(Dispatchers.IO) {
        runCatching {
            val permanentDir = File(context.filesDir, "audio").apply { if (!exists()) mkdirs() }
            val permanentFile = File(permanentDir, finalName)

            // Copy to permanent app location
            tempFile.copyTo(permanentFile, overwrite = true)
            tempFile.delete()

            // Also mirror to device MediaStore Music collection organized by Artist/Album
            try {
                val cleanArtist = if (artist.isNotBlank() && artist != "Unknown Artist") {
                    artist.replace(Regex("""[^\w.-]"""), "_")
                } else null

                val cleanAlbum = if (album.isNotBlank()) {
                    album.replace(Regex("""[^\w.-]"""), "_")
                } else null

                val subfolder = when {
                    cleanArtist != null && cleanAlbum != null ->
                        "${Environment.DIRECTORY_MUSIC}/VideoToAudio/$cleanArtist/$cleanAlbum"
                    cleanArtist != null ->
                        "${Environment.DIRECTORY_MUSIC}/VideoToAudio/$cleanArtist"
                    else ->
                        "${Environment.DIRECTORY_MUSIC}/VideoToAudio"
                }

                val values = ContentValues().apply {
                    put(MediaStore.Audio.Media.DISPLAY_NAME, finalName)
                    put(MediaStore.Audio.Media.MIME_TYPE, mimeType)
                    put(MediaStore.Audio.Media.IS_MUSIC, 1)
                    if (artist.isNotBlank()) put(MediaStore.Audio.Media.ARTIST, artist)
                    if (album.isNotBlank()) put(MediaStore.Audio.Media.ALBUM, album)
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        put(MediaStore.Audio.Media.RELATIVE_PATH, subfolder)
                        put(MediaStore.Audio.Media.IS_PENDING, 1)
                    }
                }
                val collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
                } else {
                    MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
                }
                context.contentResolver.insert(collection, values)?.let { uri ->
                    context.contentResolver.openOutputStream(uri)?.use { os ->
                        FileInputStream(permanentFile).use { it.copyTo(os) }
                    }
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        values.clear()
                        values.put(MediaStore.Audio.Media.IS_PENDING, 0)
                        context.contentResolver.update(uri, values, null, null)
                    }
                }
            } catch (_: Exception) {}

            FileProvider.getUriForFile(context, "${context.packageName}.provider", permanentFile)
        }
    }

    fun clearTempFiles() {
        try {
            val jobsDir = File(context.cacheDir, "jobs")
            if (jobsDir.exists()) jobsDir.deleteRecursively()
        } catch (_: Exception) {}
    }
}
