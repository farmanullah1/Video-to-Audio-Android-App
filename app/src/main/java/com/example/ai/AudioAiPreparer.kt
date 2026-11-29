package com.example.ai

import android.content.Context
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import com.example.data.AudioEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

data class PreparedAiAudio(
    val bytes: ByteArray,
    val mimeType: String,
    val wasCompressedPreview: Boolean
)

object AudioAiPreparer {
    private const val MAX_INLINE_BYTES = 16 * 1024 * 1024 // Safely below Gemini 20 MB inline limit
    private const val PREVIEW_TARGET_DURATION_US = 12 * 60 * 1_000_000L // Up to 12 minutes at 40 kbps ~ 3.6 MB

    suspend fun prepare(context: Context, record: AudioEntity): Result<PreparedAiAudio> = withContext(Dispatchers.IO) {
        runCatching {
            val file = File(record.filePath)
            if (!file.exists() || file.length() <= 0L) {
                error("Audio file is missing on device.")
            }

            val directMime = when (record.format.lowercase()) {
                "m4a", "aac" -> "audio/mp4"
                "mp3" -> "audio/mpeg"
                "wav" -> "audio/wav"
                "ogg", "opus" -> "audio/ogg"
                "flac" -> "audio/flac"
                else -> "audio/mp4"
            }

            if (file.length() <= MAX_INLINE_BYTES && record.format.lowercase() in setOf("m4a", "aac", "mp3", "wav", "ogg", "flac")) {
                return@runCatching PreparedAiAudio(
                    bytes = file.readBytes(),
                    mimeType = directMime,
                    wasCompressedPreview = false
                )
            }

            val prepDir = File(context.cacheDir, "ai_prep").apply { if (!exists()) mkdirs() }
            val tempM4a = File(prepDir, "ai_clip_${System.currentTimeMillis()}.m4a")
            try {
                transcodeCompactAac(file, tempM4a)
                val outBytes = tempM4a.readBytes()
                if (outBytes.isEmpty() || outBytes.size > MAX_INLINE_BYTES) {
                    error("Prepared audio preview exceeds inline size limit.")
                }
                PreparedAiAudio(
                    bytes = outBytes,
                    mimeType = "audio/mp4",
                    wasCompressedPreview = true
                )
            } finally {
                runCatching { tempM4a.delete() }
            }
        }
    }

    private fun transcodeCompactAac(source: File, outM4a: File) {
        val extractor = MediaExtractor()
        var decoder: MediaCodec? = null
        var encoder: MediaCodec? = null
        var muxer: MediaMuxer? = null
        var muxerStarted = false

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

            val inMime = inputFormat.getString(MediaFormat.KEY_MIME) ?: error("Unknown audio MIME.")
            val srcSampleRate = if (inputFormat.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                inputFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            } else 44100
            val srcChannels = if (inputFormat.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                inputFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
            } else 1

            decoder = MediaCodec.createDecoderByType(inMime).apply {
                configure(inputFormat, null, null, 0)
                start()
            }

            val pcmOut = ByteArrayOutputStream()
            val decInfo = MediaCodec.BufferInfo()
            var decInputDone = false
            var decOutputDone = false

            while (!decOutputDone) {
                if (!decInputDone) {
                    val inIdx = decoder.dequeueInputBuffer(5000L)
                    if (inIdx >= 0) {
                        val inBuf = decoder.getInputBuffer(inIdx)!!
                        val sampleSize = extractor.readSampleData(inBuf, 0)
                        val pts = extractor.sampleTime
                        if (sampleSize < 0 || pts > PREVIEW_TARGET_DURATION_US) {
                            decoder.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            decInputDone = true
                        } else {
                            decoder.queueInputBuffer(inIdx, 0, sampleSize, pts, 0)
                            extractor.advance()
                        }
                    }
                }
                val outIdx = decoder.dequeueOutputBuffer(decInfo, 5000L)
                if (outIdx >= 0) {
                    if ((decInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                        decOutputDone = true
                    }
                    if (decInfo.size > 0) {
                        val outBuf = decoder.getOutputBuffer(outIdx)
                        if (outBuf != null) {
                            outBuf.position(decInfo.offset)
                            outBuf.limit(decInfo.offset + decInfo.size)
                            val chunk = ByteArray(decInfo.size)
                            outBuf.get(chunk)
                            // Downmix & downsample roughly to ~16kHz mono for compact speech/music AI analysis
                            appendDownsampledMono(chunk, srcChannels, srcSampleRate, 16000, pcmOut)
                        }
                    }
                    decoder.releaseOutputBuffer(outIdx, false)
                }
            }

            val monoPcm = pcmOut.toByteArray()
            if (monoPcm.isEmpty()) error("Decoded audio preview was empty.")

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
            var offset = 0
            var framesEncoded = 0L
            val encInfo = MediaCodec.BufferInfo()

            while (!encOutputDone) {
                if (!encInputDone) {
                    val inIdx = encoder.dequeueInputBuffer(5000L)
                    if (inIdx >= 0) {
                        val inBuf = encoder.getInputBuffer(inIdx)!!
                        inBuf.clear()
                        val remaining = monoPcm.size - offset
                        if (remaining <= 0) {
                            val ptsUs = (framesEncoded * 1_000_000L) / 16000L
                            encoder.queueInputBuffer(inIdx, 0, 0, ptsUs, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            encInputDone = true
                        } else {
                            val toCopy = minOf(remaining, minOf(4096, inBuf.capacity()))
                            inBuf.put(monoPcm, offset, toCopy)
                            val ptsUs = (framesEncoded * 1_000_000L) / 16000L
                            encoder.queueInputBuffer(inIdx, 0, toCopy, ptsUs, 0)
                            offset += toCopy
                            framesEncoded += (toCopy / 2)
                        }
                    }
                }
                var outIdx = encoder.dequeueOutputBuffer(encInfo, 5000L)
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
        } finally {
            runCatching { decoder?.stop(); decoder?.release() }
            runCatching { encoder?.stop(); encoder?.release() }
            runCatching { if (muxerStarted) muxer?.stop(); muxer?.release() }
            runCatching { extractor.release() }
        }
    }

    private fun appendDownsampledMono(
        srcBytes: ByteArray,
        srcChannels: Int,
        srcRate: Int,
        targetRate: Int,
        out: ByteArrayOutputStream
    ) {
        val ch = srcChannels.coerceAtLeast(1)
        val totalFrames = srcBytes.size / (2 * ch)
        if (totalFrames <= 0) return
        val sb = ByteBuffer.wrap(srcBytes, 0, totalFrames * 2 * ch)
            .order(ByteOrder.LITTLE_ENDIAN)
            .asShortBuffer()
        val ratio = srcRate.toDouble() / targetRate.toDouble()
        var pos = 0.0
        while (pos < totalFrames) {
            val frameIdx = pos.toInt().coerceIn(0, totalFrames - 1)
            var sum = 0
            for (c in 0 until ch) {
                sum += sb.get(frameIdx * ch + c).toInt()
            }
            val mono = (sum / ch).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
            out.write(mono and 0xFF)
            out.write((mono shr 8) and 0xFF)
            pos += ratio
        }
    }
}
