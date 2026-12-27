package com.example.dsp

import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tanh

enum class FadeCurveType(val label: String) {
    LINEAR("Linear"),
    EASE_IN_OUT("Ease"),
    LOGARITHMIC("Log"),
    S_CURVE("S-Curve")
}

data class GainKeyframe(
    val timeFraction: Float,
    val gainDb: Float
) {
    val normalizedTime: Float get() = timeFraction.coerceIn(0f, 1f)
    val clampedDb: Float get() = gainDb.coerceIn(MIN_GAIN_DB, MAX_GAIN_DB)

    companion object {
        const val MIN_GAIN_DB = -24f
        const val MAX_GAIN_DB = 12f
    }
}

data class GainEnvelopeConfig(
    val fadeInMs: Long = 0L,
    val fadeOutMs: Long = 0L,
    val fadeInCurve: FadeCurveType = FadeCurveType.EASE_IN_OUT,
    val fadeOutCurve: FadeCurveType = FadeCurveType.EASE_IN_OUT,
    val keyframes: List<GainKeyframe> = emptyList()
) {
    val hasActiveEnvelope: Boolean
        get() = fadeInMs > 0L || fadeOutMs > 0L || keyframes.any { abs(it.clampedDb) >= 0.1f }
}

object GainEnvelopeMath {

    fun shapeFade(t: Float, curve: FadeCurveType): Float {
        val u = t.coerceIn(0f, 1f)
        return when (curve) {
            FadeCurveType.LINEAR -> u
            FadeCurveType.EASE_IN_OUT -> (0.5f - 0.5f * cos(u * PI.toFloat()))
            FadeCurveType.LOGARITHMIC -> (log10(1f + u * 9f)).coerceIn(0f, 1f)
            FadeCurveType.S_CURVE -> u * u * (3f - 2f * u)
        }
    }

    fun evaluateDbAt(timeFraction: Float, keyframes: List<GainKeyframe>): Float {
        if (keyframes.isEmpty()) return 0f
        val sorted = keyframes.sortedBy { it.normalizedTime }
        val t = timeFraction.coerceIn(0f, 1f)
        if (t <= sorted.first().normalizedTime) return sorted.first().clampedDb
        if (t >= sorted.last().normalizedTime) return sorted.last().clampedDb

        for (i in 0 until sorted.lastIndex) {
            val a = sorted[i]
            val b = sorted[i + 1]
            if (t in a.normalizedTime..b.normalizedTime) {
                val span = (b.normalizedTime - a.normalizedTime).coerceAtLeast(1e-5f)
                val frac = (t - a.normalizedTime) / span
                return a.clampedDb + (b.clampedDb - a.clampedDb) * frac
            }
        }
        return 0f
    }

    fun linearGainAt(
        positionMs: Long,
        totalDurationMs: Long,
        config: GainEnvelopeConfig
    ): Float {
        val duration = totalDurationMs.coerceAtLeast(1L)
        val clampedPos = positionMs.coerceIn(0L, duration)
        var gain = 1f

        val fadeIn = config.fadeInMs.coerceIn(0L, duration)
        if (fadeIn > 0L && clampedPos < fadeIn) {
            val t = clampedPos.toFloat() / fadeIn.toFloat()
            gain *= shapeFade(t, config.fadeInCurve)
        }

        val fadeOut = config.fadeOutMs.coerceIn(0L, duration)
        if (fadeOut > 0L && clampedPos > duration - fadeOut) {
            val remaining = (duration - clampedPos).toFloat() / fadeOut.toFloat()
            gain *= shapeFade(remaining, config.fadeOutCurve)
        }

        if (config.keyframes.isNotEmpty()) {
            val frac = clampedPos.toFloat() / duration.toFloat()
            val db = evaluateDbAt(frac, config.keyframes)
            gain *= 10f.pow(db / 20f)
        }

        return gain.coerceIn(0f, 4f)
    }

