package com.example.ui.library

import com.example.data.AudioEntity
import com.example.data.DuplicateDetector
import com.example.data.PlaylistWithTracks
import com.example.domain.AudioQualityScorer
import com.example.domain.AudioQualityTier

enum class LibraryFilter(val label: String) {
    ALL("All"),
    PLAYLISTS("Playlists"),
    LOSSLESS("Lossless"),
    PEAK_HOT("Peak Hot"),
    VOICE_MEMOS("Voice Memos"),
    LONG_FORM("Long 10m+"),
    RECENT("Recent 7d"),
    FAVORITES("Favorites"),
    WITH_TEXT("Lyrics & Text"),
    DUPLICATES("Duplicates")
}

enum class LibrarySortOrder(val label: String) {
    NEWEST("Newest First"),
    OLDEST("Oldest First"),
    TITLE_ASC("Title A–Z"),
    DURATION_DESC("Longest First"),
    SIZE_DESC("Largest First")
}

enum class SmartAutoPlaylist(val title: String, val subtitle: String) {
    AI_TRANSCRIBED("AI Transcribed", "Tracks with SRT transcripts or AI summaries"),
    VOICE_MEMOS("Voice Memos", "Recorded speech notes and memos"),
    FAVORITES("Favorites", "Starred studio tracks"),
    PODCAST_MASTERS("Podcast Masters", "Clean Podcast & spoken-word masters"),
    HAS_LYRICS("Has Lyrics", "Tracks with synced LRC lyrics"),
    LONG_CLIPS("Long Clips 10m+", "Recordings 10 minutes or longer");

    fun matches(record: AudioEntity): Boolean = when (this) {
        AI_TRANSCRIBED -> record.transcriptText.isNotBlank() || record.aiSummary.isNotBlank()
        VOICE_MEMOS -> record.collectionName.equals("Voice Memos", ignoreCase = true) ||
            record.artist.equals("Voice Memo", ignoreCase = true)
        FAVORITES -> record.favorite
        PODCAST_MASTERS -> record.title.contains("Clean Podcast", ignoreCase = true) ||
            record.collectionName.contains("Podcast", ignoreCase = true) ||
            record.genre.contains("Podcast", ignoreCase = true) ||
            record.smartTags.contains("podcast", ignoreCase = true)
        HAS_LYRICS -> record.lyricsText.isNotBlank()
        LONG_CLIPS -> record.durationMs >= 600_000L
    }

    fun filter(records: List<AudioEntity>): List<AudioEntity> = records.filter(::matches)
}

data class SmartPlaylistBucket(
    val rule: SmartAutoPlaylist,
    val tracks: List<AudioEntity>
) {
    val totalDurationMs: Long
        get() = tracks.sumOf { it.durationMs.coerceAtLeast(0L) }
}

data class LibraryComputedStats(
    val duplicateIds: Set<Long> = emptySet(),
    val duplicateReclaimableBytes: Long = 0L,
    val availableFormats: List<String> = emptyList(),
    val availableCollections: List<String> = emptyList(),
    val formatCounts: Map<String, Int> = emptyMap(),
    val collectionCounts: Map<String, Int> = emptyMap(),
    val filterCounts: Map<LibraryFilter, Int> = emptyMap(),
    val smartPlaylistCounts: Map<SmartAutoPlaylist, Int> = emptyMap(),
    val recentCutoffMs: Long = 0L
) {
    companion object {
        fun compute(
            records: List<AudioEntity>,
            playlists: List<PlaylistWithTracks>,
            nowMs: Long = System.currentTimeMillis()
        ): LibraryComputedStats {
            val duplicateGroups = DuplicateDetector.findDuplicates(records)
            val duplicateIds = duplicateGroups.flatMap { it.duplicates }.map { it.id }.toSet()
            val duplicateReclaimableBytes = DuplicateDetector.reclaimableBytes(duplicateGroups)
            val availableFormats = records.map { it.format.uppercase() }.distinct().sorted()
            val availableCollections = records.map { it.collectionName.trim() }
                .filter { it.isNotEmpty() && !it.equals("Voice Memos", ignoreCase = true) }
                .distinct()
                .sorted()
            val formatCounts = availableFormats.associateWith { fmt ->
                records.count { it.format.equals(fmt, ignoreCase = true) }
            }
            val collectionCounts = availableCollections.associateWith { col ->
                records.count { it.collectionName.equals(col, ignoreCase = true) }
            }
            val recentCutoffMs = nowMs - (7L * 24L * 60L * 60L * 1000L)
            var losslessCount = 0
            var peakHotCount = 0
            for (r in records) {
                val report = AudioQualityScorer.analyzeTrack(r)
                if (report.tier == AudioQualityTier.HI_RES || report.tier == AudioQualityTier.LOSSLESS) {
                    losslessCount++
                }
                if (report.hasPeakWarning) {
                    peakHotCount++
                }
            }
            val filterCounts = mapOf(
                LibraryFilter.ALL to records.size,
                LibraryFilter.PLAYLISTS to playlists.size,
                LibraryFilter.LOSSLESS to losslessCount,
                LibraryFilter.PEAK_HOT to peakHotCount,
                LibraryFilter.VOICE_MEMOS to records.count(SmartAutoPlaylist.VOICE_MEMOS::matches),
                LibraryFilter.LONG_FORM to records.count(SmartAutoPlaylist.LONG_CLIPS::matches),
                LibraryFilter.RECENT to records.count { it.timestamp >= recentCutoffMs },
                LibraryFilter.FAVORITES to records.count { it.favorite },
                LibraryFilter.WITH_TEXT to records.count { it.transcriptText.isNotBlank() || it.lyricsText.isNotBlank() },
                LibraryFilter.DUPLICATES to duplicateIds.size
            )
            val smartPlaylistCounts = SmartAutoPlaylist.entries.associateWith { rule ->
                records.count(rule::matches)
            }
            return LibraryComputedStats(
                duplicateIds = duplicateIds,
                duplicateReclaimableBytes = duplicateReclaimableBytes,
                availableFormats = availableFormats,
                availableCollections = availableCollections,
                formatCounts = formatCounts,
                collectionCounts = collectionCounts,
                filterCounts = filterCounts,
                smartPlaylistCounts = smartPlaylistCounts,
                recentCutoffMs = recentCutoffMs
            )
        }
    }
}

