package com.example.domain

import com.example.dsp.EqFilterType
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

data class CustomStudioPreset(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val format: OutputFormat = OutputFormat.M4A,
    val bitrateKbps: Int = 192,
    val sampleRateHz: Int = 44100,
    val channels: Int = 2,
    val normalizeLoudness: Boolean = false,
    val targetLufs: Double = -14.0,
    val noiseReduction: Boolean = false,
    val trimSilence: Boolean = false,
    val compressDynamics: Boolean = false,
    val vocalRemover: Boolean = false,
    val eqEnabled: Boolean = false,
    val eqBands: List<Int> = listOf(0, 0, 0, 0, 0),
    val eqQFactors: List<Float> = List(5) { 1.05f },
    val eqFilterTypes: List<EqFilterType> = List(5) { EqFilterType.PEAKING },
    val bassBoostStrength: Int = 0,
    val vocalEnhancer: Boolean = false,
    val createdAtMs: Long = System.currentTimeMillis()
)

object PresetBundleCodec {

    const val SCHEMA_VERSION = 1

    private val ALLOWED_BITRATES = setOf(32, 64, 96, 128, 160, 192, 256, 320)
    private val ALLOWED_SAMPLE_RATES = setOf(16000, 22050, 32000, 44100, 48000, 96000, 192000)

    data class DecodeResult(
        val presets: List<CustomStudioPreset>,
        val warnings: List<String> = emptyList(),
        val error: String? = null
    )

    fun encodePresets(presets: List<CustomStudioPreset>): String {
        val root = JSONObject()
        root.put("schemaVersion", SCHEMA_VERSION)
        root.put("exportedAtMs", System.currentTimeMillis())
        val arr = JSONArray()
        presets.forEach { preset ->
            val obj = JSONObject()
            obj.put("id", preset.id.ifBlank { UUID.randomUUID().toString() })
            obj.put("name", preset.name.trim().take(60).ifBlank { "Custom Preset" })
            obj.put("format", preset.format.name)
            obj.put("bitrateKbps", preset.bitrateKbps.coerceIn(32, 320))
            obj.put("sampleRateHz", preset.sampleRateHz.coerceIn(16000, 192000))
            obj.put("channels", preset.channels.coerceIn(1, 2))
            obj.put("normalizeLoudness", preset.normalizeLoudness)
            obj.put("targetLufs", preset.targetLufs.coerceIn(-24.0, -9.0))
            obj.put("noiseReduction", preset.noiseReduction)
            obj.put("trimSilence", preset.trimSilence)
            obj.put("compressDynamics", preset.compressDynamics)
            obj.put("vocalRemover", preset.vocalRemover)
            obj.put("eqEnabled", preset.eqEnabled)
            obj.put("eqBands", JSONArray(List(5) { i -> preset.eqBands.getOrElse(i) { 0 }.coerceIn(-12, 12) }))
            obj.put("eqQFactors", JSONArray(List(5) { i -> preset.eqQFactors.getOrElse(i) { 1.05f }.coerceIn(0.4f, 4.0f).toDouble() }))
            obj.put("eqFilterTypes", JSONArray(List(5) { i -> preset.eqFilterTypes.getOrElse(i) { EqFilterType.PEAKING }.name }))
            obj.put("bassBoostStrength", preset.bassBoostStrength.coerceIn(0, 1000))
            obj.put("vocalEnhancer", preset.vocalEnhancer)
            obj.put("createdAtMs", preset.createdAtMs)
            arr.put(obj)
        }
        root.put("presets", arr)
        return root.toString(2)
    }