    fun applyInPlace(
        pcmBytes: ByteArray,
        channels: Int,
        startFrame: Long,
        totalFrames: Long,
        sampleRate: Int,
        config: GainEnvelopeConfig
    ): ByteArray {
        if (!config.hasActiveEnvelope || pcmBytes.size < 2 || totalFrames <= 0L) return pcmBytes
        val chCount = channels.coerceIn(1, 2)
        val fs = sampleRate.coerceIn(8000, 192000).toLong()
        val totalDurationMs = ((totalFrames * 1000L) / fs).coerceAtLeast(1L)

        val shortBuf = ByteBuffer.wrap(pcmBytes).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
        val sampleCount = shortBuf.remaining()
        val frameCount = sampleCount / chCount
        val samples = ShortArray(sampleCount)
        shortBuf.get(samples)

        val outBuf = ByteBuffer.wrap(pcmBytes).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
        for (frame in 0 until frameCount) {
            val posMs = (((startFrame + frame) * 1000L) / fs).coerceIn(0L, totalDurationMs)
            val gain = linearGainAt(posMs, totalDurationMs, config)
            val base = frame * chCount
            for (ch in 0 until chCount) {
                val scaled = samples[base + ch] * gain
                outBuf.put(LoudnessNormalizer.softLimit(scaled))
            }
        }
        return pcmBytes
    }
}

data class NoiseGateConfig(
    val enabled: Boolean = false,
    val thresholdDb: Float = -42f,
    val floorDb: Float = -24f,
    val attackMs: Float = 8f,
    val releaseMs: Float = 140f
) {
    val clampedThresholdDb: Float get() = thresholdDb.coerceIn(-68f, -10f)
    val clampedFloorDb: Float get() = floorDb.coerceIn(-60f, -3f)
}

data class DeEsserConfig(
    val enabled: Boolean = false,
    val centerFreqHz: Float = 6500f,
    val thresholdDb: Float = -22f,
    val maxReductionDb: Float = 8f
) {
    val clampedFreqHz: Float get() = centerFreqHz.coerceIn(4000f, 10000f)
    val clampedThresholdDb: Float get() = thresholdDb.coerceIn(-45f, -6f)
    val clampedMaxReductionDb: Float get() = maxReductionDb.coerceIn(1f, 16f)
}

data class VocalClarityConfig(
    val enabled: Boolean = false,
    val presenceAmount: Float = 0.55f,
    val warmthAmount: Float = 0.25f
) {
    val clampedPresence: Float get() = presenceAmount.coerceIn(0f, 1f)
    val clampedWarmth: Float get() = warmthAmount.coerceIn(0f, 1f)
}

enum class MasteringMacro(
    val label: String,
    val description: String,
    val gate: NoiseGateConfig,
    val deEsser: DeEsserConfig,
    val clarity: VocalClarityConfig
) {
    BYPASS(
        "Bypass",
        "No dynamics or clarity processing",
        NoiseGateConfig(enabled = false),
        DeEsserConfig(enabled = false),
        VocalClarityConfig(enabled = false)
    ),
    CLEAN_VOICE(
        "Clean Voice",
        "Gentle gate + speech clarity boost",
        NoiseGateConfig(enabled = true, thresholdDb = -44f, floorDb = -20f),
        DeEsserConfig(enabled = true, centerFreqHz = 6500f, thresholdDb = -22f, maxReductionDb = 6f),
        VocalClarityConfig(enabled = true, presenceAmount = 0.55f, warmthAmount = 0.25f)
    ),
    DE_ESS_PODCAST(
        "De-Ess Podcast",
        "Tames harsh S/T sibilance on bright mics",
        NoiseGateConfig(enabled = true, thresholdDb = -48f, floorDb = -16f),
        DeEsserConfig(enabled = true, centerFreqHz = 6200f, thresholdDb = -26f, maxReductionDb = 11f),
        VocalClarityConfig(enabled = true, presenceAmount = 0.35f, warmthAmount = 0.35f)
    ),
    ELIMINATE_ROOM_HUM(
        "Reduce Room Noise",
        "Tighter gate floor for noisy rooms",
        NoiseGateConfig(enabled = true, thresholdDb = -36f, floorDb = -34f, attackMs = 5f, releaseMs = 180f),
        DeEsserConfig(enabled = false),
        VocalClarityConfig(enabled = true, presenceAmount = 0.45f, warmthAmount = 0.15f)
    )
}

