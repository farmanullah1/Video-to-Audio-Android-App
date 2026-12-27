package com.example.dsp

import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs

/**
 * Streaming on-device PCM loudness & true-peak scanner using MediaExtractor + MediaCodec.
 * Downsamples long tracks into a bounded ring/stride buffer to keep memory flat.
 */
object LoudnessPcmScanner {

    private const val MAX_COLLECTED_SAMPLES = 250_000
    private const val MAX_DECODE_MS = 180_000L

    suspend fun scanFile(file: File): Result<LoudnessReport> = withContext(Dispatchers.IO) {
        runCatching {
            if (!file.exists() || file.length() == 0L) {
                error("Audio file not found for loudness scan.")
            }
            val collected = ShortArray(MAX_COLLECTED_SAMPLES)
            var collectedCount = 0
            var totalSamplesSeen = 0L
            var clippedTotal = 0
            var maxAbs = 0
            var silentTotal = 0L
            var sumSq = 0.0

            val extractor = MediaExtractor()
            var decoder: MediaCodec? = null
            try {
                extractor.setDataSource(file.absolutePath)
                var audioTrackIdx = -1
                var inputFormat: MediaFormat? = null
                for (i in 0 until extractor.trackCount) {
                    val fmt = extractor.getTrackFormat(i)
                    val mime = fmt.getString(MediaFormat.KEY_MIME).orEmpty()
                    if (mime.startsWith("audio/")) {
                        audioTrackIdx = i
                        inputFormat = fmt
                        break
                    }
                }
                if (audioTrackIdx < 0 || inputFormat == null) error("No audio track found.")
                extractor.selectTrack(audioTrackIdx)
                val mime = inputFormat.getString(MediaFormat.KEY_MIME).orEmpty()
                decoder = MediaCodec.createDecoderByType(mime).apply {
                    configure(inputFormat, null, null, 0)
                    start()
                }

                val info = MediaCodec.BufferInfo()
                var inputDone = false
                var outputDone = false
                val maxPtsUs = MAX_DECODE_MS * 1000L

                while (!outputDone) {
                    if (!inputDone) {
                        val inIdx = decoder.dequeueInputBuffer(5000L)
                        if (inIdx >= 0) {
                            val buf = decoder.getInputBuffer(inIdx)
                            if (buf != null) {
                                val read = extractor.readSampleData(buf, 0)
                                val pts = extractor.sampleTime
                                if (read < 0 || pts > maxPtsUs) {
                                    decoder.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                    inputDone = true
                                } else {
                                    decoder.queueInputBuffer(inIdx, 0, read, pts.coerceAtLeast(0L), 0)
                                    extractor.advance()
                                }
                            }
                        }
                    }
                    val outIdx = decoder.dequeueOutputBuffer(info, 5000L)
                    if (outIdx >= 0) {
                        if (info.size > 0) {
                            val outBuf = decoder.getOutputBuffer(outIdx)
                            if (outBuf != null) {
                                outBuf.position(info.offset)
                                outBuf.limit(info.offset + info.size)
                                val sb = outBuf.order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
                                while (sb.hasRemaining()) {
                                    val s = sb.get()
                                    val a = abs(s.toInt())
                                    if (a > maxAbs) maxAbs = a
                                    if (a >= 32700) clippedTotal++
                                    val norm = s.toDouble() / 32768.0
                                    if (abs(norm) < 0.005) silentTotal++
                                    sumSq += norm * norm
                                    if (collectedCount < MAX_COLLECTED_SAMPLES && (totalSamplesSeen % 4L == 0L)) {
                                        collected[collectedCount++] = s
                                    }
                                    totalSamplesSeen++
                                }
                            }
                        }
                        decoder.releaseOutputBuffer(outIdx, false)
                        if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                            outputDone = true
                        }
                    } else if (outIdx == MediaCodec.INFO_TRY_AGAIN_LATER && inputDone) {
                        break
                    }
                }
            } finally {
                runCatching { decoder?.stop() }
                runCatching { decoder?.release() }
                runCatching { extractor.release() }
            }

            if (totalSamplesSeen == 0L) error("Decoded zero audio samples.")
            val trimmed = collected.copyOf(collectedCount.coerceAtLeast(1))
            val baseReport = LoudnessReportAnalyzer.analyzeSamples(trimmed)
            val rms = kotlin.math.sqrt(sumSq / totalSamplesSeen)
            val rmsDbfs = if (rms <= 1e-6) -70.0 else (20.0 * kotlin.math.log10(rms)).coerceIn(-70.0, 0.0)
            val peakNorm = maxAbs.toDouble() / 32768.0
            val peakDbfs = if (peakNorm <= 1e-6) -70.0 else (20.0 * kotlin.math.log10(peakNorm)).coerceIn(-70.0, 0.0)
            val silencePct = (silentTotal.toFloat() / totalSamplesSeen.toFloat()) * 100f
            baseReport.copy(
                peakDbfs = peakDbfs,
                crestFactorDb = (peakDbfs - rmsDbfs).coerceAtLeast(0.0),
                silencePercent = silencePct.coerceIn(0f, 100f),
                clippedSamples = clippedTotal,
                totalSamples = totalSamplesSeen.coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
            )
        }
    }
}
