package com.example.data

import android.content.Context
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import com.example.domain.AppError
import com.example.domain.AudioTrack
import com.example.domain.MediaProbe
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object MediaProber {

    suspend fun probe(context: Context, uri: Uri): MediaProbe = withContext(Dispatchers.IO) {
        var name = "video_${System.currentTimeMillis()}"
        var size: Long? = null
        var mime: String? = null
        var probeError: String? = null

        try {
            context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                if (cursor.moveToFirst()) {
                    if (nameIdx != -1) name = cursor.getString(nameIdx) ?: name
                    if (sizeIdx != -1 && !cursor.isNull(sizeIdx)) size = cursor.getLong(sizeIdx)
                }
            }
        } catch (e: SecurityException) {
            probeError = AppError.PermissionDenied.message
        } catch (e: Exception) {
            probeError = e.localizedMessage ?: AppError.CorruptedMedia.message
        }

        var durationMs: Long? = null
        var videoCodec: String? = null
        var thumbnailUri: String? = null
        var hasSubtitles = false

        if (probeError == null) {
            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(context, uri)
                val dur = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                durationMs = dur?.toLongOrNull()
                mime = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_MIMETYPE) ?: mime
                val hasVideoMeta = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_VIDEO)
                if (hasVideoMeta == "yes" || mime?.startsWith("video/") == true) {
                    thumbnailUri = CoverArtManager.extractVideoThumbnail(context, retriever, durationMs, name)
                }
            } catch (_: SecurityException) {
                probeError = AppError.PermissionDenied.message
            } catch (_: Exception) {
                // Fallback to MediaExtractor below before declaring error
            } finally {
                try {
                    retriever.release()
                } catch (_: Exception) {}
            }
        }

        val audioTracks = mutableListOf<AudioTrack>()
        var audioRelativeIdx = 0

        if (probeError == null) {
            val extractor = MediaExtractor()
            try {
                val pfd = context.contentResolver.openFileDescriptor(uri, "r")
                if (pfd == null) {
                    probeError = AppError.PermissionDenied.message
                } else {
                    pfd.use { descriptor ->
                        extractor.setDataSource(descriptor.fileDescriptor)
                        for (i in 0 until extractor.trackCount) {
                            val format = extractor.getTrackFormat(i)
                            val trackMime = format.getString(MediaFormat.KEY_MIME) ?: ""
                            if (trackMime.startsWith("audio/")) {
                                val sampleRate = if (format.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                                    format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                                } else null
                                val channels = if (format.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                                    format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                                } else null
                                val bitrate = if (format.containsKey(MediaFormat.KEY_BIT_RATE)) {
                                    format.getInteger(MediaFormat.KEY_BIT_RATE).toLong()
                                } else null
                                val lang = if (format.containsKey(MediaFormat.KEY_LANGUAGE)) {
                                    format.getString(MediaFormat.KEY_LANGUAGE)
                                } else "und"

                                if (durationMs == null && format.containsKey(MediaFormat.KEY_DURATION)) {
                                    durationMs = format.getLong(MediaFormat.KEY_DURATION) / 1000L
                                }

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
                            } else if (com.example.text.SubtitleExtractor.isSubtitleMime(trackMime)) {
                                hasSubtitles = true
                            }
                        }
                    }
                }
            } catch (_: SecurityException) {
                probeError = AppError.PermissionDenied.message
            } catch (e: Exception) {
                probeError = AppError.CorruptedMedia.message
            } finally {
                try {
                    extractor.release()
                } catch (_: Exception) {}
            }
        }

        if (probeError == null && audioTracks.isEmpty()) {
            probeError = AppError.MissingAudioStream.message
        }

        MediaProbe(
            uri = uri,
            displayName = name,
            sizeBytes = size,
            mimeType = mime,
            durationMs = durationMs,
            container = name.substringAfterLast(".", "mp4"),
            videoCodec = videoCodec,
            audioTracks = audioTracks,
            probeError = probeError,
            thumbnailUri = thumbnailUri,
            hasSubtitles = hasSubtitles
        )
    }
}
