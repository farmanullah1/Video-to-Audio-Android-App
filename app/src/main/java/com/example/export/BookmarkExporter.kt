package com.example.export

import com.example.data.AudioRepository
import com.example.data.BookmarkEntity

/**
 * Exports timestamped track bookmarks and cue labels to CSV or Markdown formats.
 */
object BookmarkExporter {

    fun toCsv(trackTitle: String, bookmarks: List<BookmarkEntity>): String {
        val sorted = bookmarks.sortedBy { it.positionMs }
        return buildString {
            appendLine("track,timestamp,milliseconds,label")
            sorted.forEach { bm ->
                val safeTrack = csvEscape(trackTitle)
                val ts = AudioRepository.formatDuration(bm.positionMs)
                val safeLabel = csvEscape(bm.label.ifBlank { "Pin @ $ts" })
                appendLine("$safeTrack,$ts,${bm.positionMs},$safeLabel")
            }
        }
    }

    fun toMarkdown(trackTitle: String, bookmarks: List<BookmarkEntity>): String {
        val sorted = bookmarks.sortedBy { it.positionMs }
        return buildString {
            appendLine("## Bookmarks — ${trackTitle.ifBlank { "Track" }}")
            appendLine()
            if (sorted.isEmpty()) {
                appendLine("_No bookmarks saved._")
            } else {
                sorted.forEach { bm ->
                    val ts = AudioRepository.formatDuration(bm.positionMs)
                    val label = bm.label.ifBlank { "Saved Moment" }
                    appendLine("- **$ts** — $label")
                }
            }
        }
    }

    private fun csvEscape(raw: String): String {
        val needsQuotes = raw.contains(',') || raw.contains('"') || raw.contains('\n')
        return if (needsQuotes) "\"${raw.replace("\"", "\"\"")}\"" else raw
    }
}
