package com.example.ai

import android.content.Context
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import com.example.data.AudioEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.coroutines.coroutineContext

data class PreparedAiAudio(
    val bytes: ByteArray,
    val mimeType: String,
    val wasCompressedPreview: Boolean
)

data class PreparedAiChunk(
    val bytes: ByteArray,
    val mimeType: String,
    val offsetMs: Long,
    val durationMs: Long,
    val chunkIndex: Int,
    val totalChunks: Int,
    val wasCompressedPreview: Boolean
)

object AudioAiPreparer {
    private const val MAX_INLINE_BYTES = 16 * 1024 * 1024 // Safely below Gemini 20 MB inline limit
    internal const val SINGLE_PASS_MAX_DURATION_MS = 12 * 60 * 1_000L // Up to 12 minutes in one pass
    internal const val CHUNK_DURATION_MS = 10 * 60 * 1_000L // 10-minute segments for long audio (~3 MB @ 40 kbps)
    private const val MAX_CHUNKS = 18 // Up to 3 hours of continuous audio
    private val DIRECT_INLINE_FORMATS = setOf("m4a", "aac", "mp3", "wav", "ogg", "flac")

    internal fun computeChunkWindows(
        totalDurationMs: Long,
        singlePassMaxMs: Long = SINGLE_PASS_MAX_DURATION_MS,
        chunkDurationMs: Long = CHUNK_DURATION_MS,
        maxChunks: Int = MAX_CHUNKS
    ): List<Pair<Long, Long>> {
        if (totalDurationMs <= 0L) return listOf(0L to singlePassMaxMs)
        if (totalDurationMs <= singlePassMaxMs) return listOf(0L to totalDurationMs)

        val windows = mutableListOf<Pair<Long, Long>>()
        var startMs = 0L
        while (startMs < totalDurationMs && windows.size < maxChunks) {
            val nominalEnd = minOf(startMs + chunkDurationMs, totalDurationMs)
            val remainingAfter = totalDurationMs - nominalEnd
            // Fold tiny trailing tail (<= 15s) into current chunk to avoid an extra request
            val endMs = if (remainingAfter in 1L..15_000L) totalDurationMs else nominalEnd
            windows.add(startMs to endMs)
            startMs = endMs
        }
        return windows
    }

    suspend fun prepare(context: Context, record: AudioEntity): Result<PreparedAiAudio> =
        prepareChunks(context, record).map { chunks ->
            val first = chunks.first()
            PreparedAiAudio(
                bytes = first.bytes,
                mimeType = first.mimeType,
                wasCompressedPreview = first.wasCompressedPreview || chunks.size > 1
            )
        }

    suspend fun prepareChunks(context: Context, record: AudioEntity): Result<List<PreparedAiChunk>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val file = File(record.filePath)
                if (!file.exists() || file.length() <= 0L) {
                    error("Audio file is missing on device.")
                }

                val formatLower = record.format.lowercase()
                val directMime = when (formatLower) {
                    "m4a", "aac" -> "audio/mp4"
                    "mp3" -> "audio/mpeg"
                    "wav" -> "audio/wav"
                    "ogg", "opus" -> "audio/ogg"
                    "flac" -> "audio/flac"
                    else -> "audio/mp4"
                }

                val resolvedDurationMs = if (record.durationMs > 0L) {
                    record.durationMs
                } else {
                    probeFileDurationMs(file)
                }

                if (resolvedDurationMs in 1L..SINGLE_PASS_MAX_DURATION_MS &&
                    file.length() <= MAX_INLINE_BYTES &&
                    formatLower in DIRECT_INLINE_FORMATS
                ) {
                    return@runCatching listOf(
                        PreparedAiChunk(
                            bytes = file.readBytes(),
                            mimeType = directMime,
                            offsetMs = 0L,
                            durationMs = resolvedDurationMs,
                            chunkIndex = 0,
                            totalChunks = 1,
                            wasCompressedPreview = false
                        )
                    )
                }

                val windows = computeChunkWindows(resolvedDurationMs)
                val prepDir = File(context.cacheDir, "ai_prep").apply { if (!exists()) mkdirs() }
                val chunks = mutableListOf<PreparedAiChunk>()

                windows.forEachIndexed { idx, (startMs, endMs) ->
                    coroutineContext.ensureActive()
                    val tempM4a = File(prepDir, "ai_chunk_${idx}_${System.currentTimeMillis()}.m4a")
                    try {
                        transcodeCompactAacWindow(
                            source = file,
                            outM4a = tempM4a,
                            windowStartUs = startMs * 1000L,
                            windowEndUs = endMs * 1000L
                        )
                        if (!tempM4a.exists() || tempM4a.length() == 0L || tempM4a.length() > MAX_INLINE_BYTES) {
                            error("Prepared audio segment ${idx + 1} exceeds inline size limit.")
                        }
                        val outBytes = tempM4a.readBytes()
                        chunks.add(
                            PreparedAiChunk(
                                bytes = outBytes,
                                mimeType = "audio/mp4",
                                offsetMs = startMs,
                                durationMs = (endMs - startMs).coerceAtLeast(1000L),
                                chunkIndex = idx,
                                totalChunks = windows.size,
                                wasCompressedPreview = true
                            )
                        )
                    } finally {
                        runCatching { tempM4a.delete() }
                    }
                }

