package com.example

import android.graphics.Bitmap
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.example.data.CoverArtManager
import com.example.domain.Effects
import com.example.domain.OutputFormat
import com.example.domain.Preset
import com.example.dsp.EqCurveMath
import com.example.dsp.EqualizerState
import com.example.export.AudiogramCaptionPosition
import com.example.export.AudiogramCaptionScale
import com.example.export.AudiogramStyleConfig
import com.example.export.AudiogramTheme
import com.example.export.AudiogramWaveStyle
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.io.FileOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class StudioUpgradeTests {

    private val testRecordId = 987654L

    @After
    fun cleanup() {
        val context = ApplicationProvider.getApplicationContext<android.app.Application>()
        CoverArtManager.deleteCoverHistory(context, testRecordId)
    }

    @Test
    fun eqCurveMath_flatAndBypassedCurvesReturnZeroDb_andBoostRaisesCenterBand() {
        val flat = EqCurveMath.evaluateResponseCurveDb(
            bandLevelsDb = listOf(0, 0, 0, 0, 0),
            bassBoostStrength = 0,
            vocalEnhancer = false,
            enabled = true,
            pointCount = 40
        )
        assertEquals(40, flat.size)
        assertTrue(flat.all { it == 0f })

        val disabled = EqCurveMath.evaluateResponseCurveDb(
            bandLevelsDb = listOf(8, 6, 0, -6, 8),
            bassBoostStrength = 500,
            vocalEnhancer = true,
            enabled = false,
            pointCount = 32
        )
        assertEquals(32, disabled.size)
        assertTrue(disabled.all { it == 0f })

        val midBoost = EqCurveMath.evaluateResponseCurveDb(
            bandLevelsDb = listOf(0, 0, 8, 0, 0),
            bassBoostStrength = 0,
            vocalEnhancer = false,
            enabled = true,
            pointCount = 56
        )
        val midIdx = (EqCurveMath.frequencyToLogFraction(910f) * 55f).toInt()
        assertTrue("Expected significant mid boost near 910Hz, got ${midBoost[midIdx]}", midBoost[midIdx] > 6.5f)
    }

    @Test
    fun eqCurveMath_frequencyLogMappingRoundTripsCleanly() {
        val freqs = listOf(60f, 230f, 910f, 3600f, 14000f)
        freqs.forEach { freq ->
            val fraction = EqCurveMath.frequencyToLogFraction(freq)
            val roundTrip = EqCurveMath.logFractionToFrequency(fraction)
            assertEquals(freq, roundTrip, freq * 0.01f)
        }
    }

    @Test
    fun eqCurveMath_dynamicsMeterComputesGainReductionWhenCompressorActive() {
        val loudSpectrum = List(16) { 0.85f }
        val idle = EqCurveMath.computeDynamicsMeterSample(
            spectrumBands = loudSpectrum,
            isPlaying = false,
            compressDynamics = true,
            equalizerState = EqualizerState()
        )
        assertEquals(0f, idle.inputLevelFraction, 0.001f)
        assertEquals(0f, idle.gainReductionDb, 0.001f)

        val uncompressed = EqCurveMath.computeDynamicsMeterSample(
            spectrumBands = loudSpectrum,
            isPlaying = true,
            compressDynamics = false,
            equalizerState = EqualizerState()
        )
        assertTrue(uncompressed.inputLevelFraction > 0.7f)
        assertEquals(0f, uncompressed.gainReductionDb, 0.001f)

        val compressed = EqCurveMath.computeDynamicsMeterSample(
            spectrumBands = loudSpectrum,
            isPlaying = true,
            compressDynamics = true,
            equalizerState = EqualizerState()
        )
        assertTrue("Expected positive gain reduction, got ${compressed.gainReductionDb}", compressed.gainReductionDb > 1.5f)
        assertTrue(compressed.outputLevelFraction > 0f)
    }

    @Test
    fun audiogramStyleConfig_fromNamesParsesThemesWavesAndFallsBackSafely() {
        val parsed = AudiogramStyleConfig.fromNames(
            themeName = AudiogramTheme.NEON_PULSE.name,
            waveStyleName = AudiogramWaveStyle.RING.name,
            captionPositionName = AudiogramCaptionPosition.CENTER.name,
            captionScaleName = AudiogramCaptionScale.BOLD.name
        )
        assertEquals(AudiogramTheme.NEON_PULSE, parsed.theme)
        assertEquals(AudiogramWaveStyle.RING, parsed.waveStyle)
        assertEquals(AudiogramCaptionPosition.CENTER, parsed.captionPosition)
        assertEquals(AudiogramCaptionScale.BOLD, parsed.captionScale)

        val fallback = AudiogramStyleConfig.fromNames("UNKNOWN_THEME", null, "BAD_POS", "BAD_SCALE")
        assertEquals(AudiogramTheme.MIDNIGHT_GLASS, fallback.theme)
        assertEquals(AudiogramWaveStyle.BARS, fallback.waveStyle)
        assertEquals(AudiogramCaptionPosition.BOTTOM, fallback.captionPosition)
        assertEquals(AudiogramCaptionScale.STANDARD, fallback.captionScale)
    }

    @Test
    fun cleanPodcastPreset_existsAndEffectsRecognizeMasteringFlags() {
        assertEquals("Clean Podcast", Preset.CLEAN_PODCAST.label)
        assertEquals(OutputFormat.M4A.ext, "m4a")
        val fx = Effects(
            normalizeLoudness = true,
            noiseReduction = true,
            trimSilence = true,
            vocalEnhancer = true,
            compressDynamics = true,
            targetLufs = com.example.dsp.LoudnessNormalizer.TARGET_LUFS_SPEECH
        )
        assertTrue(fx.any())
        assertTrue(fx.hasBakedEq())
        assertTrue(fx.hasMasteringFx())
        assertEquals(-14.0, Effects().targetLufs, 0.001)
        assertEquals(-16.0, fx.targetLufs, 0.001)

        val pcm = ShortArray(256) { if (it % 2 == 0) 3000 else -3000 }
        val musicGain = com.example.dsp.LoudnessNormalizer.SmoothedGainEnvelope(
            targetLufs = com.example.dsp.LoudnessNormalizer.TARGET_LUFS_MUSIC
        ).nextGain(pcm)
        val speechGain = com.example.dsp.LoudnessNormalizer.SmoothedGainEnvelope(
            targetLufs = com.example.dsp.LoudnessNormalizer.TARGET_LUFS_SPEECH
        ).nextGain(pcm)
        assertTrue("Speech (-16 LUFS) target should apply less gain than Music (-14 LUFS)", speechGain < musicGain)
    }

    @Test
    fun coverArtManager_historyCapsAtEight_protectsFromDeleteCoverIfInternal_andSupportsEntryDeletion() {
        val context = ApplicationProvider.getApplicationContext<android.app.Application>()
        val coversDir = File(context.filesDir, "covers").apply { mkdirs() }
        val nonHistoryTemp = File(coversDir, "temp_external_pick.jpg")
        val bmp = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888)
        FileOutputStream(nonHistoryTemp).use { fos ->
            bmp.compress(Bitmap.CompressFormat.JPEG, 85, fos)
        }
        bmp.recycle()
        val tempUri = Uri.fromFile(nonHistoryTemp).toString()

        repeat(10) { idx ->
            val saved = CoverArtManager.saveToCoverHistory(
                context = context,
                recordId = testRecordId,
                sourceUriString = tempUri,
                styleLabel = "Style $idx",
                isAiGenerated = idx % 2 == 0
            )
            assertNotNull(saved)
            assertTrue(CoverArtManager.isInsideCoverHistory(context, testRecordId, saved))
        }

        val listed = CoverArtManager.listCoverHistory(context, testRecordId)
        assertEquals(CoverArtManager.MAX_HISTORY_PER_TRACK, listed.size)

        val firstEntry = listed.first()
        CoverArtManager.deleteCoverIfInternal(context, firstEntry.uriString)
        val firstFile = File(Uri.parse(firstEntry.uriString).path!!)
        assertTrue("deleteCoverIfInternal must NOT delete history assets", firstFile.exists())

        val removed = CoverArtManager.deleteCoverHistoryEntry(context, testRecordId, firstEntry.uriString)
        assertTrue(removed)
        assertFalse(firstFile.exists())
        assertEquals(CoverArtManager.MAX_HISTORY_PER_TRACK - 1, CoverArtManager.listCoverHistory(context, testRecordId).size)

        CoverArtManager.deleteCoverHistory(context, testRecordId)
        assertTrue(CoverArtManager.listCoverHistory(context, testRecordId).isEmpty())
        CoverArtManager.deleteCoverIfInternal(context, tempUri)
        assertFalse(nonHistoryTemp.exists())
    }
}
