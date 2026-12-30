package com.example.domain

import com.example.dsp.EqFilterType
import com.example.dsp.EqualizerState
import com.example.export.AudiogramAspect
import com.example.export.AudiogramBackgroundMode
import com.example.export.AudiogramCaptionPosition
import com.example.export.AudiogramCaptionScale
import com.example.export.AudiogramFontStyle
import com.example.export.AudiogramStyleConfig
import com.example.export.AudiogramTheme
import com.example.export.AudiogramWatermarkPosition
import com.example.export.AudiogramWaveStyle
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

data class AudiogramBrandTemplate(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val aspect: AudiogramAspect = AudiogramAspect.SQUARE_1_1,
    val includeCaptions: Boolean = true,
    val styleConfig: AudiogramStyleConfig = AudiogramStyleConfig(),
    val createdAtMs: Long = System.currentTimeMillis()
)

object AudiogramTemplateCodec {
    const val SCHEMA_VERSION = 1

    fun encode(templates: List<AudiogramBrandTemplate>): String {
        val root = JSONObject()
        root.put("schemaVersion", SCHEMA_VERSION)
        val arr = JSONArray()
        templates.forEach { tpl ->
            val s = tpl.styleConfig
            arr.put(
                JSONObject().apply {
                    put("id", tpl.id.ifBlank { UUID.randomUUID().toString() })
                    put("name", tpl.name.trim().take(48).ifBlank { "Brand Template" })
                    put("aspect", tpl.aspect.name)
                    put("includeCaptions", tpl.includeCaptions)
                    put("theme", s.theme.name)
                    put("waveStyle", s.waveStyle.name)
                    put("captionPosition", s.captionPosition.name)
                    put("captionScale", s.captionScale.name)
                    put("fontStyle", s.fontStyle.name)
                    put("showWatermark", s.showWatermark)
                    put("watermarkText", s.sanitizedWatermark)
                    put("watermarkPosition", s.watermarkPosition.name)
                    put("backgroundMode", s.backgroundMode.name)
                    put("backgroundBlurRadius", s.clampedBlurRadius.toDouble())
                    put("backgroundDimAlpha", s.clampedDimAlpha.toDouble())
                    put("showParticles", s.showParticles)
                    put("showRadialGlow", s.showRadialGlow)
                    put("showVignette", s.showVignette)
                    put("frameLayout", s.frameLayout.name)
                    put("showFilmGrain", s.showFilmGrain)
                    put("createdAtMs", tpl.createdAtMs.coerceAtLeast(0L))
                }
            )
        }
        root.put("templates", arr)
        return root.toString()
    }

