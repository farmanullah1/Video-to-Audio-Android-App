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
    ): String = AiPromptBuilders.buildCoverArtPrompt(record, style, customPrompt, isRemix)

    private fun buildSrtPrompt(title: String, prep: PreparedAiChunk): String =
        AiPromptBuilders.buildSrtPrompt(title, prep)

    private fun buildLrcPrompt(title: String, prep: PreparedAiChunk): String =
        AiPromptBuilders.buildLrcPrompt(title, prep)

    private fun parseInsightsJson(
        jsonRaw: String,
        fallbackRecord: AudioEntity,
        segmentDurationMs: Long,
        offsetMs: Long
    ): AiTrackInsights = AiPromptBuilders.parseInsightsJson(jsonRaw, fallbackRecord, segmentDurationMs, offsetMs)

    private fun cleanCodeFences(raw: String): String = AiPromptBuilders.cleanCodeFences(raw)

    companion object {
        internal fun mapAiErrorMessage(error: Throwable, isImage: Boolean = false): String =
            AiPromptBuilders.mapAiErrorMessage(error, isImage)

        internal fun mergeInsightsChunks(
            chunks: List<AiTrackInsights>,
            totalDurationMs: Long,
            fallbackRecord: AudioEntity
        ): AiTrackInsights = AiPromptBuilders.mergeInsightsChunks(chunks, totalDurationMs, fallbackRecord)
    }
}
