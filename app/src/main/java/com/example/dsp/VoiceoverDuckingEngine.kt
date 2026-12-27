package com.example.dsp

import android.content.Context
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import com.example.domain.OutputFormat
import com.example.extractor.WavWriter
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
import java.util.Locale
import kotlin.coroutines.coroutineContext
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sqrt

data class VoiceoverDuckingSpec(
    val voiceoverFile: File,
    val musicBedFile: File,
    val outFile: File,
    val outputFormat: OutputFormat = OutputFormat.M4A,
    val duckDepthDb: Float = -14f,
    val threshold: Float = 0.04f,
    val bedBaseGain: Float = 0.65f,
    val loopBedToMatchVoice: Boolean = true,
    val voiceGain: Float = 1.05f
)

data class VoiceoverDuckingResult(
    val file: File,
    val formatExt: String,
    val mimeType: String,
    val sampleRateHz: Int,
    val channels: Int,
    val bitrateKbps: Int,
    val durationMs: Long,
    val waveformPoints: String
)

object VoiceoverDuckingEngine {

    private const val TARGET_SAMPLE_RATE = 44100
    private const val TARGET_CHANNELS = 2

    suspend fun mix(
        context: Context,
        spec: VoiceoverDuckingSpec,
        onProgress: (Float, String) -> Unit
    ): Result<VoiceoverDuckingResult> = withContext(Dispatchers.IO) {
        val workDir = File(context.cacheDir, "duck_${System.currentTimeMillis()}").apply { mkdirs() }
        val voicePcm = File(workDir, "voice.pcm")
        val bedPcm = File(workDir, "bed.pcm")
        val mixPcm = File(workDir, "mix.pcm")

        try {
            if (!spec.voiceoverFile.exists()) error("Voiceover audio file not found.")
            if (!spec.musicBedFile.exists()) error("Background music file not found.")

            onProgress(0.08f, "Decoding voiceover track...")
            val voiceFrames = decodeToStereo44kPcm(spec.voiceoverFile, voicePcm)
            if (voiceFrames <= 0L) error("Voiceover track contains no audio frames.")
            coroutineContext.ensureActive()

            onProgress(0.28f, "Decoding background music bed...")
            val bedFrames = decodeToStereo44kPcm(spec.musicBedFile, bedPcm)
            if (bedFrames <= 0L) error("Background music track contains no audio frames.")
            coroutineContext.ensureActive()

            onProgress(0.50f, "Applying sidechain envelope ducking...")
            val mixedFrames = applySidechainMix(
                voicePcm = voicePcm,
                bedPcm = bedPcm,
                mixPcm = mixPcm,
                voiceFrames = voiceFrames,
                bedFrames = bedFrames,
                spec = spec
            )
            coroutineContext.ensureActive()

            val waveform = computeWaveformFromStereoPcm(mixPcm)
            val durationMs = ((mixedFrames * 1000L) / TARGET_SAMPLE_RATE).coerceAtLeast(100L)

            onProgress(0.75f, "Encoding mastered mix...")
            val finalExt: String
            val finalMime: String
            val finalBitrate: Int

            if (spec.outputFormat == OutputFormat.WAV) {
                FileOutputStream(spec.outFile).use { fos ->
                    fos.write(ByteArray(44))
                    FileInputStream(mixPcm).use { it.copyTo(fos) }
                }
                WavWriter.writeWavHeader(
                    file = spec.outFile,
                    sampleRate = TARGET_SAMPLE_RATE,
                    channels = TARGET_CHANNELS,
                    pcmDataLength = mixPcm.length()
                )
                finalExt = "wav"
                finalMime = "audio/wav"
                finalBitrate = 1411
            } else {
                finalExt = "m4a"
                finalMime = "audio/mp4"
                finalBitrate = 192
                encodeStereoPcmToAacM4a(mixPcm, spec.outFile, finalBitrate * 1000) { encFrac ->
                    onProgress(0.75f + encFrac * 0.23f, "Encoding mastered mix...")
                }
            }

            onProgress(1f, "Done")
            Result.success(
                VoiceoverDuckingResult(
                    file = spec.outFile,
                    formatExt = finalExt,
                    mimeType = finalMime,
                    sampleRateHz = TARGET_SAMPLE_RATE,
                    channels = TARGET_CHANNELS,
                    bitrateKbps = finalBitrate,
                    durationMs = durationMs,
                    waveformPoints = waveform
                )
            )
        } catch (t: Throwable) {
            if (t is kotlinx.coroutines.CancellationException) throw t
            Result.failure(t)
        } finally {
            runCatching { workDir.deleteRecursively() }
        }
    }