    fun decode(json: String): List<AudiogramBrandTemplate> {
        if (json.isBlank()) return emptyList()
        return runCatching {
            val root = JSONObject(json)
            if (root.optInt("schemaVersion", -1) != SCHEMA_VERSION) return emptyList()
            val arr = root.optJSONArray("templates") ?: return emptyList()
            val seenIds = mutableSetOf<String>()
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val name = obj.optString("name", "").trim().take(48)
                    if (name.isEmpty()) continue
                    val rawId = obj.optString("id", "").trim()
                    val safeId = if (rawId.isNotEmpty() && seenIds.add(rawId)) rawId
                    else UUID.randomUUID().toString().also { seenIds.add(it) }
                    val aspect = AudiogramAspect.entries.firstOrNull { it.name == obj.optString("aspect") }
                        ?: AudiogramAspect.SQUARE_1_1
                    val rawBg = obj.optString("backgroundMode", AudiogramBackgroundMode.THEME.name)
                    // Do not restore ephemeral cache paths across unrelated tracks; fall back to THEME if CUSTOM_PHOTO
                    val safeBg = if (rawBg == AudiogramBackgroundMode.CUSTOM_PHOTO.name) {
                        AudiogramBackgroundMode.COVER_BLUR.name
                    } else rawBg
                    val style = AudiogramStyleConfig.fromNames(
                        themeName = obj.optString("theme", AudiogramTheme.MIDNIGHT_GLASS.name),
                        waveStyleName = obj.optString("waveStyle", AudiogramWaveStyle.BARS.name),
                        captionPositionName = obj.optString("captionPosition", AudiogramCaptionPosition.BOTTOM.name),
                        captionScaleName = obj.optString("captionScale", AudiogramCaptionScale.STANDARD.name),
                        fontStyleName = obj.optString("fontStyle", AudiogramFontStyle.SANS.name),
                        showWatermark = obj.optBoolean("showWatermark", false),
                        watermarkText = obj.optString("watermarkText", ""),
                        watermarkPositionName = obj.optString("watermarkPosition", AudiogramWatermarkPosition.TOP_END.name),
                        backgroundModeName = safeBg,
                        backgroundImagePath = null,
                        backgroundBlurRadius = obj.optDouble("backgroundBlurRadius", AudiogramStyleConfig.DEFAULT_BLUR_RADIUS.toDouble()).toFloat(),
                        backgroundDimAlpha = obj.optDouble("backgroundDimAlpha", AudiogramStyleConfig.DEFAULT_DIM_ALPHA.toDouble()).toFloat(),
                        showParticles = obj.optBoolean("showParticles", true),
                        showRadialGlow = obj.optBoolean("showRadialGlow", true),
                        showVignette = obj.optBoolean("showVignette", true),
                        frameLayoutName = obj.optString("frameLayout", com.example.export.AudiogramFrameLayout.CENTERED_CARD.name),
                        showFilmGrain = obj.optBoolean("showFilmGrain", false)
                    )
                    add(
                        AudiogramBrandTemplate(
                            id = safeId,
                            name = name,
                            aspect = aspect,
                            includeCaptions = obj.optBoolean("includeCaptions", true),
                            styleConfig = style,
                            createdAtMs = obj.optLong("createdAtMs", 0L).coerceAtLeast(0L)
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }
}

data class CustomEqPreset(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val bandLevels: List<Int> = listOf(0, 0, 0, 0, 0),
    val bandQFactors: List<Float> = List(5) { EqualizerState.DEFAULT_Q_FACTOR },
    val bandFilterTypes: List<EqFilterType> = List(5) { EqFilterType.PEAKING },
    val bassBoostStrength: Int = 0,
    val vocalEnhancer: Boolean = false,
    val createdAtMs: Long = System.currentTimeMillis()
) {
    fun toEqualizerState(enabled: Boolean = true): EqualizerState = EqualizerState(
        isEnabled = enabled,
        presetName = name,
        bandLevels = List(5) { i -> bandLevels.getOrElse(i) { 0 }.coerceIn(-12, 12) },
        bassBoostStrength = bassBoostStrength.coerceIn(0, 1000),
        vocalEnhancer = vocalEnhancer,
        bandQFactors = List(5) { i ->
            bandQFactors.getOrElse(i) { EqualizerState.DEFAULT_Q_FACTOR }
                .coerceIn(EqualizerState.MIN_Q_FACTOR, EqualizerState.MAX_Q_FACTOR)
        },
        bandFilterTypes = List(5) { i -> bandFilterTypes.getOrElse(i) { EqFilterType.PEAKING } }
    )
}

object CustomEqPresetCodec {
    const val SCHEMA_VERSION = 1

    fun encode(presets: List<CustomEqPreset>): String {
        val root = JSONObject()
        root.put("schemaVersion", SCHEMA_VERSION)
        val arr = JSONArray()
        presets.forEach { preset ->
            arr.put(
                JSONObject().apply {
                    put("id", preset.id.ifBlank { UUID.randomUUID().toString() })
                    put("name", preset.name.trim().take(40).ifBlank { "EQ Preset" })
                    put("bandLevels", JSONArray(List(5) { i -> preset.bandLevels.getOrElse(i) { 0 }.coerceIn(-12, 12) }))
                    put(
                        "bandQFactors",
                        JSONArray(List(5) { i ->
                            preset.bandQFactors.getOrElse(i) { EqualizerState.DEFAULT_Q_FACTOR }
                                .coerceIn(EqualizerState.MIN_Q_FACTOR, EqualizerState.MAX_Q_FACTOR)
                                .toDouble()
                        })
                    )
                    put(
                        "bandFilterTypes",
                        JSONArray(List(5) { i -> preset.bandFilterTypes.getOrElse(i) { EqFilterType.PEAKING }.name })
                    )
                    put("bassBoostStrength", preset.bassBoostStrength.coerceIn(0, 1000))
                    put("vocalEnhancer", preset.vocalEnhancer)
                    put("createdAtMs", preset.createdAtMs.coerceAtLeast(0L))
                }
            )
        }
        root.put("presets", arr)
        return root.toString()
    }

    fun decode(json: String): List<CustomEqPreset> {
        if (json.isBlank()) return emptyList()
        return runCatching {
            val root = JSONObject(json)
            if (root.optInt("schemaVersion", -1) != SCHEMA_VERSION) return emptyList()
            val arr = root.optJSONArray("presets") ?: return emptyList()
            val seenIds = mutableSetOf<String>()
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val name = obj.optString("name", "").trim().take(40)
                    if (name.isEmpty()) continue
                    val rawId = obj.optString("id", "").trim()
                    val safeId = if (rawId.isNotEmpty() && seenIds.add(rawId)) rawId
                    else UUID.randomUUID().toString().also { seenIds.add(it) }
                    val bandsArr = obj.optJSONArray("bandLevels")
                    val qArr = obj.optJSONArray("bandQFactors")
                    val ftArr = obj.optJSONArray("bandFilterTypes")
                    add(
                        CustomEqPreset(
                            id = safeId,
                            name = name,
                            bandLevels = List(5) { b -> (bandsArr?.optInt(b, 0) ?: 0).coerceIn(-12, 12) },
                            bandQFactors = List(5) { b ->
                                val raw = qArr?.optDouble(b, EqualizerState.DEFAULT_Q_FACTOR.toDouble())
                                    ?: EqualizerState.DEFAULT_Q_FACTOR.toDouble()
                                if (raw.isFinite()) {
                                    raw.toFloat().coerceIn(EqualizerState.MIN_Q_FACTOR, EqualizerState.MAX_Q_FACTOR)
                                } else EqualizerState.DEFAULT_Q_FACTOR
                            },
                            bandFilterTypes = List(5) { b ->
                                val ft = ftArr?.optString(b, EqFilterType.PEAKING.name) ?: EqFilterType.PEAKING.name
                                EqFilterType.entries.firstOrNull { it.name == ft } ?: EqFilterType.PEAKING
                            },
                            bassBoostStrength = obj.optInt("bassBoostStrength", 0).coerceIn(0, 1000),
                            vocalEnhancer = obj.optBoolean("vocalEnhancer", false),
                            createdAtMs = obj.optLong("createdAtMs", 0L).coerceAtLeast(0L)
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }
}
