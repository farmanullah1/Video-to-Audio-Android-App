package com.example.data

import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/**
 * User-defined smart playlist rule persisted in DataStore.
 */
data class CustomSmartRule(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val formatFilter: String = "",
    val minDurationSec: Int = 0,
    val keyword: String = "",
    val favoritesOnly: Boolean = false
) {
    fun matches(record: AudioEntity): Boolean {
        if (favoritesOnly && !record.favorite) return false
        if (formatFilter.isNotBlank() && !record.format.equals(formatFilter.trim(), ignoreCase = true)) return false
        if (minDurationSec > 0 && record.durationMs < minDurationSec * 1000L) return false
        if (keyword.isNotBlank()) {
            val q = keyword.trim()
            val hit = record.title.contains(q, ignoreCase = true) ||
                record.artist.contains(q, ignoreCase = true) ||
                record.album.contains(q, ignoreCase = true) ||
                record.genre.contains(q, ignoreCase = true) ||
                record.collectionName.contains(q, ignoreCase = true) ||
                record.smartTags.contains(q, ignoreCase = true)
            if (!hit) return false
        }
        return true
    }
}

object CustomSmartRuleCodec {
    private const val MAX_RULES = 20

    fun encode(rules: List<CustomSmartRule>): String = JSONArray().apply {
        rules.take(MAX_RULES).forEach { r ->
            put(
                JSONObject().apply {
                    put("id", r.id)
                    put("name", r.name.trim())
                    put("fmt", r.formatFilter.trim())
                    put("minSec", r.minDurationSec.coerceAtLeast(0))
                    put("kw", r.keyword.trim())
                    put("fav", r.favoritesOnly)
                }
            )
        }
    }.toString()

    fun decode(raw: String): List<CustomSmartRule> {
        if (raw.isBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length().coerceAtMost(MAX_RULES)) {
                    val o = arr.optJSONObject(i) ?: continue
                    val name = o.optString("name").trim()
                    if (name.isEmpty()) continue
                    add(
                        CustomSmartRule(
                            id = o.optString("id").ifBlank { UUID.randomUUID().toString() },
                            name = name,
                            formatFilter = o.optString("fmt").trim(),
                            minDurationSec = o.optInt("minSec", 0).coerceAtLeast(0),
                            keyword = o.optString("kw").trim(),
                            favoritesOnly = o.optBoolean("fav", false)
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }
}