internal fun computeSmartPlaylistBuckets(records: List<AudioEntity>): List<SmartPlaylistBucket> {
    return SmartAutoPlaylist.entries.map { rule ->
        SmartPlaylistBucket(rule = rule, tracks = rule.filter(records))
    }
}

internal fun filterAndSortLibraryRecords(
    records: List<AudioEntity>,
    searchQuery: String,
    selectedFilter: LibraryFilter,
    selectedFormatFilter: String?,
    selectedCollectionFilter: String?,
    selectedSmartPlaylist: SmartAutoPlaylist?,
    sortOrder: LibrarySortOrder,
    duplicateIds: Set<Long>,
    recentCutoffMs: Long
): List<AudioEntity> {
    val filtered = records.filter { record ->
        val matchesQuery = searchQuery.isBlank() ||
            record.title.contains(searchQuery, ignoreCase = true) ||
            record.artist.contains(searchQuery, ignoreCase = true) ||
            record.collectionName.contains(searchQuery, ignoreCase = true) ||
            record.smartTags.contains(searchQuery, ignoreCase = true) ||
            record.outputFileName.contains(searchQuery, ignoreCase = true)

        val matchesSmart = selectedSmartPlaylist == null || selectedSmartPlaylist.matches(record)

        val matchesFilter = when (selectedFilter) {
            LibraryFilter.ALL, LibraryFilter.PLAYLISTS -> true
            LibraryFilter.LOSSLESS -> {
                val tier = AudioQualityScorer.classifyTier(record.format, record.sampleRateHz, record.bitrateKbps)
                tier == AudioQualityTier.HI_RES || tier == AudioQualityTier.LOSSLESS
            }
            LibraryFilter.PEAK_HOT -> AudioQualityScorer.analyzeTrack(record).hasPeakWarning
            LibraryFilter.VOICE_MEMOS -> SmartAutoPlaylist.VOICE_MEMOS.matches(record)
            LibraryFilter.LONG_FORM -> SmartAutoPlaylist.LONG_CLIPS.matches(record)
            LibraryFilter.RECENT -> record.timestamp >= recentCutoffMs
            LibraryFilter.FAVORITES -> record.favorite
            LibraryFilter.WITH_TEXT -> record.transcriptText.isNotBlank() || record.lyricsText.isNotBlank()
            LibraryFilter.DUPLICATES -> record.id in duplicateIds
        }

        val matchesFormat = selectedFormatFilter == null ||
            record.format.equals(selectedFormatFilter, ignoreCase = true)

        val matchesCollection = selectedCollectionFilter == null ||
            record.collectionName.equals(selectedCollectionFilter, ignoreCase = true)

        matchesQuery && matchesSmart && matchesFilter && matchesFormat && matchesCollection
    }

    return when (sortOrder) {
        LibrarySortOrder.NEWEST -> filtered.sortedByDescending { it.timestamp }
        LibrarySortOrder.OLDEST -> filtered.sortedBy { it.timestamp }
        LibrarySortOrder.TITLE_ASC -> filtered.sortedBy { it.title.lowercase() }
        LibrarySortOrder.DURATION_DESC -> filtered.sortedByDescending { it.durationMs }
        LibrarySortOrder.SIZE_DESC -> filtered.sortedByDescending { it.fileSizeBytes }
    }
}
