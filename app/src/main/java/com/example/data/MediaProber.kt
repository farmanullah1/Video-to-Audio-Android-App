package com.example.data

import android.content.Context
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import com.example.domain.AudioTrack
import com.example.domain.MediaProbe
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object MediaProber {

    suspend fun probe(context: Context, uri: Uri): MediaProbe = withContext(Dispatchers.IO) {
        var name = "video_${System.currentTimeMillis()}"
        var size: Long? = null
        var mime: String? = null

        context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
            if (cursor.moveToFirst()) {
                if (nameIdx != -1) name = cursor.getString(nameIdx) ?: name
                if (sizeIdx != -1) size = cursor.getLong(sizeIdx)
            }
        }

        var durationMs: Long? = null
        var videoCodec: String? = null

        try {
            val retriever = MediaMetadataRetriever()
            retriever.setDataSource(context, uri)
            val dur = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
            durationMs = dur?.toLongOrNull()
            mime = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_MIMETYPE) ?: mime
            retriever.release()
        } catch (_: Exception) {}

        val audioTracks = mutableListOf<AudioTrack>()
        var audioRelativeIdx = 0

        try {
            val extractor = MediaExtractor()
            context.contentResolver.openFileDescriptor(uri, "r")?.use { pfd ->
                extractor.setDataSource(pfd.fileDescriptor)
                for (i in 0 until extractor.trackCount) {
                    val format = extractor.getTrackFormat(i)
                    val trackMime = format.getString(MediaFormat.KEY_MIME) ?: ""
                    if (trackMime.startsWith("audio/")) {
                        val sampleRate = if (format.containsKey(MediaFormat.KEY_SAMPLE_RATE)) format.getInteger(MediaFormat.KEY_SAMPLE_RATE) else null
                        val channels = if (format.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) format.getInteger(MediaFormat.KEY_CHANNEL_COUNT) else null
                        val bitrate = if (format.containsKey(MediaFormat.KEY_BIT_RATE)) format.getInteger(MediaFormat.KEY_BIT_RATE).toLong() else null
                        val lang = if (format.containsKey(MediaFormat.KEY_LANGUAGE)) format.getString(MediaFormat.KEY_LANGUAGE) else "und"

                        audioTracks.add(
                            AudioTrack(
                                index = audioRelativeIdx,
                                codec = trackMime,
                                language = lang,
                                sampleRate = sampleRate,
                                channels = channels,
                                bitrate = bitrate,
                                isDefault = audioRelativeIdx == 0
                            )
                        )
                        audioRelativeIdx++
                    } else if (trackMime.startsWith("video/") && videoCodec == null) {
                        videoCodec = trackMime
                    }
                }
                extractor.release()
            }
        } catch (_: Exception) {}

        MediaProbe(
            uri = uri,
            displayName = name,
            sizeBytes = size,
            mimeType = mime,
            durationMs = durationMs,
            container = name.substringAfterLast(".", "mp4"),
            videoCodec = videoCodec,
            audioTracks = audioTracks
        )
    }
}
