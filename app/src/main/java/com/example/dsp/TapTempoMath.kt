package com.example.dsp

import kotlin.math.roundToInt
import kotlin.math.roundToLong

/**
 * Pure-Kotlin tap-tempo calibrator and BPM beat-grid loop snapping helpers.
 */
object TapTempoMath {

    /**
     * Computes BPM from sequential tap timestamps in milliseconds, ignoring pauses > 3s.
     */
    fun computeBpm(tapTimestampsMs: List<Long>, minBpm: Int = 40, maxBpm: Int = 240): Int? {
        if (tapTimestampsMs.size < 2) return null
        val sorted = tapTimestampsMs.sorted()
        val intervals = buildList {
            for (i in 1 until sorted.size) {
                val dt = sorted[i] - sorted[i - 1]
                if (dt in 200L..3000L) add(dt)
            }
        }
        if (intervals.isEmpty()) return null
        val avgMs = intervals.average()
        if (avgMs <= 0.0) return null
        return (60_000.0 / avgMs).roundToInt().coerceIn(minBpm, maxBpm)
    }

    /** Duration of a single beat in milliseconds for [bpm]. */
    fun beatMs(bpm: Int): Double = 60_000.0 / bpm.coerceIn(40, 240)

    /**
     * Snaps [timestampMs] to the nearest beat or bar grid line for [bpm].
     */
    fun snapMsToBeatGrid(
        timestampMs: Long,
        bpm: Int,
        beatsPerStep: Int = 1,
        maxDurationMs: Long = Long.MAX_VALUE
    ): Long {
        if (bpm <= 0 || beatsPerStep <= 0) return timestampMs.coerceIn(0L, maxDurationMs.coerceAtLeast(0L))
        val stepMs = beatMs(bpm) * beatsPerStep
        val snapped = (timestampMs / stepMs).roundToLong() * stepMs
        return snapped.roundToLong().coerceIn(0L, maxDurationMs.coerceAtLeast(0L))
    }

    /** Returns an exact bar-aligned loop range `(startMs, endMs)` starting near [anchorMs]. */
    fun alignedLoopRange(
        anchorMs: Long,
        bpm: Int,
        bars: Int = 2,
        durationMs: Long
    ): Pair<Long, Long> {
        val safeDur = durationMs.coerceAtLeast(1000L)
        val start = snapMsToBeatGrid(anchorMs, bpm, beatsPerStep = 4, maxDurationMs = safeDur)
        val loopLenMs = (beatMs(bpm) * 4 * bars.coerceIn(1, 16)).roundToLong().coerceAtLeast(500L)
        val end = (start + loopLenMs).coerceAtMost(safeDur)
        return if (end - start < 400L) {
            (safeDur - loopLenMs).coerceAtLeast(0L) to safeDur
        } else {
            start to end
        }
    }
}
