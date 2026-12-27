package com.example.domain

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

enum class PlayerArtworkStyle(val label: String, val subtitle: String) {
    VINYL_DISC("Vinyl Disc", "Spinning grooves & pivoting tonearm"),
    TILT_CARD("3D Tilt", "Interactive sleeve with specular sheen"),
    CLASSIC("Classic", "Clean rounded album cover art")
}

/**
 * Computes low-frequency / overall playback energy in 0f..1f from FFT/waveform bands.
 */
object AudioEnergyMeter {
    fun computeEnergy(bands: List<Float>, isPlaying: Boolean): Float {
        if (!isPlaying) return 0f
        if (bands.isEmpty()) return 0.35f
        val bassCount = max(1, min(bands.size, 6))
        var bassSum = 0f
        for (i in 0 until bassCount) {
            bassSum += bands[i].coerceIn(0f, 1f)
        }
        val totalAvg = bands.sumOf { it.coerceIn(0f, 1f).toDouble() }.toFloat() / bands.size
        val bassAvg = bassSum / bassCount
        return (bassAvg * 0.68f + totalAvg * 0.32f).coerceIn(0f, 1f)
    }
}

/**
 * Ballistics helper for dual-channel stereo VU metering (fast attack, smooth release, peak hold).
 */
class StereoVuBallistics {
    var leftLevel: Float = 0f
        private set
    var rightLevel: Float = 0f
        private set
    var leftPeak: Float = 0f
        private set
    var rightPeak: Float = 0f
        private set
    private var leftHoldTimer: Float = 0f
    private var rightHoldTimer: Float = 0f

    fun update(
        bands: List<Float>,
        isPlaying: Boolean,
        dtSec: Float,
        holdDurationSec: Float = 0.45f,
        attackRate: Float = 16f,
        releaseRate: Float = 4.2f,
        peakFallRate: Float = 0.55f
    ) {
        val safeDt = dtSec.coerceIn(0f, 0.25f)
        val (targetL, targetR) = deriveStereoTargets(bands, isPlaying)

        leftLevel = smoothValue(leftLevel, targetL, safeDt, attackRate, releaseRate)
        rightLevel = smoothValue(rightLevel, targetR, safeDt, attackRate, releaseRate)

        val lPeakNext = updatePeak(leftPeak, leftLevel, leftHoldTimer, safeDt, holdDurationSec, peakFallRate)
        leftPeak = lPeakNext.first
        leftHoldTimer = lPeakNext.second

        val rPeakNext = updatePeak(rightPeak, rightLevel, rightHoldTimer, safeDt, holdDurationSec, peakFallRate)
        rightPeak = rPeakNext.first
        rightHoldTimer = rPeakNext.second
    }

    fun reset() {
        leftLevel = 0f
        rightLevel = 0f
        leftPeak = 0f
        rightPeak = 0f
        leftHoldTimer = 0f
        rightHoldTimer = 0f
    }

    private fun deriveStereoTargets(bands: List<Float>, isPlaying: Boolean): Pair<Float, Float> {
        if (!isPlaying) return 0f to 0f
        if (bands.isEmpty()) return 0.36f to 0.32f
        var leftSum = 0f
        var leftCount = 0
        var rightSum = 0f
        var rightCount = 0
        for (i in bands.indices) {
            val v = bands[i].coerceIn(0f, 1f)
            if (i % 2 == 0) {
                leftSum += v
                leftCount++
            } else {
                rightSum += v
                rightCount++
            }
        }
        val lAvg = if (leftCount > 0) leftSum / leftCount else 0f
        val rAvg = if (rightCount > 0) rightSum / rightCount else lAvg
        return (lAvg * 1.18f).coerceIn(0f, 1f) to (rAvg * 1.18f).coerceIn(0f, 1f)
    }

    private fun smoothValue(current: Float, target: Float, dt: Float, attack: Float, release: Float): Float {
        val rate = if (target > current) attack else release
        val alpha = (rate * dt).coerceIn(0f, 1f)
        return (current + (target - current) * alpha).coerceIn(0f, 1f)
    }

    private fun updatePeak(
        currentPeak: Float,
        level: Float,
        holdTimer: Float,
        dt: Float,
        holdDuration: Float,
        fallRate: Float
    ): Pair<Float, Float> {
        return when {
            level >= currentPeak -> level to holdDuration
            holdTimer > 0f -> currentPeak to (holdTimer - dt).coerceAtLeast(0f)
            else -> (currentPeak - fallRate * dt).coerceAtLeast(level) to 0f
        }
    }
}

/**
 * Clamps interactive drag offsets into comfortable 3D card tilt angles (degrees).
 */
object CardTiltMath {
    const val MAX_TILT_DEG = 14f

    fun tiltAngles(
        normalizedX: Float,
        normalizedY: Float,
        maxDeg: Float = MAX_TILT_DEG
    ): Pair<Float, Float> {
        val clampedX = normalizedX.coerceIn(-1f, 1f)
        val clampedY = normalizedY.coerceIn(-1f, 1f)
        val rotationY = clampedX * maxDeg
        val rotationX = -clampedY * maxDeg
        return rotationX to rotationY
    }
}

/**
 * Deterministic ambient bokeh particle descriptor shared between Compose preview and MP4 exporter
 * so exported videos match the live preview faithfully.
 */
data class AudiogramParticleState(
    val xFraction: Float,
    val yFraction: Float,
    val radiusFraction: Float,
    val alpha: Float
)

object AudiogramParticleMath {
    fun computeParticles(
        count: Int,
        timeSec: Float,
        audioEnergy: Float
    ): List<AudiogramParticleState> {
        if (count <= 0) return emptyList()
        val energy = audioEnergy.coerceIn(0f, 1f)
        val safeTime = timeSec.coerceAtLeast(0f)
        return List(count) { i ->
            val seedA = ((i * 73 + 19) % 97) / 97f
            val seedB = ((i * 41 + 31) % 89) / 89f
            val speed = 0.035f + (i % 5) * 0.014f
            val driftX = sin(safeTime * (0.35f + (i % 4) * 0.12f) + seedA * 6.283f) * 0.055f
            val rawY = (seedB - safeTime * speed) % 1f
            val wrappedY = if (rawY < 0f) rawY + 1f else rawY
            val wrappedX = ((seedA + driftX) % 1f).let { if (it < 0f) it + 1f else it }
            val pulse = 0.72f + 0.28f * abs(sin(safeTime * 1.6f + i * 0.9f))
            val radius = (0.008f + (i % 4) * 0.0055f) * (1f + energy * 0.42f)
            val alpha = (0.14f + (i % 3) * 0.09f) * pulse * (0.7f + energy * 0.5f)
            AudiogramParticleState(
                xFraction = wrappedX.coerceIn(0f, 1f),
                yFraction = wrappedY.coerceIn(0f, 1f),
                radiusFraction = radius.coerceIn(0.004f, 0.06f),
                alpha = alpha.coerceIn(0.05f, 0.75f)
            )
        }
    }
}