                if (chunks.isEmpty()) error("No audio segments could be prepared for AI analysis.")
                chunks
            }
        }

    private fun probeFileDurationMs(file: File): Long = runCatching {
        val extractor = MediaExtractor()
        try {
            extractor.setDataSource(file.absolutePath)
            for (i in 0 until extractor.trackCount) {
                val fmt = extractor.getTrackFormat(i)
                val mime = fmt.getString(MediaFormat.KEY_MIME) ?: continue
                if (mime.startsWith("audio/") && fmt.containsKey(MediaFormat.KEY_DURATION)) {
                    return@runCatching (fmt.getLong(MediaFormat.KEY_DURATION) / 1000L).coerceAtLeast(0L)
                }
            }
            0L
        } finally {
            runCatching { extractor.release() }
        }
    }.getOrDefault(0L)

    private suspend fun transcodeCompactAacWindow(
        source: File,
        outM4a: File,
        windowStartUs: Long,
        windowEndUs: Long
    ) {
        val extractor = MediaExtractor()
        var decoder: MediaCodec? = null
        var encoder: MediaCodec? = null
        var muxer: MediaMuxer? = null
        var muxerStarted = false
        val pcmTemp = File(outM4a.parentFile, "${outM4a.nameWithoutExtension}.pcm")

        try {
            extractor.setDataSource(source.absolutePath)
            var audioTrack = -1
            var inputFormat: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val fmt = extractor.getTrackFormat(i)
                val mime = fmt.getString(MediaFormat.KEY_MIME) ?: continue
                if (mime.startsWith("audio/")) {
                    audioTrack = i
                    inputFormat = fmt
                    break
                }
            }
            if (audioTrack < 0 || inputFormat == null) error("No audio track found in file.")
            extractor.selectTrack(audioTrack)
            if (windowStartUs > 0L) {
                extractor.seekTo(windowStartUs, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
            }

            val inMime = inputFormat.getString(MediaFormat.KEY_MIME) ?: error("Unknown audio MIME.")
            var srcSampleRate = if (inputFormat.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                inputFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE).coerceIn(8000, 192000)
            } else 44100
            var srcChannels = if (inputFormat.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                inputFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceIn(1, 8)
            } else 1

            decoder = MediaCodec.createDecoderByType(inMime).apply {
                configure(inputFormat, null, null, 0)
                start()
            }

            val decInfo = MediaCodec.BufferInfo()
            var decInputDone = false
            var decOutputDone = false
            var decPostEosSpins = 0

            BufferedOutputStream(FileOutputStream(pcmTemp), 32 * 1024).use { pcmOut ->
                while (!decOutputDone && decPostEosSpins < 300) {
                    coroutineContext.ensureActive()
                    if (!decInputDone) {
                        val inIdx = decoder.dequeueInputBuffer(5000L)
                        if (inIdx >= 0) {
                            val inBuf = decoder.getInputBuffer(inIdx)
                            if (inBuf == null) {
                                decoder.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                decInputDone = true
                            } else {
                                inBuf.clear()
                                val sampleSize = extractor.readSampleData(inBuf, 0)
                                val pts = extractor.sampleTime
                                if (sampleSize < 0 || (windowEndUs > 0L && pts > windowEndUs + 20_000L)) {
                                    decoder.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                    decInputDone = true
                                } else {
                                    decoder.queueInputBuffer(inIdx, 0, sampleSize, pts, 0)
                                    extractor.advance()
                                }
                            }
                        }
                    }
                    val outIdx = decoder.dequeueOutputBuffer(decInfo, 5000L)
                    if (outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                        val outFmt = decoder.outputFormat
                        if (outFmt.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                            srcSampleRate = outFmt.getInteger(MediaFormat.KEY_SAMPLE_RATE).coerceIn(8000, 192000)
                        }
                        if (outFmt.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                            srcChannels = outFmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceIn(1, 8)
                        }
                    } else if (outIdx >= 0) {
                        if ((decInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                            decOutputDone = true
                        }
                        val withinWindow = (decInfo.presentationTimeUs + 15_000L >= windowStartUs) &&
                            (windowEndUs <= 0L || decInfo.presentationTimeUs <= windowEndUs)
                        if (decInfo.size > 0 && withinWindow) {
                            val outBuf = decoder.getOutputBuffer(outIdx)
                            if (outBuf != null) {
                                outBuf.position(decInfo.offset)
                                outBuf.limit(decInfo.offset + decInfo.size)
                                val chunk = ByteArray(decInfo.size)
                                outBuf.get(chunk)
                                val monoBytes = downsampleToMono16BitPcm(chunk, srcChannels, srcSampleRate, 16000)
                                if (monoBytes.isNotEmpty()) {
                                    pcmOut.write(monoBytes)
                                }
                            }
                        }
                        decoder.releaseOutputBuffer(outIdx, false)
                    } else if (decInputDone && outIdx == MediaCodec.INFO_TRY_AGAIN_LATER) {
                        decPostEosSpins++
                    }
                }
                pcmOut.flush()
            }

            if (!pcmTemp.exists() || pcmTemp.length() <= 0L) error("Decoded audio preview was empty.")

            val encFormat = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, 16000, 1).apply {
                setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
                setInteger(MediaFormat.KEY_BIT_RATE, 40_000)
                setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 16 * 1024)
            }
            encoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC).apply {
                configure(encFormat, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
                start()
            }
            muxer = MediaMuxer(outM4a.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)

            var trackIndex = -1
            var encInputDone = false
            var encOutputDone = false
            var encPostEosSpins = 0
            var framesEncoded = 0L
            val encInfo = MediaCodec.BufferInfo()
            val ioChunk = ByteArray(4096)

            BufferedInputStream(FileInputStream(pcmTemp), 32 * 1024).use { pcmIn ->
                while (!encOutputDone && encPostEosSpins < 300) {
                    coroutineContext.ensureActive()
                    if (!encInputDone) {
                        val inIdx = encoder.dequeueInputBuffer(5000L)
                        if (inIdx >= 0) {
                            val inBuf = encoder.getInputBuffer(inIdx)
                            if (inBuf == null) {
                                val ptsUs = (framesEncoded * 1_000_000L) / 16000L
                                encoder.queueInputBuffer(inIdx, 0, 0, ptsUs, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                encInputDone = true
                            } else {
                                inBuf.clear()
                                val rawMax = minOf(ioChunk.size, inBuf.capacity())
                                val toRead = ((rawMax / 2) * 2).coerceAtLeast(2)
                                val read = pcmIn.read(ioChunk, 0, toRead)
                                if (read <= 0) {
                                    val ptsUs = (framesEncoded * 1_000_000L) / 16000L
                                    encoder.queueInputBuffer(inIdx, 0, 0, ptsUs, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                    encInputDone = true
                                } else {
                                    inBuf.put(ioChunk, 0, read)
                                    val ptsUs = (framesEncoded * 1_000_000L) / 16000L
                                    encoder.queueInputBuffer(inIdx, 0, read, ptsUs, 0)
                                    framesEncoded += (read / 2)
                                }
                            }
                        }
                    }
                    var outIdx = encoder.dequeueOutputBuffer(encInfo, 5000L)
                    if (encInputDone && outIdx == MediaCodec.INFO_TRY_AGAIN_LATER) {
                        encPostEosSpins++
                    }
                    while (outIdx >= 0 || outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                        if (outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                            if (!muxerStarted) {
                                trackIndex = muxer.addTrack(encoder.outputFormat)
                                muxer.start()
                                muxerStarted = true
                            }
                        } else if (outIdx >= 0) {
                            if ((encInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                                encOutputDone = true
                            }
                            if (encInfo.size > 0 && muxerStarted && (encInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0) {
                                val outBuf = encoder.getOutputBuffer(outIdx)
                                if (outBuf != null) {
                                    outBuf.position(encInfo.offset)
                                    outBuf.limit(encInfo.offset + encInfo.size)
                                    muxer.writeSampleData(trackIndex, outBuf, encInfo)
                                }
                            }
                            encoder.releaseOutputBuffer(outIdx, false)
                        }
                        if (encOutputDone) break
                        outIdx = encoder.dequeueOutputBuffer(encInfo, 0L)
                    }
                }
            }
        } finally {
            runCatching { decoder?.stop() }
            runCatching { decoder?.release() }
            runCatching { encoder?.stop() }
            runCatching { encoder?.release() }
            runCatching { if (muxerStarted) muxer?.stop() }
            runCatching { muxer?.release() }
            runCatching { extractor.release() }
            runCatching { pcmTemp.delete() }
        }
    }

    private fun downsampleToMono16BitPcm(
        srcBytes: ByteArray,
        srcChannels: Int,
        srcRate: Int,
        targetRate: Int
    ): ByteArray {
        val ch = srcChannels.coerceAtLeast(1)
        val totalFrames = srcBytes.size / (2 * ch)
        if (totalFrames <= 0) return ByteArray(0)
        val sb = ByteBuffer.wrap(srcBytes, 0, totalFrames * 2 * ch)
            .order(ByteOrder.LITTLE_ENDIAN)
            .asShortBuffer()
        val ratio = srcRate.coerceAtLeast(1).toDouble() / targetRate.coerceAtLeast(1).toDouble()
        val estOutFrames = ((totalFrames / ratio).toInt() + 2).coerceAtLeast(1)
        val out = ByteArray(estOutFrames * 2)
        var outPos = 0
        var pos = 0.0
        while (pos < totalFrames && outPos + 1 < out.size) {
            val frameIdx = pos.toInt().coerceIn(0, totalFrames - 1)
            var sum = 0
            for (c in 0 until ch) {
                sum += sb.get(frameIdx * ch + c).toInt()
            }
            val mono = (sum / ch).coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
            out[outPos++] = (mono and 0xFF).toByte()
            out[outPos++] = ((mono shr 8) and 0xFF).toByte()
            pos += ratio
        }
        return if (outPos == out.size) out else out.copyOf(outPos)
    }
}
