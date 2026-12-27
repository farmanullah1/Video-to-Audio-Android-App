package com.example.dsp

import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.sqrt

data class DeadAirResult(
    val samples: ShortArray,
    val removedMs: Long,
    val cutCount: Int
)

data class DeadAirEstimate(
    val estimatedRemovedMs: Long,
    val pauseCount: Int
)

/**
 * Pure-Kotlin dead-air / long-pause remover for podcasts and voice recordings.
 * Keeps up to [keepPauseMs] of each silence gap so speech still breathes naturally.
 */
object DeadAirRemover {

    fun removeDeadAir(
        samples: ShortArray,
        sampleRateHz: Int,
        channels: Int = 1,
        thresholdDb: Float = -38f,
        minSilenceMs: Int = 700,
        keepPauseMs: Int = 220
    ): DeadAirResult {
        val safeCh = channels.coerceIn(1, 2)
        val safeSr = sampleRateHz.coerceAtLeast(8000)
        val totalFrames = samples.size / safeCh
        if (totalFrames == 0) return DeadAirResult(samples, 0L, 0)

        val ampThreshold = (10.0.pow(thresholdDb.coerceIn(-60f, -10f) / 20.0) * 32767.0).toFloat()
        val windowFrames = (safeSr * 0.020f).toInt().coerceAtLeast(16) // 20ms analysis window
        val minSilenceFrames = ((minSilenceMs.coerceAtLeast(120) / 1000.0) * safeSr).toInt()
        val keepFrames = ((keepPauseMs.coerceIn(0, minSilenceMs) / 1000.0) * safeSr).toInt()

        val out = ArrayList<Short>(samples.size)
        var frameIdx = 0
        var silentStart = -1
        var cutCount = 0
        var removedFrames = 0L

        fun appendFrames(startF: Int, endF: Int) {
            val s = startF * safeCh
            val e = (endF * safeCh).coerceAtMost(samples.size)
            for (i in s until e) out.add(samples[i])
        }

        fun applyMiniFadeOut(countFrames: Int) {
            val fadeF = countFrames.coerceAtMost(out.size / safeCh)
            val baseIdx = out.size - fadeF * safeCh
            for (f in 0 until fadeF) {
                val gain = 1f - (f.toFloat() / fadeF.coerceAtLeast(1))
                for (ch in 0 until safeCh) {
                    val idx = baseIdx + f * safeCh + ch
                    out[idx] = (out[idx] * gain).toInt().toShort()
                }
            }
        }

        while (frameIdx < totalFrames) {
            val endFrame = (frameIdx + windowFrames).coerceAtMost(totalFrames)
            var sumSq = 0.0
            var count = 0
            for (f in frameIdx until endFrame) {
                val base = f * safeCh
                for (ch in 0 until safeCh) {
                    val v = abs(samples[base + ch].toInt()).toDouble()
                    sumSq += v * v
                    count++
                }
            }
            val rms = if (count > 0) sqrt(sumSq / count).toFloat() else 0f
            val isSilent = rms <= ampThreshold

            if (isSilent) {
                if (silentStart < 0) silentStart = frameIdx
            } else {
                if (silentStart >= 0) {
                    val runLen = frameIdx - silentStart
                    if (runLen >= minSilenceFrames && keepFrames < runLen) {
                        val halfKeep = keepFrames / 2
                        appendFrames(silentStart, silentStart + halfKeep)
                        applyMiniFadeOut((safeSr * 0.008f).toInt().coerceAtLeast(4))
                        appendFrames(frameIdx - (keepFrames - halfKeep), frameIdx)
                        removedFrames += (runLen - keepFrames)
                        cutCount++
                    } else {
                        appendFrames(silentStart, frameIdx)
                    }
                    silentStart = -1
                }
                appendFrames(frameIdx, endFrame)
            }
            frameIdx = endFrame
        }

        if (silentStart >= 0) {
            val runLen = totalFrames - silentStart
            if (runLen >= minSilenceFrames && keepFrames < runLen) {
                appendFrames(silentStart, silentStart + keepFrames)
                applyMiniFadeOut((safeSr * 0.010f).toInt().coerceAtLeast(4))
                removedFrames += (runLen - keepFrames)
                cutCount++
            } else {
                appendFrames(silentStart, totalFrames)
            }
        }

        val removedMs = (removedFrames * 1000L) / safeSr
        val resultArr = ShortArray(out.size) { i -> out[i] }
        return DeadAirResult(resultArr, removedMs, cutCount)
    }

    /**
     * Fast waveform-only dead-air savings preview for UI cards before rendering.
     */
    fun estimateSavingsFromWaveform(
        waveform: List<Float>,
        durationMs: Long,
        threshold: Float = 0.06f,
        minPauseMs: Long = 700L,
        keepPauseMs: Long = 220L
    ): DeadAirEstimate {
        if (waveform.isEmpty() || durationMs <= 0L) return DeadAirEstimate(0L, 0)
        val msPerBin = durationMs.toDouble() / waveform.size
        var runBins = 0
        var totalRemovedMs = 0L
        var pauses = 0
        for (amp in waveform) {
            if (amp <= threshold) {
                runBins++
            } else if (runBins > 0) {
                val runMs = (runBins * msPerBin).toLong()
                if (runMs >= minPauseMs) {
                    totalRemovedMs += (runMs - keepPauseMs).coerceAtLeast(0L)
                    pauses++
                }
                runBins = 0
            }
        }
        if (runBins > 0) {
            val runMs = (runBins * msPerBin).toLong()
            if (runMs >= minPauseMs) {
                totalRemovedMs += (runMs - keepPauseMs).coerceAtLeast(0L)
                pauses++
            }
        }
        return DeadAirEstimate(totalRemovedMs, pauses)
    }
}
