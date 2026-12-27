package com.example.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

enum class StorageCategory(val label: String, val reclaimable: Boolean) {
    EXTRACTED_AUDIO("Extracted Audio", false),
    COVER_ART("Cover Art & History", true),
    AUDIOGRAM_EXPORTS("Audiogram Exports", true),
    TEMP_CACHE("Temp & Preview Cache", true),
    DIAGNOSTICS("Diagnostics Logs", true)
}

data class StorageCategoryStat(
    val category: StorageCategory,
    val bytes: Long,
    val fileCount: Int
)

data class StorageBreakdown(
    val categories: List<StorageCategoryStat>,
    val totalAppBytes: Long,
    val reclaimableBytes: Long,
    val deviceFreeBytes: Long
) {
    fun statFor(category: StorageCategory): StorageCategoryStat =
        categories.firstOrNull { it.category == category } ?: StorageCategoryStat(category, 0L, 0)
}

/**
 * Strictly app-scoped storage accounting & safe cleanup (zero broad storage permissions).
 */
object StorageInspector {

    suspend fun inspect(context: Context): StorageBreakdown = withContext(Dispatchers.IO) {
        val filesDir = context.filesDir
        val cacheDir = context.cacheDir

        val audioDir = File(filesDir, "audio")
        val coversDir = File(filesDir, "covers")
        val diagnosticsDir = File(filesDir, "diagnostics")
        val audiogramCacheDir = File(cacheDir, "audiograms")
        val audiogramBgDir = File(cacheDir, "audiogram_bg")

        val audioStats = dirStats(audioDir)
        val coverStats = dirStats(coversDir)
        val diagStats = dirStats(diagnosticsDir)
        val agExportStats = dirStats(audiogramCacheDir)
        val agBgStats = dirStats(audiogramBgDir)

        val excludedCacheNames = setOf("audiograms", "audiogram_bg")
        var otherCacheBytes = 0L
        var otherCacheFiles = 0
        cacheDir.listFiles()?.forEach { child ->
            if (child.name !in excludedCacheNames) {
                val (b, c) = dirStats(child)
                otherCacheBytes += b
                otherCacheFiles += c
            }
        }
        val tempBytes = agBgStats.first + otherCacheBytes
        val tempFiles = agBgStats.second + otherCacheFiles

        val list = listOf(
            StorageCategoryStat(StorageCategory.EXTRACTED_AUDIO, audioStats.first, audioStats.second),
            StorageCategoryStat(StorageCategory.COVER_ART, coverStats.first, coverStats.second),
            StorageCategoryStat(StorageCategory.AUDIOGRAM_EXPORTS, agExportStats.first, agExportStats.second),
            StorageCategoryStat(StorageCategory.TEMP_CACHE, tempBytes, tempFiles),
            StorageCategoryStat(StorageCategory.DIAGNOSTICS, diagStats.first, diagStats.second)
        )
        val total = list.sumOf { it.bytes }
        val reclaimable = list.filter { it.category.reclaimable }.sumOf { it.bytes }
        val freeBytes = runCatching { filesDir.usableSpace }.getOrDefault(0L)

        StorageBreakdown(
            categories = list,
            totalAppBytes = total,
            reclaimableBytes = reclaimable,
            deviceFreeBytes = freeBytes
        )
    }

    suspend fun clearTempCache(context: Context): Long = withContext(Dispatchers.IO) {
        val cacheDir = context.cacheDir
        val excluded = setOf("audiograms")
        var freed = 0L
        cacheDir.listFiles()?.forEach { child ->
            if (child.name !in excluded) {
                freed += dirStats(child).first
                runCatching { child.deleteRecursively() }
            }
        }
        freed
    }

    suspend fun clearAudiogramExports(context: Context): Long = withContext(Dispatchers.IO) {
        val dir = File(context.cacheDir, "audiograms")
        val freed = dirStats(dir).first
        runCatching { dir.deleteRecursively() }
        freed
    }

    suspend fun pruneCoverHistory(context: Context, keepLatestPerTrack: Int = 2): Long = withContext(Dispatchers.IO) {
        val historyRoot = File(context.filesDir, "covers/history")
        if (!historyRoot.exists()) return@withContext 0L
        var freed = 0L
        historyRoot.listFiles()?.filter { it.isDirectory }?.forEach { trackDir ->
            val files = trackDir.listFiles()?.filter { it.isFile }?.sortedByDescending { it.lastModified() }.orEmpty()
            files.drop(keepLatestPerTrack.coerceAtLeast(1)).forEach { old ->
                freed += old.length()
                runCatching { old.delete() }
            }
        }
        freed
    }

    fun dirStats(root: File): Pair<Long, Int> {
        if (!root.exists()) return 0L to 0
        if (root.isFile) return root.length() to 1
        var bytes = 0L
        var count = 0
        root.walkTopDown().forEach { f ->
            if (f.isFile) {
                bytes += f.length()
                count++
            }
        }
        return bytes to count
    }

    fun formatBytes(bytes: Long): String {
        val b = bytes.coerceAtLeast(0L).toDouble()
        return when {
            b >= 1_073_741_824.0 -> "%.2f GB".format(b / 1_073_741_824.0)
            b >= 1_048_576.0 -> "%.1f MB".format(b / 1_048_576.0)
            b >= 1024.0 -> "%.0f KB".format(b / 1024.0)
            else -> "${bytes.coerceAtLeast(0L)} B"
        }
    }
}
