package com.example.ai

import android.util.Log
import com.example.data.AudioEntity
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONArray
import org.json.JSONObject

data class AiBatchTagSuggestion(
    val recordId: Long,
    val title: String,
    val artist: String,
    val genre: String
)

/**
 * Optional metadata-only Firebase AI Logic helper for the Batch Rename & Tag Cleanup Wizard.
 * Never uploads audio binary data; uses gemini-4-hydrogen (LOW) with gemini-3.5-flash-lite failover.
 */
object AiBatchMetadataAssistant {

    private const val TAG = "AiBatchMetadata"
    private const val PRIMARY_TIMEOUT_MS = 25_000L
    private const val FALLBACK_TIMEOUT_MS = 35_000L

    private val responseSchema = Schema.obj(
        properties = mapOf(
            "items" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "id" to Schema.integer(description = "Original numeric record id"),
                        "title" to Schema.string(description = "Clean human-readable track title without file noise"),
                        "artist" to Schema.string(description = "Cleaned artist or creator name"),
                        "genre" to Schema.string(description = "Short genre label e.g. Podcast, Interview, Music, Voice Memo")
                    )
                ),
                description = "Cleaned metadata suggestions matching input ids"
            )
        )
    )

    private fun buildConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = this@AiBatchMetadataAssistant.responseSchema
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig { thinkingLevel = level }
    }

    private val primaryModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = buildConfig(ThinkingLevel.LOW)
        )
    }

    private val fallbackModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = buildConfig(ThinkingLevel.MINIMAL)
        )
    }

    private fun isTransient(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val m = e.message.orEmpty().lowercase()
            if ("app check" in m || Regex("""\b(?:400|401|403)\b""").containsMatchIn(m)) return false
            return Regex("""\b(?:429|503|504)\b""").containsMatchIn(m) ||
                listOf("unavailable", "overloaded", "quota", "rate limit", "deadline exceeded").any { it in m }
        }
        return false
    }

    suspend fun suggestCleanMetadata(records: List<AudioEntity>): Result<List<AiBatchTagSuggestion>> {
        if (records.isEmpty()) return Result.success(emptyList())
        val payload = JSONArray().apply {
            records.take(30).forEach { r ->
                put(
                    JSONObject().apply {
                        put("id", r.id)
                        put("title", r.title)
                        put("artist", r.artist)
                        put("genre", r.genre)
                        put("format", r.format)
                    }
                )
            }
        }
        val prompt = """
            Clean up these audio library filenames and tags so they read naturally.
            Strip noisy underscores, file hashes, brackets like (official) or [1080p], and fix capitalization.
            Keep the original meaning intact and preserve every numeric id exactly.
            Input JSON:
            $payload
        """.trimIndent()

        return try {
            val jsonText = try {
                withTimeout(PRIMARY_TIMEOUT_MS) { streamCollect(primaryModel, prompt) }
            } catch (e: TimeoutCancellationException) {
                currentCoroutineContext().ensureActive()
                Log.w(TAG, "Primary model timed out; failing over", e)
                withTimeout(FALLBACK_TIMEOUT_MS) { streamCollect(fallbackModel, prompt) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (!isTransient(e)) throw e
                Log.w(TAG, "Primary model transient error; failing over", e)
                withTimeout(FALLBACK_TIMEOUT_MS) { streamCollect(fallbackModel, prompt) }
            }
            if (jsonText.isBlank()) error("AI returned an empty metadata response.")
            val root = JSONObject(jsonText)
            val arr = root.getJSONArray("items")
            val parsed = buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    add(
                        AiBatchTagSuggestion(
                            recordId = obj.getLong("id"),
                            title = obj.optString("title").trim(),
                            artist = obj.optString("artist").trim(),
                            genre = obj.optString("genre").trim()
                        )
                    )
                }
            }
            Result.success(parsed)
        } catch (e: CancellationException) {
            throw e
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "AI batch cleanup timed out", e)
            Result.failure(Exception("AI cleanup timed out. Check connection and try again."))
        } catch (e: Exception) {
            Log.e(TAG, "AI batch cleanup failed", e)
            Result.failure(e)
        }
    }

    private suspend fun streamCollect(model: GenerativeModel, prompt: String): String {
        val sb = StringBuilder()
        model.generateContentStream(prompt).collect { chunk ->
            val t = chunk.text
            if (!t.isNullOrEmpty()) sb.append(t)
        }
        return sb.toString()
    }
}
