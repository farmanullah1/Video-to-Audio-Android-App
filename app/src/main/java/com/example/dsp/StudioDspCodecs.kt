package com.example.dsp

import org.json.JSONArray
import org.json.JSONObject

/**
 * Lightweight org.json codecs for persisting [GainEnvelopeConfig] and [ClarityDynamicsState]
 * inside DataStore without adding reflection or schema migrations.
 */
object GainEnvelopeCodec {

    fun encode(config: GainEnvelopeConfig): String = JSONObject().apply {
        put("fadeInMs", config.fadeInMs)
        put("fadeOutMs", config.fadeOutMs)
        put("fadeInCurve", config.fadeInCurve.name)
        put("fadeOutCurve", config.fadeOutCurve.name)
        put(
            "keyframes",
            JSONArray().apply {
                config.keyframes.forEach { kf ->
                    put(
                        JSONObject().apply {
                            put("t", kf.normalizedTime.toDouble())
                            put("db", kf.clampedDb.toDouble())
                        }
                    )
                }
            }
        )
    }.toString()

    fun decode(raw: String): GainEnvelopeConfig {
        if (raw.isBlank()) return GainEnvelopeConfig()
        return runCatching {
            val obj = JSONObject(raw)
            val fadeInCurve = FadeCurveType.entries.firstOrNull {
                it.name == obj.optString("fadeInCurve")
            } ?: FadeCurveType.EASE_IN_OUT
            val fadeOutCurve = FadeCurveType.entries.firstOrNull {
                it.name == obj.optString("fadeOutCurve")
            } ?: FadeCurveType.EASE_IN_OUT
            val arr = obj.optJSONArray("keyframes")
            val kfs = buildList {
                if (arr != null) {
                    for (i in 0 until arr.length()) {
                        val item = arr.optJSONObject(i) ?: continue
                        add(
                            GainKeyframe(
                                timeFraction = item.optDouble("t", 0.0).toFloat(),
                                gainDb = item.optDouble("db", 0.0).toFloat()
                            )
                        )
                    }
                }
            }
            GainEnvelopeConfig(
                fadeInMs = obj.optLong("fadeInMs", 0L).coerceAtLeast(0L),
                fadeOutMs = obj.optLong("fadeOutMs", 0L).coerceAtLeast(0L),
                fadeInCurve = fadeInCurve,
                fadeOutCurve = fadeOutCurve,
                keyframes = kfs
            )
        }.getOrDefault(GainEnvelopeConfig())
    }

    fun encodeMap(map: Map<Long, GainEnvelopeConfig>): String = JSONObject().apply {
        map.forEach { (id, cfg) ->
            if (cfg.hasActiveEnvelope) {
                put(id.toString(), encode(cfg))
            }
        }
    }.toString()

    fun decodeMap(raw: String): Map<Long, GainEnvelopeConfig> {
        if (raw.isBlank()) return emptyMap()
        return runCatching {
            val obj = JSONObject(raw)
            buildMap {
                val keys = obj.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    val id = k.toLongOrNull() ?: continue
                    val value = obj.optString(k)
                    if (value.isNotBlank()) put(id, decode(value))
                }
            }
        }.getOrDefault(emptyMap())
    }
}

object ClarityDynamicsCodec {

    fun encode(state: ClarityDynamicsState): String = JSONObject().apply {
        put("macro", state.activeMacro.name)
        put(
            "gate",
            JSONObject().apply {
                put("enabled", state.noiseGate.enabled)
                put("thresholdDb", state.noiseGate.clampedThresholdDb.toDouble())
                put("floorDb", state.noiseGate.clampedFloorDb.toDouble())
                put("attackMs", state.noiseGate.attackMs.toDouble())
                put("releaseMs", state.noiseGate.releaseMs.toDouble())
            }
        )
        put(
            "deEsser",
            JSONObject().apply {
                put("enabled", state.deEsser.enabled)
                put("freqHz", state.deEsser.clampedFreqHz.toDouble())
                put("thresholdDb", state.deEsser.clampedThresholdDb.toDouble())
                put("maxReductionDb", state.deEsser.clampedMaxReductionDb.toDouble())
            }
        )
        put(
            "clarity",
            JSONObject().apply {
                put("enabled", state.vocalClarity.enabled)
                put("presence", state.vocalClarity.clampedPresence.toDouble())
                put("warmth", state.vocalClarity.clampedWarmth.toDouble())
            }
        )
    }.toString()

    fun decode(raw: String): ClarityDynamicsState {
        if (raw.isBlank()) return ClarityDynamicsState()
        return runCatching {
            val obj = JSONObject(raw)
            val macro = MasteringMacro.entries.firstOrNull {
                it.name == obj.optString("macro")
            } ?: MasteringMacro.BYPASS
            val gateObj = obj.optJSONObject("gate")
            val deObj = obj.optJSONObject("deEsser")
            val clObj = obj.optJSONObject("clarity")
            ClarityDynamicsState(
                noiseGate = if (gateObj != null) {
                    NoiseGateConfig(
                        enabled = gateObj.optBoolean("enabled", false),
                        thresholdDb = gateObj.optDouble("thresholdDb", -42.0).toFloat(),
                        floorDb = gateObj.optDouble("floorDb", -24.0).toFloat(),
                        attackMs = gateObj.optDouble("attackMs", 8.0).toFloat(),
                        releaseMs = gateObj.optDouble("releaseMs", 140.0).toFloat()
                    )
                } else NoiseGateConfig(),
                deEsser = if (deObj != null) {
                    DeEsserConfig(
                        enabled = deObj.optBoolean("enabled", false),
                        centerFreqHz = deObj.optDouble("freqHz", 6500.0).toFloat(),
                        thresholdDb = deObj.optDouble("thresholdDb", -22.0).toFloat(),
                        maxReductionDb = deObj.optDouble("maxReductionDb", 8.0).toFloat()
                    )
                } else DeEsserConfig(),
                vocalClarity = if (clObj != null) {
                    VocalClarityConfig(
                        enabled = clObj.optBoolean("enabled", false),
                        presenceAmount = clObj.optDouble("presence", 0.55).toFloat(),
                        warmthAmount = clObj.optDouble("warmth", 0.25).toFloat()
                    )
                } else VocalClarityConfig(),
                activeMacro = macro
            )
        }.getOrDefault(ClarityDynamicsState())
    }
}
