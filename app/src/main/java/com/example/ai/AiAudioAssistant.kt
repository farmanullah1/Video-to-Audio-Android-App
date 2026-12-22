package com.example.ai

import android.content.Context
import android.graphics.Bitmap
import android.util.Log
import com.example.data.AudioEntity
import com.example.diagnostics.ErrorLogManager
import com.example.diagnostics.ErrorSeverity
import com.example.dsp.ChapterMarker
import com.example.text.LrcCodec
import com.example.text.SrtCodec
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.ImagePart
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ResponseModality
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

private const val TAG = "AiAudioAssistant"
private const val PRIMARY_MODEL_ID = "gemini-4-hydrogen"
private const val FALLBACK_MODEL_ID = "gemini-3.5-flash-lite"
private const val IMAGE_PRO_MODEL_ID = "gemini-3-pro-image"
private const val IMAGE_FAST_MODEL_ID = "gemini-nano-banana-2.1"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L
private const val IMAGE_GEN_TIMEOUT_MS = 60_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded"
)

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

enum class CoverArtStyle(val label: String, val promptDirection: String) {
    STUDIO_VINYL(
        "Studio Vinyl",
        "Sleek dark studio vinyl aesthetic with subtle metallic rims, balanced rim lighting, and tactile matte shadows."
    ),
    LIQUID_GLASS(
        "Liquid Glass",
        "Translucent frosted glass layers, crisp specular reflections, refractive azure and soft violet highlights."
    ),
    NEON_SYNTH(
        "Neon Synth",
        "Atmospheric analog synthwave lighting, luminous electric highlights, deep midnight backdrop, clean modern composition."
    ),
    MINIMAL_MONO(
        "Minimalist",
        "Architectural minimalist graphic album art, sculptural geometry, quiet neutral tones, crisp gallery contrast."
    ),
    ATMOSPHERIC(
        "Atmospheric",
        "Painterly ambient fine-art landscape/abstract texture evoking rich acoustic depth and cinematic emotion."
    )
}

class AiAudioAssistant {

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

