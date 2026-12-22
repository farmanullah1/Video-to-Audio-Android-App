package com.example

import com.example.cloud.CoverThumbnailCodec
import com.example.data.AudioEntity
import com.example.export.AudiogramFontStyle
import com.example.export.AudiogramStyleConfig
import com.example.export.AudiogramTheme
import com.example.export.AudiogramWatermarkPosition
import com.example.export.AudiogramWaveStyle
import com.example.ui.PlaybackQueueHelper
import com.example.ui.components.computeWaveformViewport
import com.example.ui.components.fractionFromCanvasX
import com.example.ui.library.LibraryComputedStats
import com.example.ui.library.LibraryFilter
import com.example.ui.library.LibrarySortOrder
import com.example.ui.library.SmartAutoPlaylist
import com.example.ui.library.computeSmartPlaylistBuckets
import com.example.ui.library.filterAndSortLibraryRecords
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StudioV3Tests {

    private fun sampleRecord(
        id: Long,
        title: String,
        artist: String = "Artist",
        collectionName: String = "",
        genre: String = "",
        durationMs: Long = 120_000L,
        favorite: Boolean = false,
        transcriptText: String = "",
        aiSummary: String = "",
        lyricsText: String = "",
        smartTags: String = "",
        timestamp: Long = 1_000L
    ): AudioEntity = AudioEntity(
        id = id,
        title = title,
        artist = artist,
        collectionName = collectionName,
        genre = genre,
        originalFileName = "$title.mp4",
        outputFileName = "$title.m4a",
        filePath = "/tmp/$title.m4a",
        uriString = "file:///tmp/$title.m4a",
        format = "m4a",
        bitrateKbps = 128,
        sampleRateHz = 44100,
        channels = 2,
        durationMs = durationMs,
        fileSizeBytes = 1024L * id,
        favorite = favorite,
        transcriptText = transcriptText,
        aiSummary = aiSummary,
        lyricsText = lyricsText,
        smartTags = smartTags,
        timestamp = timestamp
    )

    @Test
    fun smartAutoPlaylists_bucketCountsAndFilteringMatchRules() {
        val records = listOf(
            sampleRecord(1, "Intro Ep", artist = "Voice Memo", collectionName = "Voice Memos", durationMs = 60_000L, favorite = true),
            sampleRecord(2, "Deep Dive (Clean Podcast)", genre = "Podcast", durationMs = 900_000L, transcriptText = "Hello world"),
            sampleRecord(3, "Acoustic Track", lyricsText = "[00:01.00] Sing along", favorite = true, aiSummary = "Warm acoustic"),
            sampleRecord(4, "Short Cue", durationMs = 45_000L)
        )

        val buckets = computeSmartPlaylistBuckets(records).associateBy { it.rule }
        assertEquals(2, buckets.getValue(SmartAutoPlaylist.AI_TRANSCRIBED).tracks.size)
        assertEquals(1, buckets.getValue(SmartAutoPlaylist.VOICE_MEMOS).tracks.size)
        assertEquals(2, buckets.getValue(SmartAutoPlaylist.FAVORITES).tracks.size)
        assertEquals(1, buckets.getValue(SmartAutoPlaylist.PODCAST_MASTERS).tracks.size)
        assertEquals(1, buckets.getValue(SmartAutoPlaylist.HAS_LYRICS).tracks.size)
        assertEquals(1, buckets.getValue(SmartAutoPlaylist.LONG_CLIPS).tracks.size)

        val stats = LibraryComputedStats.compute(records, emptyList(), nowMs = 5_000L)
        assertEquals(2, stats.smartPlaylistCounts[SmartAutoPlaylist.AI_TRANSCRIBED])
        assertEquals(1, stats.smartPlaylistCounts[SmartAutoPlaylist.LONG_CLIPS])

        val filtered = filterAndSortLibraryRecords(
            records = records,
            searchQuery = "",
            selectedFilter = LibraryFilter.ALL,
            selectedFormatFilter = null,
            selectedCollectionFilter = null,
            selectedSmartPlaylist = SmartAutoPlaylist.PODCAST_MASTERS,
            sortOrder = LibrarySortOrder.DURATION_DESC,
            duplicateIds = emptySet(),
            recentCutoffMs = 0L
        )
        assertEquals(listOf(2L), filtered.map { it.id })
    }

    @Test
    fun audiogramStyleConfig_parsesFontWatermarkAndClampsLength() {
        val longWatermark = "   @AuraExtractStudio Official Broadcast Channel 2026 Extra   "
        val parsed = AudiogramStyleConfig.fromNames(
            themeName = "EDITORIAL_PAPER",
            waveStyleName = "RING",
            captionPositionName = "CENTER",
            captionScaleName = "BOLD",
            fontStyleName = "SERIF",
            showWatermark = true,
            watermarkText = longWatermark,
            watermarkPositionName = "BOTTOM_CENTER"
        )
        assertEquals(AudiogramTheme.EDITORIAL_PAPER, parsed.theme)
        assertEquals(AudiogramWaveStyle.RING, parsed.waveStyle)
        assertEquals(AudiogramFontStyle.SERIF, parsed.fontStyle)
        assertTrue(parsed.showWatermark)
        assertEquals(AudiogramWatermarkPosition.BOTTOM_CENTER, parsed.watermarkPosition)
        assertEquals(AudiogramStyleConfig.MAX_WATERMARK_LENGTH, parsed.sanitizedWatermark.length)
        assertFalse(parsed.watermarkText.startsWith(" "))

        val fallback = AudiogramStyleConfig.fromNames(
            themeName = "UNKNOWN_THEME",
            waveStyleName = "BAD",
            captionPositionName = "BAD",
            captionScaleName = "BAD",
            fontStyleName = "COMIC_SANS",
            showWatermark = false,
            watermarkText = null,
            watermarkPositionName = "INVALID"
        )
        assertEquals(AudiogramTheme.MIDNIGHT_GLASS, fallback.theme)
        assertEquals(AudiogramFontStyle.SANS, fallback.fontStyle)
        assertEquals(AudiogramWatermarkPosition.TOP_END, fallback.watermarkPosition)
        assertEquals("", fallback.sanitizedWatermark)
    }

    @Test
    fun waveformViewport_clampsZoomPanAndCanvasMapping() {
        val full = computeWaveformViewport(zoomScale = 0.5f, focusFraction = 0.2f)
        assertEquals(1f, full.zoomScale, 0.001f)
        assertEquals(0f, full.startFraction, 0.001f)
        assertEquals(1f, full.endFraction, 0.001f)

        val edgeLeft = computeWaveformViewport(zoomScale = 4f, focusFraction = 0.01f)
        assertEquals(0f, edgeLeft.startFraction, 0.001f)
        assertEquals(0.25f, edgeLeft.endFraction, 0.001f)

        val edgeRight = computeWaveformViewport(zoomScale = 8f, focusFraction = 0.99f)
        assertEquals(0.875f, edgeRight.startFraction, 0.001f)
        assertEquals(1f, edgeRight.endFraction, 0.001f)

        val mappedMid = fractionFromCanvasX(x = 500f, width = 1000f, viewport = edgeRight)
        assertEquals(0.9375f, mappedMid, 0.001f)
        assertEquals(0.875f, fractionFromCanvasX(x = -50f, width = 1000f, viewport = edgeRight), 0.001f)
        assertEquals(1f, fractionFromCanvasX(x = 1200f, width = 1000f, viewport = edgeRight), 0.001f)
    }

    @Test
    fun playbackQueueHelper_moveItemRespectsBounds() {
        val list = listOf(10L, 20L, 30L, 40L)
        assertEquals(listOf(20L, 30L, 10L, 40L), PlaybackQueueHelper.moveItem(list, 0, 2))
        assertEquals(listOf(10L, 40L, 20L, 30L), PlaybackQueueHelper.moveItem(list, 3, 1))
        assertEquals(list, PlaybackQueueHelper.moveItem(list, -1, 2))
        assertEquals(list, PlaybackQueueHelper.moveItem(list, 1, 9))
        assertEquals(list, PlaybackQueueHelper.moveItem(list, 2, 2))
    }

    @Test
    fun coverThumbnailCodec_enforcesSizeLimitAndDeterministicSha256() {
        val payload = "cover-bytes-123".toByteArray(Charsets.UTF_8)
        val hashA = CoverThumbnailCodec.computeSha256Hex(payload)
        val hashB = CoverThumbnailCodec.computeSha256Hex(payload)
        val hashOther = CoverThumbnailCodec.computeSha256Hex("cover-bytes-456".toByteArray(Charsets.UTF_8))

        assertEquals(64, hashA.length)
        assertEquals(hashA, hashB)
        assertTrue(hashA != hashOther)

        assertFalse(CoverThumbnailCodec.isBase64WithinLimit(""))
        assertTrue(CoverThumbnailCodec.isBase64WithinLimit("a".repeat(CoverThumbnailCodec.MAX_BASE64_LENGTH)))
        assertFalse(CoverThumbnailCodec.isBase64WithinLimit("a".repeat(CoverThumbnailCodec.MAX_BASE64_LENGTH + 1)))
    }
}
