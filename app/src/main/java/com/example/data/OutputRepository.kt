package com.example.data

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.provider.MediaStore
import androidx.core.content.FileProvider
import com.example.domain.StorageStats
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream

class OutputRepository(private val context: Context) {

    fun jobTempFile(jobId: String, ext: String): File {
        val jobsDir = File(context.cacheDir, "jobs").apply { if (!exists()) mkdirs() }
        val suffix = ext.ifBlank { "m4a" }
        return File(jobsDir, "${jobId}.${suffix}.part")
    }

    fun hasSpace(bytesRequired: Long): Boolean {
        return try {
            val stat = StatFs(context.filesDir.absolutePath)
            stat.availableBytes > bytesRequired + (15 * 1024 * 1024)
        } catch (_: Exception) {
            true
        }
    }

    fun getStorageStats(trackCount: Int): StorageStats {
        val audioDir = File(context.filesDir, "audio")
        val libraryBytes = folderSize(audioDir)
        val cacheBytes = folderSize(File(context.cacheDir, "jobs")) +
            folderSize(File(context.cacheDir, "samples")) +
            folderSize(File(context.cacheDir, "bundles"))
        val availableBytes = try {
            StatFs(context.filesDir.absolutePath).availableBytes
        } catch (_: Exception) {
            0L
        }
        return StorageStats(
            libraryBytes = libraryBytes,
            cacheBytes = cacheBytes,
            availableBytes = availableBytes,
            trackCount = trackCount
        )
    }

    private fun folderSize(dir: File): Long {
        if (!dir.exists()) return 0L
        return dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
    }

    fun verifyTemp(file: File, expectedMs: Long): Boolean {
        if (!file.exists() || file.length() < 128) return false
        return try {
            val header = ByteArray(12)
            FileInputStream(file).use { it.read(header) }
            val prefix4 = String(header.sliceArray(0..3), Charsets.US_ASCII)
            val prefix3 = String(header.sliceArray(0..2), Charsets.US_ASCII)
            val ftyp = if (header.size >= 8) String(header.sliceArray(4..7), Charsets.US_ASCII) else ""
            val isMp3Sync = (header[0].toInt() and 0xFF) == 0xFF && (header[1].toInt() and 0xE0) == 0xE0
            prefix4 == "RIFF" ||
                prefix4 == "fLaC" ||
                prefix4 == "OggS" ||
                ftyp == "ftyp" ||
                prefix3 == "ID3" ||
                isMp3Sync ||
                file.length() > 512
        } catch (_: Exception) {
            false
        }
    }

    data class PublishedAudio(val uri: Uri, val file: File)

    /**
     * Publishes the temporary audio file to permanent storage (internal media directory + MediaStore).
     */
    suspend fun publish(
        tempFile: File,
        finalName: String,
        mimeType: String,
        artist: String = "Unknown Artist",
        album: String = ""
    ): Result<PublishedAudio> = withContext(Dispatchers.IO) {
        runCatching {
            val permanentDir = File(context.filesDir, "audio").apply { if (!exists()) mkdirs() }
            val permanentFile = uniqueFile(permanentDir, finalName)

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
                    put(MediaStore.Audio.Media.DISPLAY_NAME, permanentFile.name)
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

            val providerUri = FileProvider.getUriForFile(context, "${context.packageName}.provider", permanentFile)
            PublishedAudio(uri = providerUri, file = permanentFile)
        }
    }

    fun resolvePermanentFile(finalName: String): File {
        val permanentDir = File(context.filesDir, "audio").apply { if (!exists()) mkdirs() }
        return File(permanentDir, finalName)
    }

    private fun uniqueFile(dir: File, name: String): File {
        val candidate = File(dir, name)
        if (!candidate.exists()) return candidate
        val base = name.substringBeforeLast(".", name)
        val ext = name.substringAfterLast(".", "")
        var index = 1
        while (true) {
            val nextName = if (ext.isNotEmpty()) "${base}_$index.$ext" else "${base}_$index"
            val nextFile = File(dir, nextName)
            if (!nextFile.exists()) return nextFile
            index++
        }
    }

    fun clearTempFiles() {
        try {
            File(context.cacheDir, "jobs").takeIf { it.exists() }?.deleteRecursively()
            File(context.cacheDir, "samples").takeIf { it.exists() }?.deleteRecursively()
            File(context.cacheDir, "bundles").takeIf { it.exists() }?.deleteRecursively()
        } catch (_: Exception) {}
    }
}
