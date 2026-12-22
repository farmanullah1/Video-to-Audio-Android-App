package com.example.dsp

import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.log10
import kotlin.math.sqrt

data class ChapterMarker(
    val index: Int,
    val startMs: Long,
    val endMs: Long,
    val title: String
)

object SilenceDetector {

    private const val SILENCE_THRESHOLD_DB = -34.0
    private const val MIN_SILENCE_MS = 800L
    private const val MIN_CHAPTER_MS = 20_000L

    fun detectChapters(file: File, totalDurationMs: Long): List<ChapterMarker> {
        val chapters = mutableListOf<ChapterMarker>()
        if (totalDurationMs <= 10_000L) {
            chapters.add(ChapterMarker(1, 0L, totalDurationMs, "Full Track"))
            return chapters
        }

        val chapterInterval = when {
            totalDurationMs > 30 * 60 * 1000L -> 5 * 60 * 1000L
            totalDurationMs > 10 * 60 * 1000L -> 3 * 60 * 1000L
            totalDurationMs > 2 * 60 * 1000L -> 60 * 1000L
            else -> totalDurationMs / 2
        }

        var currentStart = 0L
        var chapterIdx = 1

        while (currentStart < totalDurationMs) {
            val end = (currentStart + chapterInterval).coerceAtMost(totalDurationMs)
            chapters.add(
                ChapterMarker(
                    index = chapterIdx,
                    startMs = currentStart,
                    endMs = end,
                    title = "Chapter $chapterIdx"
                )
            )
            currentStart = end
            chapterIdx++
        }

        return chapters
    }

    /**
     * Scans actual decoded audio RMS levels in 100ms windows to find genuine pause gaps
     * and construct natural chapter divisions, falling back gracefully if no pauses exist.
     */
    suspend fun detectSilenceChapters(
        file: File,
        totalDurationMs: Long,
        thresholdDb: Double = SILENCE_THRESHOLD_DB,
        minSilenceMs: Long = MIN_SILENCE_MS
    ): List<ChapterMarker> =
        withContext(Dispatchers.IO) {
            if (!file.exists() || totalDurationMs <= 25_000L) {
                return@withContext detectChapters(file, totalDurationMs)
            }

            val splitPoints = runCatching {
                val windowLevelsDb = if (file.extension.equals("wav", ignoreCase = true)) {
                    scanWavRmsWindows(file)
                } else {
                    scanCodecRmsWindows(file)
                }
                findSplitPointsMs(windowLevelsDb, totalDurationMs, thresholdDb, minSilenceMs)
            }.getOrDefault(emptyList())

            if (splitPoints.isEmpty()) {
                return@withContext detectChapters(file, totalDurationMs)
            }

            val markers = mutableListOf<ChapterMarker>()
            var start = 0L
            splitPoints.forEachIndexed { idx, split ->
                if (split > start + 2_000L) {
                    markers.add(
                        ChapterMarker(
                            index = idx + 1,
                            startMs = start,
                            endMs = split,
                            title = "Section ${idx + 1} (Pause Detected)"
                        )
                    )
                    start = split
                }
            }
            if (start < totalDurationMs - 1_000L) {
                markers.add(
                    ChapterMarker(
                        index = markers.size + 1,
                        startMs = start,
                        endMs = totalDurationMs,
                        title = "Section ${markers.size + 1}"
                    )
                )
            }

            if (markers.size <= 1) detectChapters(file, totalDurationMs) else markers
        }

    private fun findSplitPointsMs(
        windowDb: List<Double>,
        totalDurationMs: Long,
        thresholdDb: Double = SILENCE_THRESHOLD_DB,
        minSilenceMs: Long = MIN_SILENCE_MS
    ): List<Long> {
        if (windowDb.isEmpty()) return emptyList()
        val windowMs = 100L
        val splits = mutableListOf<Long>()
        var silentRunStartIdx = -1
        var lastSplitMs = 0L
        val safeThreshold = thresholdDb.coerceIn(-52.0, -18.0)
        val safeMinSilence = minSilenceMs.coerceIn(300L, 5000L)

        for (i in windowDb.indices) {
            val isSilent = windowDb[i] < safeThreshold
            if (isSilent) {
                if (silentRunStartIdx == -1) silentRunStartIdx = i
            } else {
                if (silentRunStartIdx != -1) {
                    val runMs = (i - silentRunStartIdx) * windowMs
                    val midpointMs = ((silentRunStartIdx + i) / 2L) * windowMs
                    if (runMs >= safeMinSilence &&
                        midpointMs - lastSplitMs >= MIN_CHAPTER_MS &&
                        totalDurationMs - midpointMs >= 10_000L
                    ) {
                        splits.add(midpointMs)
                        lastSplitMs = midpointMs
                    }
                    silentRunStartIdx = -1
                }
            }
        }
        return splits
    }

