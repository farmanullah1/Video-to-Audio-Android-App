package com.example.text

import java.util.Locale

data class TranscriptSegment(
    val id: Int,
    val startMs: Long,
    val endMs: Long,
    val text: String,
    val speaker: String? = null
)

object SrtCodec {

    fun formatSrt(segments: List<TranscriptSegment>): String = buildString {
        segments.forEachIndexed { i, seg ->
            append(i + 1).append('\n')
            append(formatTimestampSrt(seg.startMs))
            append(" --> ")
            append(formatTimestampSrt(seg.endMs))
            append('\n')
            if (!seg.speaker.isNullOrBlank()) {
                append("[").append(seg.speaker).append("] ")
            }
            append(seg.text).append("\n\n")
        }
    }

    fun formatVtt(segments: List<TranscriptSegment>): String = buildString {
        append("WEBVTT\n\n")
        segments.forEach { seg ->
            append(formatTimestampVtt(seg.startMs))
            append(" --> ")
            append(formatTimestampVtt(seg.endMs))
            append('\n')
            if (!seg.speaker.isNullOrBlank()) {
                append("<v ").append(seg.speaker).append(">")
            }
            append(seg.text).append("\n\n")
        }
    }

    fun formatTxt(segments: List<TranscriptSegment>): String = buildString {
        segments.forEach { seg ->
            if (!seg.speaker.isNullOrBlank()) {
                append("[").append(seg.speaker).append("] ")
            }
            append(seg.text).append('\n')
        }
    }

    fun parse(content: String): List<TranscriptSegment> {
        val result = mutableListOf<TranscriptSegment>()
        val blocks = content.replace("\r\n", "\n").split("\n\n")

        for (block in blocks) {
            val lines = block.lines().filter { it.isNotBlank() }
            if (lines.isEmpty()) continue

            var timeLineIdx = -1
            for (idx in lines.indices) {
                if (lines[idx].contains("-->")) {
                    timeLineIdx = idx
                    break
                }
            }

            if (timeLineIdx != -1) {
                val timeParts = lines[timeLineIdx].split("-->")
                if (timeParts.size == 2) {
                    val start = parseTimestamp(timeParts[0].trim())
                    val end = parseTimestamp(timeParts[1].trim())
                    val textLines = lines.subList(timeLineIdx + 1, lines.size)
                    val text = textLines.joinToString(" ").trim()
                    if (start >= 0 && end > start && text.isNotEmpty()) {
                        result.add(TranscriptSegment(id = result.size + 1, startMs = start, endMs = end, text = text))
                    }
                }
            }
        }
        return result
    }

    private fun formatTimestampSrt(ms: Long): String {
        val hours = ms / 3600000
        val rem1 = ms % 3600000
        val mins = rem1 / 60000
        val rem2 = rem1 % 60000
        val secs = rem2 / 1000
        val millis = rem2 % 1000
        return String.format(Locale.US, "%02d:%02d:%02d,%03d", hours, mins, secs, millis)
    }

    private fun formatTimestampVtt(ms: Long): String {
        val hours = ms / 3600000
        val rem1 = ms % 3600000
        val mins = rem1 / 60000
        val rem2 = rem1 % 60000
        val secs = rem2 / 1000
        val millis = rem2 % 1000
        return String.format(Locale.US, "%02d:%02d:%02d.%03d", hours, mins, secs, millis)
    }

    private fun parseTimestamp(raw: String): Long {
        val clean = raw.replace(',', '.').trim()
        val parts = clean.split(':')
        return try {
            when (parts.size) {
                3 -> {
                    val h = parts[0].toLong()
                    val m = parts[1].toLong()
                    val sParts = parts[2].split('.')
                    val s = sParts[0].toLong()
                    val ms = if (sParts.size > 1) sParts[1].padEnd(3, '0').take(3).toLong() else 0L
                    h * 3600000 + m * 60000 + s * 1000 + ms
                }
                2 -> {
                    val m = parts[0].toLong()
                    val sParts = parts[1].split('.')
                    val s = sParts[0].toLong()
                    val ms = if (sParts.size > 1) sParts[1].padEnd(3, '0').take(3).toLong() else 0L
                    m * 60000 + s * 1000 + ms
                }
                else -> -1L
            }
        } catch (_: Exception) {
            -1L
        }
    }
}
