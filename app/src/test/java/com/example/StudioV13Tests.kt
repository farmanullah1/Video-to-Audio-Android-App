package com.example

import com.example.data.AudioEntity
import com.example.domain.LibraryHealthChecker
import com.example.dsp.AutoFadeAndTrimMath
import com.example.dsp.FadeCurve
import com.example.text.CueTimingMath
import com.example.text.TranscriptSegment
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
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
class StudioV13Tests {

    @Test
    fun autoTrimBounds_stripsSilenceWithPadding() {
        val wf = List(100) { i -> if (i in 20..79) 0.5f else 0.01f }
        val bounds = AutoFadeAndTrimMath.findActiveContentBounds(
            waveform = wf,
            durationMs = 10_000L,
            threshold = 0.055f,
            padMs = 150L
        )
        assertNotNull(bounds)
        assertEquals(1850L, bounds!!.first)
        assertEquals(8150L, bounds.second)
    }

    @Test
    fun autoTrimBounds_returnsNullForSilence() {
        val silent = List(50) { 0.005f }
        assertNull(AutoFadeAndTrimMath.findActiveContentBounds(silent, 10_000L))
    }

    @Test
    fun fadeEnvelope_attenuatesEdgesForAllCurves() {
        val input = ShortArray(16_000) { 20_000 }
        FadeCurve.entries.forEach { curve ->
            val out = AutoFadeAndTrimMath.applyFadeEnvelope(
                samples = input,
                sampleRateHz = 16_000,
                channels = 1,
                fadeInMs = 200,
                fadeOutMs = 200,
                curve = curve
            )
            assertEquals("Start should fade from 0 for $curve", 0, out.first().toInt())
            assertTrue("End should fade near 0 for $curve", abs(out.last().toInt()) < 100)
            assertEquals("Midpoint should stay untouched for $curve", 20_000, out[8_000].toInt())
        }
    }

    @Test
    fun stereoMetrics_detectsMonoInvertedPhaseAndBalance() {
        val n = 400
        val same = ShortArray(n * 2)
        val inverted = ShortArray(n * 2)
        val leftHeavy = ShortArray(n * 2)
        for (i in 0 until n) {
            val s = (sin(2.0 * PI * 440.0 * i / 16_000.0) * 16_000).toInt().toShort()
            same[i * 2] = s
            same[i * 2 + 1] = s

            inverted[i * 2] = s
            inverted[i * 2 + 1] = (-s.toInt()).toShort()

            leftHeavy[i * 2] = s
            leftHeavy[i * 2 + 1] = (s / 4).toShort()
        }

        val mSame = AutoFadeAndTrimMath.computeStereoMetrics(same, 2)
        assertTrue(mSame.phaseCorrelation > 0.99f)
        assertFalse(mSame.hasPhaseWarning)
        assertEquals(0f, mSame.balance, 0.01f)

        val mInv = AutoFadeAndTrimMath.computeStereoMetrics(inverted, 2)
        assertTrue(mInv.phaseCorrelation < -0.99f)
        assertTrue(mInv.hasPhaseWarning)

        val mLeft = AutoFadeAndTrimMath.computeStereoMetrics(leftHeavy, 2)
        assertTrue(mLeft.balance < -0.4f)
    }

    @Test
    fun cueTimingMath_shiftsSrtAndClampsAtZero() {
        val srt = """
            1
            00:00:00,200 --> 00:00:01,500
            Hello

            2
            00:00:02,000 --> 00:00:03,000
            World
        """.trimIndent()

        val forward = CueTimingMath.shiftSrt(srt, 500L)
        assertTrue(forward.contains("00:00:00,700 --> 00:00:02,000"))

        val backward = CueTimingMath.shiftSrt(srt, -1000L)
        assertTrue(backward.contains("00:00:00,000 --> 00:00:01,300"))
    }

    @Test
    fun cueTimingMath_shiftsLrcTimestamps() {
        val lrc = "[00:01.00]First line\n[00:05.50]Second line"
        val shifted = CueTimingMath.shiftLrc(lrc, 1000L)
        assertTrue(shifted.contains("[00:02.00]First line"))
        assertTrue(shifted.contains("[00:06.50]Second line"))
    }

    @Test
    fun cueTimingMath_mergesAdjacentShortCuesAndReindexes() {
        val cues = listOf(
            TranscriptSegment(id = 1, startMs = 0L, endMs = 600L, text = "Hi"),
            TranscriptSegment(id = 2, startMs = 800L, endMs = 1500L, text = "there"),
            TranscriptSegment(id = 3, startMs = 5000L, endMs = 8000L, text = "Long segment")
        )
        val merged = CueTimingMath.mergeShortCues(cues, minDurationMs = 1200L, maxGapMs = 600L)
        assertEquals(2, merged.size)
        assertEquals(1, merged[0].id)
        assertEquals("Hi there", merged[0].text)
        assertEquals(0L, merged[0].startMs)
        assertEquals(1500L, merged[0].endMs)
        assertEquals(2, merged[1].id)
        assertEquals("Long segment", merged[1].text)
    }

    @Test
    fun sanitizeExportFileName_stripsReservedCharacters() {
        assertEquals("Ep_12_Best_of_2026", CueTimingMath.sanitizeExportFileName("Ep 12: Best/of*2026?!"))
        assertEquals("fallback", CueTimingMath.sanitizeExportFileName("   ///   ", "fallback"))
    }

    @Test
    fun libraryHealthChecker_separatesHealthyAndMissingRecords() {
        val a = AudioEntity(
            id = 1L,
            title = "Exists",
            originalFileName = "exists.mp4",
            outputFileName = "exists.m4a",
            filePath = "/tmp/exists.m4a",
            uriString = "file:///tmp/exists.m4a",
            format = "M4A",
            bitrateKbps = 192,
            sampleRateHz = 44100,
            channels = 2,
            durationMs = 5000L,
            fileSizeBytes = 1024L
        )
        val b = a.copy(id = 2L, title = "Gone", filePath = "/tmp/gone.m4a")
        val report = LibraryHealthChecker.inspect(listOf(a, b)) { path -> path.contains("exists") }
        assertEquals(1, report.healthyCount)
        assertEquals(1, report.missingCount)
        assertTrue(report.hasIssues)
        assertEquals(2L, report.missingRecords.first().id)
    }
}
