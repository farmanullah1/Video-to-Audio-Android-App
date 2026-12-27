package com.example.search

import com.example.data.AudioEntity
import com.example.data.BookmarkEntity
import com.example.text.LrcCodec
import com.example.text.SrtCodec

enum class SearchScope(val label: String) {
    TITLES("Titles"),
    ALL_TEXT("All Text")
}

enum class TranscriptMatchSource(val label: String) {
    TITLE("Title"),
    SUMMARY("Summary"),
    TRANSCRIPT("Transcript"),
    LYRICS("Lyrics"),
    BOOKMARK("Bookmark"),
    NOTES("Note")
}

data class TranscriptSearchMatch(
    val recordId: Long,
    val recordTitle: String,
    val source: TranscriptMatchSource,
    val snippet: String,
    val highlightStart: Int,
    val highlightEnd: Int,
    val timestampMs: Long?
)

object TranscriptSearchEngine {

    private const val SNIPPET_RADIUS = 44

    fun search(
        records: List<AudioEntity>,
        bookmarks: List<BookmarkEntity>,
        query: String,
        maxPerTrack: Int = 3,
        trackNotes: Map<Long, String> = emptyMap()
    ): List<TranscriptSearchMatch> {
        val needle = query.trim()
        if (needle.isEmpty() || records.isEmpty() || maxPerTrack <= 0) return emptyList()
        val lowerNeedle = needle.lowercase()

        val bookmarksByRecord = bookmarks.groupBy { it.recordId }
        val results = mutableListOf<TranscriptSearchMatch>()

        for (record in records) {
            var countForTrack = 0

            fun addMatch(
                source: TranscriptMatchSource,
                rawText: String,
                timestampMs: Long?
            ): Boolean {
                if (countForTrack >= maxPerTrack) return false
                val matchIdx = rawText.lowercase().indexOf(lowerNeedle)
                if (matchIdx < 0) return false
                val (snippet, hStart, hEnd) = buildSnippet(rawText, matchIdx, needle.length)
                results.add(
                    TranscriptSearchMatch(
                        recordId = record.id,
                        recordTitle = record.title,
                        source = source,
                        snippet = snippet,
                        highlightStart = hStart,
                        highlightEnd = hEnd,
                        timestampMs = timestampMs
                    )
                )
                countForTrack++
                return true
            }

            // 1. Metadata match (title / artist / album / smart tags)
            val metaText = listOf(record.title, record.artist, record.album, record.smartTags)
                .filter { it.isNotBlank() }
                .joinToString(" · ")
            addMatch(TranscriptMatchSource.TITLE, metaText, null)

            // 2. Bookmarks
            if (countForTrack < maxPerTrack) {
                val trackBookmarks = bookmarksByRecord[record.id].orEmpty().sortedBy { it.positionMs }
                for (bm in trackBookmarks) {
                    if (countForTrack >= maxPerTrack) break
                    val label = bm.label.ifBlank { "Bookmark" }
                    addMatch(TranscriptMatchSource.BOOKMARK, label, bm.positionMs)
                }
            }

            // 3. AI / Local Summary
            if (countForTrack < maxPerTrack && record.aiSummary.isNotBlank()) {
                addMatch(TranscriptMatchSource.SUMMARY, record.aiSummary, null)
            }

            // 4. Transcript (SRT timed cues preferred, fallback to plain lines)
            if (countForTrack < maxPerTrack && record.transcriptText.isNotBlank()) {
                val segments = SrtCodec.parse(record.transcriptText)
                if (segments.isNotEmpty()) {
                    for (seg in segments) {
                        if (countForTrack >= maxPerTrack) break
                        val cueText = if (!seg.speaker.isNullOrBlank()) "[${seg.speaker}] ${seg.text}" else seg.text
                        addMatch(TranscriptMatchSource.TRANSCRIPT, cueText, seg.startMs)
                    }
                } else {
                    for (line in record.transcriptText.lineSequence()) {
                        if (countForTrack >= maxPerTrack) break
                        val trimmed = line.trim()
                        if (trimmed.isNotEmpty()) {
                            addMatch(TranscriptMatchSource.TRANSCRIPT, trimmed, null)
                        }
                    }
                }
            }

            // 5. Lyrics (LRC timed lines preferred)
            if (countForTrack < maxPerTrack && record.lyricsText.isNotBlank()) {
                val lyricLines = LrcCodec.parse(record.lyricsText)
                if (lyricLines.isNotEmpty()) {
                    for (line in lyricLines) {
                        if (countForTrack >= maxPerTrack) break
                        if (line.text.isNotBlank()) {
                            addMatch(TranscriptMatchSource.LYRICS, line.text, line.startMs)
                        }
                    }
                } else {
                    for (line in record.lyricsText.lineSequence()) {
                        if (countForTrack >= maxPerTrack) break
                        val trimmed = line.trim()
                        if (trimmed.isNotEmpty()) {
                            addMatch(TranscriptMatchSource.LYRICS, trimmed, null)
                        }
                    }
                }
            }

            // 6. Private per-track notes
            if (countForTrack < maxPerTrack) {
                val note = trackNotes[record.id].orEmpty()
                if (note.isNotBlank()) {
                    addMatch(TranscriptMatchSource.NOTES, note, null)
                }
            }
        }

        return results
    }

    internal fun buildSnippet(
        text: String,
        matchIndex: Int,
        matchLength: Int,
        radius: Int = SNIPPET_RADIUS
    ): Triple<String, Int, Int> {
        val clean = text.replace('\n', ' ').replace('\r', ' ').trim()
        if (clean.isEmpty()) return Triple("", 0, 0)
        // Re-locate relative to cleaned text bounds safely
        val safeMatchIdx = matchIndex.coerceIn(0, (clean.length - 1).coerceAtLeast(0))
        val safeMatchEnd = (safeMatchIdx + matchLength).coerceIn(safeMatchIdx, clean.length)

        val rawStart = (safeMatchIdx - radius).coerceAtLeast(0)
        val rawEnd = (safeMatchEnd + radius).coerceAtMost(clean.length)

        val prefix = if (rawStart > 0) "…" else ""
        val suffix = if (rawEnd < clean.length) "…" else ""

        val core = clean.substring(rawStart, rawEnd)
        val snippet = prefix + core + suffix
        val hStart = (prefix.length + (safeMatchIdx - rawStart)).coerceIn(0, snippet.length)
        val hEnd = (prefix.length + (safeMatchEnd - rawStart)).coerceIn(hStart, snippet.length)
        return Triple(snippet, hStart, hEnd)
    }
}