data class ClarityDynamicsState(
    val noiseGate: NoiseGateConfig = NoiseGateConfig(),
    val deEsser: DeEsserConfig = DeEsserConfig(),
    val vocalClarity: VocalClarityConfig = VocalClarityConfig(),
    val activeMacro: MasteringMacro = MasteringMacro.BYPASS
) {
    val hasActiveProcessing: Boolean
        get() = noiseGate.enabled || deEsser.enabled || vocalClarity.enabled
}

/**
 * RMS envelope follower noise gate with smooth attack/release to suppress room floor without clicks.
 */
class NoiseGateProcessor(
    sampleRate: Int,
    private val config: NoiseGateConfig
) {
    private val fs = sampleRate.coerceIn(8000, 192000).toFloat()
    private val attackCoeff = exp(-1f / ((config.attackMs.coerceIn(1f, 80f) / 1000f) * fs))
    private val releaseCoeff = exp(-1f / ((config.releaseMs.coerceIn(20f, 600f) / 1000f) * fs))
    private val thresholdLinear = 10f.pow(config.clampedThresholdDb / 20f)
    private val floorGain = 10f.pow(config.clampedFloorDb / 20f)

    private var env = 0f
    private var currentGain = 1f
    var isGateOpen: Boolean = true
        private set

    fun processSamples(samples: FloatArray, channels: Int) {
        if (!config.enabled || samples.isEmpty()) return
        val chCount = channels.coerceIn(1, 2)
        val frames = samples.size / chCount
        for (f in 0 until frames) {
            val base = f * chCount
            var peak = 0f
            for (ch in 0 until chCount) {
                val a = abs(samples[base + ch])
                if (a > peak) peak = a
            }
            val envCoeff = if (peak > env) attackCoeff else releaseCoeff
            env = envCoeff * env + (1f - envCoeff) * peak

            val targetGain = if (env >= thresholdLinear) 1f else floorGain
            isGateOpen = env >= thresholdLinear
            val gCoeff = if (targetGain > currentGain) attackCoeff else releaseCoeff
            currentGain = gCoeff * currentGain + (1f - gCoeff) * targetGain

            for (ch in 0 until chCount) {
                samples[base + ch] = (samples[base + ch] * currentGain).coerceIn(-1f, 1f)
            }
        }
    }
}

/**
 * Split-band high-frequency dynamic de-esser attenuating harsh sibilance around 4–10 kHz.
 */
class DeEsserProcessor(
    sampleRate: Int,
    private val config: DeEsserConfig
) {
    private val fs = sampleRate.coerceIn(8000, 192000).toDouble()
    private val f0 = config.clampedFreqHz.toDouble().coerceAtMost(fs * 0.42)
    private val w0 = 2.0 * PI * f0 / fs
    private val cosW0 = cos(w0)
    private val sinW0 = sin(w0)
    private val q = 2.0
    private val alpha = sinW0 / (2.0 * q)

    private val a0 = 1.0 + alpha
    private val b0 = alpha / a0
    private val b1 = 0.0
    private val b2 = -alpha / a0
    private val a1 = (-2.0 * cosW0) / a0
    private val a2 = (1.0 - alpha) / a0

    private var x1 = 0.0
    private var x2 = 0.0
    private var y1 = 0.0
    private var y2 = 0.0

    private var sibEnv = 0f
    private var gainEnv = 1f
    private val thresholdLin = 10f.pow(config.clampedThresholdDb / 20f)
    private val maxAttenLin = 10f.pow(-config.clampedMaxReductionDb / 20f)
    private val attack = exp(-1f / (0.004f * fs.toFloat()))
    private val release = exp(-1f / (0.065f * fs.toFloat()))

    var currentReductionDb: Float = 0f
        private set

    fun processSamples(samples: FloatArray, channels: Int) {
        if (!config.enabled || samples.isEmpty()) return
        val chCount = channels.coerceIn(1, 2)
        val frames = samples.size / chCount
        for (f in 0 until frames) {
            val base = f * chCount
            var mono = 0.0
            for (ch in 0 until chCount) mono += samples[base + ch]
            mono /= chCount.toDouble()

            val bp = b0 * mono + b1 * x1 + b2 * x2 - a1 * y1 - a2 * y2
            x2 = x1; x1 = mono
            y2 = y1; y1 = bp

            val sibAbs = abs(bp).toFloat()
            val cEnv = if (sibAbs > sibEnv) attack else release
            sibEnv = cEnv * sibEnv + (1f - cEnv) * sibAbs

            val targetGain = if (sibEnv > thresholdLin) {
                val excessRatio = (thresholdLin / sibEnv).coerceIn(maxAttenLin, 1f)
                excessRatio
            } else {
                1f
            }
            val cGain = if (targetGain < gainEnv) attack else release
            gainEnv = cGain * gainEnv + (1f - cGain) * targetGain

            // Attenuate detected sibilant energy smoothly while keeping core body intact
            val hfDiff = bp.toFloat() * (1f - gainEnv)
            for (ch in 0 until chCount) {
                samples[base + ch] = (samples[base + ch] - hfDiff).coerceIn(-1f, 1f)
            }
        }
        currentReductionDb = if (gainEnv < 0.999f) (-20f * log10(gainEnv.coerceAtLeast(0.05f))) else 0f
    }
}

