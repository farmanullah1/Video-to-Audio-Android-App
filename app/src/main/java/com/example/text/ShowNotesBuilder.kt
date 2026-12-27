package com.example.text

import com.example.data.AudioEntity
import com.example.data.BookmarkEntity
import com.example.dsp.ChapterMarker
import java.util.Locale

object ShowNotesBuilder {

    fun buildMarkdown(
        record: AudioEntity,
        chapters: List<ChapterMarker> = emptyList(),
        bookmarks: List<BookmarkEntity> = emptyList(),
        maxHighlights: Int = 10
    ): String = buildString {
        append("# ").append(record.title.ifBlank { "Untitled Episode" }).append("\n\n")

        val meta = buildList {
            if (record.artist.isNotBlank() && record.artist != "Unknown Artist") add("**Host/Artist:** ${record.artist}")
            if (record.album.isNotBlank()) add("**Show/Album:** ${record.album}")
            if (record.durationMs > 0L) add("**Duration:** ${formatTime(record.durationMs)}")
            add("**Format:** ${record.format.uppercase(Locale.US)} · ${record.bitrateKbps} kbps · ${record.sampleRateHz} Hz")
            if (record.smartTagList.isNotEmpty()) add("**Tags:** ${record.smartTagList.joinToString(", ") { "#$it" }}")
        }
        if (meta.isNotEmpty()) {
            meta.forEach { append("- ").append(it).append('\n') }
            append('\n')
        }

        if (record.aiSummary.isNotBlank()) {
            append("## Summary\n\n")
            append(record.aiSummary.trim()).append("\n\n")
        }

        val sortedChapters = chapters.sortedBy { it.startMs }
        if (sortedChapters.isNotEmpty()) {
            append("## Chapters\n\n")
            sortedChapters.forEach { ch ->
                append("- `").append(formatTime(ch.startMs)).append("` ").append(ch.title.ifBlank { "Chapter" }).append('\n')
            }
            append('\n')
        }

        val sortedBookmarks = bookmarks.sortedBy { it.positionMs }
        if (sortedBookmarks.isNotEmpty()) {
            append("## Key Moments\n\n")
            sortedBookmarks.forEach { bm ->
                val label = bm.label.ifBlank { "Bookmark" }
                append("- `").append(formatTime(bm.positionMs)).append("` ").append(label).append('\n')
            }
            append('\n')
        }

        val highlights = extractTranscriptHighlights(record.transcriptText, maxHighlights)
        if (highlights.isNotEmpty()) {
            append("## Transcript Highlights\n\n")
            highlights.forEach { (ts, text) ->
                if (ts != null) {
                    append("- `").append(formatTime(ts)).append("` ").append(text).append('\n')
                } else {
                    append("- ").append(text).append('\n')
                }
            }
            append('\n')
        }
    }.trim()

    fun buildPlainText(
        record: AudioEntity,
        chapters: List<ChapterMarker> = emptyList(),
        bookmarks: List<BookmarkEntity> = emptyList(),
        maxHighlights: Int = 10
    ): String = buildString {
        append(record.title.ifBlank { "Untitled Episode" }).append('\n')
        if (record.artist.isNotBlank() && record.artist != "Unknown Artist") {
            append("Host/Artist: ").append(record.artist).append('\n')
        }
        if (record.album.isNotBlank()) {
            append("Show/Album: ").append(record.album).append('\n')
        }
        if (record.durationMs > 0L) {
            append("Duration: ").append(formatTime(record.durationMs)).append('\n')
        }
        append('\n')

        if (record.aiSummary.isNotBlank()) {
            append("SUMMARY\n").append(record.aiSummary.trim()).append("\n\n")
        }

        val sortedChapters = chapters.sortedBy { it.startMs }
        if (sortedChapters.isNotEmpty()) {
            append("CHAPTERS\n")
            sortedChapters.forEach { ch ->
                append(formatTime(ch.startMs)).append(" - ").append(ch.title.ifBlank { "Chapter" }).append('\n')
            }
            append('\n')
        }

        val sortedBookmarks = bookmarks.sortedBy { it.positionMs }
        if (sortedBookmarks.isNotEmpty()) {
            append("KEY MOMENTS\n")
            sortedBookmarks.forEach { bm ->
                append(formatTime(bm.positionMs)).append(" - ").append(bm.label.ifBlank { "Bookmark" }).append('\n')
            }
            append('\n')
        }

        val highlights = extractTranscriptHighlights(record.transcriptText, maxHighlights)
        if (highlights.isNotEmpty()) {
            append("TRANSCRIPT HIGHLIGHTS\n")
            highlights.forEach { (ts, text) ->
                if (ts != null) {
                    append(formatTime(ts)).append(" - ").append(text).append('\n')
                } else {
                    append("- ").append(text).append('\n')
                }
            }
        }
    }.trim()

    fun buildBilingualSrt(
        segments: List<TranscriptSegment>,
        translations: Map<Int, String>,
        includeOriginal: Boolean = true
    ): String {
        val merged = segments.map { seg ->
            val translated = translations[seg.id]?.trim().orEmpty()
            val text = when {
                translated.isEmpty() -> seg.text
                includeOriginal -> "${seg.text}\n$translated"
                else -> translated
            }
            seg.copy(text = text)
        }
        return SrtCodec.formatSrt(merged).trim()
    }

    private fun extractTranscriptHighlights(
        transcriptText: String,
        maxHighlights: Int
    ): List<Pair<Long?, String>> {
        if (transcriptText.isBlank() || maxHighlights <= 0) return emptyList()
        val segments = SrtCodec.parse(transcriptText)
        if (segments.isNotEmpty()) {
            val step = if (segments.size <= maxHighlights) 1 else (segments.size.toDouble() / maxHighlights).toInt().coerceAtLeast(1)
            return segments.filterIndexed { idx, _ -> idx % step == 0 }
                .take(maxHighlights)
                .map { seg -> seg.startMs to seg.text.trim() }
        }
        return transcriptText.lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .take(maxHighlights)
            .map { null to it }
            .toList()
    }

    fun buildYouTubeTimestampChapters(
        chapters: List<ChapterMarker>,
        fallbackTitle: String = "Intro"
    ): String {
        val sorted = chapters.filter { it.title.isNotBlank() }.sortedBy { it.startMs }
        if (sorted.isEmpty()) return "00:00 $fallbackTitle"
        return buildString {
            if (sorted.first().startMs >= 1000L) {
                append("00:00 ").append(fallbackTitle).append('\n')
            }
            sorted.forEach { ch ->
                append(formatTime(ch.startMs)).append(' ').append(ch.title.trim()).append('\n')
            }
        }.trim()
    }

    fun formatTime(ms: Long): String {
        val safe = ms.coerceAtLeast(0L) / 1000L
        val h = safe / 3600L
        val m = (safe % 3600L) / 60L
        val s = safe % 60L
        return if (h > 0L) {
            String.format(Locale.US, "%d:%02d:%02d", h, m, s)
        } else {
            String.format(Locale.US, "%02d:%02d", m, s)
        }
    }

    const val DEFAULT_MARKDOWN_TEMPLATE = """# {{title}}

{{meta}}

{{summary}}

{{chapters}}

{{bookmarks}}

{{highlights}}"""

    val AVAILABLE_TOKENS: List<Pair<String, String>> = listOf(
        "{{title}}" to "Title",
        "{{meta}}" to "Metadata",
        "{{summary}}" to "Summary",
        "{{chapters}}" to "Chapters",
        "{{bookmarks}}" to "Bookmarks",
        "{{highlights}}" to "Highlights",
        "{{tags}}" to "Tags"
    )

    fun buildFromTemplate(
        template: String,
        record: AudioEntity,
        chapters: List<ChapterMarker> = emptyList(),
        bookmarks: List<BookmarkEntity> = emptyList(),
        maxHighlights: Int = 10
    ): String {
        val activeTemplate = template.ifBlank { DEFAULT_MARKDOWN_TEMPLATE }
        val metaBlock = buildList {
            if (record.artist.isNotBlank() && record.artist != "Unknown Artist") add("- **Host/Artist:** ${record.artist}")
            if (record.album.isNotBlank()) add("- **Show/Album:** ${record.album}")
            if (record.durationMs > 0L) add("- **Duration:** ${formatTime(record.durationMs)}")
            add("- **Format:** ${record.format.uppercase(Locale.US)} · ${record.bitrateKbps} kbps · ${record.sampleRateHz} Hz")
            if (record.smartTagList.isNotEmpty()) add("- **Tags:** ${record.smartTagList.joinToString(", ") { "#$it" }}")
        }.joinToString("\n")

        val summaryBlock = if (record.aiSummary.isNotBlank()) {
            "## Summary\n\n${record.aiSummary.trim()}"
        } else ""

        val sortedChapters = chapters.sortedBy { it.startMs }
        val chaptersBlock = if (sortedChapters.isNotEmpty()) {
            buildString {
                append("## Chapters\n\n")
                sortedChapters.forEach { ch ->
                    append("- `").append(formatTime(ch.startMs)).append("` ").append(ch.title.ifBlank { "Chapter" }).append('\n')
                }
            }.trim()
        } else ""

        val sortedBookmarks = bookmarks.sortedBy { it.positionMs }
        val bookmarksBlock = if (sortedBookmarks.isNotEmpty()) {
            buildString {
                append("## Key Moments\n\n")
                sortedBookmarks.forEach { bm ->
                    append("- `").append(formatTime(bm.positionMs)).append("` ").append(bm.label.ifBlank { "Bookmark" }).append('\n')
                }
            }.trim()
        } else ""

        val highlights = extractTranscriptHighlights(record.transcriptText, maxHighlights)
        val highlightsBlock = if (highlights.isNotEmpty()) {
            buildString {
                append("## Transcript Highlights\n\n")
                highlights.forEach { (ts, text) ->
                    if (ts != null) append("- `").append(formatTime(ts)).append("` ").append(text).append('\n')
                    else append("- ").append(text).append('\n')
                }
            }.trim()
        } else ""

        val tagsLine = record.smartTagList.joinToString(" ") { "#$it" }

        val raw = activeTemplate
            .replace("{{title}}", record.title.ifBlank { "Untitled Episode" })
            .replace("{{meta}}", metaBlock)
            .replace("{{summary}}", summaryBlock)
            .replace("{{chapters}}", chaptersBlock)
            .replace("{{bookmarks}}", bookmarksBlock)
            .replace("{{highlights}}", highlightsBlock)
            .replace("{{tags}}", tagsLine)

        return raw.replace(Regex("""\n{3,}"""), "\n\n").trim()
    }
}
