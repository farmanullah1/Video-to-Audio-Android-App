package com.example.text

/**
 * Pure-Kotlin helpers for shifting SRT/LRC cue timestamps, merging short adjacent cues,
 * and sanitizing SAF export filenames.
 */
object CueTimingMath {

    fun shiftSegments(
        segments: List<TranscriptSegment>,
        offsetMs: Long,
        maxDurationMs: Long = Long.MAX_VALUE
    ): List<TranscriptSegment> {
        if (segments.isEmpty()) return emptyList()
        return segments.mapIndexed { idx, seg ->
            val rawStart = (seg.startMs + offsetMs).coerceIn(0L, maxDurationMs.coerceAtLeast(0L))
            val duration = (seg.endMs - seg.startMs).coerceAtLeast(200L)
            val rawEnd = (rawStart + duration).coerceAtMost(maxDurationMs.coerceAtLeast(rawStart + 200L))
            seg.copy(id = idx + 1, startMs = rawStart, endMs = rawEnd)
        }
    }

    fun shiftSrt(srtText: String, offsetMs: Long, maxDurationMs: Long = Long.MAX_VALUE): String {
        val parsed = SrtCodec.parse(srtText)
        if (parsed.isEmpty()) return srtText
        return SrtCodec.formatSrt(shiftSegments(parsed, offsetMs, maxDurationMs)).trim()
    }

    fun shiftLrc(lrcText: String, offsetMs: Long, maxDurationMs: Long = Long.MAX_VALUE): String {
        val parsed = LrcCodec.parse(lrcText)
        if (parsed.isEmpty()) return lrcText
        val shifted = parsed.map { line ->
            val shiftedMs = line.startMs?.let { (it + offsetMs).coerceIn(0L, maxDurationMs.coerceAtLeast(0L)) }
            line.copy(startMs = shiftedMs)
        }
        return LrcCodec.format(shifted).trim()
    }

    /**
     * Merges consecutive cues shorter than [minDurationMs] into their neighbor when the gap
     * between them is <= [maxGapMs], keeping captions easier to read.
     */
    fun mergeShortCues(
        segments: List<TranscriptSegment>,
        minDurationMs: Long = 1200L,
        maxGapMs: Long = 600L
    ): List<TranscriptSegment> {
        if (segments.size < 2) return segments
        val sorted = segments.sortedBy { it.startMs }
        val result = mutableListOf<TranscriptSegment>()
        for (seg in sorted) {
            val prev = result.lastOrNull()
            val prevDur = prev?.let { it.endMs - it.startMs } ?: Long.MAX_VALUE
            val curDur = seg.endMs - seg.startMs
            val gap = prev?.let { seg.startMs - it.endMs } ?: Long.MAX_VALUE
            if (prev != null && gap <= maxGapMs && (prevDur < minDurationMs || curDur < minDurationMs)) {
                val mergedText = listOf(prev.text.trim(), seg.text.trim())
                    .filter { it.isNotEmpty() }
                    .joinToString(" ")
                result[result.lastIndex] = prev.copy(
                    endMs = maxOf(prev.endMs, seg.endMs),
                    text = mergedText
                )
            } else {
                result.add(seg)
            }
        }
        return result.mapIndexed { idx, s -> s.copy(id = idx + 1) }
    }

    fun sanitizeExportFileName(raw: String, fallback: String = "export"): String {
        val cleaned = raw.trim()
            .replace(Regex("[^A-Za-z0-9._-]+"), "_")
            .replace(Regex("_+"), "_")
            .trim('_', '.')
        return cleaned.ifBlank { fallback }.take(80)
    }
}
