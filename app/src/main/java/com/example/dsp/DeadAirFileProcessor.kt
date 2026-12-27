package com.example.dsp

import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import com.example.extractor.WavWriter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteOrder
import kotlin.math.abs

data class DeadAirFileResult(
    val outputFile: File,
    val sampleRateHz: Int,
    val channels: Int,
    val durationMs: Long,
    val removedMs: Long,
    val cutCount: Int,
    val waveformPoints: String
)

/**
 * Decodes an audio file with MediaExtractor/MediaCodec, runs [DeadAirRemover],
 * and writes a valid 16-bit PCM WAV copy with dead-air pauses shortened.
 */
object DeadAirFileProcessor {

    private const val MAX_SAMPLES = 44_100 * 2 * 180 // cap ~3 min stereo (~32 MB short array)

    suspend fun processToWav(
        sourceFile: File,
        outFile: File,
        thresholdDb: Float = -38f,
        minSilenceMs: Int = 700,
        keepPauseMs: Int = 220
    ): Result<DeadAirFileResult> = withContext(Dispatchers.IO) {
        runCatching {
            if (!sourceFile.exists() || sourceFile.length() == 0L) {
                error("Source audio file not found.")
            }

            val extractor = MediaExtractor()
            var decoder: MediaCodec? = null
            var sampleRate = 44_100
            var channels = 1
            val chunks = mutableListOf<ShortArray>()
            var totalSamples = 0

            try {
                extractor.setDataSource(sourceFile.absolutePath)
                var audioIdx = -1
                var format: MediaFormat? = null
                for (i in 0 until extractor.trackCount) {
                    val fmt = extractor.getTrackFormat(i)
                    val mime = fmt.getString(MediaFormat.KEY_MIME).orEmpty()
                    if (mime.startsWith("audio/")) {
                        audioIdx = i
                        format = fmt
                        break
                    }
                }
                if (audioIdx < 0 || format == null) error("No audio stream found.")
                if (format.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                    sampleRate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE).coerceAtLeast(8000)
                }
                if (format.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                    channels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceIn(1, 2)
                }
                extractor.selectTrack(audioIdx)
                val mime = format.getString(MediaFormat.KEY_MIME).orEmpty()
                decoder = MediaCodec.createDecoderByType(mime).apply {
                    configure(format, null, null, 0)
                    start()
                }

                val info = MediaCodec.BufferInfo()
                var inputDone = false
                var outputDone = false

                while (!outputDone && totalSamples < MAX_SAMPLES) {
                    if (!inputDone) {
                        val inIdx = decoder.dequeueInputBuffer(5000L)
                        if (inIdx >= 0) {
                            val buf = decoder.getInputBuffer(inIdx)
                            if (buf != null) {
                                val read = extractor.readSampleData(buf, 0)
                                val pts = extractor.sampleTime
                                if (read < 0) {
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
                    if (outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                        val outFmt = decoder.outputFormat
                        if (outFmt.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                            sampleRate = outFmt.getInteger(MediaFormat.KEY_SAMPLE_RATE).coerceAtLeast(8000)
                        }
                        if (outFmt.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                            channels = outFmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceIn(1, 2)
                        }
                    } else if (outIdx >= 0) {
                        if (info.size > 0) {
                            val outBuf = decoder.getOutputBuffer(outIdx)
                            if (outBuf != null) {
                                outBuf.position(info.offset)
                                outBuf.limit(info.offset + info.size)
                                val sb = outBuf.order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
                                val count = sb.remaining().coerceAtMost(MAX_SAMPLES - totalSamples)
                                if (count > 0) {
                                    val arr = ShortArray(count)
                                    sb.get(arr)
                                    chunks.add(arr)
                                    totalSamples += count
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

            if (totalSamples == 0) error("Decoded zero audio samples.")
            val pcm = ShortArray(totalSamples)
            var offset = 0
            for (chunk in chunks) {
                chunk.copyInto(pcm, offset)
                offset += chunk.size
            }
            chunks.clear()

            val cleaned = DeadAirRemover.removeDeadAir(
                samples = pcm,
                sampleRateHz = sampleRate,
                channels = channels,
                thresholdDb = thresholdDb,
                minSilenceMs = minSilenceMs,
                keepPauseMs = keepPauseMs
            )

            outFile.parentFile?.mkdirs()
            val pcmBytesLen = cleaned.samples.size.toLong() * 2L
            BufferedOutputStream(FileOutputStream(outFile)).use { os ->
                os.write(ByteArray(44))
                val buf = ByteArray(minOf(cleaned.samples.size, 8192) * 2)
                var idx = 0
                while (idx < cleaned.samples.size) {
                    val count = minOf(8192, cleaned.samples.size - idx)
                    for (i in 0 until count) {
                        val s = cleaned.samples[idx + i].toInt()
                        buf[i * 2] = (s and 0xFF).toByte()
                        buf[i * 2 + 1] = ((s ushr 8) and 0xFF).toByte()
                    }
                    os.write(buf, 0, count * 2)
                    idx += count
                }
            }
            WavWriter.writeWavHeader(
                file = outFile,
                sampleRate = sampleRate,
                channels = channels,
                pcmDataLength = pcmBytesLen
            )

            val frames = cleaned.samples.size / channels
            val durationMs = (frames * 1000L) / sampleRate
            val bins = 64
            val wf = buildWaveformCsv(cleaned.samples, bins)

            DeadAirFileResult(
                outputFile = outFile,
                sampleRateHz = sampleRate,
                channels = channels,
                durationMs = durationMs.coerceAtLeast(100L),
                removedMs = cleaned.removedMs,
                cutCount = cleaned.cutCount,
                waveformPoints = wf
            )
        }
    }

    private fun buildWaveformCsv(samples: ShortArray, bins: Int): String {
        if (samples.isEmpty()) return ""
        val stride = (samples.size / bins).coerceAtLeast(1)
        val peaks = FloatArray(bins)
        var maxPeak = 1f
        for (b in 0 until bins) {
            val start = b * stride
            val end = ((b + 1) * stride).coerceAtMost(samples.size)
            var peak = 0
            for (i in start until end) {
                val a = abs(samples[i].toInt())
                if (a > peak) peak = a
            }
            peaks[b] = peak.toFloat()
            if (peaks[b] > maxPeak) maxPeak = peaks[b]
        }
        return peaks.joinToString(",") {
            val norm = (it / maxPeak).coerceIn(0.02f, 1f)
            String.format(java.util.Locale.US, "%.2f", norm)
        }
    }
}
