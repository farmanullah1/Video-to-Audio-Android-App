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
    suspend fun detectSilenceChapters(file: File, totalDurationMs: Long): List<ChapterMarker> =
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
                findSplitPointsMs(windowLevelsDb, totalDurationMs)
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

    private fun findSplitPointsMs(windowDb: List<Double>, totalDurationMs: Long): List<Long> {
        if (windowDb.isEmpty()) return emptyList()
        val windowMs = 100L
        val splits = mutableListOf<Long>()
        var silentRunStartIdx = -1
        var lastSplitMs = 0L

        for (i in windowDb.indices) {
            val isSilent = windowDb[i] < SILENCE_THRESHOLD_DB
            if (isSilent) {
                if (silentRunStartIdx == -1) silentRunStartIdx = i
            } else {
                if (silentRunStartIdx != -1) {
                    val runMs = (i - silentRunStartIdx) * windowMs
                    val midpointMs = ((silentRunStartIdx + i) / 2L) * windowMs
                    if (runMs >= MIN_SILENCE_MS &&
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
            val channels = ByteBuffer.wrap(header, 22, 2).order(ByteOrder.LITTLE_ENDIAN).short.toInt().coerceIn(1, 2)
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
                format.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceIn(1, 2)
            } else 2

            decoder = MediaCodec.createDecoderByType(mime).apply {
                configure(format, null, null, 0)
                start()
            }

            val info = MediaCodec.BufferInfo()
            var inputDone = false
            var outputDone = false
            var accumSq = 0.0
            var accumSamples = 0
            var windowSamples = ((sampleRate / 10) * channels).coerceAtLeast(800)

            while (!outputDone && dbList.size < 36_000) {
                if (!inputDone) {
                    val inIdx = decoder.dequeueInputBuffer(3000L)
                    if (inIdx >= 0) {
                        val inBuf = decoder.getInputBuffer(inIdx)!!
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

                var outIdx = decoder.dequeueOutputBuffer(info, 3000L)
                if (outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    val outFmt = decoder.outputFormat
                    if (outFmt.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                        sampleRate = outFmt.getInteger(MediaFormat.KEY_SAMPLE_RATE).coerceIn(8000, 96000)
                    }
                    if (outFmt.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                        channels = outFmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceIn(1, 2)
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
}
