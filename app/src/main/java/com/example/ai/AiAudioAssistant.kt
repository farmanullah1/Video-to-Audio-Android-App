package com.example.ai

import android.content.Context
import android.util.Log
import com.example.data.AudioEntity
import com.example.diagnostics.ErrorLogManager
import com.example.diagnostics.ErrorSeverity
import com.example.dsp.ChapterMarker
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

private const val TAG = "AiAudioAssistant"
private const val AI_MODEL_ID = "gemini-3.8-flash"

data class AiTrackInsights(
    val summary: String,
    val suggestedTitle: String,
    val suggestedArtist: String,
    val suggestedGenre: String,
    val smartTags: List<String>,
    val chapters: List<ChapterMarker>
)

sealed interface AiStreamEvent {
    data object Preparing : AiStreamEvent
    data class Streaming(val partialText: String) : AiStreamEvent
    data class Completed(val text: String, val usedCompressedPreview: Boolean) : AiStreamEvent
    data class Error(val message: String) : AiStreamEvent
}

class AiAudioAssistant {

    private val streamModel by lazy {
        Firebase.ai.generativeModel(modelName = AI_MODEL_ID)
    }

    private val insightsSchema by lazy {
        Schema.obj(
            properties = mapOf(
                "summary" to Schema.string(description = "Concise 2-4 sentence summary of the audio content."),
                "suggestedTitle" to Schema.string(description = "Clean, descriptive human-readable title."),
                "suggestedArtist" to Schema.string(description = "Speaker, creator, or artist name if discernible, otherwise empty string."),
                "suggestedGenre" to Schema.string(description = "Primary category or genre such as Podcast, Lecture, Voice Memo, Acoustic, Electronic, Ambient, or Interview."),
                "smartTags" to Schema.array(
                    items = Schema.string(),
                    description = "Up to 8 concise lowercase tags describing mood, topic, instruments, or style."
                ),
                "chapters" to Schema.array(
                    items = Schema.obj(
                        properties = mapOf(
                            "startMs" to Schema.integer(description = "Chapter start timestamp in milliseconds."),
                            "title" to Schema.string(description = "Short chapter title (2-6 words)."),
                            "summary" to Schema.string(description = "One-sentence description of what occurs in this section.")
                        )
                    ),
                    description = "Chronological chapter markers covering the track duration."
                )
            ),
            optionalProperties = listOf("suggestedArtist")
        )
    }

