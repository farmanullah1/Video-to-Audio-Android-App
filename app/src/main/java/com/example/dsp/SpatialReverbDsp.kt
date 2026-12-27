package com.example.dsp

import org.json.JSONObject
import kotlin.math.abs

/**
 * Spatial imaging & subtle room ambience DSP parameters (persisted in DataStore).
 *
 * - [stereoWidth]: `0f` = mono fold, `1f` = natural stereo, `1.8f` = wide stereo.
 * - [balance]: `-1f` = hard left, `0f` = center, `+1f` = hard right.
 * - [reverbMix]: `0f` = dry, `0.35f` = subtle room tail.
 */
data class SpatialReverbState(
    val stereoWidth: Float = 1.0f,
    val balance: Float = 0.0f,
    val reverbMix: Float = 0.0f
) {
    val isActive: Boolean
        get() = abs(stereoWidth - 1.0f) > 0.02f || abs(balance) > 0.02f || reverbMix > 0.01f

    fun clamped(): SpatialReverbState = copy(
        stereoWidth = stereoWidth.coerceIn(0f, 1.8f),
        balance = balance.coerceIn(-1f, 1f),
        reverbMix = reverbMix.coerceIn(0f, 0.45f)
    )
}

object SpatialReverbCodec {
    fun encode(state: SpatialReverbState): String = JSONObject().apply {
        val s = state.clamped()
        put("w", s.stereoWidth.toDouble())
        put("b", s.balance.toDouble())
        put("r", s.reverbMix.toDouble())
    }.toString()

    fun decode(raw: String): SpatialReverbState {
        if (raw.isBlank()) return SpatialReverbState()
        return runCatching {
            val o = JSONObject(raw)
            SpatialReverbState(
                stereoWidth = o.optDouble("w", 1.0).toFloat(),
                balance = o.optDouble("b", 0.0).toFloat(),
                reverbMix = o.optDouble("r", 0.0).toFloat()
            ).clamped()
        }.getOrDefault(SpatialReverbState())
    }
}

/**
 * Pure-Kotlin Mid/Side stereo width, L/R balance, and lightweight dual-comb room reverb processor.
 */
object SpatialReverbDsp {

    fun processInterleaved(
        samples: ShortArray,
        channels: Int,
        sampleRateHz: Int,
        state: SpatialReverbState
    ): ShortArray {
        val cfg = state.clamped()
        if (samples.isEmpty() || !cfg.isActive) return samples

        val out = ShortArray(samples.size)
        val isStereo = channels >= 2
        val sr = sampleRateHz.coerceAtLeast(8000)

        // Short natural room comb delays (29.7ms & 37.1ms)
        val delayA = ((sr * 0.0297).toInt()).coerceAtLeast(16)
        val delayB = ((sr * 0.0371).toInt()).coerceAtLeast(24)
        val combA = FloatArray(delayA)
        val combB = FloatArray(delayB)
        var idxA = 0
        var idxB = 0
        val feedback = 0.34f
        val wet = cfg.reverbMix
        val dry = 1f - (wet * 0.45f)

        val leftGain = if (cfg.balance > 0f) (1f - cfg.balance) else 1f
        val rightGain = if (cfg.balance < 0f) (1f + cfg.balance) else 1f

        if (isStereo) {
            var i = 0
            while (i + 1 < samples.size) {
                val rawL = samples[i] / 32768f
                val rawR = samples[i + 1] / 32768f
                val mid = (rawL + rawR) * 0.5f
                val side = (rawL - rawR) * 0.5f * cfg.stereoWidth
                var l = (mid + side) * leftGain
                var r = (mid - side) * rightGain

                if (wet > 0.01f) {
                    val mono = (l + r) * 0.5f
                    val tapA = combA[idxA]
                    val tapB = combB[idxB]
                    combA[idxA] = mono + tapA * feedback
                    combB[idxB] = mono + tapB * (feedback * 0.9f)
                    idxA = (idxA + 1) % delayA
                    idxB = (idxB + 1) % delayB
                    l = l * dry + tapA * wet
                    r = r * dry + tapB * wet
                }

                out[i] = (l * 32767f).toInt().coerceIn(-32768, 32767).toShort()
                out[i + 1] = (r * 32767f).toInt().coerceIn(-32768, 32767).toShort()
                i += 2
            }
            if (i < samples.size) out[i] = samples[i]
        } else {
            for (i in samples.indices) {
                var m = samples[i] / 32768f
                if (wet > 0.01f) {
                    val tapA = combA[idxA]
                    val tapB = combB[idxB]
                    combA[idxA] = m + tapA * feedback
                    combB[idxB] = m + tapB * (feedback * 0.9f)
                    idxA = (idxA + 1) % delayA
                    idxB = (idxB + 1) % delayB
                    m = m * dry + ((tapA + tapB) * 0.5f) * wet
                }
                out[i] = (m * 32767f).toInt().coerceIn(-32768, 32767).toShort()
            }
        }
        return out
    }

    /**
     * Convenience wrapper for 16-bit little-endian PCM byte chunks used in WavEngine and MuxedAudioEngine.
     */
    fun processPcmInPlace(
        pcmBytes: ByteArray,
        channels: Int,
        sampleRateHz: Int,
        state: SpatialReverbState
    ) {
        val cfg = state.clamped()
        val count = pcmBytes.size / 2
        if (count <= 0 || !cfg.isActive) return
        val shorts = ShortArray(count)
        for (i in 0 until count) {
            val lo = pcmBytes[i * 2].toInt() and 0xFF
            val hi = pcmBytes[i * 2 + 1].toInt()
            shorts[i] = ((hi shl 8) or lo).toShort()
        }
        val processed = processInterleaved(shorts, channels, sampleRateHz, cfg)
        for (i in 0 until count) {
            val v = processed[i].toInt()
            pcmBytes[i * 2] = (v and 0xFF).toByte()
            pcmBytes[i * 2 + 1] = ((v ushr 8) and 0xFF).toByte()
        }
    }
}
