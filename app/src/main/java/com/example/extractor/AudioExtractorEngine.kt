package com.example.extractor

import android.content.Context
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.Uri
import com.example.model.AudioBitrate
import com.example.model.AudioChannels
import com.example.model.AudioFormat
import com.example.model.AudioSampleRate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.max

data class ExtractionResult(
    val outputFile: File,
    val durationMs: Long,
    val sampleRate: Int,
    val channels: Int,
    val bitrateKbps: Int,
    val waveformPoints: String
)

class AudioExtractorEngine(private val context: Context) {

    /**
     * Extracts, trims, boosts and converts audio from a video URI.
     */
    suspend fun extractAudio(
        videoUri: Uri,
        outputFormat: AudioFormat,
        targetBitrate: AudioBitrate,
        targetSampleRate: AudioSampleRate,
        targetChannels: AudioChannels,
        outputBaseName: String,
        startMs: Long = 0L,
        endMs: Long = 0L,
        gainMultiplier: Float = 1.0f,
        fadeInOut: Boolean = false,
        onProgress: (Float) -> Unit
    ): ExtractionResult = withContext(Dispatchers.IO) {
        val audioDir = File(context.filesDir, "audio").apply {
            if (!exists()) mkdirs()
        }

        val cleanName = outputBaseName.substringBeforeLast(".")
            .replace(Regex("[^a-zA-Z0-9_-]"), "_")
        val timestamp = System.currentTimeMillis()
        val outputFile = File(audioDir, "${cleanName}_${timestamp}.${outputFormat.extension}")

        val extractor = MediaExtractor()
        val pfd = context.contentResolver.openFileDescriptor(videoUri, "r")
            ?: throw IllegalStateException("Cannot access video file from storage.")

        try {
            extractor.setDataSource(pfd.fileDescriptor)

            var audioTrackIndex = -1
            var inputAudioFormat: MediaFormat? = null

            for (i in 0 until extractor.trackCount) {
                val format = extractor.getTrackFormat(i)
                val mime = format.getString(MediaFormat.KEY_MIME) ?: ""
                if (mime.startsWith("audio/")) {
                    audioTrackIndex = i
                    inputAudioFormat = format
                    break
                }
            }

            if (audioTrackIndex == -1 || inputAudioFormat == null) {
                throw IllegalStateException("No audio track detected inside the selected video file.")
            }

            val totalDurationUs = if (inputAudioFormat.containsKey(MediaFormat.KEY_DURATION)) {
                inputAudioFormat.getLong(MediaFormat.KEY_DURATION)
            } else {
                0L
            }

            val startUs = (startMs * 1000L).coerceIn(0L, totalDurationUs)
            val endUs = if (endMs > startMs) (endMs * 1000L).coerceIn(startUs, totalDurationUs) else totalDurationUs
            val targetRangeUs = (endUs - startUs).coerceAtLeast(100_000L)

            extractor.selectTrack(audioTrackIndex)
            if (startUs > 0) {
                extractor.seekTo(startUs, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
            }

            when (outputFormat) {
                AudioFormat.WAV -> {
                    extractToWav(
                        extractor = extractor,
                        inputFormat = inputAudioFormat,
                        outputFile = outputFile,
                        startUs = startUs,
                        endUs = endUs,
                        targetRangeUs = targetRangeUs,
                        gainMultiplier = gainMultiplier,
                        fadeInOut = fadeInOut,
                        onProgress = onProgress
                    )
                }
                AudioFormat.M4A, AudioFormat.AAC, AudioFormat.MP3 -> {
                    extractToMuxedAudio(
                        extractor = extractor,
                        inputFormat = inputAudioFormat,
                        outputFile = outputFile,
                        outputFormat = outputFormat,
                        targetBitrate = targetBitrate,
                        targetSampleRate = targetSampleRate,
                        targetChannels = targetChannels,
                        startUs = startUs,
                        endUs = endUs,
                        targetRangeUs = targetRangeUs,
                        gainMultiplier = gainMultiplier,
                        fadeInOut = fadeInOut,
                        onProgress = onProgress
                    )
                }
            }
        } finally {
            try { extractor.release() } catch (_: Exception) {}
            try { pfd.close() } catch (_: Exception) {}
        }
    }

    private fun extractToWav(
        extractor: MediaExtractor,
        inputFormat: MediaFormat,
        outputFile: File,
        startUs: Long,
        endUs: Long,
        targetRangeUs: Long,
        gainMultiplier: Float,
        fadeInOut: Boolean,
        onProgress: (Float) -> Unit
    ): ExtractionResult {
        val mime = inputFormat.getString(MediaFormat.KEY_MIME)!!
        val decoder = MediaCodec.createDecoderByType(mime)
        decoder.configure(inputFormat, null, null, 0)
        decoder.start()

        val sampleRate = if (inputFormat.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
            inputFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE)
        } else {
            44100
        }
        val channels = if (inputFormat.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
            inputFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
        } else {
            2
        }

        val totalExpectedSamples = (targetRangeUs * sampleRate * channels) / 1_000_000L

        val fos = FileOutputStream(outputFile)
        fos.write(ByteArray(44)) // 44-byte WAV header placeholder

        val bufferInfo = MediaCodec.BufferInfo()
        var isEOS = false
        var inputEOS = false
        var totalPcmBytes = 0L
        var processedSamples = 0L

        val peakSamples = mutableListOf<Float>()
        var currentBlockMax = 0
        var sampleCountInBlock = 0
        val samplesPerBlock = max(1000, (sampleRate * channels / 10))

        try {
            while (!isEOS) {
                if (!inputEOS) {
                    val inIndex = decoder.dequeueInputBuffer(10000L)
                    if (inIndex >= 0) {
                        val inBuffer = decoder.getInputBuffer(inIndex)!!
                        inBuffer.clear()
                        val sampleSize = extractor.readSampleData(inBuffer, 0)
                        val presentationTimeUs = extractor.sampleTime

                        if (sampleSize < 0 || (endUs > 0 && presentationTimeUs > endUs)) {
                            decoder.queueInputBuffer(inIndex, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputEOS = true
                        } else {
                            decoder.queueInputBuffer(inIndex, 0, sampleSize, presentationTimeUs, 0)
                            extractor.advance()

                            if (targetRangeUs > 0) {
                                val progress = ((presentationTimeUs - startUs).toFloat() / targetRangeUs.toFloat()).coerceIn(0f, 0.95f)
                                onProgress(progress)
                            }
                        }
                    }
                }

                var outIndex = decoder.dequeueOutputBuffer(bufferInfo, 10000L)
                while (outIndex >= 0) {
                    if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                        isEOS = true
                    }

                    val outBuffer = decoder.getOutputBuffer(outIndex)
                    // Skip frames occurring before start trim point
                    val isPastStart = bufferInfo.presentationTimeUs >= startUs || startUs == 0L
                    if (outBuffer != null && bufferInfo.size > 0 && isPastStart) {
                        outBuffer.position(bufferInfo.offset)
                        outBuffer.limit(bufferInfo.offset + bufferInfo.size)

                        val chunk = ByteArray(bufferInfo.size)
                        outBuffer.get(chunk)

                        // Process Gain & Fade
                        applyGainAndFade(
                            chunk = chunk,
                            startSample = processedSamples,
                            totalSamples = totalExpectedSamples,
                            sampleRate = sampleRate,
                            channels = channels,
                            gain = gainMultiplier,
                            fadeInOut = fadeInOut
                        )

                        fos.write(chunk)
                        totalPcmBytes += chunk.size
                        processedSamples += (chunk.size / 2)

                        // Compute peaks for waveform
                        val shortBuffer = ByteBuffer.wrap(chunk).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
                        while (shortBuffer.hasRemaining()) {
                            val s = abs(shortBuffer.get().toInt())
                            if (s > currentBlockMax) currentBlockMax = s
                            sampleCountInBlock++
                            if (sampleCountInBlock >= samplesPerBlock) {
                                peakSamples.add((currentBlockMax / 32768f).coerceIn(0.05f, 1.0f))
                                currentBlockMax = 0
                                sampleCountInBlock = 0
                            }
                        }
                    }

                    decoder.releaseOutputBuffer(outIndex, false)
                    outIndex = decoder.dequeueOutputBuffer(bufferInfo, 0L)
                }
            }
        } finally {
            try { decoder.stop(); decoder.release() } catch (_: Exception) {}
            try { fos.flush(); fos.close() } catch (_: Exception) {}
        }

        WavWriter.writeWavHeader(
            file = outputFile,
            sampleRate = sampleRate,
            channels = channels,
            pcmDataLength = totalPcmBytes
        )

        val durationMs = if (sampleRate > 0 && channels > 0) {
            (totalPcmBytes * 1000L) / (sampleRate * channels * 2L)
        } else {
            0L
        }

        val waveformString = normalizeWaveform(peakSamples, 64)
        onProgress(1.0f)

        return ExtractionResult(
            outputFile = outputFile,
            durationMs = durationMs,
            sampleRate = sampleRate,
            channels = channels,
            bitrateKbps = (sampleRate * channels * 16) / 1000,
            waveformPoints = waveformString
        )
    }

