package com.example

import com.example.domain.AudioEnergyMeter
import com.example.domain.AudiogramBrandTemplate
import com.example.domain.AudiogramParticleMath
import com.example.domain.AudiogramTemplateCodec
import com.example.domain.CardTiltMath
import com.example.domain.StereoVuBallistics
import com.example.export.AudiogramStyleConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class StudioV6GraphicsTests {

    @Test
    fun audioEnergyMeter_computesBoundedBassWeightedEnergy() {
        assertEquals(0f, AudioEnergyMeter.computeEnergy(listOf(0.9f, 0.8f), isPlaying = false), 0.001f)
        assertTrue(AudioEnergyMeter.computeEnergy(emptyList(), isPlaying = true) > 0f)
        val loudBass = AudioEnergyMeter.computeEnergy(listOf(1f, 1f, 0.9f, 0.9f, 0.2f, 0.2f, 0.1f, 0.1f), true)
        val quietBass = AudioEnergyMeter.computeEnergy(listOf(0.1f, 0.1f, 0.1f, 0.1f, 0.8f, 0.8f, 0.8f, 0.8f), true)
        assertTrue(loudBass > quietBass)
        assertTrue(loudBass in 0f..1f)
    }

    @Test
    fun stereoVuBallistics_attacksHoldsPeaksDecaysAndResets() {
        val vu = StereoVuBallistics()
        val hotBands = listOf(0.9f, 0.7f, 0.85f, 0.65f, 0.8f, 0.6f)
        repeat(6) {
            vu.update(hotBands, isPlaying = true, dtSec = 0.05f)
        }
        assertTrue(vu.leftLevel > 0.6f)
        assertTrue(vu.rightLevel > 0.4f)
        assertTrue(vu.leftPeak >= vu.leftLevel)

        // Hold peak briefly on silence
        val peakBefore = vu.leftPeak
        vu.update(emptyList(), isPlaying = false, dtSec = 0.12f)
        assertEquals(peakBefore, vu.leftPeak, 0.001f)
        assertTrue(vu.leftLevel < peakBefore)

        // Release further past hold window
        repeat(10) {
            vu.update(emptyList(), isPlaying = false, dtSec = 0.1f)
        }
        assertTrue(vu.leftPeak < peakBefore)

        vu.reset()
        assertEquals(0f, vu.leftLevel, 0.001f)
        assertEquals(0f, vu.rightLevel, 0.001f)
        assertEquals(0f, vu.leftPeak, 0.001f)
    }

    @Test
    fun cardTiltMath_clampsExtremesAndInvertsVerticalAxis() {
        val (rxCenter, ryCenter) = CardTiltMath.tiltAngles(0f, 0f)
        assertEquals(0f, rxCenter, 0.001f)
        assertEquals(0f, ryCenter, 0.001f)

        val (rxExtreme, ryExtreme) = CardTiltMath.tiltAngles(3f, -2f, maxDeg = 12f)
        assertEquals(12f, ryExtreme, 0.001f)
        assertEquals(12f, rxExtreme, 0.001f)
    }

    @Test
    fun audiogramParticleMath_isDeterministicBoundedAndEnergyReactive() {
        val a = AudiogramParticleMath.computeParticles(20, timeSec = 2.5f, audioEnergy = 0.1f)
        val b = AudiogramParticleMath.computeParticles(20, timeSec = 2.5f, audioEnergy = 0.1f)
        val loud = AudiogramParticleMath.computeParticles(20, timeSec = 2.5f, audioEnergy = 0.95f)

        assertEquals(20, a.size)
        assertEquals(a, b)
        assertTrue(a.all { it.xFraction in 0f..1f && it.yFraction in 0f..1f && it.alpha in 0f..1f })
        assertTrue(loud[0].radiusFraction > a[0].radiusFraction)
        assertTrue(loud[0].alpha > a[0].alpha)
    }

    @Test
    fun audiogramTemplateCodec_persistsAtmosphericFlagsWithLegacyDefaults() {
        val custom = AudiogramBrandTemplate(
            id = "fx-off",
            name = "Clean Flat",
            styleConfig = AudiogramStyleConfig(
                showParticles = false,
                showRadialGlow = false,
                showVignette = false
            )
        )
        val decoded = AudiogramTemplateCodec.decode(AudiogramTemplateCodec.encode(listOf(custom))).single()
        assertFalse(decoded.styleConfig.showParticles)
        assertFalse(decoded.styleConfig.showRadialGlow)
        assertFalse(decoded.styleConfig.showVignette)

        // Legacy v1 template JSON omitting atmospheric flags defaults to true
        val legacyJson = """{"schemaVersion":1,"templates":[{"id":"old","name":"Legacy"}]}"""
        val legacy = AudiogramTemplateCodec.decode(legacyJson).single()
        assertTrue(legacy.styleConfig.showParticles)
        assertTrue(legacy.styleConfig.showRadialGlow)
        assertTrue(legacy.styleConfig.showVignette)
    }
}
