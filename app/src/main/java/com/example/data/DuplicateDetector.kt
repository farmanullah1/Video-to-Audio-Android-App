package com.example.data

import kotlin.math.abs

object DuplicateDetector {

    data class DuplicateGroup(
        val originalRecord: AudioEntity,
        val duplicates: List<AudioEntity>
    )

    fun findDuplicates(records: List<AudioEntity>): List<DuplicateGroup> {
        val groups = mutableListOf<DuplicateGroup>()
        val processedIds = mutableSetOf<Long>()

        for (i in records.indices) {
            val recordA = records[i]
            if (recordA.id in processedIds) continue

            val cluster = mutableListOf(recordA)
            for (j in (i + 1) until records.size) {
                val recordB = records[j]
                if (recordB.id in processedIds) continue

                val durationMatch = abs(recordA.durationMs - recordB.durationMs) < 500L
                val sizeMatch = recordA.fileSizeBytes == recordB.fileSizeBytes
                val titleMatch = recordA.title.equals(recordB.title, ignoreCase = true)

                if ((durationMatch && sizeMatch) || (durationMatch && titleMatch)) {
                    cluster.add(recordB)
                    processedIds.add(recordB.id)
                }
            }

            if (cluster.size > 1) {
                processedIds.add(recordA.id)
                val ranked = cluster.sortedWith(
                    compareByDescending<AudioEntity> { it.favorite }
                        .thenByDescending { it.lyricsText.isNotBlank() || it.transcriptText.isNotBlank() }
                        .thenByDescending { it.format.equals("wav", ignoreCase = true) || it.format.equals("flac", ignoreCase = true) }
                        .thenByDescending { it.bitrateKbps }
                        .thenByDescending { it.timestamp }
                )
                groups.add(
                    DuplicateGroup(
                        originalRecord = ranked.first(),
                        duplicates = ranked.drop(1)
                    )
                )
            }
        }

        return groups
    }

    fun reclaimableBytes(groups: List<DuplicateGroup>): Long {
        return groups.sumOf { group -> group.duplicates.sumOf { it.fileSizeBytes } }
    }
}
