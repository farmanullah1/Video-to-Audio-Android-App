package com.example.work

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.example.ai.AiAudioAssistant
import com.example.ai.AiStreamEvent
import com.example.data.AppDatabase
import com.example.data.AudioRepository
import kotlinx.coroutines.CancellationException

class AiBatchWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val trackIds = inputData.getLongArray(KEY_TRACK_IDS) ?: LongArray(0)
        val wantSrtArr = inputData.getBooleanArray(KEY_WANT_SRT) ?: BooleanArray(trackIds.size)
        val wantLrcArr = inputData.getBooleanArray(KEY_WANT_LRC) ?: BooleanArray(trackIds.size)
        if (trackIds.isEmpty()) {
            return Result.success(workDataOf(KEY_COMPLETED_COUNT to 0))
        }

        val db = AppDatabase.getInstance(applicationContext)
        val dao = db.audioRecordDao()
        val audioRepository = AudioRepository(applicationContext, dao)
        val aiAssistant = AiAudioAssistant()

        runCatching {
            setForeground(
                StudioWorkChannels.buildForegroundInfo(
                    context = applicationContext,
                    notificationId = NOTIFICATION_ID,
                    title = "Gemini AI Enrichment",
                    subtitle = "Processing ${trackIds.size} track${if (trackIds.size == 1) "" else "s"}...",
                    progressFraction = null
                )
            )
        }

        val remainingIds = trackIds.toMutableSet()
        var completedCount = 0
        var lastError: String? = null

        try {
            for (i in trackIds.indices) {
                val trackId = trackIds[i]
                val wantSrt = wantSrtArr.getOrElse(i) { false }
                val wantLrc = wantLrcArr.getOrElse(i) { false }
                remainingIds.remove(trackId)

                var record = dao.getRecordById(trackId) ?: continue
                if (wantSrt) {
                    setProgressAsync(
                        workDataOf(
                            KEY_ACTIVE_TRACK_ID to trackId,
                            KEY_REMAINING_IDS to remainingIds.toLongArray(),
                            KEY_PARTIAL_TEXT to "",
                            KEY_STATUS_MESSAGE to "Transcribing \"${record.title}\" with Gemini AI..."
                        )
                    )
                    aiAssistant.transcribeSrtStream(applicationContext, record).collect { ev ->
                        when (ev) {
                            AiStreamEvent.Preparing -> Unit
                            is AiStreamEvent.Streaming -> {
                                setProgressAsync(
                                    workDataOf(
                                        KEY_ACTIVE_TRACK_ID to trackId,
                                        KEY_REMAINING_IDS to remainingIds.toLongArray(),
                                        KEY_PARTIAL_TEXT to ev.partialText,
                                        KEY_STATUS_MESSAGE to "Transcribing \"${record.title}\" with Gemini AI..."
                                    )
                                )
                            }
                            is AiStreamEvent.Completed -> {
                                audioRepository.updateTranscript(trackId, ev.text)
                                record = record.copy(transcriptText = ev.text)
                                completedCount++
                                setProgressAsync(
                                    workDataOf(
                                        KEY_ACTIVE_TRACK_ID to trackId,
                                        KEY_REMAINING_IDS to remainingIds.toLongArray(),
                                        KEY_SAVED_TRANSCRIPT_TRACK_ID to trackId,
                                        KEY_SAVED_TRANSCRIPT_TEXT to ev.text
                                    )
                                )
                            }
                            is AiStreamEvent.Error -> {
                                lastError = ev.message
                            }
                        }
                    }
                }

                if (wantLrc) {
                    setProgressAsync(
                        workDataOf(
                            KEY_ACTIVE_TRACK_ID to trackId,
                            KEY_REMAINING_IDS to remainingIds.toLongArray(),
                            KEY_STATUS_MESSAGE to "Syncing LRC lyrics for \"${record.title}\" with Gemini AI..."
                        )
                    )
                    aiAssistant.generateSyncedLrc(applicationContext, record)
                        .onSuccess { lrc ->
                            audioRepository.updateLyrics(trackId, lrc)
                            completedCount++
                            setProgressAsync(
                                workDataOf(
                                    KEY_ACTIVE_TRACK_ID to trackId,
                                    KEY_REMAINING_IDS to remainingIds.toLongArray(),
                                    KEY_SAVED_LRC_TRACK_ID to trackId,
                                    KEY_SAVED_LRC_TEXT to lrc
                                )
                            )
                        }
                        .onFailure { err ->
                            lastError = err.localizedMessage ?: "AI LRC sync failed."
                        }
                }
            }
            return Result.success(
                workDataOf(
                    KEY_COMPLETED_COUNT to completedCount,
                    KEY_ERROR_MESSAGE to lastError
                )
            )
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            return Result.failure(
                workDataOf(
                    KEY_COMPLETED_COUNT to completedCount,
                    KEY_ERROR_MESSAGE to (t.localizedMessage ?: "AI enrichment failed.")
                )
            )
        }
    }

    companion object {
        const val UNIQUE_WORK_NAME = "studio_ai_batch_work"
        const val NOTIFICATION_ID = 3103
        const val KEY_TRACK_IDS = "track_ids"
        const val KEY_WANT_SRT = "want_srt"
        const val KEY_WANT_LRC = "want_lrc"
        const val KEY_ACTIVE_TRACK_ID = "active_track_id"
        const val KEY_REMAINING_IDS = "remaining_ids"
        const val KEY_PARTIAL_TEXT = "partial_text"
        const val KEY_STATUS_MESSAGE = "status_message"
        const val KEY_SAVED_TRANSCRIPT_TRACK_ID = "saved_transcript_track_id"
        const val KEY_SAVED_TRANSCRIPT_TEXT = "saved_transcript_text"
        const val KEY_SAVED_LRC_TRACK_ID = "saved_lrc_track_id"
        const val KEY_SAVED_LRC_TEXT = "saved_lrc_text"
        const val KEY_COMPLETED_COUNT = "completed_count"
        const val KEY_ERROR_MESSAGE = "error_message"
    }
}