    private fun extractToMuxedAudio(
        extractor: MediaExtractor,
        inputFormat: MediaFormat,
        outputFile: File,
        outputFormat: AudioFormat,
        targetBitrate: AudioBitrate,
        targetSampleRate: AudioSampleRate,
        targetChannels: AudioChannels,
        startUs: Long,
        endUs: Long,
        targetRangeUs: Long,
        gainMultiplier: Float,
        fadeInOut: Boolean,
        onProgress: (Float) -> Unit
    ): ExtractionResult {
        val sampleRate = if (inputFormat.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
            inputFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE)
        } else {
            targetSampleRate.hz
        }
        val channels = if (inputFormat.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
            inputFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
        } else {
            targetChannels.count
        }

        val totalExpectedSamples = (targetRangeUs * sampleRate * channels) / 1_000_000L

        val inputMime = inputFormat.getString(MediaFormat.KEY_MIME)!!
        val decoder = MediaCodec.createDecoderByType(inputMime)
        decoder.configure(inputFormat, null, null, 0)
        decoder.start()

        val encoderMime = MediaFormat.MIMETYPE_AUDIO_AAC
        val encodeFormat = MediaFormat.createAudioFormat(encoderMime, sampleRate, channels).apply {
            setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
            setInteger(MediaFormat.KEY_BIT_RATE, targetBitrate.kbps * 1000)
            setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 64 * 1024)
        }
        val encoder = MediaCodec.createEncoderByType(encoderMime)
        encoder.configure(encodeFormat, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
        encoder.start()

        val muxer = MediaMuxer(outputFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        var muxerAudioTrack = -1
        var muxerStarted = false

        val decoderBufferInfo = MediaCodec.BufferInfo()
        val encoderBufferInfo = MediaCodec.BufferInfo()

        var decoderDone = false
        var encoderDone = false
        var processedSamples = 0L

        val peakSamples = mutableListOf<Float>()
        var currentBlockMax = 0
        var sampleCountInBlock = 0
        val samplesPerBlock = max(1000, (sampleRate * channels / 10))

        try {
            while (!encoderDone) {
                if (!decoderDone) {
                    val inIndex = decoder.dequeueInputBuffer(5000L)
                    if (inIndex >= 0) {
                        val inBuffer = decoder.getInputBuffer(inIndex)!!
                        inBuffer.clear()
                        val sampleSize = extractor.readSampleData(inBuffer, 0)
                        val timeUs = extractor.sampleTime

                        if (sampleSize < 0 || (endUs > 0 && timeUs > endUs)) {
                            decoder.queueInputBuffer(inIndex, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            decoderDone = true
                        } else {
                            decoder.queueInputBuffer(inIndex, 0, sampleSize, timeUs, 0)
                            extractor.advance()

                            if (targetRangeUs > 0) {
                                val progress = ((timeUs - startUs).toFloat() / targetRangeUs.toFloat()).coerceIn(0f, 0.90f)
                                onProgress(progress)
                            }
                        }
                    }
                }

                var decOutIndex = decoder.dequeueOutputBuffer(decoderBufferInfo, 5000L)
                while (decOutIndex >= 0) {
                    val decOutBuffer = decoder.getOutputBuffer(decOutIndex)
                    val isEos = (decoderBufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0
                    val isPastStart = decoderBufferInfo.presentationTimeUs >= startUs || startUs == 0L

                    if (decOutBuffer != null && decoderBufferInfo.size > 0 && isPastStart) {
                        decOutBuffer.position(decoderBufferInfo.offset)
                        decOutBuffer.limit(decoderBufferInfo.offset + decoderBufferInfo.size)

                        val chunk = ByteArray(decoderBufferInfo.size)
                        decOutBuffer.get(chunk)

                        applyGainAndFade(
                            chunk = chunk,
                            startSample = processedSamples,
                            totalSamples = totalExpectedSamples,
                            sampleRate = sampleRate,
                            channels = channels,
                            gain = gainMultiplier,
                            fadeInOut = fadeInOut
                        )
                        processedSamples += (chunk.size / 2)

                        // Sample amplitudes for waveform
                        val shortBuffer = ByteBuffer.wrap(chunk).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
                        while (shortBuffer.hasRemaining()) {
                            val s = abs(shortBuffer.get().toInt())
                            if (s > currentBlockMax) currentBlockMax = s
                            sampleCountInBlock++
                            if (sampleCountInBlock >= samplesPerBlock) {
                                peakSamples.add((currentBlockMax / 32768f).coerceIn(0.05f, 1.0f))
                                currentBlockMax = 0
                                sampleCountInBlock = 0
                            }
                        }

                        val encInIndex = encoder.dequeueInputBuffer(5000L)
                        if (encInIndex >= 0) {
                            val encInBuffer = encoder.getInputBuffer(encInIndex)!!
                            encInBuffer.clear()
                            encInBuffer.put(chunk)
                            val flags = if (isEos) MediaCodec.BUFFER_FLAG_END_OF_STREAM else 0
                            val relativeTimeUs = (decoderBufferInfo.presentationTimeUs - startUs).coerceAtLeast(0L)
                            encoder.queueInputBuffer(
                                encInIndex,
                                0,
                                chunk.size,
                                relativeTimeUs,
                                flags
                            )
                        }
                    } else if (isEos) {
                        val encInIndex = encoder.dequeueInputBuffer(5000L)
                        if (encInIndex >= 0) {
                            encoder.queueInputBuffer(encInIndex, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                        }
                    }

                    decoder.releaseOutputBuffer(decOutIndex, false)
                    decOutIndex = decoder.dequeueOutputBuffer(decoderBufferInfo, 0L)
                }

                var encOutIndex = encoder.dequeueOutputBuffer(encoderBufferInfo, 5000L)
                while (encOutIndex >= 0) {
                    if (encoderBufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) {
                        encoderDone = true
                    }

                    if (encoderBufferInfo.size > 0 && muxerStarted) {
                        val encOutBuffer = encoder.getOutputBuffer(encOutIndex)!!
                        encOutBuffer.position(encoderBufferInfo.offset)
                        encOutBuffer.limit(encoderBufferInfo.offset + encoderBufferInfo.size)
                        muxer.writeSampleData(muxerAudioTrack, encOutBuffer, encoderBufferInfo)
                    }

                    encoder.releaseOutputBuffer(encOutIndex, false)
                    encOutIndex = encoder.dequeueOutputBuffer(encoderBufferInfo, 0L)
                }

                if (encOutIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED && !muxerStarted) {
                    val newFormat = encoder.outputFormat
                    muxerAudioTrack = muxer.addTrack(newFormat)
                    muxer.start()
                    muxerStarted = true
                }
            }
        } finally {
            try { decoder.stop(); decoder.release() } catch (_: Exception) {}
            try { encoder.stop(); encoder.release() } catch (_: Exception) {}
            try { if (muxerStarted) muxer.stop(); muxer.release() } catch (_: Exception) {}
        }

        val durationMs = if (targetRangeUs > 0) targetRangeUs / 1000L else 0L
        val waveformString = normalizeWaveform(peakSamples, 64)
        onProgress(1.0f)

        return ExtractionResult(
            outputFile = outputFile,
            durationMs = durationMs,
            sampleRate = sampleRate,
            channels = channels,
            bitrateKbps = targetBitrate.kbps,
            waveformPoints = waveformString
        )
    }

    private fun applyGainAndFade(
        chunk: ByteArray,
        startSample: Long,
        totalSamples: Long,
        sampleRate: Int,
        channels: Int,
        gain: Float,
        fadeInOut: Boolean
    ) {
        if (gain == 1.0f && !fadeInOut) return

        val fadeSamples = (sampleRate * channels * 1.5).toLong().coerceAtLeast(100L)
        val buffer = ByteBuffer.wrap(chunk).order(ByteOrder.LITTLE_ENDIAN)

        var idx = startSample
        while (buffer.hasRemaining()) {
            val sampleVal = buffer.getShort().toFloat()
            var currentGain = gain

            if (fadeInOut && totalSamples > fadeSamples * 2) {
                if (idx < fadeSamples) {
                    currentGain *= (idx.toFloat() / fadeSamples.toFloat()).coerceIn(0f, 1f)
                } else if (idx > totalSamples - fadeSamples) {
                    val remaining = totalSamples - idx
                    currentGain *= (remaining.toFloat() / fadeSamples.toFloat()).coerceIn(0f, 1f)
                }
            }

            // Soft-saturation compression limiter to prevent harsh digital clipping
            val scaled = sampleVal * currentGain
            val limited = when {
                scaled > 32767f -> 32767f
                scaled < -32768f -> -32768f
                else -> scaled
            }.toInt().toShort()

            buffer.position(buffer.position() - 2)
            buffer.putShort(limited)
            idx++
        }
    }

    private fun normalizeWaveform(peaks: List<Float>, targetCount: Int): String {
        if (peaks.isEmpty()) {
            return (1..targetCount).joinToString(",") { ((it % 5) * 0.15f + 0.2f).toString() }
        }
        val maxPeak = peaks.maxOrNull() ?: 1.0f
        val scale = if (maxPeak > 0f) 1.0f / maxPeak else 1.0f

        val step = peaks.size.toFloat() / targetCount.toFloat()
        val result = mutableListOf<Float>()
        for (i in 0 until targetCount) {
            val idx = (i * step).toInt().coerceIn(0, peaks.lastIndex)
            val normalized = (peaks[idx] * scale).coerceIn(0.08f, 1.0f)
            result.add(String.format("%.2f", normalized).toFloat())
        }
        return result.joinToString(",")
    }
}
