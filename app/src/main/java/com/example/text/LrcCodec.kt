package com.example.text

import java.util.Locale

data class LyricLine(
    val startMs: Long?,
    val text: String,
    val section: String? = null
)

object LrcCodec {
    private val TAG_REGEX = Regex("""\[(\d{1,3}):(\d{2})(?:[.:](\d{1,3}))?]""")
    private val TITLE_TAG = Regex("""\[ti:(.*?)]""")
    private val ARTIST_TAG = Regex("""\[ar:(.*?)]""")

    fun formatTimestamp(timeMs: Long): String {
        val totalSec = timeMs / 1000
        val min = totalSec / 60
        val sec = totalSec % 60
        val ms = timeMs % 1000
        val cs = (ms / 10).toInt()
        return String.format(Locale.US, "[%02d:%02d.%02d]", min, sec, cs)
    }

    fun format(lines: List<LyricLine>, title: String? = null, artist: String? = null): String = buildString {
        title?.let { append("[ti:$it]\n") }
        artist?.let { append("[ar:$it]\n") }
        for (l in lines) {
            val t = l.startMs
            if (t == null) {
                append(l.text).append('\n')
            } else {
                append(formatTimestamp(t)).append(l.text).append('\n')
            }
        }
    }

    fun parse(content: String): List<LyricLine> {
        val result = mutableListOf<LyricLine>()
        content.lineSequence().forEach { line ->
            val trimmed = line.trim()
            if (trimmed.isEmpty() || trimmed.startsWith("[ti:") || trimmed.startsWith("[ar:") || trimmed.startsWith("[al:")) {
                return@forEach
            }
            val match = TAG_REGEX.find(trimmed)
            if (match != null) {
                val min = match.groupValues[1].toLongOrNull() ?: 0L
                val sec = match.groupValues[2].toLongOrNull() ?: 0L
                val fracStr = match.groupValues.getOrNull(3) ?: "0"
                val fracMs = when (fracStr.length) {
                    1 -> (fracStr.toLongOrNull() ?: 0L) * 100
                    2 -> (fracStr.toLongOrNull() ?: 0L) * 10
                    3 -> fracStr.toLongOrNull() ?: 0L
                    else -> 0L
                }
                val startMs = (min * 60 + sec) * 1000 + fracMs
                val text = trimmed.substring(match.range.last + 1).trim()
                result.add(LyricLine(startMs = startMs, text = text))
            } else {
                result.add(LyricLine(startMs = null, text = trimmed))
            }
        }
        return result
    }

    fun shiftLines(lines: List<LyricLine>, offsetMs: Long): List<LyricLine> {
        if (offsetMs == 0L) return lines
        return lines.map { line ->
            val t = line.startMs
            if (t == null) line else line.copy(startMs = (t + offsetMs).coerceAtLeast(0L))
        }
    }

    fun mergeChunkLrcs(
        chunks: List<Pair<Long, String>>,
        title: String? = null,
        artist: String? = null
    ): String {
        if (chunks.isEmpty()) return ""
        val combined = chunks
            .flatMap { (offsetMs, lrc) -> shiftLines(parse(lrc), offsetMs) }
            .filter { it.text.isNotBlank() || it.startMs != null }
        val timed = combined.filter { it.startMs != null }.sortedBy { it.startMs }
        val untimed = combined.filter { it.startMs == null }
        val finalLines = timed + untimed
        if (finalLines.isEmpty()) return ""
        return format(finalLines, title = title?.takeIf { it.isNotBlank() }, artist = artist?.takeIf { it.isNotBlank() }).trim()
    }
}