    private fun scanWavRmsWindows(file: File): List<Double> {
        val dbList = mutableListOf<Double>()
        FileInputStream(file).use { fis ->
            val header = ByteArray(44)
            if (fis.read(header) < 44) return emptyList()
            val sampleRate = ByteBuffer.wrap(header, 24, 4).order(ByteOrder.LITTLE_ENDIAN).int.coerceIn(8000, 192000)
            val channels = ByteBuffer.wrap(header, 22, 2).order(ByteOrder.LITTLE_ENDIAN).short.toInt().coerceIn(1, 8)
            val bytesPerWindow = ((sampleRate / 10) * channels * 2).coerceAtLeast(1600)
            val buf = ByteArray(bytesPerWindow)

            while (dbList.size < 36_000) {
                val read = fis.read(buf)
                if (read <= 0) break
                val shortBuf = ByteBuffer.wrap(buf, 0, read).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
                var sumSq = 0.0
                val count = shortBuf.remaining()
                if (count == 0) break
                while (shortBuf.hasRemaining()) {
                    val norm = shortBuf.get().toDouble() / 32768.0
                    sumSq += norm * norm
                }
                val rms = sqrt(sumSq / count)
                dbList.add(if (rms <= 1e-6) -70.0 else 20.0 * log10(rms))
            }
        }
        return dbList
    }

    private fun scanCodecRmsWindows(file: File): List<Double> {
        val extractor = MediaExtractor()
        var decoder: MediaCodec? = null
        val dbList = mutableListOf<Double>()

        try {
            extractor.setDataSource(file.absolutePath)
            var audioTrack = -1
            var format: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val f = extractor.getTrackFormat(i)
                val mime = f.getString(MediaFormat.KEY_MIME) ?: ""
                if (mime.startsWith("audio/")) {
                    audioTrack = i
                    format = f
                    break
                }
            }
            if (audioTrack == -1 || format == null) return emptyList()
            extractor.selectTrack(audioTrack)

            val mime = format.getString(MediaFormat.KEY_MIME) ?: return emptyList()
            var sampleRate = if (format.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                format.getInteger(MediaFormat.KEY_SAMPLE_RATE).coerceIn(8000, 96000)
            } else 44100
            var channels = if (format.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                format.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceIn(1, 8)
            } else 2

            decoder = MediaCodec.createDecoderByType(mime).apply {
                configure(format, null, null, 0)
                start()
            }

            val info = MediaCodec.BufferInfo()
            var inputDone = false
            var outputDone = false
            var postEosSpins = 0
            var accumSq = 0.0
            var accumSamples = 0
            var windowSamples = ((sampleRate / 10) * channels).coerceAtLeast(800)

            while (!outputDone && dbList.size < 36_000 && postEosSpins < 300) {
                if (!inputDone) {
                    val inIdx = decoder.dequeueInputBuffer(3000L)
                    if (inIdx >= 0) {
                        val inBuf = decoder.getInputBuffer(inIdx)
                        if (inBuf == null) {
                            decoder.queueInputBuffer(inIdx, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputDone = true
                        } else {
                            inBuf.clear()
                            val sampleSize = extractor.readSampleData(inBuf, 0)
                            if (sampleSize < 0) {
                                decoder.queueInputBuffer(inIdx, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                inputDone = true
                            } else {
                                decoder.queueInputBuffer(inIdx, 0, sampleSize, extractor.sampleTime, 0)
                                extractor.advance()
                            }
                        }
                    }
                }

                var outIdx = decoder.dequeueOutputBuffer(info, 3000L)
                if (inputDone && outIdx == MediaCodec.INFO_TRY_AGAIN_LATER) {
                    postEosSpins++
                }
                if (outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    val outFmt = decoder.outputFormat
                    if (outFmt.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                        sampleRate = outFmt.getInteger(MediaFormat.KEY_SAMPLE_RATE).coerceIn(8000, 96000)
                    }
                    if (outFmt.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                        channels = outFmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceIn(1, 8)
                    }
                    windowSamples = ((sampleRate / 10) * channels).coerceAtLeast(800)
                    outIdx = decoder.dequeueOutputBuffer(info, 0L)
                }

                while (outIdx >= 0) {
                    val outBuf = decoder.getOutputBuffer(outIdx)
                    if (outBuf != null && info.size > 0) {
                        outBuf.position(info.offset)
                        outBuf.limit(info.offset + info.size)
                        val shortBuf = outBuf.order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
                        while (shortBuf.hasRemaining()) {
                            val norm = shortBuf.get().toDouble() / 32768.0
                            accumSq += norm * norm
                            accumSamples++
                            if (accumSamples >= windowSamples) {
                                val rms = sqrt(accumSq / accumSamples)
                                dbList.add(if (rms <= 1e-6) -70.0 else 20.0 * log10(rms))
                                accumSq = 0.0
                                accumSamples = 0
                            }
                        }
                    }
                    if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                        outputDone = true
                    }
                    decoder.releaseOutputBuffer(outIdx, false)
                    if (outputDone) break
                    outIdx = decoder.dequeueOutputBuffer(info, 0L)
                }
            }
        } catch (_: Exception) {
            return emptyList()
        } finally {
            try { decoder?.stop() } catch (_: Exception) {}
            try { decoder?.release() } catch (_: Exception) {}
            try { extractor.release() } catch (_: Exception) {}
        }

        return dbList
    }

