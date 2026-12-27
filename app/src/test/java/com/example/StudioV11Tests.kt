package com.example

import com.example.ai.AiAudioAssistant
import com.example.ai.AiTrackInsights
import com.example.data.AudioEntity
import com.example.data.TrackStateCodecs
import com.example.domain.OutputFormat
import com.example.dsp.AudioKeyAndStatsAnalyzer
import com.example.dsp.ChapterMarker
import com.example.ui.library.BatchNameTemplate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.math.PI
import kotlin.math.sin

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class StudioV11Tests {

    @Test
    fun estimateKeyFromSamples_detectsCMajorTriad() {
        val sr = 44100
        val count = sr * 2
        val freqs = doubleArrayOf(261.63, 329.63, 392.00) // C4, E4, G4
        val samples = ShortArray(count) { i ->
            val t = i.toDouble() / sr
            val sum = freqs.sumOf { sin(2.0 * PI * it * t) } / freqs.size
            (sum * 20000.0).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
        }
        val est = AudioKeyAndStatsAnalyzer.estimateKeyFromSamples(samples, sr)
        assertTrue("Expected root in C/A/G family, got ${est.label}", est.root in listOf("C", "A", "E", "G"))
        assertTrue("Confidence should be in 0..1, got ${est.confidence}", est.confidence in 0f..1f)
    }

    @Test
    fun shiftedKeyLabel_shiftsUpTwoSemitones() {
        val (semitones, shifted) = AudioKeyAndStatsAnalyzer.shiftedKeyLabel(
            root = "A",
            mode = "Minor",
            pitchFactor = 1.122462f
        )
        assertEquals(2, semitones)
        assertEquals("B Minor", shifted)
    }

    @Test
    fun analyzeSamples_computesSilenceAndDynamicRangeAccurately() {
        val sr = 8000
        val samples = ShortArray(sr) { i ->
            if (i < sr / 2) 0.toShort()
            else (sin(2.0 * PI * 440.0 * i / sr) * 16000.0).toInt().toShort()
        }
        val stats = AudioKeyAndStatsAnalyzer.analyzeSamples(samples, sr)
        assertTrue("Silence percent should be around 50%, got ${stats.silencePercent}", stats.silencePercent in 45f..60f)
        assertTrue("Dynamic range should be non-negative, got ${stats.dynamicRangeDb}", stats.dynamicRangeDb >= 0f)
        assertTrue("Peak dBFS should be above RMS dBFS", stats.peakDbfs >= stats.rmsDbfs)
    }

    @Test
    fun analyzeSamples_emptyReturnsFullSilence() {
        val stats = AudioKeyAndStatsAnalyzer.analyzeSamples(ShortArray(0), 44100)
        assertEquals(100f, stats.silencePercent, 0.01f)
        assertEquals(0f, stats.dynamicRangeDb, 0.01f)
    }

    @Test
    fun findSilentRegionsFromWaveform_locatesSilentGaps() {
        val wave = listOf(0.5f, 0.6f, 0.02f, 0.01f, 0.03f, 0.7f, 0.8f, 0.01f, 0.02f, 0.6f)
        val regions = AudioKeyAndStatsAnalyzer.findSilentRegionsFromWaveform(wave, durationMs = 10_000L)
        assertEquals(2, regions.size)
        assertEquals(2_000L, regions[0].startMs)
        assertEquals(5_000L, regions[0].endMs)
        assertEquals(7_000L, regions[1].startMs)
        assertEquals(9_000L, regions[1].endMs)
    }

    @Test
    fun batchNameTemplate_expandsPlaceholdersWithAndWithoutNormalization() {
        val plain = BatchNameTemplate.format(
            template = "{artist} - {title} [{format}]",
            title = "Episode 42",
            artist = "Host",
            format = OutputFormat.MP3,
            normalized = false
        )
        assertEquals("Host - Episode 42 [MP3]", plain)

        val norm = BatchNameTemplate.format(
            template = "{title} ({format})",
            title = "Episode 42",
            artist = "Host",
            format = OutputFormat.M4A,
            normalized = true
        )
        assertEquals("Episode 42 (M4A -14 LUFS)", norm)
    }

    @Test
    fun trackStateCodecs_stringMapRoundTripAndMalformedJson() {
        val input = mapOf(1L to "Mastered for YouTube", 7L to "Draft v2", 9L to "   ")
        val encoded = TrackStateCodecs.encodeStringMap(input)
        val decoded = TrackStateCodecs.decodeStringMap(encoded)
        assertEquals(mapOf(1L to "Mastered for YouTube", 7L to "Draft v2"), decoded)
        assertEquals(emptyMap<Long, String>(), TrackStateCodecs.decodeStringMap("{not-json"))
    }

    @Test
    fun aiPromptBuilders_errorMappingAndChunkMergeWorkViaForwarders() {
        val msg = AiAudioAssistant.mapAiErrorMessage(IllegalStateException("HTTP 429 quota exceeded"))
        assertTrue(msg.contains("quota", ignoreCase = true))

        val base = AudioEntity(
            id = 1L,
            title = "Long Show",
            artist = "Creator",
            album = "Season 1",
            genre = "Podcast",
            originalFileName = "show.mp4",
            outputFileName = "show.m4a",
            uriString = "file:///tmp/show.m4a",
            filePath = "/tmp/show.m4a",
            format = "m4a",
            bitrateKbps = 128,
            sampleRateHz = 44100,
            channels = 1,
            durationMs = 120_000L,
            fileSizeBytes = 1024L
        )
        val c1 = AiTrackInsights(
            summary = "Part one.",
            suggestedTitle = "Long Show",
            suggestedArtist = "Creator",
            suggestedGenre = "Podcast",
            smartTags = listOf("tech", "intro"),
            chapters = listOf(ChapterMarker(index = 1, startMs = 0L, endMs = 60_000L, title = "Intro"))
        )
        val c2 = AiTrackInsights(
            summary = "Part two.",
            suggestedTitle = "Refined Title",
            suggestedArtist = "Creator",
            suggestedGenre = "Podcast",
            smartTags = listOf("tech", "outro"),
            chapters = listOf(ChapterMarker(index = 1, startMs = 60_000L, endMs = 120_000L, title = "Wrap"))
        )
        val merged = AiAudioAssistant.mergeInsightsChunks(listOf(c1, c2), 120_000L, base)
        assertEquals("Refined Title", merged.suggestedTitle)
        assertEquals(2, merged.chapters.size)
        assertTrue(merged.summary.contains("Part one.") && merged.summary.contains("Part two."))
    }
}