    private suspend fun applySidechainMix(
        voicePcm: File,
        bedPcm: File,
        mixPcm: File,
        voiceFrames: Long,
        bedFrames: Long,
        spec: VoiceoverDuckingSpec
    ): Long {
        val totalOutFrames = voiceFrames
        val frameBlock = 1024
        val blockBytes = frameBlock * TARGET_CHANNELS * 2

        val voiceBuf = ByteArray(blockBytes)
        val bedBuf = ByteArray(blockBytes)
        val mixBuf = ByteArray(blockBytes)

        val duckMinGain = 10.0.pow((spec.duckDepthDb.coerceIn(-30f, -2f)) / 20.0).toFloat()
        val attackCoeff = 1f - exp(-1f / (TARGET_SAMPLE_RATE * 0.025f))   // 25 ms fast duck
        val releaseCoeff = 1f - exp(-1f / (TARGET_SAMPLE_RATE * 0.28f))   // 280 ms smooth recovery
        var envFollower = 0f
        var currentDuckGain = 1f

        BufferedInputStream(FileInputStream(voicePcm)).use { vIn ->
            var bIn = BufferedInputStream(FileInputStream(bedPcm))
            try {
                BufferedOutputStream(FileOutputStream(mixPcm)).use { out ->
                    var processedFrames = 0L
                    var bedFrameCursor = 0L

                    while (processedFrames < totalOutFrames) {
                        coroutineContext.ensureActive()
                        val framesRemaining = (totalOutFrames - processedFrames).toInt()
                        val framesThisPass = minOf(frameBlock, framesRemaining)
                        val bytesToRead = framesThisPass * TARGET_CHANNELS * 2

                        val vRead = readExactOrEof(vIn, voiceBuf, bytesToRead)
                        if (vRead <= 0) break
                        val actualFrames = vRead / (TARGET_CHANNELS * 2)

                        // Read bed bytes with optional seamless looping
                        var bFilled = 0
                        while (bFilled < vRead) {
                            val got = bIn.read(bedBuf, bFilled, vRead - bFilled)
                            if (got <= 0) {
                                if (spec.loopBedToMatchVoice && bedFrames > 0L) {
                                    bIn.close()
                                    bIn = BufferedInputStream(FileInputStream(bedPcm))
                                    bedFrameCursor = 0L
                                } else {
                                    bedBuf.fill(0, bFilled, vRead)
                                    bFilled = vRead
                                }
                            } else {
                                bFilled += got
                                bedFrameCursor += got / (TARGET_CHANNELS * 2)
                            }
                        }

                        val vShorts = ByteBuffer.wrap(voiceBuf, 0, vRead).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
                        val bShorts = ByteBuffer.wrap(bedBuf, 0, vRead).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
                        val mShorts = ByteBuffer.wrap(mixBuf, 0, vRead).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()

                        // Compute block RMS of voiceover to detect speech presence smoothly
                        var sumSq = 0.0
                        for (f in 0 until actualFrames) {
                            val l = vShorts.get(f * 2) / 32768.0
                            val r = vShorts.get(f * 2 + 1) / 32768.0
                            val mono = (l + r) * 0.5
                            sumSq += mono * mono
                        }
                        val blockRms = sqrt(sumSq / actualFrames.coerceAtLeast(1)).toFloat()
                        val speechRatio = ((blockRms - spec.threshold * 0.5f) / (spec.threshold * 1.5f)).coerceIn(0f, 1f)

                        for (f in 0 until actualFrames) {
                            envFollower = if (speechRatio > envFollower) {
                                envFollower + attackCoeff * (speechRatio - envFollower)
                            } else {
                                envFollower + releaseCoeff * (speechRatio - envFollower)
                            }
                            val targetGain = 1f - envFollower * (1f - duckMinGain)
                            currentDuckGain += (targetGain - currentDuckGain) * 0.08f

                            val effBedGain = spec.bedBaseGain * currentDuckGain
                            val vl = vShorts.get(f * 2).toFloat() * spec.voiceGain
                            val vr = vShorts.get(f * 2 + 1).toFloat() * spec.voiceGain
                            val bl = bShorts.get(f * 2).toFloat() * effBedGain
                            val br = bShorts.get(f * 2 + 1).toFloat() * effBedGain

                            mShorts.put(LoudnessNormalizer.softLimit(vl + bl))
                            mShorts.put(LoudnessNormalizer.softLimit(vr + br))
                        }
                        out.write(mixBuf, 0, vRead)
                        processedFrames += actualFrames
                    }
                }
            } finally {
                runCatching { bIn.close() }
            }
        }
        return totalOutFrames
    }

