package com.example

import com.example.data.AudioEntity
import com.example.domain.NearDuplicateDetector
import com.example.dsp.BiquadFilterMath
import com.example.dsp.ChapterMarker
import com.example.dsp.DeadAirRemover
import com.example.dsp.HumNotchPreset
import com.example.dsp.TapTempoMath
import com.example.export.CaptionAndCueExporter
import com.example.export.TrackSpecReportExporter
import com.example.search.TranscriptMatchSource
import com.example.search.TranscriptSearchEngine
import com.example.text.TranscriptSegment
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.math.PI
import kotlin.math.sin
import kotlin.math.sqrt

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class StudioV12Tests {

    private fun makeRecord(
        id: Long,
        title: String,
        durationMs: Long,
        waveformCsv: String
    ) = AudioEntity(
        id = id,
        title = title,
        artist = "Test Artist",
        album = "Test Album",
        originalFileName = "$title.mp4",
        outputFileName = "$title.m4a",
        filePath = "/tmp/$title.m4a",
        uriString = "file:///tmp/$title.m4a",
        format = "m4a",
        bitrateKbps = 192,
        sampleRateHz = 44_100,
        channels = 2,
        durationMs = durationMs,
        fileSizeBytes = 1024L * 512L,
        waveformPoints = waveformCsv
    )

    private fun rms(samples: ShortArray, skipFrames: Int = 0): Double {
        if (samples.size <= skipFrames) return 0.0
        var sum = 0.0
        val n = samples.size - skipFrames
        for (i in skipFrames until samples.size) {
            val v = samples[i].toDouble()
            sum += v * v
        }
        return sqrt(sum / n)
    }

    @Test
    fun humNotch60Hz_attenuates60HzAndPreserves1kHz() {
        val sr = 8_000
        val n = sr // 1 second
        val hum = ShortArray(n) { i ->
            (sin(2.0 * PI * 60.0 * i / sr) * 16_000.0).toInt().toShort()
        }
        val tone = ShortArray(n) { i ->
            (sin(2.0 * PI * 1000.0 * i / sr) * 16_000.0).toInt().toShort()
        }
        val humRmsBefore = rms(hum, 1000)
        val toneRmsBefore = rms(tone, 1000)

        val humFiltered = BiquadFilterMath.applyHumNotch(hum, channels = 1, sampleRateHz = sr, preset = HumNotchPreset.HUM_60HZ)
        val toneFiltered = BiquadFilterMath.applyHumNotch(tone, channels = 1, sampleRateHz = sr, preset = HumNotchPreset.HUM_60HZ)

        val humRmsAfter = rms(humFiltered, 2000)
        val toneRmsAfter = rms(toneFiltered, 2000)
        assertTrue("Expected 60Hz hum heavily attenuated ($humRmsAfter vs $humRmsBefore)", humRmsAfter < humRmsBefore * 0.25)
        assertTrue("Expected 1kHz tone preserved ($toneRmsAfter vs $toneRmsBefore)", toneRmsAfter > toneRmsBefore * 0.85)
    }

    @Test
    fun deadAirRemover_compactsLongPauseAndEstimatesSavings() {
        val sr = 8_000
        // 0.4s speech + 1.4s silence + 0.4s speech = 2.2s
        val total = (sr * 2.2).toInt()
        val samples = ShortArray(total) { i ->
            val t = i.toDouble() / sr
            if (t < 0.4 || t >= 1.8) (sin(2.0 * PI * 440.0 * t) * 14_000.0).toInt().toShort() else 0
        }
        val result = DeadAirRemover.removeDeadAir(
            samples = samples,
            sampleRateHz = sr,
            channels = 1,
            thresholdDb = -38f,
            minSilenceMs = 700,
            keepPauseMs = 220
        )
        assertEquals(1, result.cutCount)
        assertTrue("Expected > 1000ms removed, got ${result.removedMs}", result.removedMs in 950L..1300L)
        assertTrue(result.samples.size < samples.size)

        val wf = List(22) { idx -> if (idx in 4..17) 0.01f else 0.7f }
        val est = DeadAirRemover.estimateSavingsFromWaveform(wf, durationMs = 2200L)
        assertEquals(1, est.pauseCount)
        assertTrue("Expected positive waveform savings, got ${est.estimatedRemovedMs}", est.estimatedRemovedMs > 900L)
    }

    @Test
    fun tapTempoMath_computesBpmAndSnapsLoopRange() {
        val bpm = TapTempoMath.computeBpm(listOf(0L, 500L, 1000L, 1500L))
        assertEquals(120, bpm)

        val snapped = TapTempoMath.snapMsToBeatGrid(timestampMs = 520L, bpm = 120, beatsPerStep = 1)
        assertEquals(500L, snapped)

        val (startMs, endMs) = TapTempoMath.alignedLoopRange(anchorMs = 2100L, bpm = 120, bars = 2, durationMs = 20_000L)
        assertEquals(2000L, startMs)
        assertEquals(6000L, endMs)
    }

    @Test
    fun captionAndCueExporter_formatsWebVttAndCueSheets() {
        val segs = listOf(
            TranscriptSegment(id = 1, startMs = 0L, endMs = 2500L, text = "Hello world"),
            TranscriptSegment(id = 2, startMs = 65_120L, endMs = 70_000L, text = "Second cue")
        )
        val vtt = CaptionAndCueExporter.toWebVtt(segs)
        assertTrue(vtt.startsWith("WEBVTT"))
        assertTrue(vtt.contains("00:00:00.000 --> 00:00:02.500"))
        assertTrue(vtt.contains("00:01:05.120 --> 00:01:10.000"))

        val chapters = listOf(
            ChapterMarker(index = 1, startMs = 0L, endMs = 60_500L, title = "Intro"),
            ChapterMarker(index = 2, startMs = 60_500L, endMs = 120_000L, title = "Main Topic")
        )
        val cue = CaptionAndCueExporter.toCueSheet("My \"Show\"", "Host", "show.mp3", "mp3", chapters)
        assertTrue(cue.contains("FILE \"show.mp3\" MP3"))
        assertTrue(cue.contains("TRACK 01 AUDIO"))
        assertTrue(cue.contains("INDEX 01 00:00:00"))
        assertTrue(cue.contains("INDEX 01 01:00:37"))
    }

    @Test
    fun trackSpecReportExporter_buildsMarkdownAndEscapedHtml() {
        val rec = makeRecord(1L, "Ep <1> & Mix", 90_000L, "0.2,0.5,0.8,0.4,0.6")
        val chs = listOf(ChapterMarker(index = 1, startMs = 0L, endMs = 45_000L, title = "Opening & News"))
        val md = TrackSpecReportExporter.buildMarkdown(rec, chs, "Master", "Tightened vocal bed", bpm = 118, musicalKey = "C Major")
        assertTrue(md.contains("# Ep <1> & Mix"))
        assertTrue(md.contains("`Master`"))
        assertTrue(md.contains("118 BPM"))
        assertTrue(md.contains("C Major"))
        assertTrue(md.contains("Opening & News"))

        val html = TrackSpecReportExporter.buildHtml(rec, chs, "Master", "Line1\n<script>", bpm = 118, musicalKey = "C Major")
        assertTrue(html.contains("Ep &lt;1&gt; &amp; Mix"))
        assertTrue(html.contains("&lt;script&gt;"))
        assertTrue(html.contains("Opening &amp; News"))
    }

    @Test
    fun nearDuplicateDetector_matchesSimilarPairsAndRejectsDifferent() {
        val a = makeRecord(1L, "Take A", 10_000L, "0.1,0.5,0.9,0.4,0.2,0.7,0.8,0.3")
        val b = makeRecord(2L, "Take B", 10_400L, "0.11,0.52,0.88,0.39,0.21,0.69,0.81,0.31")
        val c = makeRecord(3L, "Different", 10_200L, "0.9,0.1,0.05,0.9,0.8,0.1,0.05,0.9")
        val d = makeRecord(4L, "Longer", 25_000L, "0.1,0.5,0.9,0.4,0.2,0.7,0.8,0.3")

        val pairs = NearDuplicateDetector.findNearDuplicates(listOf(a, b, c, d))
        assertEquals(1, pairs.size)
        assertEquals(1L, pairs[0].trackA.id)
        assertEquals(2L, pairs[0].trackB.id)
        assertTrue(pairs[0].similarity > 0.99f)
    }

    @Test
    fun transcriptSearchEngine_matchesPrivateTrackNotes() {
        val rec = makeRecord(42L, "Studio Session", 60_000L, "0.3,0.4,0.5")
        val matches = TranscriptSearchEngine.search(
            records = listOf(rec),
            bookmarks = emptyList(),
            query = "de-esser",
            trackNotes = mapOf(42L to "Boost 3kHz slightly and tighten de-esser before final")
        )
        val noteMatch = matches.firstOrNull { it.source == TranscriptMatchSource.NOTES }
        assertNotNull("Expected NOTES match", noteMatch)
        assertEquals(42L, noteMatch?.recordId)
        assertTrue(noteMatch?.snippet?.contains("de-esser") == true)
    }
}