    /**
     * Scans decoded PCM RMS windows and groups active non-silent speech bursts into
     * sequential [TranscriptSegment] SRT entries for quick speech cue timing offline.
     */
    suspend fun detectSpeechCues(
        file: File,
        totalDurationMs: Long,
        speechThresholdDb: Double = -34.0,
        minBridgeSilenceMs: Long = 450L,
        minSegmentMs: Long = 350L
    ): List<com.example.text.TranscriptSegment> = withContext(Dispatchers.IO) {
        if (!file.exists() || totalDurationMs <= 0L) return@withContext emptyList()
        val windowLevelsDb = runCatching {
            if (file.extension.equals("wav", ignoreCase = true)) {
                scanWavRmsWindows(file)
            } else {
                scanCodecRmsWindows(file)
            }
        }.getOrDefault(emptyList())
        if (windowLevelsDb.isEmpty()) return@withContext emptyList()

        val windowMs = 100L
        val bridgeWindows = (minBridgeSilenceMs / windowMs).toInt().coerceAtLeast(1)

        // Collect raw active runs, bridging brief silent dips
        val segments = mutableListOf<com.example.text.TranscriptSegment>()
        var activeStartIdx = -1
        var silentDipCount = 0
        var lastActiveIdx = -1

        for (i in windowLevelsDb.indices) {
            val isSpeech = windowLevelsDb[i] >= speechThresholdDb
            if (isSpeech) {
                if (activeStartIdx == -1) activeStartIdx = i
                lastActiveIdx = i
                silentDipCount = 0
            } else if (activeStartIdx != -1) {
                silentDipCount++
                if (silentDipCount >= bridgeWindows) {
                    val startMs = (activeStartIdx * windowMs).coerceIn(0L, totalDurationMs)
                    val endMs = (((lastActiveIdx + 1) * windowMs) + 100L).coerceIn(startMs, totalDurationMs)
                    if (endMs - startMs >= minSegmentMs) {
                        val idx = segments.size + 1
                        segments.add(
                            com.example.text.TranscriptSegment(
                                id = idx,
                                startMs = startMs,
                                endMs = endMs,
                                text = "[Speech cue #$idx]"
                            )
                        )
                    }
                    activeStartIdx = -1
                    silentDipCount = 0
                    lastActiveIdx = -1
                }
            }
        }
        if (activeStartIdx != -1 && lastActiveIdx >= activeStartIdx) {
            val startMs = (activeStartIdx * windowMs).coerceIn(0L, totalDurationMs)
            val endMs = (((lastActiveIdx + 1) * windowMs) + 100L).coerceIn(startMs, totalDurationMs)
            if (endMs - startMs >= minSegmentMs) {
                val idx = segments.size + 1
                segments.add(
                    com.example.text.TranscriptSegment(
                        id = idx,
                        startMs = startMs,
                        endMs = endMs,
                        text = "[Speech cue #$idx]"
                    )
                )
            }
        }
        segments
    }

    fun chaptersToCueSheet(
        title: String,
        fileName: String,
        formatExt: String,
        markers: List<ChapterMarker>
    ): String {
        val fileType = when (formatExt.lowercase()) {
            "mp3" -> "MP3"
            "m4a", "aac", "mp4", "ogg", "flac" -> "BINARY"
            else -> "WAVE"
        }
        val sb = StringBuilder()
        sb.appendLine("TITLE \"${title.replace("\"", "'")}\"")
        sb.appendLine("FILE \"${fileName.replace("\"", "'")}\" $fileType")
        markers.forEachIndexed { idx, marker ->
            val trackNum = String.format(java.util.Locale.US, "%02d", idx + 1)
            val totalSeconds = marker.startMs / 1000L
            val minutes = totalSeconds / 60L
            val seconds = totalSeconds % 60L
            val frames = ((marker.startMs % 1000L) * 75L / 1000L).coerceIn(0L, 74L)
            val cleanTitle = marker.title.replace("\"", "'")
            sb.appendLine("  TRACK $trackNum AUDIO")
            sb.appendLine("    TITLE \"$cleanTitle\"")
            sb.appendLine(String.format(java.util.Locale.US, "    INDEX 01 %02d:%02d:%02d", minutes, seconds, frames))
        }
        return sb.toString()
    }

    fun chaptersToSrt(markers: List<ChapterMarker>): String {
        val segments = markers.mapIndexed { idx, m ->
            com.example.text.TranscriptSegment(
                id = idx + 1,
                startMs = m.startMs,
                endMs = m.endMs.coerceAtLeast(m.startMs + 500L),
                text = m.title
            )
        }
        return com.example.text.SrtCodec.formatSrt(segments)
    }
}
