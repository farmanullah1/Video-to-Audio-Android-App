package com.example.data

import org.json.JSONObject

/**
 * Pure-Kotlin JSON codecs for per-track playback resume positions and custom chapter titles.
 */
object TrackStateCodecs {

    private const val MAX_TRACK_ENTRIES = 100

    fun encodeLongMap(map: Map<Long, Long>): String = JSONObject().apply {
        map.entries.take(MAX_TRACK_ENTRIES).forEach { (k, v) ->
            put(k.toString(), v)
        }
    }.toString()

    fun decodeLongMap(raw: String): Map<Long, Long> {
        if (raw.isBlank()) return emptyMap()
        return runCatching {
            val obj = JSONObject(raw)
            buildMap {
                obj.keys().forEach { key ->
                    val id = key.toLongOrNull() ?: return@forEach
                    val pos = obj.optLong(key, 0L)
                    if (pos > 0L) put(id, pos)
                }
            }
        }.getOrDefault(emptyMap())
    }

    fun encodeNestedStringMap(map: Map<Long, Map<Long, String>>): String = JSONObject().apply {
        map.entries.take(MAX_TRACK_ENTRIES).forEach { (trackId, inner) ->
            if (inner.isNotEmpty()) {
                put(
                    trackId.toString(),
                    JSONObject().apply {
                        inner.forEach { (markerMs, title) ->
                            if (title.isNotBlank()) put(markerMs.toString(), title.trim())
                        }
                    }
                )
            }
        }
    }.toString()

    fun decodeNestedStringMap(raw: String): Map<Long, Map<Long, String>> {
        if (raw.isBlank()) return emptyMap()
        return runCatching {
            val obj = JSONObject(raw)
            buildMap {
                obj.keys().forEach { trackKey ->
                    val trackId = trackKey.toLongOrNull() ?: return@forEach
                    val innerObj = obj.optJSONObject(trackKey) ?: return@forEach
                    val inner = buildMap {
                        innerObj.keys().forEach { msKey ->
                            val ms = msKey.toLongOrNull() ?: return@forEach
                            val title = innerObj.optString(msKey).trim()
                            if (title.isNotEmpty()) put(ms, title)
                        }
                    }
                    if (inner.isNotEmpty()) put(trackId, inner)
                }
            }
        }.getOrDefault(emptyMap())
    }

    fun encodeStringMap(map: Map<Long, String>): String = JSONObject().apply {
        map.entries.take(MAX_TRACK_ENTRIES).forEach { (k, v) ->
            if (v.isNotBlank()) put(k.toString(), v.trim())
        }
    }.toString()

    fun decodeStringMap(raw: String): Map<Long, String> {
        if (raw.isBlank()) return emptyMap()
        return runCatching {
            val obj = JSONObject(raw)
            buildMap {
                obj.keys().forEach { key ->
                    val id = key.toLongOrNull() ?: return@forEach
                    val value = obj.optString(key, "").trim()
                    if (value.isNotEmpty()) put(id, value)
                }
            }
        }.getOrDefault(emptyMap())
    }
}
