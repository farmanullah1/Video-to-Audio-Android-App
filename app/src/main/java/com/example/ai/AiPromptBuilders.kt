package com.example.ai

import com.example.data.AudioEntity
import com.example.dsp.ChapterMarker
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import kotlinx.coroutines.TimeoutCancellationException
import org.json.JSONObject

/**
 * Pure prompt builders, response parsers, chunk mergers, and user-friendly error mapping
 * extracted from [AiAudioAssistant].
 */
internal object AiPromptBuilders {

    fun buildCoverArtPrompt(
        record: AudioEntity,
        style: CoverArtStyle,
        customPrompt: String,
        isRemix: Boolean
    ): String = buildString {
        if (isRemix) {
            appendLine("Transform and restyle the attached image into a cohesive, studio-grade square album cover artwork.")
            appendLine("Preserve the recognizable subject or visual mood while elevating lighting, depth, and texture.")
        } else {
            appendLine("Create a cohesive, studio-grade square album cover artwork inspired by this audio track:")
        }
        appendLine("- Track title theme: ${record.title}")
        if (record.artist.isNotBlank() && !record.artist.equals("Unknown Artist", ignoreCase = true)) {
            appendLine("- Artist/creator mood: ${record.artist}")
        }
        if (record.genre.isNotBlank() && !record.genre.equals("General", ignoreCase = true)) {
            appendLine("- Genre: ${record.genre}")
        }
        if (record.aiSummary.isNotBlank()) {
            appendLine("- Audio atmosphere: ${record.aiSummary.take(220)}")
        }
        if (record.smartTagList.isNotEmpty()) {
            appendLine("- Visual motif tags: ${record.smartTagList.take(5).joinToString(", ")}")
        }
        appendLine("- Art direction (${style.label}): ${style.promptDirection}")
        if (customPrompt.isNotBlank()) {
            appendLine("- Custom user visual direction: ${customPrompt.trim().take(280)}")
        }
        append("Full-bleed 1:1 square artwork, centered visual focal point, no borders, no typography, no letters, no watermarks.")
    }

    fun buildSrtPrompt(title: String, prep: PreparedAiChunk): String = buildString {
        if (prep.totalChunks > 1) {
            appendLine("Listen carefully to segment ${prep.chunkIndex + 1} of ${prep.totalChunks} from audio track \"$title\" (segment duration ${prep.durationMs} ms).")
            appendLine("Produce an accurate SubRip (.srt) transcript with timestamps starting from 00:00:00,000 relative to the beginning of THIS audio segment.")
        } else {
            appendLine("Listen carefully to the attached audio track titled \"$title\" (duration ${prep.durationMs} ms).")
            appendLine("Produce an accurate, properly punctuated SubRip (.srt) transcript with sequential cue numbers and realistic timestamps in HH:MM:SS,mmm --> HH:MM:SS,mmm format.")
        }
        appendLine("If the audio is purely instrumental music with no spoken words, return a single concise SRT cue noting [Instrumental Music] and key musical shifts.")
        appendLine("Output ONLY valid SRT cues without markdown fences or extra commentary.")
    }

    fun buildLrcPrompt(title: String, prep: PreparedAiChunk): String = buildString {
        if (prep.totalChunks > 1) {
            appendLine("Listen to segment ${prep.chunkIndex + 1} of ${prep.totalChunks} from audio track \"$title\" (segment duration ${prep.durationMs} ms).")
            appendLine("Generate time-synced lyrics or spoken-line captions in standard LRC format: [mm:ss.xx] Line text, with timestamps relative to the start of THIS segment starting at [00:00.00].")
        } else {
            appendLine("Listen to the attached audio track \"$title\" (${prep.durationMs} ms).")
            appendLine("Generate time-synced lyrics or spoken-line captions in standard LRC format: [mm:ss.xx] Line text.")
        }
        appendLine("Keep lines concise for karaoke/follow-along display. Output ONLY valid LRC lines without markdown code fences.")
    }

    fun parseInsightsJson(
        jsonRaw: String,
        fallbackRecord: AudioEntity,
        segmentDurationMs: Long,
        offsetMs: Long
    ): AiTrackInsights {
        val json = JSONObject(jsonRaw)
        val summary = json.optString("summary", "").trim()
        val suggestedTitle = json.optString("suggestedTitle", fallbackRecord.title).trim().ifEmpty { fallbackRecord.title }
        val suggestedArtist = json.optString("suggestedArtist", fallbackRecord.artist).trim()
        val suggestedGenre = json.optString("suggestedGenre", fallbackRecord.genre).trim().ifEmpty { fallbackRecord.genre }

        val tagsArr = json.optJSONArray("smartTags")
        val tags = buildList {
            if (tagsArr != null) {
                for (i in 0 until tagsArr.length()) {
                    val t = tagsArr.optString(i, "").trim().lowercase()
                    if (t.isNotEmpty()) add(t)
                }
            }
        }.distinct().take(8)

        val chaptersArr = json.optJSONArray("chapters")
        val rawChapters = buildList {
            if (chaptersArr != null) {
                for (i in 0 until chaptersArr.length()) {
                    val obj = chaptersArr.optJSONObject(i) ?: continue
                    val start = offsetMs + obj.optLong("startMs", 0L).coerceIn(0L, segmentDurationMs)
                    val chTitle = obj.optString("title", "Chapter ${i + 1}").trim()
                    add(start to chTitle)
                }
            }
        }.sortedBy { it.first }

        val maxEnd = offsetMs + segmentDurationMs
        val chapters = rawChapters.mapIndexed { idx, (start, chTitle) ->
            val end = if (idx < rawChapters.lastIndex) {
                rawChapters[idx + 1].first.coerceAtLeast(start + 500L).coerceAtMost(maxEnd)
            } else {
                maxEnd
            }
            ChapterMarker(
                index = idx + 1,
                title = chTitle.ifEmpty { "Chapter ${idx + 1}" },
                startMs = start,
                endMs = end
            )
        }

        return AiTrackInsights(
            summary = summary,
            suggestedTitle = suggestedTitle,
            suggestedArtist = suggestedArtist,
            suggestedGenre = suggestedGenre,
            smartTags = tags,
            chapters = chapters
        )
    }

