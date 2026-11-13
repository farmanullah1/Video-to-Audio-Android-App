package com.example.export

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import com.example.model.AudioRecord
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream

object MediaStoreExporter {

    enum class TargetFolder {
        MUSIC, RINGTONE
    }

    suspend fun exportAudio(
        context: Context,
        record: AudioRecord,
        target: TargetFolder
    ): Result<Uri> = withContext(Dispatchers.IO) {
        runCatching {
            val sourceFile = File(record.filePath)
            if (!sourceFile.exists()) {
                throw IllegalStateException("Audio file does not exist at ${record.filePath}")
            }

            val mimeType = when (record.format.lowercase()) {
                "wav" -> "audio/wav"
                "mp3" -> "audio/mpeg"
                "aac" -> "audio/aac"
                "m4a" -> "audio/mp4"
                else -> "audio/*"
            }

            val values = ContentValues().apply {
                put(MediaStore.Audio.Media.DISPLAY_NAME, sourceFile.name)
                put(MediaStore.Audio.Media.TITLE, record.title)
                put(MediaStore.Audio.Media.ARTIST, record.artist)
                put(MediaStore.Audio.Media.MIME_TYPE, mimeType)

                if (target == TargetFolder.RINGTONE) {
                    put(MediaStore.Audio.Media.IS_RINGTONE, 1)
                    put(MediaStore.Audio.Media.IS_NOTIFICATION, 1)
                    put(MediaStore.Audio.Media.IS_ALARM, 1)
                    put(MediaStore.Audio.Media.IS_MUSIC, 0)
                } else {
                    put(MediaStore.Audio.Media.IS_MUSIC, 1)
                    put(MediaStore.Audio.Media.IS_RINGTONE, 0)
                }

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    val relativePath = if (target == TargetFolder.RINGTONE) {
                        "${Environment.DIRECTORY_RINGTONES}/AuraExtract"
                    } else {
                        "${Environment.DIRECTORY_MUSIC}/AuraExtract"
                    }
                    put(MediaStore.Audio.Media.RELATIVE_PATH, relativePath)
                    put(MediaStore.Audio.Media.IS_PENDING, 1)
                }
            }

            val collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            } else {
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
            }

            val resolver = context.contentResolver
            val uri = resolver.insert(collection, values)
                ?: throw IllegalStateException("Failed to create MediaStore entry")

            // Stream content into MediaStore URI
            resolver.openOutputStream(uri)?.use { outputStream ->
                FileInputStream(sourceFile).use { inputStream ->
                    inputStream.copyTo(outputStream)
                }
            } ?: throw IllegalStateException("Failed to open MediaStore output stream")

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                values.clear()
                values.put(MediaStore.Audio.Media.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
            }

            uri
        }
    }
}
