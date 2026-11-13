package com.example.naming

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object NamingEngine {

    const val DEFAULT_TEMPLATE = "{source_name_clean}"

    val AVAILABLE_TEMPLATES = listOf(
        "{source_name_clean}",
        "{source_name_clean} - {format}",
        "{artist} - {title}",
        "{date}_{source_name_clean}",
        "{sequence}_{source_name_clean}"
    )

    fun applyTemplate(
        template: String,
        sourceName: String,
        format: String,
        sequence: Int = 1,
        title: String? = null,
        artist: String? = null,
        date: Long = System.currentTimeMillis()
    ): String {
        val cleanSource = Sanitizer.sanitize(sourceName.substringBeforeLast("."))
        val resolvedTitle = if (!title.isNullOrBlank()) Sanitizer.sanitize(title) else cleanSource
        val resolvedArtist = if (!artist.isNullOrBlank()) Sanitizer.sanitize(artist) else "Unknown Artist"
        val dateStr = SimpleDateFormat("yyyyMMdd", Locale.US).format(Date(date))
        val seqStr = String.format(Locale.US, "%02d", sequence)

        var result = template
            .replace("{source_name_clean}", cleanSource)
            .replace("{source_name}", sourceName.substringBeforeLast("."))
            .replace("{format}", format.lowercase())
            .replace("{FORMAT}", format.uppercase())
            .replace("{sequence}", seqStr)
            .replace("{date}", dateStr)
            .replace("{title}", resolvedTitle)
            .replace("{artist}", resolvedArtist)

        return Sanitizer.sanitize(result, cleanPrefixes = false)
    }

    /**
     * Resolves in-batch duplicate names by appending incremental indices.
     */
    fun resolveConflicts(names: List<String>): List<String> {
        val seen = mutableMapOf<String, Int>()
        return names.map { name ->
            val key = name.lowercase()
            val count = seen.getOrDefault(key, 0)
            seen[key] = count + 1
            if (count == 0) {
                name
            } else {
                "$name ($count)"
            }
        }
    }
}
