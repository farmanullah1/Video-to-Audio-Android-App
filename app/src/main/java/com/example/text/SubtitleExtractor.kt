package com.example.text

import android.content.Context
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.nio.ByteBuffer

object SubtitleExtractor {

    fun isSubtitleMime(mime: String?): Boolean {
        if (mime.isNullOrBlank()) return false
        val lower = mime.lowercase()
        return lower.startsWith("text/") ||
            lower.contains("subrip") ||
            lower.contains("vtt") ||
            lower.contains("ttml") ||
            lower.contains("cea-608") ||
            lower.contains("cea-708")
    }

    suspend fun extractSubtitles(
        context: Context,
        uri: Uri,
        trimStartMs: Long = 0L,
        trimEndMs: Long = Long.MAX_VALUE
    ): List<TranscriptSegment> = withContext(Dispatchers.IO) {
        val extractor = MediaExtractor()
        val pfd = try {
            context.contentResolver.openFileDescriptor(uri, "r")
        } catch (_: Exception) {
            null
        } ?: return@withContext emptyList()

        val rawCues = mutableListOf<Triple<Long, Long, String>>()
        try {
            pfd.use { descriptor ->
                extractor.setDataSource(descriptor.fileDescriptor)
                var textTrackIndex = -1
                for (i in 0 until extractor.trackCount) {
                    val mime = extractor.getTrackFormat(i).getString(MediaFormat.KEY_MIME)
                    if (isSubtitleMime(mime)) {
                        textTrackIndex = i
                        break
                    }
                }
                if (textTrackIndex == -1) return@withContext emptyList()

                extractor.selectTrack(textTrackIndex)
                val buffer = ByteBuffer.allocate(64 * 1024)
                while (rawCues.size < 2000) {
                    buffer.clear()
                    val size = extractor.readSampleData(buffer, 0)
                    if (size < 0) break

                    val timeMs = (extractor.sampleTime / 1000L).coerceAtLeast(0L)
                    if (timeMs > trimEndMs) break

                    if (size > 0 && timeMs >= trimStartMs) {
                        val bytes = ByteArray(size)
                        buffer.get(bytes)
                        val text = cleanCueText(bytes.toString(Charsets.UTF_8))
                        if (text.isNotBlank()) {
                            val shiftedStart = (timeMs - trimStartMs).coerceAtLeast(0L)
                            val estEnd = shiftedStart + 3500L
                            rawCues.add(Triple(shiftedStart, estEnd, text))
                        }
                    }
                    if (!extractor.advance()) break
                }
            }
        } catch (_: Exception) {
            return@withContext emptyList()
        } finally {
            try {
                extractor.release()
            } catch (_: Exception) {}
        }

        if (rawCues.isEmpty()) return@withContext emptyList()

        rawCues.mapIndexed { idx, (start, defaultEnd, text) ->
            val nextStart = rawCues.getOrNull(idx + 1)?.first
            val end = if (nextStart != null && nextStart > start) {
                minOf(defaultEnd, nextStart)
            } else {
                defaultEnd
            }
            TranscriptSegment(
                id = idx + 1,
                startMs = start,
                endMs = end.coerceAtLeast(start + 500L),
                text = text
            )
        }
    }

    fun segmentsToLrc(segments: List<TranscriptSegment>): String {
        if (segments.isEmpty()) return ""
        return segments.joinToString("\n") { seg ->
            "${LrcCodec.formatTimestamp(seg.startMs)} ${seg.text}"
        }
    }

    internal fun cleanCueText(raw: String): String {
        return raw
            .replace(Regex("""<[^>]+>"""), "")
            .replace(Regex("""\{\\[^}]+\}"""), "")
            .replace('\u0000', ' ')
            .lines()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .joinToString(" ")
            .trim()
    }
}