    fun decodePresets(json: String): DecodeResult {
        if (json.isBlank()) {
            return DecodeResult(emptyList(), emptyList(), "Preset file is empty.")
        }
        return try {
            val root = JSONObject(json)
            val version = root.optInt("schemaVersion", -1)
            if (version != SCHEMA_VERSION) {
                return DecodeResult(
                    presets = emptyList(),
                    error = "Unsupported preset schema version ($version). Expected version $SCHEMA_VERSION."
                )
            }
            val arr = root.optJSONArray("presets")
                ?: return DecodeResult(emptyList(), error = "Preset bundle is missing the 'presets' list.")

            val warnings = mutableListOf<String>()
            val decoded = mutableListOf<CustomStudioPreset>()
            val seenIds = mutableSetOf<String>()

            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val rawName = obj.optString("name", "").trim()
                if (rawName.isEmpty()) {
                    warnings.add("Skipped preset #${i + 1}: missing name.")
                    continue
                }
                val rawId = obj.optString("id", "").trim()
                val safeId = if (rawId.isNotEmpty() && seenIds.add(rawId)) {
                    rawId
                } else {
                    UUID.randomUUID().toString().also { seenIds.add(it) }
                }

                val formatStr = obj.optString("format", OutputFormat.M4A.name)
                val format = OutputFormat.entries.firstOrNull { it.name == formatStr }
                    ?: OutputFormat.M4A.also { warnings.add("Preset '$rawName': unknown format '$formatStr', reset to M4A.") }

                val rawBitrate = obj.optInt("bitrateKbps", 192).coerceIn(32, 320)
                val bitrate = ALLOWED_BITRATES.minByOrNull { kotlin.math.abs(it - rawBitrate) } ?: 192

                val rawSr = obj.optInt("sampleRateHz", 44100).coerceIn(16000, 192000)
                val sampleRate = ALLOWED_SAMPLE_RATES.minByOrNull { kotlin.math.abs(it - rawSr) } ?: 44100

                val channels = obj.optInt("channels", 2).coerceIn(1, 2)
                val targetLufs = obj.optDouble("targetLufs", -14.0).let {
                    if (it.isFinite()) it.coerceIn(-24.0, -9.0) else -14.0
                }

                val bandsArr = obj.optJSONArray("eqBands")
                val bands = List(5) { b ->
                    (bandsArr?.optInt(b, 0) ?: 0).coerceIn(-12, 12)
                }

                val qArr = obj.optJSONArray("eqQFactors")
                val qFactors = List(5) { b ->
                    val raw = qArr?.optDouble(b, 1.05) ?: 1.05
                    if (raw.isFinite()) raw.toFloat().coerceIn(0.4f, 4.0f) else 1.05f
                }

                val ftArr = obj.optJSONArray("eqFilterTypes")
                val filterTypes = List(5) { b ->
                    val ftName = ftArr?.optString(b, EqFilterType.PEAKING.name) ?: EqFilterType.PEAKING.name
                    EqFilterType.entries.firstOrNull { it.name == ftName } ?: EqFilterType.PEAKING
                }

                decoded.add(
                    CustomStudioPreset(
                        id = safeId,
                        name = rawName.take(60),
                        format = format,
                        bitrateKbps = bitrate,
                        sampleRateHz = sampleRate,
                        channels = channels,
                        normalizeLoudness = obj.optBoolean("normalizeLoudness", false),
                        targetLufs = targetLufs,
                        noiseReduction = obj.optBoolean("noiseReduction", false),
                        trimSilence = obj.optBoolean("trimSilence", false),
                        compressDynamics = obj.optBoolean("compressDynamics", false),
                        vocalRemover = obj.optBoolean("vocalRemover", false),
                        eqEnabled = obj.optBoolean("eqEnabled", false),
                        eqBands = bands,
                        eqQFactors = qFactors,
                        eqFilterTypes = filterTypes,
                        bassBoostStrength = obj.optInt("bassBoostStrength", 0).coerceIn(0, 1000),
                        vocalEnhancer = obj.optBoolean("vocalEnhancer", false),
                        createdAtMs = obj.optLong("createdAtMs", System.currentTimeMillis()).coerceAtLeast(0L)
                    )
                )
            }

            DecodeResult(presets = decoded, warnings = warnings, error = null)
        } catch (e: Exception) {
            DecodeResult(emptyList(), error = "Invalid preset JSON: ${e.message ?: "parse error"}")
        }
    }

    fun mergePresets(
        existing: List<CustomStudioPreset>,
        incoming: List<CustomStudioPreset>
    ): List<CustomStudioPreset> {
        val byId = LinkedHashMap<String, CustomStudioPreset>()
        existing.forEach { byId[it.id] = it }
        incoming.forEach { byId[it.id] = it }
        return byId.values.toList()
    }
}
