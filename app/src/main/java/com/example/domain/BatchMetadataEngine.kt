package com.example.domain

import com.example.data.AudioEntity
import java.util.Locale

enum class BatchCaseMode(val label: String) {
    KEEP("Keep Case"),
    TITLE_CASE("Title Case"),
    SENTENCE_CASE("Sentence Case"),
    LOWERCASE("lowercase")
}

data class BatchCleanupRuleSet(
    val patternTemplate: String = "{title}",
    val findText: String = "",
    val replaceText: String = "",
    val useRegex: Boolean = false,
    val stripUnderscoresAndDots: Boolean = true,
    val stripBracketedTags: Boolean = false,
    val caseMode: BatchCaseMode = BatchCaseMode.KEEP,
    val startNumber: Int = 1,
    val padDigits: Int = 2,
    val artistOverride: String = "",
    val albumOverride: String = "",
    val genreOverride: String = "",
    val collectionOverride: String = ""
)

data class BatchCleanupPreviewItem(
    val recordId: Long,
    val oldTitle: String,
    val newTitle: String,
    val newArtist: String,
    val newAlbum: String,
    val newGenre: String,
    val newCollection: String,
    val hasChanged: Boolean,
    val hasCollision: Boolean,
    val regexError: String? = null
)

object BatchMetadataEngine {

    private val BRACKET_REGEX = Regex("""\s*[\[\(][^\]\)]*[\]\)]""")
    private val MULTI_SPACE_REGEX = Regex("""\s{2,}""")

    val AVAILABLE_TOKENS = listOf(
        "{title}" to "Title",
        "{artist}" to "Artist",
        "{album}" to "Album",
        "{genre}" to "Genre",
        "{index}" to "Track #",
        "{format}" to "Format"
    )

    fun buildPreview(
        records: List<AudioEntity>,
        rules: BatchCleanupRuleSet
    ): List<BatchCleanupPreviewItem> {
        val compiledRegex = if (rules.useRegex && rules.findText.isNotEmpty()) {
            runCatching { Regex(rules.findText) }.getOrElse { ex ->
                return records.map { r ->
                    BatchCleanupPreviewItem(
                        recordId = r.id,
                        oldTitle = r.title,
                        newTitle = r.title,
                        newArtist = r.artist,
                        newAlbum = r.album,
                        newGenre = r.genre,
                        newCollection = r.collectionName,
                        hasChanged = false,
                        hasCollision = false,
                        regexError = ex.message ?: "Invalid regex pattern"
                    )
                }
            }
        } else null

        val drafts = records.mapIndexed { idx, record ->
            val trackNum = (rules.startNumber + idx).toString().padStart(rules.padDigits.coerceIn(1, 4), '0')
            var title = record.title

            if (rules.stripBracketedTags) {
                title = title.replace(BRACKET_REGEX, " ")
            }
            if (rules.stripUnderscoresAndDots) {
                title = title.replace('_', ' ').replace('.', ' ')
            }
            if (rules.findText.isNotEmpty()) {
                title = if (compiledRegex != null) {
                    title.replace(compiledRegex, rules.replaceText)
                } else {
                    title.replace(rules.findText, rules.replaceText, ignoreCase = true)
                }
            }
            title = applyCase(title.replace(MULTI_SPACE_REGEX, " ").trim(), rules.caseMode)
            if (title.isBlank()) title = record.title

            val artist = rules.artistOverride.trim().ifBlank { record.artist }
            val album = rules.albumOverride.trim().ifBlank { record.album }
            val genre = rules.genreOverride.trim().ifBlank { record.genre }
            val collection = rules.collectionOverride.trim().ifBlank { record.collectionName }

            val template = rules.patternTemplate.ifBlank { "{title}" }
            val finalTitle = template
                .replace("{title}", title)
                .replace("{artist}", artist)
                .replace("{album}", album)
                .replace("{genre}", genre)
                .replace("{index}", trackNum)
                .replace("{format}", record.format.uppercase(Locale.US))
                .replace(MULTI_SPACE_REGEX, " ")
                .trim()
                .ifBlank { record.title }

            val changed = finalTitle != record.title ||
                artist != record.artist ||
                album != record.album ||
                genre != record.genre ||
                collection != record.collectionName

            BatchCleanupPreviewItem(
                recordId = record.id,
                oldTitle = record.title,
                newTitle = finalTitle,
                newArtist = artist,
                newAlbum = album,
                newGenre = genre,
                newCollection = collection,
                hasChanged = changed,
                hasCollision = false
            )
        }

        val counts = drafts.groupingBy { it.newTitle.lowercase(Locale.ROOT) }.eachCount()
        return drafts.map { item ->
            item.copy(hasCollision = (counts[item.newTitle.lowercase(Locale.ROOT)] ?: 0) > 1)
        }
    }

    private fun applyCase(text: String, mode: BatchCaseMode): String = when (mode) {
        BatchCaseMode.KEEP -> text
        BatchCaseMode.LOWERCASE -> text.lowercase(Locale.ROOT)
        BatchCaseMode.SENTENCE_CASE -> {
            val lower = text.lowercase(Locale.ROOT)
            lower.replaceFirstChar { ch -> if (ch.isLowerCase()) ch.titlecase(Locale.ROOT) else ch.toString() }
        }
        BatchCaseMode.TITLE_CASE -> text.split(' ').joinToString(" ") { word ->
            if (word.isEmpty()) word
            else word.lowercase(Locale.ROOT).replaceFirstChar { ch ->
                if (ch.isLowerCase()) ch.titlecase(Locale.ROOT) else ch.toString()
            }
        }
    }
}
