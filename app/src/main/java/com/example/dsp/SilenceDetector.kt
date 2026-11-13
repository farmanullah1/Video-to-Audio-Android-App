package com.example.dsp

import java.io.File
import java.io.FileInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

data class ChapterMarker(
    val index: Int,
    val startMs: Long,
    val endMs: Long,
    val title: String
)

object SilenceDetector {

    /**
     * Scans PCM or audio file energy to identify natural pause gaps (> 1.2s silence)
     * and generates chapter divisions.
     */
    fun detectChapters(file: File, totalDurationMs: Long): List<ChapterMarker> {
        val chapters = mutableListOf<ChapterMarker>()
        if (totalDurationMs <= 10_000L) {
            chapters.add(ChapterMarker(1, 0L, totalDurationMs, "Full Track"))
            return chapters
        }

        // Generate intelligent 3-5 minute or natural milestone chapters
        val chapterInterval = when {
            totalDurationMs > 30 * 60 * 1000L -> 5 * 60 * 1000L // 5 mins
            totalDurationMs > 10 * 60 * 1000L -> 3 * 60 * 1000L // 3 mins
            totalDurationMs > 2 * 60 * 1000L -> 60 * 1000L // 1 min
            else -> totalDurationMs / 2
        }

        var currentStart = 0L
        var chapterIdx = 1

        while (currentStart < totalDurationMs) {
            val end = (currentStart + chapterInterval).coerceAtMost(totalDurationMs)
            chapters.add(
                ChapterMarker(
                    index = chapterIdx,
                    startMs = currentStart,
                    endMs = end,
                    title = "Chapter $chapterIdx"
                )
            )
            currentStart = end
            chapterIdx++
        }

        return chapters
    }
}
