package com.example

import com.example.data.AudioEntity
import com.example.data.BookmarkEntity
import com.example.domain.CustomStudioPreset
import com.example.domain.OutputFormat
import com.example.domain.PresetBundleCodec
import com.example.dsp.ChapterMarker
import com.example.dsp.EqCurveMath
import com.example.dsp.EqFilterType
import com.example.dsp.EqualizerState
import com.example.dsp.FftCalibration
import com.example.dsp.HeadroomStatus
import com.example.export.AudiogramBackgroundMode
import com.example.export.AudiogramStyleConfig
import com.example.search.TranscriptMatchSource
import com.example.search.TranscriptSearchEngine
import com.example.text.ShowNotesBuilder
import com.example.text.TranscriptSegment
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class StudioV4Tests {

    private fun sampleRecord(
        id: Long = 1L,
        title: String = "Morning Tech Podcast",
        artist: String = "Alex Rivera",
        album: String = "Daily Signal",
        transcript: String = "",
        lyrics: String = "",
        summary: String = "",
        smartTags: String = "",
        durationMs: Long = 125_000L
    ) = AudioEntity(
        id = id,
        title = title,
        artist = artist,
        album = album,
        originalFileName = "episode_$id.mp4",
        outputFileName = "episode_$id.m4a",
        filePath = "/tmp/episode_$id.m4a",
        uriString = "file:///tmp/episode_$id.m4a",
        format = "m4a",
        bitrateKbps = 192,
        sampleRateHz = 44100,
        channels = 2,
        durationMs = durationMs,
        fileSizeBytes = 2_400_000L,
        transcriptText = transcript,
        lyricsText = lyrics,
        aiSummary = summary,
        smartTags = smartTags
    )

    @Test
    fun transcriptSearch_matchesSrtLrcSummaryAndBookmarksWithValidHighlights() {
        val srt = """
            1
            00:00:05,000 --> 00:00:09,000
            Welcome to the parametric equalizer deep dive.

            2
            00:00:12,500 --> 00:00:16,000
            Today we tune the low shelf filter carefully.
        """.trimIndent()
        val lrc = "[00:22.00]Turning up the equalizer on the bridge"
        val rec = sampleRecord(
            id = 42L,
            title = "Audio Mastering 101",
            summary = "Covers equalizer Q-factor and LUFS metering.",
            transcript = srt,
            lyrics = lrc
        )
        val bookmarks = listOf(
            BookmarkEntity(id = 1L, recordId = 42L, positionMs = 31_000L, label = "Best equalizer tip")
        )

        val blankRes = TranscriptSearchEngine.search(listOf(rec), bookmarks, "   ")
        assertTrue(blankRes.isEmpty())

        val matches = TranscriptSearchEngine.search(listOf(rec), bookmarks, "equalizer", maxPerTrack = 5)
        assertEquals(4, matches.size)
        val sources = matches.map { it.source }.toSet()
        assertTrue(TranscriptMatchSource.BOOKMARK in sources)
        assertTrue(TranscriptMatchSource.SUMMARY in sources)
        assertTrue(TranscriptMatchSource.TRANSCRIPT in sources)
        assertTrue(TranscriptMatchSource.LYRICS in sources)

        matches.forEach { m ->
            assertTrue(m.highlightStart in 0..m.highlightEnd)
            assertTrue(m.highlightEnd <= m.snippet.length)
            assertEquals("equalizer", m.snippet.substring(m.highlightStart, m.highlightEnd).lowercase())
        }

        val srtMatch = matches.first { it.source == TranscriptMatchSource.TRANSCRIPT }
        assertEquals(5_000L, srtMatch.timestampMs)
        val lrcMatch = matches.first { it.source == TranscriptMatchSource.LYRICS }
        assertEquals(22_000L, lrcMatch.timestampMs)
        val bmMatch = matches.first { it.source == TranscriptMatchSource.BOOKMARK }
        assertEquals(31_000L, bmMatch.timestampMs)
    }

    @Test
    fun transcriptSearch_respectsMaxPerTrackCap() {
        val srt = (1..6).joinToString("\n\n") { i ->
            "$i\n00:00:0$i,000 --> 00:00:0${i + 1},000\nKeyword segment number $i"
        }
        val matches = TranscriptSearchEngine.search(listOf(sampleRecord(transcript = srt)), emptyList(), "keyword", maxPerTrack = 2)
        assertEquals(2, matches.size)
    }

    @Test
    fun showNotesBuilder_buildsMarkdownPlainTextAndBilingualSrt() {
        val rec = sampleRecord(
            summary = "A concise summary of local editing workflows.",
            smartTags = "podcast,local",
            transcript = """
                1
                00:00:02,000 --> 00:00:06,000
                Hello listeners and creators.
            """.trimIndent()
        )
        val chapters = listOf(ChapterMarker(index = 0, startMs = 0L, endMs = 60_000L, title = "Intro"))
        val bookmarks = listOf(BookmarkEntity(recordId = 1L, positionMs = 45_000L, label = "Key Takeaway"))

        val md = ShowNotesBuilder.buildMarkdown(rec, chapters, bookmarks)
        assertTrue(md.contains("# Morning Tech Podcast"))
        assertTrue(md.contains("## Summary"))
        assertTrue(md.contains("## Chapters"))
        assertTrue(md.contains("`00:00` Intro"))
        assertTrue(md.contains("`00:45` Key Takeaway"))
        assertTrue(md.contains("#podcast, #local"))

        val plain = ShowNotesBuilder.buildPlainText(rec, chapters, bookmarks)
        assertTrue(plain.contains("CHAPTERS"))
        assertTrue(plain.contains("00:00 - Intro"))
        assertTrue(plain.contains("KEY MOMENTS"))

        val segments = listOf(
            TranscriptSegment(id = 1, startMs = 0L, endMs = 3_000L, text = "Hello world"),
            TranscriptSegment(id = 2, startMs = 3_000L, endMs = 6_000L, text = "Second line")
        )
        val bilingual = ShowNotesBuilder.buildBilingualSrt(
            segments = segments,
            translations = mapOf(1 to "Hola mundo"),
            includeOriginal = true
        )
        assertTrue(bilingual.contains("Hello world\nHola mundo"))
        assertTrue(bilingual.contains("Second line"))
    }

    @Test
    fun presetBundleCodec_roundTripsAndValidatesSchemaRangesAndEnums() {
        val original = listOf(
            CustomStudioPreset(
                id = "preset-1",
                name = "Warm Podcast",
                format = OutputFormat.FLAC,
                bitrateKbps = 256,
                sampleRateHz = 48000,
                channels = 1,
                normalizeLoudness = true,
                targetLufs = -16.0,
                noiseReduction = true,
                trimSilence = true,
                compressDynamics = true,
                eqEnabled = true,
                eqBands = listOf(2, -1, 0, 3, 1),
                eqQFactors = listOf(0.8f, 1.5f, 1.0f, 2.2f, 0.7f),
                eqFilterTypes = listOf(
                    EqFilterType.LOW_SHELF,
                    EqFilterType.PEAKING,
                    EqFilterType.PEAKING,
                    EqFilterType.PEAKING,
                    EqFilterType.HIGH_SHELF
                ),
                bassBoostStrength = 250,
                vocalEnhancer = true
            )
        )

        val encoded = PresetBundleCodec.encodePresets(original)
        val decoded = PresetBundleCodec.decodePresets(encoded)
        assertNull(decoded.error)
        assertEquals(1, decoded.presets.size)
        val p = decoded.presets.first()
        assertEquals("preset-1", p.id)
        assertEquals(OutputFormat.FLAC, p.format)
        assertEquals(listOf(0.8f, 1.5f, 1.0f, 2.2f, 0.7f), p.eqQFactors)
        assertEquals(EqFilterType.LOW_SHELF, p.eqFilterTypes[0])
        assertEquals(EqFilterType.HIGH_SHELF, p.eqFilterTypes[4])

        // Bad schema version rejected
        val badSchema = PresetBundleCodec.decodePresets("""{"schemaVersion": 99, "presets": []}""")
        assertNotNull(badSchema.error)

        // Out-of-range clamping, invalid enum fallback, duplicate ID deduplication
        val dirtyJson = """
            {
              "schemaVersion": 1,
              "presets": [
                {
                  "id": "dup",
                  "name": "Dirty One",
                  "format": "UNKNOWN_CODEC",
                  "bitrateKbps": 9999,
                  "sampleRateHz": 1000,
                  "channels": 8,
                  "targetLufs": -40.0,
                  "eqBands": [99, -99, 0, 3, 0],
                  "eqQFactors": [0.01, 99.0, 1.0, 1.0, 1.0],
                  "eqFilterTypes": ["BOGUS", "LOW_SHELF", "PEAKING", "PEAKING", "HIGH_SHELF"],
                  "bassBoostStrength": 5000
                },
                {
                  "id": "dup",
                  "name": "Duplicate ID Item"
                }
              ]
            }
        """.trimIndent()
        val dirtyRes = PresetBundleCodec.decodePresets(dirtyJson)
        assertNull(dirtyRes.error)
        assertEquals(2, dirtyRes.presets.size)
        assertTrue(dirtyRes.presets[0].id != dirtyRes.presets[1].id)
        assertEquals(OutputFormat.M4A, dirtyRes.presets[0].format)
        assertEquals(320, dirtyRes.presets[0].bitrateKbps)
        assertEquals(16000, dirtyRes.presets[0].sampleRateHz)
        assertEquals(2, dirtyRes.presets[0].channels)
        assertEquals(-24.0, dirtyRes.presets[0].targetLufs, 0.01)
        assertEquals(12, dirtyRes.presets[0].eqBands[0])
        assertEquals(-12, dirtyRes.presets[0].eqBands[1])
        assertEquals(0.4f, dirtyRes.presets[0].eqQFactors[0], 0.001f)
        assertEquals(4.0f, dirtyRes.presets[0].eqQFactors[1], 0.001f)
        assertEquals(EqFilterType.PEAKING, dirtyRes.presets[0].eqFilterTypes[0])
        assertEquals(1000, dirtyRes.presets[0].bassBoostStrength)
    }

    @Test
    fun eqCurveMath_parametricShelvesAndHeadroomClassification() {
        val lowShelf = EqCurveMath.evaluateResponseCurveDb(
            bandLevelsDb = listOf(8, 0, 0, 0, 0),
            bassBoostStrength = 0,
            vocalEnhancer = false,
            qFactors = List(5) { 0.7f },
            filterTypes = listOf(EqFilterType.LOW_SHELF, EqFilterType.PEAKING, EqFilterType.PEAKING, EqFilterType.PEAKING, EqFilterType.PEAKING)
        )
        assertTrue("Low shelf should strongly boost lowest frequency", lowShelf.first() > 4f)
        assertTrue("Low shelf should leave high end near 0 dB", kotlin.math.abs(lowShelf.last()) < 1f)

        val highShelf = EqCurveMath.evaluateResponseCurveDb(
            bandLevelsDb = listOf(0, 0, 0, 0, 8),
            bassBoostStrength = 0,
            vocalEnhancer = false,
            qFactors = List(5) { 0.7f },
            filterTypes = listOf(EqFilterType.PEAKING, EqFilterType.PEAKING, EqFilterType.PEAKING, EqFilterType.PEAKING, EqFilterType.HIGH_SHELF)
        )
        assertTrue("High shelf should boost top frequency", highShelf.last() > 3f)
        assertTrue("High shelf should leave bass near 0 dB", kotlin.math.abs(highShelf.first()) < 1f)

        // Narrow Q should have less energy away from center than wide Q
        val wideQ = EqCurveMath.evaluateResponseCurveDb(
            bandLevelsDb = listOf(0, 0, 10, 0, 0),
            bassBoostStrength = 0,
            vocalEnhancer = false,
            qFactors = listOf(1f, 1f, 0.5f, 1f, 1f),
            filterTypes = List(5) { EqFilterType.PEAKING }
        )
        val narrowQ = EqCurveMath.evaluateResponseCurveDb(
            bandLevelsDb = listOf(0, 0, 10, 0, 0),
            bassBoostStrength = 0,
            vocalEnhancer = false,
            qFactors = listOf(1f, 1f, 3.8f, 1f, 1f),
            filterTypes = List(5) { EqFilterType.PEAKING }
        )
        assertTrue("Wide Q should lift adjacent mid-bass more than narrow Q", wideQ[18] > narrowQ[18])

        assertEquals(HeadroomStatus.OK, EqCurveMath.classifyHeadroom(-3.5f))
        assertEquals(HeadroomStatus.WARN, EqCurveMath.classifyHeadroom(-0.6f))
        assertEquals(HeadroomStatus.CLIP, EqCurveMath.classifyHeadroom(0.0f))

        val hotSample = EqCurveMath.computeDynamicsMeterSample(
            spectrumBands = List(16) { 0.96f },
            isPlaying = true,
            compressDynamics = false,
            equalizerState = EqualizerState(isEnabled = true, bandLevels = listOf(4, 4, 4, 4, 4))
        )
        assertEquals(HeadroomStatus.CLIP, hotSample.headroomStatus)
        assertTrue(hotSample.momentaryLufs > -20f)
    }

    @Test
    fun fftCalibration_clampsGatesFloorAndSmoothsEma() {
        val raw = FftCalibration(gain = 99f, noiseFloor = 0.8f, smoothing = 0.99f).clamped()
        assertEquals(FftCalibration.MAX_GAIN, raw.gain, 0.001f)
        assertEquals(FftCalibration.MAX_FLOOR, raw.noiseFloor, 0.001f)
        assertEquals(FftCalibration.MAX_SMOOTHING, raw.smoothing, 0.001f)

        val cal = FftCalibration(gain = 1.0f, noiseFloor = 0.20f, smoothing = 0.5f)
        val first = cal.apply(listOf(0.10f, 0.60f), prevSmoothed = null)
        assertEquals("Below floor should clamp to minimum bar", 0.04f, first[0], 0.001f)
        assertEquals(0.50f, first[1], 0.01f)

        val second = cal.apply(listOf(0.10f, 1.0f), prevSmoothed = first)
        assertEquals("EMA smoothing should blend prev and boosted", 0.75f, second[1], 0.01f)
    }

    @Test
    fun audiogramStyleConfig_parsesAndClampsBackgroundSettings() {
        val cfg = AudiogramStyleConfig.fromNames(
            themeName = "NEON_PULSE",
            waveStyleName = "RING",
            captionPositionName = "CENTER",
            captionScaleName = "BOLD",
            backgroundModeName = "CUSTOM_PHOTO",
            backgroundImagePath = "/cache/bg.jpg",
            backgroundBlurRadius = 99f,
            backgroundDimAlpha = -1f
        )
        assertEquals(AudiogramBackgroundMode.CUSTOM_PHOTO, cfg.backgroundMode)
        assertEquals("/cache/bg.jpg", cfg.backgroundImagePath)
        assertEquals(AudiogramStyleConfig.MAX_BLUR_RADIUS, cfg.clampedBlurRadius, 0.001f)
        assertEquals(AudiogramStyleConfig.MIN_DIM_ALPHA, cfg.clampedDimAlpha, 0.001f)

        val fallback = AudiogramStyleConfig.fromNames(
            themeName = null,
            waveStyleName = null,
            captionPositionName = null,
            captionScaleName = null,
            backgroundModeName = "NON_EXISTENT"
        )
        assertEquals(AudiogramBackgroundMode.THEME, fallback.backgroundMode)
        assertEquals(AudiogramStyleConfig.DEFAULT_BLUR_RADIUS, fallback.clampedBlurRadius, 0.001f)
        assertEquals(AudiogramStyleConfig.DEFAULT_DIM_ALPHA, fallback.clampedDimAlpha, 0.001f)
    }
}