    fun cleanCodeFences(raw: String): String {
        val trimmed = raw.trim()
        if (!trimmed.startsWith("```")) return trimmed
        return trimmed
            .removePrefix("```srt")
            .removePrefix("```lrc")
            .removePrefix("```text")
            .removePrefix("```")
            .removeSuffix("```")
            .trim()
    }

    fun mapAiErrorMessage(error: Throwable, isImage: Boolean = false): String {
        if (error is TimeoutCancellationException || error is RequestTimeoutException) {
            return if (isImage) {
                "Image generation timed out. Please retry."
            } else {
                "AI request timed out. Try a shorter clip or retry."
            }
        }
        val raw = generateSequence(error) { it.cause }
            .mapNotNull { it.message }
            .joinToString(" | ")
        val lower = raw.lowercase()

        if ("app check" in lower || "appcheck" in lower || "attestation" in lower ||
            Regex("\\b40[13]\\b").containsMatchIn(lower)
        ) {
            return "Firebase App Check verification failed — register your Play Integrity or Debug token in Firebase Console."
        }

        if (error is QuotaExceededException ||
            "quota" in lower ||
            "resource_exhausted" in lower ||
            "resource exhausted" in lower ||
            "billing" in lower ||
            "blaze" in lower ||
            "429" in lower ||
            "rate limit" in lower
        ) {
            return if (isImage) {
                "Image generation quota reached — verify your Firebase Blaze billing plan or wait for quota reset."
            } else {
                "Gemini quota reached — wait for reset or verify your project's Firebase Blaze billing plan."
            }
        }

        if ("network" in lower || "unable to resolve host" in lower || "connect" in lower) {
            return "Network unavailable for AI processing. Check your connection and retry."
        }

        return error.localizedMessage?.takeIf { it.isNotBlank() }
            ?: if (isImage) "AI image generation failed." else "AI processing failed."
    }

    fun mergeInsightsChunks(
        chunks: List<AiTrackInsights>,
        totalDurationMs: Long,
        fallbackRecord: AudioEntity
    ): AiTrackInsights {
        if (chunks.isEmpty()) {
            return AiTrackInsights(
                summary = "",
                suggestedTitle = fallbackRecord.title,
                suggestedArtist = fallbackRecord.artist,
                suggestedGenre = fallbackRecord.genre,
                smartTags = emptyList(),
                chapters = emptyList()
            )
        }
        if (chunks.size == 1) return chunks.first()

        val mergedSummary = chunks
            .map { it.summary.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
            .joinToString(" ")
            .take(1200)

        val title = chunks.firstOrNull {
            it.suggestedTitle.isNotBlank() && it.suggestedTitle != fallbackRecord.title
        }?.suggestedTitle ?: chunks.first().suggestedTitle.ifBlank { fallbackRecord.title }

        val artist = chunks.firstOrNull {
            it.suggestedArtist.isNotBlank() && it.suggestedArtist != fallbackRecord.artist
        }?.suggestedArtist ?: chunks.first().suggestedArtist

        val genre = chunks.firstOrNull {
            it.suggestedGenre.isNotBlank() && !it.suggestedGenre.equals("General", ignoreCase = true)
        }?.suggestedGenre ?: chunks.first().suggestedGenre.ifBlank { fallbackRecord.genre }

        val tags = chunks.flatMap { it.smartTags }
            .groupingBy { it }
            .eachCount()
            .entries
            .sortedByDescending { it.value }
            .map { it.key }
            .take(8)

        val clampedDuration = totalDurationMs.coerceAtLeast(1000L)
        val rawChapters = chunks
            .flatMap { it.chapters }
            .sortedBy { it.startMs }
            .distinctBy { it.startMs to it.title }

        val mergedChapters = rawChapters.mapIndexed { idx, ch ->
            val start = ch.startMs.coerceIn(0L, clampedDuration)
            val end = if (idx < rawChapters.lastIndex) {
                rawChapters[idx + 1].startMs.coerceIn(start + 500L, clampedDuration)
            } else {
                clampedDuration
            }
            ch.copy(
                index = idx + 1,
                startMs = start,
                endMs = end
            )
        }

        return AiTrackInsights(
            summary = mergedSummary,
            suggestedTitle = title,
            suggestedArtist = artist,
            suggestedGenre = genre,
            smartTags = tags,
            chapters = mergedChapters
        )
    }
}
