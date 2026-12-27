package com.example

import com.example.data.AudioEntity
import com.example.data.BookmarkEntity
import com.example.data.CustomSmartRule
import com.example.data.CustomSmartRuleCodec
import com.example.dsp.AudioInsightsMath
import com.example.dsp.RecorderState
import com.example.dsp.SpatialReverbCodec
import com.example.dsp.SpatialReverbDsp
import com.example.dsp.SpatialReverbState
import com.example.dsp.SpectrogramAnalyzer
import com.example.export.BookmarkExporter
import com.example.export.PodcastRssExporter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class StudioV10Tests {

    @Test
    fun spectrogramAnalyzerDetectsSinePeakAndNormalizesMagnitudes() {
        val sampleRate = 16_000
        val targetHz = 1000.0
        val totalSamples = sampleRate // 1 second
        val pcm = ShortArray(totalSamples) { i ->
            (sin(2.0 * PI * targetHz * i / sampleRate) * 20_000.0).toInt().toShort()
        }

        val data = SpectrogramAnalyzer.computeFromSamples(
            samples = pcm,
            sampleRateHz = sampleRate,
            targetColumns = 24,
            frequencyBands = 32
        )

        assertTrue("Expected non-empty spectrogram columns", data.columns.isNotEmpty())
        assertTrue("Peak frequency should be near 1kHz, was ${data.peakFrequencyHz}", abs(data.peakFrequencyHz - 1000) <= 450)
        data.columns.forEach { col ->
            assertEquals(32, col.size)
            col.forEach { v ->
                assertTrue("Magnitude out of [0,1]: $v", v in 0f..1f)
            }
        }
    }

    @Test
    fun audioInsightsMathFindsPeakRingtoneWindowAndEnergy() {
        val waveform = List(100) { idx ->
            if (idx in 60..89) 0.92f else 0.12f
        }
        val peak = AudioInsightsMath.findPeakWindowFromWaveform(
            waveform = waveform,
            durationMs = 100_000L,
            windowMs = 30_000L
        )
        assertTrue("Peak start should be near 60s, was ${peak.startMs}", abs(peak.startMs - 60_000L) <= 2_000L)
        assertEquals(30_000L, peak.endMs - peak.startMs)
        assertEquals("Full / Loud", AudioInsightsMath.classifyWaveformEnergy(List(40) { 0.85f }))
        assertEquals("Soft / Ambient", AudioInsightsMath.classifyWaveformEnergy(List(40) { 0.15f }))
        assertEquals("Balanced", AudioInsightsMath.classifyWaveformEnergy(List(40) { 0.40f }))
    }

    @Test
    fun audioInsightsMathEstimatesPeriodicBpm() {
        val sampleRate = 8_000
        val seconds = 8
        val pcm = ShortArray(sampleRate * seconds)
        val beatIntervalSamples = sampleRate / 2 // 120 BPM
        var pos = 0
        while (pos < pcm.size) {
            for (k in 0 until 200) {
                if (pos + k < pcm.size) {
                    pcm[pos + k] = ((200 - k) * 140).coerceAtMost(28_000).toShort()
                }
            }
            pos += beatIntervalSamples
        }
        val est = AudioInsightsMath.estimateBpmFromSamples(pcm, sampleRate)
        assertTrue("BPM should be in 60..180, was ${est.bpm}", est.bpm in 60..180)
        assertTrue("Expected near 120 BPM, was ${est.bpm}", abs(est.bpm - 120) <= 10)
    }

    @Test
    fun spatialReverbDspCodecAndMonoFoldWork() {
        val orig = SpatialReverbState(stereoWidth = 1.4f, balance = -0.35f, reverbMix = 0.2f)
        val decoded = SpatialReverbCodec.decode(SpatialReverbCodec.encode(orig))
        assertEquals(orig.stereoWidth, decoded.stereoWidth, 0.01f)
        assertEquals(orig.balance, decoded.balance, 0.01f)
        assertEquals(orig.reverbMix, decoded.reverbMix, 0.01f)
        assertEquals(SpatialReverbState(), SpatialReverbCodec.decode("{bad"))

        // Mono-fold: stereoWidth = 0f -> L == R for asymmetric stereo input
        val stereo = ShortArray(200) { idx -> if (idx % 2 == 0) 20_000 else -10_000 }
        val folded = SpatialReverbDsp.processInterleaved(
            samples = stereo,
            channels = 2,
            sampleRateHz = 44_100,
            state = SpatialReverbState(stereoWidth = 0f, balance = 0f, reverbMix = 0f)
        )
        for (i in 0 until folded.size step 2) {
            assertEquals(folded[i], folded[i + 1])
        }

        // Hard left balance silences right channel
        val hardLeft = SpatialReverbDsp.processInterleaved(
            samples = stereo,
            channels = 2,
            sampleRateHz = 44_100,
            state = SpatialReverbState(stereoWidth = 1f, balance = -1f, reverbMix = 0f)
        )
        assertEquals(0, hardLeft[1].toInt())

        // Reverb generates a non-zero tail after an impulse
        val impulse = ShortArray(8_000)
        impulse[0] = 28_000
        impulse[1] = 28_000
        val wet = SpatialReverbDsp.processInterleaved(
            samples = impulse,
            channels = 2,
            sampleRateHz = 44_100,
            state = SpatialReverbState(stereoWidth = 1f, balance = 0f, reverbMix = 0.35f)
        )
        val tailEnergy = wet.drop(2000).sumOf { abs(it.toInt()) }
        assertTrue("Expected audible reverb tail energy, got $tailEnergy", tailEnergy > 0)
    }

    @Test
    fun podcastRssExporterProducesEscapedRss2Feed() {
        val ep = sampleRecord(id = 7L, title = "Q&A <Special>", format = "m4a", durationMs = 3_665_000L)
        val xml = PodcastRssExporter.buildFeedXml(
            channelTitle = "Tech & Audio",
            channelDescription = "Daily studio tips",
            author = "Alex",
            episodes = listOf(ep)
        )
        assertTrue(xml.contains("""<rss version="2.0" xmlns:itunes="http://www.itunes.com/dtds/podcast-1.0.dtd">"""))
        assertTrue(xml.contains("<title>Tech &amp; Audio</title>"))
        assertTrue(xml.contains("<title>Q&amp;A &lt;Special&gt;</title>"))
        assertTrue(xml.contains("<itunes:duration>01:01:05</itunes:duration>"))
        assertTrue(xml.contains("""type="audio/mp4""""))
    }

    @Test
    fun bookmarkExporterFormatsCsvAndMarkdownWithEscaping() {
        val bookmarks = listOf(
            BookmarkEntity(id = 1, recordId = 10, positionMs = 65_000L, label = "Key, \"quote\""),
            BookmarkEntity(id = 2, recordId = 10, positionMs = 5_000L, label = "Intro")
        )
        val csv = BookmarkExporter.toCsv("My, Episode", bookmarks)
        assertTrue(csv.contains("track,timestamp,milliseconds,label"))
        assertTrue(csv.contains("\"My, Episode\",00:05,5000,Intro"))
        assertTrue(csv.contains("\"Key, \"\"quote\"\"\""))

        val md = BookmarkExporter.toMarkdown("Demo", bookmarks)
        assertTrue(md.contains("## Bookmarks — Demo"))
        assertTrue(md.contains("- **00:05** — Intro"))
        assertTrue(md.contains("- **01:05** — Key, \"quote\""))
    }

    @Test
    fun customSmartRuleCodecRoundTripsAndMatchesTracks() {
        val rule = CustomSmartRule(
            id = "r1",
            name = "Fav WAVs",
            keyword = "studio",
            formatFilter = "WAV",
            minDurationSec = 60,
            favoritesOnly = true
        )
        val decoded = CustomSmartRuleCodec.decode(CustomSmartRuleCodec.encode(listOf(rule)))
        assertEquals(1, decoded.size)
        assertEquals(rule, decoded.first())
        assertTrue(CustomSmartRuleCodec.decode("invalid-json").isEmpty())

        val matching = sampleRecord(id = 1, title = "Studio Take", format = "wav", durationMs = 90_000L, isFavorite = true)
        val wrongFmt = sampleRecord(id = 2, title = "Studio Take", format = "mp3", durationMs = 90_000L, isFavorite = true)
        val tooShort = sampleRecord(id = 3, title = "Studio Take", format = "wav", durationMs = 20_000L, isFavorite = true)

        assertTrue(rule.matches(matching))
        assertFalse(rule.matches(wrongFmt))
        assertFalse(rule.matches(tooShort))
    }

    @Test
    fun recorderStateV10DefaultsAreSafe() {
        val rs = RecorderState()
        assertEquals(0f, rs.inputGainDb, 0.001f)
        assertFalse(rs.isClipping)
        assertEquals(-60f, rs.peakDbfs, 0.01f)
    }

    private fun sampleRecord(
        id: Long,
        title: String,
        format: String,
        durationMs: Long,
        isFavorite: Boolean = false
    ) = AudioEntity(
        id = id,
        title = title,
        artist = "Tester",
        album = "Unit Suite",
        originalFileName = "$title.$format",
        outputFileName = "out_$id.$format",
        filePath = "/tmp/out_$id.$format",
        uriString = "file:///tmp/out_$id.$format",
        format = format,
        bitrateKbps = 192,
        sampleRateHz = 44_100,
        channels = 2,
        durationMs = durationMs,
        fileSizeBytes = 123_456L,
        favorite = isFavorite
    )
}
