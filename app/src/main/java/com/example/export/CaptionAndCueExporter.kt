package com.example.export

import com.example.dsp.ChapterMarker
import com.example.text.TranscriptSegment
import java.util.Locale

/**
 * Pure-Kotlin exporters for WebVTT (.vtt) subtitles and CD/Podcast CUE (.cue) sheets.
 */
object CaptionAndCueExporter {

    fun toWebVtt(segments: List<TranscriptSegment>): String = buildString {
        appendLine("WEBVTT")
        appendLine()
        segments.forEachIndexed { idx, seg ->
            appendLine(idx + 1)
            appendLine("${formatVttTimestamp(seg.startMs)} --> ${formatVttTimestamp(seg.endMs.coerceAtLeast(seg.startMs + 200L))}")
            appendLine(seg.text.trim())
            appendLine()
        }
    }.trimEnd() + "\n"

    fun formatVttTimestamp(ms: Long): String {
        val safe = ms.coerceAtLeast(0L)
        val hours = safe / 3_600_000L
        val mins = (safe % 3_600_000L) / 60_000L
        val secs = (safe % 60_000L) / 1_000L
        val millis = safe % 1_000L
        return String.format(Locale.US, "%02d:%02d:%02d.%03d", hours, mins, secs, millis)
    }

    fun toCueSheet(
        title: String,
        artist: String,
        fileName: String,
        format: String,
        chapters: List<ChapterMarker>
    ): String = buildString {
        val safeTitle = sanitizeCueText(title.ifBlank { "Untitled Track" })
        val safeArtist = sanitizeCueText(artist.ifBlank { "Unknown Artist" })
        val cueFileType = when (format.lowercase(Locale.US)) {
            "mp3" -> "MP3"
            "flac" -> "WAVE"
            "wav" -> "WAVE"
            else -> "WAVE"
        }
        appendLine("PERFORMER \"$safeArtist\"")
        appendLine("TITLE \"$safeTitle\"")
        appendLine("FILE \"$fileName\" $cueFileType")
        chapters.sortedBy { it.startMs }.forEachIndexed { idx, ch ->
            val trackNum = String.format(Locale.US, "%02d", (idx + 1).coerceAtMost(99))
            appendLine("  TRACK $trackNum AUDIO")
            appendLine("    TITLE \"${sanitizeCueText(ch.title.ifBlank { "Chapter ${idx + 1}" })}\"")
            appendLine("    PERFORMER \"$safeArtist\"")
            appendLine("    INDEX 01 ${formatCueTimestamp(ch.startMs)}")
        }
    }

    fun formatCueTimestamp(ms: Long): String {
        val safe = ms.coerceAtLeast(0L)
        val totalSecs = safe / 1000L
        val mins = totalSecs / 60L
        val secs = totalSecs % 60L
        val frames = (((safe % 1000L) * 75L) / 1000L).coerceIn(0L, 74L)
        return String.format(Locale.US, "%02d:%02d:%02d", mins, secs, frames)
    }

    private fun sanitizeCueText(raw: String): String =
        raw.replace("\"", "'").replace("\n", " ").replace("\r", " ").trim()
}
