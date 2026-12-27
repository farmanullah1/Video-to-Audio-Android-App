package com.example.domain

import com.example.data.AudioEntity
import kotlin.math.abs
import kotlin.math.sqrt

data class NearDuplicatePair(
    val trackA: AudioEntity,
    val trackB: AudioEntity,
    val similarity: Float,
    val durationDeltaMs: Long
)

/**
 * Pure-Kotlin near-duplicate detector comparing duration proximity and normalized waveform cosine similarity.
 */
object NearDuplicateDetector {

    fun waveformCosineSimilarity(a: List<Float>, b: List<Float>): Float {
        if (a.isEmpty() || b.isEmpty()) return 0f
        val bins = minOf(a.size, b.size).coerceAtLeast(8)
        var dot = 0.0
        var normA = 0.0
        var normB = 0.0
        for (i in 0 until bins) {
            val idxA = (i * a.size) / bins
            val idxB = (i * b.size) / bins
            val va = a[idxA].coerceAtLeast(0f).toDouble()
            val vb = b[idxB].coerceAtLeast(0f).toDouble()
            dot += va * vb
            normA += va * va
            normB += vb * vb
        }
        val denom = sqrt(normA) * sqrt(normB)
        return if (denom > 1e-9) (dot / denom).toFloat().coerceIn(0f, 1f) else 0f
    }

    fun findNearDuplicates(
        records: List<AudioEntity>,
        maxDurationDeltaMs: Long = 1500L,
        minSimilarity: Float = 0.92f
    ): List<NearDuplicatePair> {
        if (records.size < 2) return emptyList()
        val sorted = records.sortedBy { it.durationMs }
        val pairs = mutableListOf<NearDuplicatePair>()
        for (i in sorted.indices) {
            val a = sorted[i]
            for (j in i + 1 until sorted.size) {
                val b = sorted[j]
                val delta = abs(b.durationMs - a.durationMs)
                if (delta > maxDurationDeltaMs) break
                val sim = waveformCosineSimilarity(a.waveformList, b.waveformList)
                if (sim >= minSimilarity) {
                    pairs.add(NearDuplicatePair(a, b, sim, delta))
                }
            }
        }
        return pairs.sortedByDescending { it.similarity }
    }
}