    private val structuredInsightsModel by lazy {
        Firebase.ai.generativeModel(
            modelName = AI_MODEL_ID,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = insightsSchema
            }
        )
    }

    fun transcribeSrtStream(context: Context, record: AudioEntity): Flow<AiStreamEvent> = flow {
        emit(AiStreamEvent.Preparing)
        val prep = AudioAiPreparer.prepare(context, record).getOrElse { err ->
            ErrorLogManager.recordNonFatal(
                tag = "ai_prepare",
                throwable = err,
                title = "AI Audio Preparation Failed",
                message = err.localizedMessage ?: "Failed to prepare audio for AI transcription.",
                severity = ErrorSeverity.ERROR,
                contextMap = mapOf("format" to record.format, "durationMs" to record.durationMs.toString())
            )
            emit(AiStreamEvent.Error(err.localizedMessage ?: "Failed to prepare audio for AI transcription."))
            return@flow
        }

        val prompt = buildString {
            appendLine("Listen carefully to the attached audio track titled \"${record.title}\" (duration ${record.durationMs} ms).")
            appendLine("Produce an accurate, properly punctuated SubRip (.srt) transcript with sequential cue numbers and realistic timestamps in HH:MM:SS,mmm --> HH:MM:SS,mmm format.")
            appendLine("If the audio is purely instrumental music with no spoken words, return a single concise SRT cue noting [Instrumental Music] and key musical shifts.")
            appendLine("Output ONLY valid SRT cues without markdown fences or extra commentary.")
        }

        val accumulated = StringBuilder()
        try {
            withTimeout(60_000L) {
                streamModel.generateContentStream(
                    content {
                        inlineData(prep.bytes, prep.mimeType)
                        text(prompt)
                    }
                ).collect { chunk ->
                    val piece = chunk.text.orEmpty()
                    if (piece.isNotEmpty()) {
                        accumulated.append(piece)
                        emit(AiStreamEvent.Streaming(cleanCodeFences(accumulated.toString())))
                    }
                }
            }
            val finalSrt = cleanCodeFences(accumulated.toString()).trim()
            if (finalSrt.isBlank()) {
                emit(AiStreamEvent.Error("Gemini returned an empty transcript."))
            } else {
                emit(AiStreamEvent.Completed(finalSrt, prep.wasCompressedPreview))
            }
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "AI transcription timed out", e)
            ErrorLogManager.recordNonFatal(
                tag = "ai_transcribe",
                throwable = e,
                title = "AI Transcription Timed Out",
                message = "AI transcription timed out after 60 seconds.",
                severity = ErrorSeverity.WARNING,
                contextMap = mapOf("model" to AI_MODEL_ID, "durationMs" to record.durationMs.toString())
            )
            emit(AiStreamEvent.Error("AI transcription timed out after 60 seconds. Try a shorter clip or retry."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "AI transcription failed", e)
            ErrorLogManager.recordNonFatal(
                tag = "ai_transcribe",
                throwable = e,
                title = "AI Transcription Failed",
                message = e.localizedMessage ?: "AI transcription failed.",
                severity = ErrorSeverity.ERROR,
                contextMap = mapOf("model" to AI_MODEL_ID, "format" to record.format)
            )
            emit(AiStreamEvent.Error(e.localizedMessage ?: "AI transcription failed."))
        }
    }

    suspend fun generateSyncedLrc(context: Context, record: AudioEntity): Result<String> {
        val prep = AudioAiPreparer.prepare(context, record).getOrElse { err ->
            ErrorLogManager.recordNonFatal(
                tag = "ai_prepare",
                throwable = err,
                title = "AI LRC Preparation Failed",
                severity = ErrorSeverity.ERROR,
                contextMap = mapOf("format" to record.format)
            )
            return Result.failure(err)
        }
        val prompt = buildString {
            appendLine("Listen to the attached audio track \"${record.title}\" (${record.durationMs} ms).")
            appendLine("Generate time-synced lyrics or spoken-line captions in standard LRC format: [mm:ss.xx] Line text.")
            appendLine("Keep lines concise for karaoke/follow-along display. Output ONLY valid LRC lines without markdown code fences.")
        }
        return try {
            val response = withTimeout(60_000L) {
                streamModel.generateContent(
                    content {
                        inlineData(prep.bytes, prep.mimeType)
                        text(prompt)
                    }
                )
            }
            val text = cleanCodeFences(response.text.orEmpty()).trim()
            if (text.isBlank()) Result.failure(IllegalStateException("Gemini returned empty LRC lyrics."))
            else Result.success(text)
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "AI LRC generation timed out", e)
            ErrorLogManager.recordNonFatal(
                tag = "ai_lyrics",
                throwable = e,
                title = "AI LRC Sync Timed Out",
                message = "AI lyric sync timed out after 60 seconds.",
                severity = ErrorSeverity.WARNING,
                contextMap = mapOf("model" to AI_MODEL_ID)
            )
            Result.failure(IllegalStateException("AI lyric sync timed out after 60 seconds."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "AI LRC generation failed", e)
            ErrorLogManager.recordNonFatal(
                tag = "ai_lyrics",
                throwable = e,
                title = "AI LRC Sync Failed",
                severity = ErrorSeverity.ERROR,
                contextMap = mapOf("model" to AI_MODEL_ID, "format" to record.format)
            )
            Result.failure(e)
        }
    }

    suspend fun analyzeTrackInsights(context: Context, record: AudioEntity): Result<AiTrackInsights> {
        val prep = AudioAiPreparer.prepare(context, record).getOrElse { err ->
            ErrorLogManager.recordNonFatal(
                tag = "ai_prepare",
                throwable = err,
                title = "AI Insights Preparation Failed",
                severity = ErrorSeverity.ERROR,
                contextMap = mapOf("format" to record.format)
            )
            return Result.failure(err)
        }
        val durationMs = record.durationMs.coerceAtLeast(1000L)
        val prompt = buildString {
            appendLine("Analyze the attached audio file (current title: \"${record.title}\", artist: \"${record.artist}\", total duration: $durationMs ms).")
            appendLine("Provide a crisp summary, clean metadata suggestions, up to 8 smart tags, and chronological chapters.")
            appendLine("Every chapter startMs must be between 0 and $durationMs.")
            if (record.transcriptText.isNotBlank()) {
                appendLine("Reference transcript excerpt:\n${record.transcriptText.take(2500)}")
            }
        }
        return try {
            val response = withTimeout(60_000L) {
                structuredInsightsModel.generateContent(
                    content {
                        inlineData(prep.bytes, prep.mimeType)
                        text(prompt)
                    }
                )
            }
            val jsonRaw = response.text?.trim()
                ?: return Result.failure(IllegalStateException("Gemini returned an empty JSON response."))
            val json = JSONObject(jsonRaw)
            val summary = json.optString("summary", "").trim()
            val suggestedTitle = json.optString("suggestedTitle", record.title).trim().ifEmpty { record.title }
            val suggestedArtist = json.optString("suggestedArtist", record.artist).trim()
            val suggestedGenre = json.optString("suggestedGenre", record.genre).trim().ifEmpty { record.genre }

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
                        val start = obj.optLong("startMs", 0L).coerceIn(0L, durationMs)
                        val chTitle = obj.optString("title", "Chapter ${i + 1}").trim()
                        val chSummary = obj.optString("summary", "").trim()
                        add(Triple(start, chTitle, chSummary))
                    }
                }
            }.sortedBy { it.first }

            val chapters = rawChapters.mapIndexed { idx, (start, chTitle, _) ->
                val end = if (idx < rawChapters.lastIndex) {
                    rawChapters[idx + 1].first.coerceAtLeast(start + 500L).coerceAtMost(durationMs)
                } else {
                    durationMs
                }
                ChapterMarker(
                    index = idx + 1,
                    title = chTitle.ifEmpty { "Chapter ${idx + 1}" },
                    startMs = start,
                    endMs = end
                )
            }

            Result.success(
                AiTrackInsights(
                    summary = summary,
                    suggestedTitle = suggestedTitle,
                    suggestedArtist = suggestedArtist,
                    suggestedGenre = suggestedGenre,
                    smartTags = tags,
                    chapters = chapters
                )
            )
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "AI structured insights timed out", e)
            ErrorLogManager.recordNonFatal(
                tag = "ai_insights",
                throwable = e,
                title = "AI Insights Timed Out",
                message = "AI analysis timed out after 60 seconds.",
                severity = ErrorSeverity.WARNING,
                contextMap = mapOf("model" to AI_MODEL_ID)
            )
            Result.failure(IllegalStateException("AI analysis timed out after 60 seconds. Please retry."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "AI structured insights failed", e)
            ErrorLogManager.recordNonFatal(
                tag = "ai_insights",
                throwable = e,
                title = "AI Track Analysis Failed",
                severity = ErrorSeverity.ERROR,
                contextMap = mapOf("model" to AI_MODEL_ID, "format" to record.format)
            )
            Result.failure(e)
        }
    }

    private fun cleanCodeFences(raw: String): String {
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
}