    private fun readExactOrEof(input: BufferedInputStream, buffer: ByteArray, len: Int): Int {
        var total = 0
        while (total < len) {
            val r = input.read(buffer, total, len - total)
            if (r <= 0) break
            total += r
        }
        return total - (total % (TARGET_CHANNELS * 2))
    }

    internal suspend fun decodeToStereo44kPcm(source: File, outPcm: File): Long {
        val extractor = MediaExtractor()
        var decoder: MediaCodec? = null
        var totalOutFrames = 0L

        try {
            extractor.setDataSource(source.absolutePath)
            var trackIndex = -1
            var format: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val fmt = extractor.getTrackFormat(i)
                val mime = fmt.getString(MediaFormat.KEY_MIME) ?: continue
                if (mime.startsWith("audio/")) {
                    trackIndex = i
                    format = fmt
                    break
                }
            }
            if (trackIndex < 0 || format == null) error("No audio track found in ${source.name}")
            extractor.selectTrack(trackIndex)

            val mime = format.getString(MediaFormat.KEY_MIME) ?: error("Unknown MIME type")
            val srcRate = if (format.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            } else TARGET_SAMPLE_RATE
            val srcCh = if (format.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
            } else TARGET_CHANNELS

            decoder = MediaCodec.createDecoderByType(mime).apply {
                configure(format, null, null, 0)
                start()
            }

            BufferedOutputStream(FileOutputStream(outPcm)).use { out ->
                val info = MediaCodec.BufferInfo()
                var inputDone = false
                var outputDone = false
                var postEosSpins = 0
                var currentRate = srcRate
                var currentCh = srcCh
                var resampleCursor = 0.0

                while (!outputDone && postEosSpins < 300) {
                    coroutineContext.ensureActive()
                    if (!inputDone) {
                        val inIdx = decoder.dequeueInputBuffer(5000L)
                        if (inIdx >= 0) {
                            val inBuf = decoder.getInputBuffer(inIdx)
                            if (inBuf == null) {
                                decoder.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                inputDone = true
                            } else {
                                inBuf.clear()
                                val sampleSize = extractor.readSampleData(inBuf, 0)
                                if (sampleSize < 0) {
                                    decoder.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                    inputDone = true
                                } else {
                                    decoder.queueInputBuffer(inIdx, 0, sampleSize, extractor.sampleTime, 0)
                                    extractor.advance()
                                }
                            }
                        }
                    }

                    val outIdx = decoder.dequeueOutputBuffer(info, 5000L)
                    if (outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                        val outFmt = decoder.outputFormat
                        if (outFmt.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                            currentRate = outFmt.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                        }
                        if (outFmt.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                            currentCh = outFmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                        }
                    } else if (outIdx >= 0) {
                        if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                            outputDone = true
                        }
                        if (info.size > 0) {
                            val buf = decoder.getOutputBuffer(outIdx)
                            if (buf != null) {
                                buf.position(info.offset)
                                buf.limit(info.offset + info.size)
                                val chunk = ByteArray(info.size)
                                buf.get(chunk)
                                val converted = resampleToStereo44k(chunk, currentCh, currentRate, resampleCursor)
                                out.write(converted.bytes)
                                totalOutFrames += converted.framesWritten
                                resampleCursor = converted.nextCursor
                            }
                        }
                        decoder.releaseOutputBuffer(outIdx, false)
                    } else if (inputDone && outIdx == MediaCodec.INFO_TRY_AGAIN_LATER) {
                        postEosSpins++
                    }
                }
            }
            return totalOutFrames
        } finally {
            runCatching { decoder?.stop() }
            runCatching { decoder?.release() }
            runCatching { extractor.release() }
        }
    }

    private data class ResampleResult(
        val bytes: ByteArray,
        val framesWritten: Int,
        val nextCursor: Double
    )

    private fun resampleToStereo44k(
        srcBytes: ByteArray,
        srcCh: Int,
        srcRate: Int,
        startCursor: Double
    ): ResampleResult {
        val ch = srcCh.coerceIn(1, 8)
        val totalSrcFrames = srcBytes.size / (ch * 2)
        if (totalSrcFrames <= 0) return ResampleResult(ByteArray(0), 0, 0.0)

        val alignedSrc = if (ch > 2) {
            val stereoBytes = LoudnessNormalizer.mixChannels(srcBytes, ch, 2)
            ResampleChannelData(stereoBytes, 2)
        } else {
            ResampleChannelData(srcBytes, ch)
        }

        val effCh = alignedSrc.channels
        val effFrames = alignedSrc.bytes.size / (effCh * 2)
        if (effFrames <= 0) return ResampleResult(ByteArray(0), 0, 0.0)

        val sb = ByteBuffer.wrap(alignedSrc.bytes, 0, effFrames * effCh * 2)
            .order(ByteOrder.LITTLE_ENDIAN)
            .asShortBuffer()
        val ratio = srcRate.coerceAtLeast(1).toDouble() / TARGET_SAMPLE_RATE.toDouble()
        val estOutFrames = (((effFrames - startCursor) / ratio).toInt() + 2).coerceAtLeast(1)
        val out = ByteArray(estOutFrames * TARGET_CHANNELS * 2)
        val outShorts = ByteBuffer.wrap(out).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()

        var pos = startCursor.coerceAtLeast(0.0)
        var written = 0
        while (pos < effFrames && written < estOutFrames) {
            val idx0 = pos.toInt().coerceIn(0, effFrames - 1)
            val idx1 = (idx0 + 1).coerceIn(0, effFrames - 1)
            val frac = (pos - idx0).toFloat()

            val l0 = sb.get(idx0 * effCh).toFloat()
            val l1 = sb.get(idx1 * effCh).toFloat()
            val l = (l0 + (l1 - l0) * frac).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()

            val r = if (effCh >= 2) {
                val r0 = sb.get(idx0 * effCh + 1).toFloat()
                val r1 = sb.get(idx1 * effCh + 1).toFloat()
                (r0 + (r1 - r0) * frac).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
            } else {
                l
            }

            outShorts.put(l)
            outShorts.put(r)
            written++
            pos += ratio
        }
        val actualBytes = out.copyOf(written * TARGET_CHANNELS * 2)
        return ResampleResult(actualBytes, written, (pos - effFrames).coerceAtLeast(0.0))
    }

    private class ResampleChannelData(
        val bytes: ByteArray,
        val channels: Int
    )

    internal suspend fun encodeStereoPcmToAacM4a(
        pcmFile: File,
        outFile: File,
        bitrateBps: Int,
        onProgress: (Float) -> Unit
    ) {
        val totalBytes = pcmFile.length().coerceAtLeast(1L)
        val format = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, TARGET_SAMPLE_RATE, TARGET_CHANNELS).apply {
            setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
            setInteger(MediaFormat.KEY_BIT_RATE, bitrateBps)
            setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 32 * 1024)
        }
        var encoder: MediaCodec? = null
        var muxer: MediaMuxer? = null
        var muxerStarted = false
        var trackIndex = -1

        try {
            encoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC)
            muxer = MediaMuxer(outFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            encoder.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            encoder.start()
            val info = MediaCodec.BufferInfo()
            val chunk = ByteArray(8192)
            var bytesReadTotal = 0L
            var framesEncoded = 0L
            var inputDone = false
            var outputDone = false
            var postEosSpins = 0

            FileInputStream(pcmFile).use { fis ->
                while (!outputDone && postEosSpins < 300) {
                    coroutineContext.ensureActive()
                    if (!inputDone) {
                        val inIdx = encoder.dequeueInputBuffer(5000L)
                        if (inIdx >= 0) {
                            val inBuf = encoder.getInputBuffer(inIdx)
                            if (inBuf == null) {
                                val ptsUs = (framesEncoded * 1_000_000L) / TARGET_SAMPLE_RATE
                                encoder.queueInputBuffer(inIdx, 0, 0, ptsUs, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                inputDone = true
                            } else {
                                inBuf.clear()
                                val frameBytes = TARGET_CHANNELS * 2
                                val rawMax = minOf(chunk.size, inBuf.capacity())
                                val toRead = ((rawMax / frameBytes) * frameBytes).coerceAtLeast(frameBytes)
                                val read = fis.read(chunk, 0, toRead)
                                if (read <= 0) {
                                    val ptsUs = (framesEncoded * 1_000_000L) / TARGET_SAMPLE_RATE
                                    encoder.queueInputBuffer(inIdx, 0, 0, ptsUs, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                    inputDone = true
                                } else {
                                    inBuf.put(chunk, 0, read)
                                    val ptsUs = (framesEncoded * 1_000_000L) / TARGET_SAMPLE_RATE
                                    encoder.queueInputBuffer(inIdx, 0, read, ptsUs, 0)
                                    framesEncoded += (read / (TARGET_CHANNELS * 2))
                                    bytesReadTotal += read
                                    onProgress((bytesReadTotal.toFloat() / totalBytes).coerceIn(0f, 1f))
                                }
                            }
                        }
                    }

                    var outIdx = encoder.dequeueOutputBuffer(info, 5000L)
                    if (inputDone && outIdx == MediaCodec.INFO_TRY_AGAIN_LATER) {
                        postEosSpins++
                    }
                    while (outIdx >= 0 || outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                        if (outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                            if (!muxerStarted) {
                                trackIndex = muxer.addTrack(encoder.outputFormat)
                                muxer.start()
                                muxerStarted = true
                            }
                        } else if (outIdx >= 0) {
                            if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) outputDone = true
                            if (info.size > 0 && muxerStarted && (info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0) {
                                val outBuf = encoder.getOutputBuffer(outIdx)
                                if (outBuf != null) {
                                    outBuf.position(info.offset)
                                    outBuf.limit(info.offset + info.size)
                                    muxer.writeSampleData(trackIndex, outBuf, info)
                                }
                            }
                            encoder.releaseOutputBuffer(outIdx, false)
                        }
                        if (outputDone) break
                        outIdx = encoder.dequeueOutputBuffer(info, 0L)
                    }
                }
            }
        } finally {
            runCatching { encoder?.stop() }
            runCatching { encoder?.release() }
            runCatching { if (muxerStarted) muxer?.stop() }
            runCatching { muxer?.release() }
        }
    }

    private fun computeWaveformFromStereoPcm(pcmFile: File): String {
        val totalFrames = (pcmFile.length() / (TARGET_CHANNELS * 2L)).coerceAtLeast(1L)
        val bucketSize = (totalFrames / 64L).coerceAtLeast(1L)
        val peaks = mutableListOf<Float>()
        var currentMax = 0
        var countInBucket = 0L

        val buf = ByteArray(8192)
        FileInputStream(pcmFile).use { fis ->
            var read = fis.read(buf)
            while (read > 0) {
                val aligned = read - (read % 4)
                val sb = ByteBuffer.wrap(buf, 0, aligned).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
                while (sb.remaining() >= 2) {
                    val l = abs(sb.get().toInt())
                    val r = abs(sb.get().toInt())
                    val peak = maxOf(l, r)
                    if (peak > currentMax) currentMax = peak
                    countInBucket++
                    if (countInBucket >= bucketSize) {
                        peaks.add((currentMax / 32768f).coerceIn(0.06f, 1.0f))
                        currentMax = 0
                        countInBucket = 0L
                    }
                }
                read = fis.read(buf)
            }
        }
        val maxPeak = peaks.maxOrNull()?.coerceAtLeast(0.05f) ?: 1.0f
        return (0 until 64).joinToString(",") { i ->
            val idx = if (peaks.isEmpty()) 0 else ((i * peaks.size) / 64).coerceIn(0, peaks.lastIndex)
            val normalized = if (peaks.isEmpty()) 0.15f else (peaks[idx] / maxPeak).coerceIn(0.08f, 1.0f)
            String.format(Locale.US, "%.2f", normalized)
        }
    }
}
