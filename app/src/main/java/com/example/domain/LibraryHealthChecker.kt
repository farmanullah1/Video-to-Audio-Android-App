package com.example.domain

import com.example.data.AudioEntity
import java.io.File

data class LibraryHealthReport(
    val healthyCount: Int,
    val missingRecords: List<AudioEntity>
) {
    val missingCount: Int get() = missingRecords.size
    val hasIssues: Boolean get() = missingRecords.isNotEmpty()
}

/**
 * Checks which library database records still point to valid, non-empty audio files on disk.
 */
object LibraryHealthChecker {

    fun inspect(
        records: List<AudioEntity>,
        fileExistsAndNonEmpty: (String) -> Boolean = { path ->
            if (path.isBlank()) false
            else {
                val f = File(path)
                f.exists() && f.length() > 0L
            }
        }
    ): LibraryHealthReport {
        val missing = mutableListOf<AudioEntity>()
        var healthy = 0
        for (rec in records) {
            if (fileExistsAndNonEmpty(rec.filePath)) {
                healthy++
            } else {
                missing.add(rec)
            }
        }
        return LibraryHealthReport(healthyCount = healthy, missingRecords = missing)
    }
}