/**
 * Lightweight vocal clarity stage: gentle low-mid mud reduction, presence sheen, and subtle harmonic warmth.
 */
class VocalClarityProcessor(
    sampleRate: Int,
    private val config: VocalClarityConfig
) {
    private val eqChain: PcmDspProcessor.BiquadEqFilterChain = PcmDspProcessor.BiquadEqFilterChain(
        sampleRate = sampleRate,
        bandLevelsDb = listOf(
            0,
            (-2.0f * config.clampedPresence).toInt(),
            0,
            (4.0f * config.clampedPresence).toInt(),
            (2.0f * config.clampedPresence).toInt()
        ),
        vocalEnhancer = config.enabled
    )

    fun processInPlace(pcmBytes: ByteArray, channels: Int): ByteArray {
        if (!config.enabled || pcmBytes.size < 2) return pcmBytes
        eqChain.processInPlace(pcmBytes, channels)
        if (config.clampedWarmth > 0.02f) {
            val drive = 1f + config.clampedWarmth * 0.65f
            val norm = tanh(drive.toDouble()).toFloat().coerceAtLeast(0.1f)
            val shortBuf = ByteBuffer.wrap(pcmBytes).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
            val count = shortBuf.remaining()
            val samples = ShortArray(count)
            shortBuf.get(samples)
            val outBuf = ByteBuffer.wrap(pcmBytes).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
            for (i in 0 until count) {
                val x = samples[i] / 32768f
                val sat = tanh((x * drive).toDouble()).toFloat() / norm
                val mixed = x * (1f - config.clampedWarmth * 0.35f) + sat * (config.clampedWarmth * 0.35f)
                outBuf.put(LoudnessNormalizer.softLimit(mixed * 32767f))
            }
        }
        return pcmBytes
    }
}

/**
 * Convenience helper applying Noise Gate + De-Esser + Vocal Clarity in a single pass over 16-bit PCM bytes.
 */
object ClarityDynamicsPipeline {
    fun processPcmInPlace(
        pcmBytes: ByteArray,
        channels: Int,
        gate: NoiseGateProcessor?,
        deEsser: DeEsserProcessor?,
        clarity: VocalClarityProcessor?
    ): ByteArray {
        if (pcmBytes.size < 2) return pcmBytes
        if (gate != null || deEsser != null) {
            val shortBuf = ByteBuffer.wrap(pcmBytes).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
            val count = shortBuf.remaining()
            val floats = FloatArray(count) { shortBuf.get(it) / 32768f }
            gate?.processSamples(floats, channels)
            deEsser?.processSamples(floats, channels)
            val outBuf = ByteBuffer.wrap(pcmBytes).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
            for (i in 0 until count) {
                outBuf.put(LoudnessNormalizer.softLimit(floats[i] * 32767f))
            }
        }
        clarity?.processInPlace(pcmBytes, channels)
        return pcmBytes
    }
}
