package com.example.data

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

            val matchingDuplicates = mutableListOf<AudioEntity>()
            for (j in (i + 1) until records.size) {
                val recordB = records[j]
                if (recordB.id in processedIds) continue

                val durationMatch = kotlin.math.abs(recordA.durationMs - recordB.durationMs) < 500L
                val sizeMatch = recordA.fileSizeBytes == recordB.fileSizeBytes
                val titleMatch = recordA.title.equals(recordB.title, ignoreCase = true)

                if ((durationMatch && sizeMatch) || (durationMatch && titleMatch)) {
                    matchingDuplicates.add(recordB)
                    processedIds.add(recordB.id)
                }
            }

            if (matchingDuplicates.isNotEmpty()) {
                processedIds.add(recordA.id)
                groups.add(DuplicateGroup(originalRecord = recordA, duplicates = matchingDuplicates))
            }
        }

        return groups
    }
}
