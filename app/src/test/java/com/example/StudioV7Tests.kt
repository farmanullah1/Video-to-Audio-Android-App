package com.example

import com.example.data.AudioEntity
import com.example.data.CoverAspectPreset
import com.example.data.CoverEditParams
import com.example.data.CoverFilterPreset
import com.example.data.CoverImageProcessor
import com.example.data.StorageInspector
import com.example.domain.BatchCaseMode
import com.example.domain.BatchCleanupRuleSet
import com.example.domain.BatchMetadataEngine
import com.example.domain.EditHistoryStack
import com.example.domain.EditSnapshot
import com.example.dsp.ClarityDynamicsPipeline
import com.example.dsp.DeEsserConfig
import com.example.dsp.DeEsserProcessor
import com.example.dsp.FadeCurveType
import com.example.dsp.GainEnvelopeConfig
import com.example.dsp.GainEnvelopeMath
import com.example.dsp.GainKeyframe
import com.example.dsp.MixLane
import com.example.dsp.MixLaneRole
import com.example.dsp.MultiTrackMixMath
import com.example.dsp.NoiseGateConfig
import com.example.dsp.NoiseGateProcessor
import com.example.dsp.VocalClarityConfig
import com.example.dsp.VocalClarityProcessor
import com.example.ui.components.StudioTooltipCatalog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.io.path.createTempDirectory
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlin.math.sqrt

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class StudioV7Tests {

    private fun sampleRecord(
        id: Long,
        title: String,
        artist: String = "Studio Artist",
        album: String = "Album A",
        genre: String = "Podcast",
        collectionName: String = "",
        format: String = "m4a"
    ) = AudioEntity(
        id = id,
        title = title,
        artist = artist,
        album = album,
        genre = genre,
        collectionName = collectionName,
        originalFileName = "$title.mp4",
        outputFileName = "$title.$format",
        filePath = "/tmp/$title.$format",
        uriString = "file:///tmp/$title.$format",
        format = format,
        bitrateKbps = 192,
        sampleRateHz = 44100,
        channels = 2,
        durationMs = 10_000L,
        fileSizeBytes = 1024L
    )

    // ─── Gain Envelope Math ──────────────────────────────────────────────────

    @Test
    fun fadeCurvesStayMonotonicAndBounded() {
        for (curve in FadeCurveType.entries) {
            assertEquals(0f, GainEnvelopeMath.shapeFade(0f, curve), 1e-3f)
            assertEquals(1f, GainEnvelopeMath.shapeFade(1f, curve), 1e-3f)
            val a = GainEnvelopeMath.shapeFade(0.25f, curve)
            val b = GainEnvelopeMath.shapeFade(0.50f, curve)
            val c = GainEnvelopeMath.shapeFade(0.75f, curve)
            assertTrue("Expected $curve monotonic at 0.25..0.5", a <= b + 1e-4f)
            assertTrue("Expected $curve monotonic at 0.5..0.75", b <= c + 1e-4f)
            assertTrue("Expected $curve clamped <= 1", c <= 1.0001f)
        }
    }

    @Test
    fun keyframeInterpolationHandlesUnsortedAndOutOfRangeInputs() {
        val kf = listOf(
            GainKeyframe(0.8f, 6f),
            GainKeyframe(0.2f, -6f)
        )
        assertEquals(-6f, GainEnvelopeMath.evaluateDbAt(0.0f, kf), 1e-3f)
        assertEquals(0f, GainEnvelopeMath.evaluateDbAt(0.5f, kf), 1e-3f)
        assertEquals(6f, GainEnvelopeMath.evaluateDbAt(1.0f, kf), 1e-3f)
    }

    @Test
    fun linearGainAtCombinesFadeInFadeOutAndKeyframes() {
        val cfg = GainEnvelopeConfig(
            fadeInMs = 1000L,
            fadeOutMs = 1000L,
            fadeInCurve = FadeCurveType.LINEAR,
            fadeOutCurve = FadeCurveType.LINEAR,
            keyframes = listOf(GainKeyframe(0.5f, 6f))
        )
        assertEquals(0f, GainEnvelopeMath.linearGainAt(0L, 10_000L, cfg), 1e-3f)
        val mid = GainEnvelopeMath.linearGainAt(5_000L, 10_000L, cfg)
        assertTrue("Expected ~2x (+6dB) gain at midpoint, got $mid", mid > 1.9f && mid < 2.1f)
        assertEquals(0f, GainEnvelopeMath.linearGainAt(10_000L, 10_000L, cfg), 1e-3f)
    }

    @Test
    fun applyInPlaceAttenuatesFadeStart() {
        val frames = 1000
        val pcm = ByteArray(frames * 2)
        val bb = ByteBuffer.wrap(pcm).order(ByteOrder.LITTLE_ENDIAN)
        repeat(frames) { bb.putShort(12000) }
        val cfg = GainEnvelopeConfig(fadeInMs = 20L, fadeInCurve = FadeCurveType.LINEAR)
        GainEnvelopeMath.applyInPlace(
            pcmBytes = pcm,
            channels = 1,
            startFrame = 0L,
            totalFrames = frames.toLong(),
            sampleRate = 44100,
            config = cfg
        )
        val out = ByteBuffer.wrap(pcm).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
        assertEquals(0, out.get(0).toInt())
        assertTrue("End of fade should be louder than start", abs(out.get(frames - 1).toInt()) > 8000)
    }

    // ─── Noise Gate, De-Esser & Vocal Clarity DSP ────────────────────────────

    @Test
    fun noiseGateAttenuatesQuietFloorAndOpensOnLoudSignal() {
        val sr = 44100
        val gate = NoiseGateProcessor(
            sampleRate = sr,
            config = NoiseGateConfig(enabled = true, thresholdDb = -30f, floorDb = -24f, attackMs = 2f, releaseMs = 20f)
        )
        // 0.2s quiet noise floor (~-54 dBFS)
        val quiet = FloatArray(sr / 5) { 0.002f * sin(2.0 * PI * 440.0 * it / sr).toFloat() }
        gate.processSamples(quiet, channels = 1)
        assertFalse("Gate should close on quiet signal", gate.isGateOpen)
        val tailAvg = quiet.takeLast(500).map { abs(it) }.average().toFloat()
        assertTrue("Quiet tail should be attenuated below 0.001, got $tailAvg", tailAvg < 0.001f)

        // 0.1s loud signal (~-6 dBFS)
        val loud = FloatArray(sr / 10) { 0.5f * sin(2.0 * PI * 440.0 * it / sr).toFloat() }
        gate.processSamples(loud, channels = 1)
        assertTrue("Gate should open on loud signal", gate.isGateOpen)
    }

    @Test
    fun deEsserReducesHighFrequencySibilanceBurst() {
        val sr = 44100
        val deEsser = DeEsserProcessor(
            sampleRate = sr,
            config = DeEsserConfig(enabled = true, centerFreqHz = 6500f, thresholdDb = -24f, maxReductionDb = 10f)
        )
        val burst = FloatArray(sr / 5) { 0.6f * sin(2.0 * PI * 6500.0 * it / sr).toFloat() }
        val inputRms = sqrt(burst.map { it * it }.average()).toFloat()
        deEsser.processSamples(burst, channels = 1)
        val outputRms = sqrt(burst.takeLast(sr / 10).map { it * it }.average()).toFloat()
        assertTrue("De-esser should report gain reduction", deEsser.currentReductionDb > 0.5f)
        assertTrue("De-esser should attenuate sibilance RMS", outputRms < inputRms)
        assertTrue("Output must contain no NaNs", burst.none { it.isNaN() || it.isInfinite() })
    }

    @Test
    fun clarityDynamicsPipelineRunsEndToEndCleanly() {
        val sr = 44100
        val frames = 2048
        val pcm = ByteArray(frames * 2)
        val bb = ByteBuffer.wrap(pcm).order(ByteOrder.LITTLE_ENDIAN)
        for (i in 0 until frames) {
            val s = (sin(2.0 * PI * 1000.0 * i / sr) * 14000.0).toInt().toShort()
            bb.putShort(s)
        }
        val gate = NoiseGateProcessor(sr, NoiseGateConfig(enabled = true))
        val deEsser = DeEsserProcessor(sr, DeEsserConfig(enabled = true))
        val clarity = VocalClarityProcessor(sr, VocalClarityConfig(enabled = true, presenceAmount = 0.6f, warmthAmount = 0.3f))

        ClarityDynamicsPipeline.processPcmInPlace(pcm, channels = 1, gate = gate, deEsser = deEsser, clarity = clarity)
        val out = ByteBuffer.wrap(pcm).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
        var nonZero = false
        for (i in 0 until frames) {
            if (out.get(i).toInt() != 0) nonZero = true
        }
        assertTrue("Processed signal should remain non-silent", nonZero)
    }

    // ─── Non-destructive EditHistoryStack ────────────────────────────────────

    @Test
    fun editHistoryStackSupportsUndoRedoBranchingAndMaxSize() {
        val stack = EditHistoryStack(maxSize = 3)
        stack.reset(EditSnapshot(actionLabel = "Initial", trimEndMs = 10_000L))
        assertFalse(stack.canUndo)
        assertFalse(stack.canRedo)

        // Duplicate state without meaningful change is ignored
        stack.push(EditSnapshot(actionLabel = "NoOp", trimEndMs = 10_000L))
        assertFalse(stack.canUndo)

        stack.push(EditSnapshot(actionLabel = "Trim 1", trimEndMs = 8_000L))
        stack.push(EditSnapshot(actionLabel = "Trim 2", trimEndMs = 6_000L))
        assertEquals(2, stack.undoCount)

        val undone = stack.undo()
        assertEquals(8_000L, undone?.trimEndMs)
        assertTrue(stack.canRedo)

        val redone = stack.redo()
        assertEquals(6_000L, redone?.trimEndMs)

        // Pushing after undo clears redo branch
        stack.undo()
        stack.push(EditSnapshot(actionLabel = "Trim Branch", trimEndMs = 7_000L))
        assertFalse(stack.canRedo)
        assertNull(stack.redo())

        // Respects maxSize bound
        stack.push(EditSnapshot(actionLabel = "Trim 3", trimEndMs = 5_000L))
        stack.push(EditSnapshot(actionLabel = "Trim 4", trimEndMs = 4_000L))
        stack.push(EditSnapshot(actionLabel = "Trim 5", trimEndMs = 3_000L))
        assertEquals(3, stack.undoCount)
    }

    // ─── Multi-Track Mix Math ────────────────────────────────────────────────

    @Test
    fun multiTrackMixMathRespectsMuteSoloPanAndDucking() {
        val voice = MixLane("1", "Voice", "/tmp/v.wav", 5_000L, MixLaneRole.VOICE, solo = true)
        val music = MixLane("2", "Music", "/tmp/m.wav", 10_000L, MixLaneRole.MUSIC, duckAgainstVoice = true)
        val mutedSolo = MixLane("3", "Muted", "/tmp/s.wav", 2_000L, MixLaneRole.SFX, solo = true, muted = true)

        val active = MultiTrackMixMath.activeLanes(listOf(voice, music, mutedSolo))
        assertEquals(listOf("1"), active.map { it.id })

        val (cL, cR) = MultiTrackMixMath.panGains(0f)
        assertEquals(cL, cR, 1e-4f)
        val (lL, lR) = MultiTrackMixMath.panGains(-1f)
        assertTrue(lL > 0.99f && lR < 0.01f)
        val (rL, rR) = MultiTrackMixMath.panGains(1f)
        assertTrue(rR > 0.99f && rL < 0.01f)

        val unducked = MultiTrackMixMath.mixSampleFrame(
            laneSamples = listOf(Triple(0.8f, 0.8f, music)),
            voiceEnergy = 0.0f,
            duckDepthDb = -12f,
            duckThreshold = 0.05f,
            masterLinear = 1f
        )
        val ducked = MultiTrackMixMath.mixSampleFrame(
            laneSamples = listOf(Triple(0.8f, 0.8f, music)),
            voiceEnergy = 0.3f,
            duckDepthDb = -12f,
            duckThreshold = 0.05f,
            masterLinear = 1f
        )
        assertTrue("Music lane should duck under voice energy", ducked.first < unducked.first * 0.4f)

        // Clipping clamp
        val hot = MultiTrackMixMath.mixSampleFrame(
            laneSamples = listOf(Triple(1.0f, 1.0f, voice), Triple(1.0f, 1.0f, music)),
            voiceEnergy = 0f,
            duckDepthDb = 0f,
            duckThreshold = 0.5f,
            masterLinear = 2f
        )
        assertEquals(1f, hot.first, 1e-4f)
        assertEquals(1f, hot.second, 1e-4f)

        val est = MultiTrackMixMath.estimateTotalDurationMs(
            listOf(
                MixLane("a", "A", "/a", 4_000L, offsetMs = 1_500L),
                MixLane("b", "B", "/b", 2_000L, loop = true)
            )
        )
        assertEquals(5_500L, est)
    }

    // ─── Batch Rename & Tag Cleanup Engine ───────────────────────────────────

    @Test
    fun batchMetadataEngineAppliesPatternsCleanupCaseAndCollisions() {
        val records = listOf(
            sampleRecord(1L, "my_track_one [raw].final", format = "m4a"),
            sampleRecord(2L, "my_track_two (demo)", format = "wav")
        )
        val rules = BatchCleanupRuleSet(
            patternTemplate = "{index} - {title} ({format})",
            stripUnderscoresAndDots = true,
            stripBracketedTags = true,
            caseMode = BatchCaseMode.TITLE_CASE,
            startNumber = 1,
            padDigits = 2,
            genreOverride = "Ambient"
        )
        val preview = BatchMetadataEngine.buildPreview(records, rules)
        assertEquals("01 - My Track One Final (M4A)", preview[0].newTitle)
        assertEquals("02 - My Track Two (WAV)", preview[1].newTitle)
        assertEquals("Ambient", preview[0].newGenre)
        assertTrue(preview.all { it.hasChanged && !it.hasCollision && it.regexError == null })

        // Collision detection
        val dupRules = BatchCleanupRuleSet(patternTemplate = "Same Title")
        val dupPreview = BatchMetadataEngine.buildPreview(records, dupRules)
        assertTrue(dupPreview.all { it.hasCollision })

        // Invalid regex returns safe regexError
        val badRegex = BatchMetadataEngine.buildPreview(
            records,
            BatchCleanupRuleSet(useRegex = true, findText = "[unclosed")
        )
        assertNotNull(badRegex.first().regexError)
        assertFalse(badRegex.first().hasChanged)
    }

    // ─── Cover Crop & Filter Math ────────────────────────────────────────────

    @Test
    fun coverImageProcessorComputesBoundedCropRectsAndColorMatrix() {
        val sq = CoverImageProcessor.computeCropRect(1600, 900, CoverAspectPreset.SQUARE_1_1.ratio, 1f, 0f, 0f)
        assertEquals(900, sq.width())
        assertEquals(900, sq.height())

        val zoomed = CoverImageProcessor.computeCropRect(1000, 1000, CoverAspectPreset.FOUR_THREE.ratio, 2f, 1f, -1f)
        assertTrue(zoomed.left >= 0 && zoomed.right <= 1000)
        assertTrue(zoomed.top >= 0 && zoomed.bottom <= 1000)
        assertTrue(zoomed.width() < 600)

        val wide = CoverImageProcessor.computeCropRect(1000, 1000, CoverAspectPreset.WIDE_16_9.ratio, 1f, 0f, 0f)
        assertEquals(1000, wide.width())
        assertTrue(wide.height() in 560..565)

        val noir = CoverImageProcessor.buildColorMatrix(
            CoverEditParams(
                preset = CoverFilterPreset.NOIR_VINYL,
                saturation = CoverFilterPreset.NOIR_VINYL.saturation,
                contrast = CoverFilterPreset.NOIR_VINYL.contrast
            )
        )
        assertEquals(20, noir.array.size)
        assertTrue(noir.array.none { it.isNaN() })
    }

    // ─── Storage Inspector & Tooltip Catalog ─────────────────────────────────

    @Test
    fun storageInspectorFormatsBytesAndComputesDirStats() {
        assertEquals("0 B", StorageInspector.formatBytes(-5L))
        assertEquals("512 B", StorageInspector.formatBytes(512L))
        assertEquals("2 KB", StorageInspector.formatBytes(2048L))
        assertEquals("1.5 MB", StorageInspector.formatBytes((1.5 * 1_048_576).toLong()))

        val tmp = createTempDirectory("storage_inspector_test").toFile()
        try {
            val a = File(tmp, "a.bin").apply { writeBytes(ByteArray(300)) }
            val sub = File(tmp, "sub").apply { mkdirs() }
            File(sub, "b.bin").apply { writeBytes(ByteArray(700)) }
            val (bytes, count) = StorageInspector.dirStats(tmp)
            assertEquals(1000L, bytes)
            assertEquals(2, count)
            assertTrue(a.exists())
        } finally {
            tmp.deleteRecursively()
        }
    }

    @Test
    fun studioTooltipCatalogTopicsAreComplete() {
        val topics = listOf(
            StudioTooltipCatalog.Q_FACTOR,
            StudioTooltipCatalog.FILTER_TYPE,
            StudioTooltipCatalog.LUFS_TARGET,
            StudioTooltipCatalog.NOISE_GATE,
            StudioTooltipCatalog.DE_ESSER,
            StudioTooltipCatalog.VOCAL_CLARITY
        )
        assertTrue(topics.all { it.title.isNotBlank() && it.body.isNotBlank() && it.tip.isNotBlank() })
        assertEquals(topics.size, topics.map { it.id }.distinct().size)
    }
}