    private fun createTextModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            }
        )

    private fun createStructuredInsightsModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = insightsSchema
                maxOutputTokens = 8192
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            }
        )

    private val primaryTextModel by lazy {
        createTextModel(PRIMARY_MODEL_ID, ThinkingLevel.LOW)
    }

    private val fallbackTextModel by lazy {
        createTextModel(FALLBACK_MODEL_ID, ThinkingLevel.MINIMAL)
    }

    private val primaryInsightsModel by lazy {
        createStructuredInsightsModel(PRIMARY_MODEL_ID, ThinkingLevel.LOW)
    }

    private val fallbackInsightsModel by lazy {
        createStructuredInsightsModel(FALLBACK_MODEL_ID, ThinkingLevel.MINIMAL)
    }

    private fun createImageModel(modelName: String): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                responseModalities = listOf(ResponseModality.IMAGE)
            }
        )

    private val proImageModel by lazy {
        createImageModel(IMAGE_PRO_MODEL_ID)
    }

    private val fastImageModel by lazy {
        createImageModel(IMAGE_FAST_MODEL_ID)
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model ($PRIMARY_MODEL_ID) timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back to $FALLBACK_MODEL_ID", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model ($PRIMARY_MODEL_ID) hit transient error; falling back to $FALLBACK_MODEL_ID", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    private fun ensureFirebaseReady(context: Context): Boolean {
        return runCatching {
            FirebaseApp.getApps(context).isNotEmpty() || FirebaseApp.initializeApp(context) != null
        }.getOrDefault(false)
    }

    fun transcribeSrtStream(context: Context, record: AudioEntity): Flow<AiStreamEvent> = flow {
        emit(AiStreamEvent.Preparing)
        if (!ensureFirebaseReady(context)) {
            emit(AiStreamEvent.Error("Firebase AI is not configured for this build."))
            return@flow
        }
        val chunks = AudioAiPreparer.prepareChunks(context, record).getOrElse { err ->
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

        val usedCompressed = chunks.any { it.wasCompressedPreview } || chunks.size > 1
        try {
            if (chunks.size == 1) {
                val prep = chunks.first()
                val prompt = buildSrtPrompt(record.title, prep)
                val finalSrt = runWithFallback(primaryTextModel, fallbackTextModel) { model ->
                    val accumulated = StringBuilder()
                    model.generateContentStream(
                        content {
                            inlineData(prep.bytes, prep.mimeType)
                            text(prompt)
                        }
                    ).collect { chunk ->
                        val piece = chunk.text
                        if (!piece.isNullOrEmpty()) {
                            accumulated.append(piece)
                            emit(AiStreamEvent.Streaming(cleanCodeFences(accumulated.toString())))
                        }
                    }
                    cleanCodeFences(accumulated.toString()).trim()
                }
                if (finalSrt.isBlank()) {
                    emit(AiStreamEvent.Error("Gemini returned an empty transcript."))
                } else {
                    emit(AiStreamEvent.Completed(finalSrt, usedCompressed))
                }
            } else {
                val completedChunks = mutableListOf<Pair<Long, String>>()
                for (prep in chunks) {
                    val prompt = buildSrtPrompt(record.title, prep)
                    val chunkSrt = runWithFallback(primaryTextModel, fallbackTextModel) { model ->
                        val acc = StringBuilder()
                        model.generateContentStream(
                            content {
                                inlineData(prep.bytes, prep.mimeType)
                                text(prompt)
                            }
                        ).collect { chunk ->
                            val piece = chunk.text
                            if (!piece.isNullOrEmpty()) {
                                acc.append(piece)
                            }
                        }
                        cleanCodeFences(acc.toString()).trim()
                    }
                    if (chunkSrt.isNotEmpty()) {
                        completedChunks.add(prep.offsetMs to chunkSrt)
                        val partialMerged = SrtCodec.mergeChunkSrts(completedChunks)
                        emit(AiStreamEvent.Streaming(partialMerged.ifBlank { chunkSrt }))
                    }
                }
                val mergedSrt = SrtCodec.mergeChunkSrts(completedChunks)
                if (mergedSrt.isBlank()) {
                    emit(AiStreamEvent.Error("Gemini returned an empty transcript."))
                } else {
                    emit(AiStreamEvent.Completed(mergedSrt, usedCompressed))
                }
            }
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "AI transcription timed out", e)
            ErrorLogManager.recordNonFatal(
                tag = "ai_transcribe",
                throwable = e,
                title = "AI Transcription Timed Out",
                message = "AI transcription timed out. Please retry or try a shorter clip.",
                severity = ErrorSeverity.WARNING,
                contextMap = mapOf("model" to PRIMARY_MODEL_ID, "durationMs" to record.durationMs.toString())
            )
            emit(AiStreamEvent.Error("AI transcription timed out. Try a shorter clip or retry."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "AI transcription failed", e)
            val friendly = mapAiErrorMessage(e)
            ErrorLogManager.recordNonFatal(
                tag = "ai_transcribe",
                throwable = e,
                title = "AI Transcription Failed",
                message = friendly,
                severity = ErrorSeverity.ERROR,
                contextMap = mapOf("model" to PRIMARY_MODEL_ID, "format" to record.format)
            )
            emit(AiStreamEvent.Error(friendly))
        }
    }

    suspend fun generateSyncedLrc(context: Context, record: AudioEntity): Result<String> {
        if (!ensureFirebaseReady(context)) {
            return Result.failure(IllegalStateException("Firebase AI is not configured for this build."))
        }
        val chunks = AudioAiPreparer.prepareChunks(context, record).getOrElse { err ->
            ErrorLogManager.recordNonFatal(
                tag = "ai_prepare",
                throwable = err,
                title = "AI LRC Preparation Failed",
                severity = ErrorSeverity.ERROR,
                contextMap = mapOf("format" to record.format)
            )
            return Result.failure(err)
        }
        return try {
            if (chunks.size == 1) {
                val prep = chunks.first()
                val prompt = buildLrcPrompt(record.title, prep)
                val text = runWithFallback(primaryTextModel, fallbackTextModel) { model ->
                    val acc = StringBuilder()
                    model.generateContentStream(
                        content {
                            inlineData(prep.bytes, prep.mimeType)
                            text(prompt)
                        }
                    ).collect { chunk ->
                        val piece = chunk.text
                        if (!piece.isNullOrEmpty()) acc.append(piece)
                    }
                    cleanCodeFences(acc.toString()).trim()
                }
                if (text.isBlank()) Result.failure(IllegalStateException("Gemini returned empty LRC lyrics."))
                else Result.success(text)
            } else {
                val lrcChunks = mutableListOf<Pair<Long, String>>()
                for (prep in chunks) {
                    val prompt = buildLrcPrompt(record.title, prep)
                    val piece = runWithFallback(primaryTextModel, fallbackTextModel) { model ->
                        val acc = StringBuilder()
                        model.generateContentStream(
                            content {
                                inlineData(prep.bytes, prep.mimeType)
                                text(prompt)
                            }
                        ).collect { chunk ->
                            val delta = chunk.text
                            if (!delta.isNullOrEmpty()) acc.append(delta)
                        }
                        cleanCodeFences(acc.toString()).trim()
                    }
                    if (piece.isNotEmpty()) {
                        lrcChunks.add(prep.offsetMs to piece)
                    }
                }
                val merged = LrcCodec.mergeChunkLrcs(
                    chunks = lrcChunks,
                    title = record.title,
                    artist = record.artist
                )
                if (merged.isBlank()) Result.failure(IllegalStateException("Gemini returned empty LRC lyrics."))
                else Result.success(merged)
            }
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "AI LRC generation timed out", e)
            ErrorLogManager.recordNonFatal(
                tag = "ai_lyrics",
                throwable = e,
                title = "AI LRC Sync Timed Out",
                message = "AI lyric sync timed out. Please retry.",
                severity = ErrorSeverity.WARNING,
                contextMap = mapOf("model" to PRIMARY_MODEL_ID)
            )
            Result.failure(IllegalStateException("AI lyric sync timed out. Please retry."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "AI LRC generation failed", e)
            val friendly = mapAiErrorMessage(e)
            ErrorLogManager.recordNonFatal(
                tag = "ai_lyrics",
                throwable = e,
                title = "AI LRC Sync Failed",
                message = friendly,
                severity = ErrorSeverity.ERROR,
                contextMap = mapOf("model" to PRIMARY_MODEL_ID, "format" to record.format)
            )
            Result.failure(IllegalStateException(friendly, e))
        }
    }

    suspend fun analyzeTrackInsights(context: Context, record: AudioEntity): Result<AiTrackInsights> {
        if (!ensureFirebaseReady(context)) {
            return Result.failure(IllegalStateException("Firebase AI is not configured for this build."))
        }
        val chunks = AudioAiPreparer.prepareChunks(context, record).getOrElse { err ->
            ErrorLogManager.recordNonFatal(
                tag = "ai_prepare",
                throwable = err,
                title = "AI Insights Preparation Failed",
                severity = ErrorSeverity.ERROR,
                contextMap = mapOf("format" to record.format)
            )
            return Result.failure(err)
        }
        val totalDurationMs = record.durationMs.coerceAtLeast(1000L)
        return try {
            val chunkInsights = mutableListOf<AiTrackInsights>()
            for (prep in chunks) {
                val segDurationMs = prep.durationMs.coerceAtLeast(1000L)
                val prompt = buildString {
                    appendLine("Analyze the attached audio file (current title: \"${record.title}\", artist: \"${record.artist}\", segment ${prep.chunkIndex + 1} of ${prep.totalChunks}, segment duration: $segDurationMs ms).")
                    appendLine("Provide a crisp summary, clean metadata suggestions, up to 8 smart tags, and chronological chapters.")
                    appendLine("Every chapter startMs must be between 0 and $segDurationMs relative to the start of this attached audio.")
                    if (record.transcriptText.isNotBlank()) {
                        appendLine("Reference transcript excerpt:\n${record.transcriptText.take(2500)}")
                    }
                }
                val jsonRaw = runWithFallback(primaryInsightsModel, fallbackInsightsModel) { model ->
                    val buf = StringBuilder()
                    model.generateContentStream(
                        content {
                            inlineData(prep.bytes, prep.mimeType)
                            text(prompt)
                        }
                    ).collect { chunk ->
                        val piece = chunk.text
                        if (!piece.isNullOrEmpty()) buf.append(piece)
                    }
                    buf.toString().trim()
                }
                if (jsonRaw.isBlank()) {
                    return Result.failure(IllegalStateException("Gemini returned an empty JSON response."))
                }
                val parsed = parseInsightsJson(
                    jsonRaw = jsonRaw,
                    fallbackRecord = record,
                    segmentDurationMs = segDurationMs,
                    offsetMs = prep.offsetMs
                )
                chunkInsights.add(parsed)
            }

            Result.success(mergeInsightsChunks(chunkInsights, totalDurationMs, record))
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "AI structured insights timed out", e)
            ErrorLogManager.recordNonFatal(
                tag = "ai_insights",
                throwable = e,
                title = "AI Insights Timed Out",
                message = "AI analysis timed out. Please retry.",
                severity = ErrorSeverity.WARNING,
                contextMap = mapOf("model" to PRIMARY_MODEL_ID)
            )
            Result.failure(IllegalStateException("AI analysis timed out. Please retry."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "AI structured insights failed", e)
            val friendly = mapAiErrorMessage(e)
            ErrorLogManager.recordNonFatal(
                tag = "ai_insights",
                throwable = e,
                title = "AI Track Analysis Failed",
                message = friendly,
                severity = ErrorSeverity.ERROR,
                contextMap = mapOf("model" to PRIMARY_MODEL_ID, "format" to record.format)
            )
            Result.failure(IllegalStateException(friendly, e))
        }
    }

    suspend fun generateAlbumCoverArt(
        context: Context,
        record: AudioEntity,
        style: CoverArtStyle,
        customPrompt: String,
        useProModel: Boolean = true,
        remixSourceBitmap: Bitmap? = null
    ): Result<Bitmap> {
        if (!ensureFirebaseReady(context)) {
            return Result.failure(IllegalStateException("Firebase AI is not configured for this build."))
        }
        val promptText = buildCoverArtPrompt(
            record = record,
            style = style,
            customPrompt = customPrompt,
            isRemix = remixSourceBitmap != null
        )

        suspend fun requestBitmap(model: GenerativeModel): Bitmap? {
            val response = if (remixSourceBitmap != null) {
                model.generateContent(
                    content {
                        image(remixSourceBitmap)
                        text(promptText)
                    }
                )
            } else {
                model.generateContent(promptText)
            }
            return response.candidates
                .firstOrNull()
                ?.content
                ?.parts
                ?.filterIsInstance<ImagePart>()
                ?.firstOrNull()
                ?.image
        }

        val activeModelId = if (useProModel) IMAGE_PRO_MODEL_ID else IMAGE_FAST_MODEL_ID
        return try {
            val bitmap = if (useProModel) {
                try {
                    withTimeout(IMAGE_GEN_TIMEOUT_MS) { requestBitmap(proImageModel) }
                } catch (e: TimeoutCancellationException) {
                    currentCoroutineContext().ensureActive()
                    Log.w(TAG, "Nano Banana Pro timed out; falling back to $IMAGE_FAST_MODEL_ID", e)
                    withTimeout(IMAGE_GEN_TIMEOUT_MS) { requestBitmap(fastImageModel) }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    if (!isTransientAiFailure(e)) throw e
                    currentCoroutineContext().ensureActive()
                    Log.w(TAG, "Nano Banana Pro hit transient error; falling back to $IMAGE_FAST_MODEL_ID", e)
                    withTimeout(IMAGE_GEN_TIMEOUT_MS) { requestBitmap(fastImageModel) }
                }
            } else {
                withTimeout(IMAGE_GEN_TIMEOUT_MS) { requestBitmap(fastImageModel) }
            }

            if (bitmap != null) {
                Result.success(bitmap)
            } else {
                Result.failure(IllegalStateException("Nano Banana did not return an image. Please refine your prompt and retry."))
            }
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Nano Banana cover generation timed out", e)
            ErrorLogManager.recordNonFatal(
                tag = "ai_cover_art",
                throwable = e,
                title = "AI Cover Art Timed Out",
                message = "Image generation timed out after 60 seconds.",
                severity = ErrorSeverity.WARNING,
                contextMap = mapOf("model" to activeModelId, "style" to style.name)
            )
            Result.failure(IllegalStateException("Image generation timed out after 60 seconds. Please try again."))
        } catch (e: QuotaExceededException) {
            Log.e(TAG, "Nano Banana quota exceeded", e)
            val friendly = mapAiErrorMessage(e, isImage = true)
            ErrorLogManager.recordNonFatal(
                tag = "ai_cover_art",
                throwable = e,
                title = "AI Cover Art Quota Reached",
                message = friendly,
                severity = ErrorSeverity.WARNING,
                contextMap = mapOf("model" to activeModelId)
            )
            Result.failure(IllegalStateException(friendly, e))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Nano Banana cover generation failed", e)
            val friendly = mapAiErrorMessage(e, isImage = true)
            ErrorLogManager.recordNonFatal(
                tag = "ai_cover_art",
                throwable = e,
                title = "AI Cover Art Failed",
                message = friendly,
                severity = ErrorSeverity.ERROR,
                contextMap = mapOf("model" to activeModelId, "style" to style.name)
            )
            Result.failure(IllegalStateException(friendly, e))
        }
    }

    private fun buildCoverArtPrompt(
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

    private fun buildSrtPrompt(title: String, prep: PreparedAiChunk): String = buildString {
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

    private fun buildLrcPrompt(title: String, prep: PreparedAiChunk): String = buildString {
        if (prep.totalChunks > 1) {
            appendLine("Listen to segment ${prep.chunkIndex + 1} of ${prep.totalChunks} from audio track \"$title\" (segment duration ${prep.durationMs} ms).")
            appendLine("Generate time-synced lyrics or spoken-line captions in standard LRC format: [mm:ss.xx] Line text, with timestamps relative to the start of THIS segment starting at [00:00.00].")
        } else {
            appendLine("Listen to the attached audio track \"$title\" (${prep.durationMs} ms).")
            appendLine("Generate time-synced lyrics or spoken-line captions in standard LRC format: [mm:ss.xx] Line text.")
        }
        appendLine("Keep lines concise for karaoke/follow-along display. Output ONLY valid LRC lines without markdown code fences.")
    }

    private fun parseInsightsJson(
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

    companion object {
        internal fun mapAiErrorMessage(error: Throwable, isImage: Boolean = false): String {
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

        internal fun mergeInsightsChunks(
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
}
