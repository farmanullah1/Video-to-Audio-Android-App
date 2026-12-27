package com.example

import com.example.data.MultiTrackMixDraft
import com.example.data.MultiTrackMixDraftStore
import com.example.domain.EditHistoryStack
import com.example.domain.EditSnapshot
import com.example.domain.Effects
import com.example.domain.OutputFormat
import com.example.dsp.ChapterMarker
import com.example.dsp.ClarityDynamicsCodec
import com.example.dsp.ClarityDynamicsState
import com.example.dsp.DeEsserConfig
import com.example.dsp.FadeCurveType
import com.example.dsp.GainEnvelopeCodec
import com.example.dsp.GainEnvelopeConfig
import com.example.dsp.GainKeyframe
import com.example.dsp.LoudnessReportAnalyzer
import com.example.dsp.MasteringMacro
import com.example.dsp.MixLane
import com.example.dsp.MixLaneRole
import com.example.dsp.NoiseGateConfig
import com.example.dsp.VocalClarityConfig
import com.example.export.ChapterAtomWriter
import com.example.text.ShowNotesBuilder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.sin

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class StudioV8Tests {

    @Test
    fun gainEnvelopeCodec_roundTripsAndHandlesMalformedJson() {
        val original = GainEnvelopeConfig(
            fadeInMs = 1500L,
            fadeOutMs = 2200L,
            fadeInCurve = FadeCurveType.LOGARITHMIC,
            fadeOutCurve = FadeCurveType.S_CURVE,
            keyframes = listOf(
                GainKeyframe(timeFraction = 0.2f, gainDb = -3.5f),
                GainKeyframe(timeFraction = 0.8f, gainDb = 4.0f)
            )
        )
        val encoded = GainEnvelopeCodec.encode(original)
        val decoded = GainEnvelopeCodec.decode(encoded)
        assertEquals(1500L, decoded.fadeInMs)
        assertEquals(2200L, decoded.fadeOutMs)
        assertEquals(FadeCurveType.LOGARITHMIC, decoded.fadeInCurve)
        assertEquals(FadeCurveType.S_CURVE, decoded.fadeOutCurve)
        assertEquals(2, decoded.keyframes.size)
        assertEquals(-3.5f, decoded.keyframes[0].gainDb, 0.01f)

        val mapEncoded = GainEnvelopeCodec.encodeMap(mapOf(42L to original))
        val mapDecoded = GainEnvelopeCodec.decodeMap(mapEncoded)
        assertEquals(1, mapDecoded.size)
        assertEquals(1500L, mapDecoded[42L]?.fadeInMs)

        // Malformed inputs safely return defaults
        assertFalse(GainEnvelopeCodec.decode("{bad json").hasActiveEnvelope)
        assertTrue(GainEnvelopeCodec.decodeMap("not-json").isEmpty())
    }

    @Test
    fun clarityDynamicsCodec_roundTripsAndHandlesMalformedJson() {
        val state = ClarityDynamicsState(
            noiseGate = NoiseGateConfig(enabled = true, thresholdDb = -38f, floorDb = -28f),
            deEsser = DeEsserConfig(enabled = true, centerFreqHz = 6800f, thresholdDb = -20f, maxReductionDb = 9f),
            vocalClarity = VocalClarityConfig(enabled = true, presenceAmount = 0.7f, warmthAmount = 0.3f),
            activeMacro = MasteringMacro.CLEAN_VOICE
        )
        val decoded = ClarityDynamicsCodec.decode(ClarityDynamicsCodec.encode(state))
        assertTrue(decoded.noiseGate.enabled)
        assertEquals(-38f, decoded.noiseGate.thresholdDb, 0.01f)
        assertTrue(decoded.deEsser.enabled)
        assertEquals(6800f, decoded.deEsser.centerFreqHz, 0.01f)
        assertTrue(decoded.vocalClarity.enabled)
        assertEquals(MasteringMacro.CLEAN_VOICE, decoded.activeMacro)

        assertFalse(ClarityDynamicsCodec.decode("broken").hasActiveProcessing)
    }

    @Test
    fun effects_reflectsClarityAndEnvelopeInFlags() {
        assertFalse(Effects().hasMasteringFx())
        assertFalse(Effects().any())

        val withEnv = Effects(gainEnvelope = GainEnvelopeConfig(fadeInMs = 1000L))
        assertTrue(withEnv.hasMasteringFx())
        assertTrue(withEnv.any())

        val withClarity = Effects(
            clarityDynamics = ClarityDynamicsState(noiseGate = NoiseGateConfig(enabled = true))
        )
        assertTrue(withClarity.hasMasteringFx())
        assertTrue(withClarity.any())
    }

    @Test
    fun loudnessReportAnalyzer_detectsQuietHealthyAndClipping() {
        val sampleRate = 8000
        val quiet = ShortArray(sampleRate) { i -> (sin(2.0 * PI * 440.0 * i / sampleRate) * 200).toInt().toShort() }
        val quietReport = LoudnessReportAnalyzer.analyzeSamples(quiet)
        assertFalse(quietReport.isClipping)
        assertTrue(quietReport.integratedLufs < -30.0)

        val clip = ShortArray(sampleRate) { i -> if (i % 2 == 0) Short.MAX_VALUE else (-Short.MAX_VALUE).toShort() }
        val clipReport = LoudnessReportAnalyzer.analyzeSamples(clip)
        assertTrue(clipReport.isClipping)
        assertTrue(clipReport.peakDbfs > -0.5)
        assertTrue(clipReport.platformReadiness.any { it.platform.contains("Spotify") })

        val waveReport = LoudnessReportAnalyzer.estimateFromWaveform(
            listOf(0f, 0.001f, 0.45f, 0.6f, 0.5f, 0.35f)
        )
        assertTrue(waveReport.silencePercent > 0f)
        assertFalse(waveReport.isClipping)
        assertTrue(waveReport.platformReadiness.isNotEmpty())
    }

    @Test
    fun chapterAtomWriter_buildsId3FramesAndChplAtomAndEmbedsInMp3() {
        val chapters = listOf(
            ChapterMarker(index = 1, startMs = 0L, endMs = 30_000L, title = "Intro"),
            ChapterMarker(index = 2, startMs = 30_000L, endMs = 90_000L, title = "Deep Dive")
        )
        val frames = ChapterAtomWriter.buildId3ChapterFrames(chapters, totalDurationMs = 90_000L)
        assertTrue(frames.isNotEmpty())
        val asAscii = String(frames, Charsets.ISO_8859_1)
        assertTrue(asAscii.contains("CTOC"))
        assertTrue(asAscii.contains("CHAP"))
        assertTrue(asAscii.contains("Intro"))
        assertTrue(asAscii.contains("Deep Dive"))

        val chpl = ChapterAtomWriter.buildMp4ChplAtom(chapters)
        assertTrue(chpl.size > 16)
        val size = ByteBuffer.wrap(chpl, 0, 4).order(ByteOrder.BIG_ENDIAN).int
        assertEquals(chpl.size, size)
        assertEquals("chpl", String(chpl, 4, 4, Charsets.ISO_8859_1))

        val tmp = File.createTempFile("v8_chap_test", ".mp3")
        try {
            tmp.writeBytes(byteArrayOf(0xFF.toByte(), 0xFB.toByte(), 0x90.toByte(), 0x00, 0x11, 0x22))
            val origLen = tmp.length()
            assertTrue(ChapterAtomWriter.embedChaptersInMp3(tmp, chapters, 90_000L))
            val bytes = tmp.readBytes()
            assertEquals("ID3", String(bytes, 0, 3, Charsets.ISO_8859_1))
            assertTrue(bytes.size > origLen)
            // Embed again on a file that already has an ID3 header
            assertTrue(ChapterAtomWriter.embedChaptersInMp3(tmp, chapters, 90_000L))
        } finally {
            tmp.delete()
        }
    }

    @Test
    fun showNotesBuilder_buildsYouTubeTimestamps() {
        val empty = ShowNotesBuilder.buildYouTubeTimestampChapters(emptyList())
        assertEquals("00:00 Intro", empty)

        val autoIntro = ShowNotesBuilder.buildYouTubeTimestampChapters(
            listOf(
                ChapterMarker(2, 125_000L, 200_000L, "Chorus"),
                ChapterMarker(1, 65_000L, 125_000L, "Verse")
            )
        )
        assertEquals("00:00 Intro\n01:05 Verse\n02:05 Chorus", autoIntro)

        val keepsZero = ShowNotesBuilder.buildYouTubeTimestampChapters(
            listOf(
                ChapterMarker(1, 0L, 30_000L, "Opening"),
                ChapterMarker(2, 30_000L, 60_000L, "Main")
            )
        )
        assertEquals("00:00 Opening\n00:30 Main", keepsZero)
    }

    @Test
    fun multiTrackMixDraftStore_roundTripsAndHandlesBadJson() {
        val drafts = listOf(
            MultiTrackMixDraft(
                id = "d1",
                name = "Podcast Intro Mix",
                updatedAtMs = 1_700_000_000_000L,
                masterGainDb = -1.5f,
                outputFormat = OutputFormat.WAV,
                lanes = listOf(
                    MixLane(
                        id = "l1",
                        title = "Host Voice",
                        filePath = "/tmp/voice.wav",
                        durationMs = 12_000L,
                        role = MixLaneRole.VOICE,
                        volumeDb = 2f,
                        pan = -0.2f,
                        offsetMs = 500L,
                        loop = false,
                        muted = false,
                        solo = true,
                        duckAgainstVoice = false
                    )
                )
            )
        )
        val decoded = MultiTrackMixDraftStore.decode(MultiTrackMixDraftStore.encode(drafts))
        assertEquals(1, decoded.size)
        assertEquals("Podcast Intro Mix", decoded[0].name)
        assertEquals(OutputFormat.WAV, decoded[0].outputFormat)
        assertEquals(-1.5f, decoded[0].masterGainDb, 0.01f)
        assertEquals(1, decoded[0].lanes.size)
        assertEquals(MixLaneRole.VOICE, decoded[0].lanes[0].role)
        assertTrue(decoded[0].lanes[0].solo)

        assertTrue(MultiTrackMixDraftStore.decode("{invalid").isEmpty())
    }

    @Test
    fun editHistoryStack_undoRedoAcrossAllTrackEdits() {
        val stack = EditHistoryStack()
        val initial = EditSnapshot(
            actionLabel = "Initial",
            envelope = GainEnvelopeConfig(),
            chapterMarkersMs = emptyList(),
            title = "Original Title",
            transcriptText = "Hello",
            lyricsText = "Line 1"
        )
        stack.reset(initial)
        stack.push(initial.copy(actionLabel = "Tags", title = "Updated Title"))
        stack.push(initial.copy(actionLabel = "Envelope", title = "Updated Title", envelope = GainEnvelopeConfig(fadeInMs = 1200L)))
        stack.push(initial.copy(actionLabel = "Transcript", title = "Updated Title", envelope = GainEnvelopeConfig(fadeInMs = 1200L), transcriptText = "Hello world"))

        assertTrue(stack.canUndo)
        assertEquals("Transcript", stack.undoLabel)

        val undo1 = stack.undo()!!
        assertEquals("Hello", undo1.transcriptText)
        assertEquals(1200L, undo1.envelope.fadeInMs)

        val undo2 = stack.undo()!!
        assertEquals(0L, undo2.envelope.fadeInMs)
        assertEquals("Updated Title", undo2.title)

        val redo1 = stack.redo()!!
        assertEquals(1200L, redo1.envelope.fadeInMs)
    }
}
