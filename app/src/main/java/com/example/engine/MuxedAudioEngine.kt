package com.example.engine

import android.content.Context
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import com.example.domain.EngineEvent
import com.example.domain.JobSpec
import com.example.domain.MediaProbe
import com.example.domain.OutputFormat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.max

class MuxedAudioEngine : AudioEngine {

    override val id: String = "MuxedAudioEngine"

    override fun canHandle(spec: JobSpec, probe: MediaProbe): Boolean {
        return spec.format == OutputFormat.M4A ||
            spec.format == OutputFormat.MP3 ||
            spec.format == OutputFormat.FLAC ||
            spec.format == OutputFormat.OGG
    }

    override fun run(
        context: Context,
        spec: JobSpec,
        probe: MediaProbe,
        tempFile: File
    ): Flow<EngineEvent> = flow {
        emit(EngineEvent.Stage("Preparing audio decoder"))

        val extractor = MediaExtractor()
        val pfd = context.contentResolver.openFileDescriptor(probe.uri, "r")
            ?: throw IllegalStateException("Cannot access source file")

        var decoder: MediaCodec? = null
        var encoder: MediaCodec? = null
        var muxer: MediaMuxer? = null
        var muxerStarted = false
        var muxerTrack = -1

        try {
            extractor.setDataSource(pfd.fileDescriptor)
            var audioTrackIndex = -1
            var inputFormat: MediaFormat? = null
            var audioRelativeIdx = 0

            for (i in 0 until extractor.trackCount) {
                val f = extractor.getTrackFormat(i)
                val mime = f.getString(MediaFormat.KEY_MIME) ?: ""
                if (mime.startsWith("audio/")) {
                    if (audioTrackIndex == -1 || audioRelativeIdx == spec.selectedAudioTrackIndex) {
                        audioTrackIndex = i
                        inputFormat = f
                        if (audioRelativeIdx == spec.selectedAudioTrackIndex) break
                    }
                    audioRelativeIdx++
                }
            }

            if (audioTrackIndex == -1 || inputFormat == null) {
                throw IllegalStateException("No audio track detected in source video")
            }

            val totalDurationUs = if (inputFormat.containsKey(MediaFormat.KEY_DURATION)) {
                inputFormat.getLong(MediaFormat.KEY_DURATION)
            } else {
                (probe.durationMs ?: 0L) * 1000L
            }

            val startUs = (spec.trim?.startMs?.times(1000L) ?: 0L).coerceIn(0L, totalDurationUs)
            val endUs = if (spec.trim?.endMs != null && spec.trim.endMs > 0) {
                (spec.trim.endMs * 1000L).coerceIn(startUs, totalDurationUs)
            } else {
                totalDurationUs
            }
            val rangeUs = (endUs - startUs).coerceAtLeast(100_000L)

            extractor.selectTrack(audioTrackIndex)
            if (startUs > 0) {
                extractor.seekTo(startUs, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
            }

            val sourceSampleRate = if (inputFormat.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                inputFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            } else 44100
            val sourceChannels = if (inputFormat.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                inputFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
            } else 2

            // Keep encoder sample rate/channel count compatible with decoded PCM frames
            val sampleRate = sourceSampleRate.coerceIn(8000, 48000)
            val channels = sourceChannels.coerceIn(1, 2)
            val targetBitrate = (spec.bitrateKbps ?: 192) * 1000

            val inputMime = inputFormat.getString(MediaFormat.KEY_MIME)
                ?: throw IllegalStateException("Missing audio MIME type")
            decoder = MediaCodec.createDecoderByType(inputMime)
            decoder.configure(inputFormat, null, null, 0)
            decoder.start()

            emit(EngineEvent.Stage("Configuring audio encoder"))

            val encoderMime = MediaFormat.MIMETYPE_AUDIO_AAC
            val encodeFormat = MediaFormat.createAudioFormat(encoderMime, sampleRate, channels).apply {
                setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
                setInteger(MediaFormat.KEY_BIT_RATE, targetBitrate)
                setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 64 * 1024)
            }
            encoder = MediaCodec.createEncoderByType(encoderMime)
            encoder.configure(encodeFormat, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            encoder.start()

            muxer = MediaMuxer(tempFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)

            emit(EngineEvent.Stage("Encoding audio track"))

            val decInfo = MediaCodec.BufferInfo()
            val encInfo = MediaCodec.BufferInfo()
            var decInputDone = false
            var decOutputDone = false
            var pendingEncoderEos = false
            var encInputEosSent = false
            var encDone = false

            val peakSamples = mutableListOf<Float>()
            var currentBlockMax = 0
            var sampleCountInBlock = 0
            val samplesPerBlock = max(1000, (sampleRate * channels / 10))
            val totalExpectedSamples = (rangeUs * sampleRate * channels) / 1_000_000L
            var processedSamples = 0L

            fun drainEncoder() {
                var encOutIndex = encoder.dequeueOutputBuffer(encInfo, 2000L)
                while (encOutIndex >= 0 || encOutIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    if (encOutIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                        if (!muxerStarted) {
                            muxerTrack = muxer.addTrack(encoder.outputFormat)
                            muxer.start()
                            muxerStarted = true
                        }
                    } else if (encOutIndex >= 0) {
                        if ((encInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                            encDone = true
                        }
                        if (encInfo.size > 0 && muxerStarted && (encInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0) {
                            val encOutBuffer = encoder.getOutputBuffer(encOutIndex)
                            if (encOutBuffer != null) {
                                encOutBuffer.position(encInfo.offset)
                                encOutBuffer.limit(encInfo.offset + encInfo.size)
                                muxer.writeSampleData(muxerTrack, encOutBuffer, encInfo)
                            }
                        }
                        encoder.releaseOutputBuffer(encOutIndex, false)
                    }
                    encOutIndex = encoder.dequeueOutputBuffer(encInfo, 0L)
                }
            }

            var postEosDrainSpins = 0
            while (!encDone) {
                currentCoroutineContext().ensureActive()
                if (!decInputDone) {
                    val inIndex = decoder.dequeueInputBuffer(5000L)
                    if (inIndex >= 0) {
                        val inBuffer = decoder.getInputBuffer(inIndex)!!
                        inBuffer.clear()
                        val sampleSize = extractor.readSampleData(inBuffer, 0)
                        val timeUs = extractor.sampleTime

                        if (sampleSize < 0 || (endUs > 0 && timeUs > endUs)) {
                            decoder.queueInputBuffer(inIndex, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            decInputDone = true
                        } else {
                            decoder.queueInputBuffer(inIndex, 0, sampleSize, timeUs, 0)
                            extractor.advance()

                            if (rangeUs > 0) {
                                val progress = ((timeUs - startUs).toFloat() / rangeUs.toFloat()).coerceIn(0f, 0.90f)
                                emit(EngineEvent.Progress(progress))
                            }
                        }
                    }
                }

                if (!decOutputDone) {
                    var decOutIndex = decoder.dequeueOutputBuffer(decInfo, 5000L)
                    while (decOutIndex >= 0) {
                        val decOutBuffer = decoder.getOutputBuffer(decOutIndex)
                        val isEos = (decInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0
                        val isPastStart = decInfo.presentationTimeUs >= startUs || startUs == 0L

                        if (decOutBuffer != null && decInfo.size > 0 && isPastStart) {
                            decOutBuffer.position(decInfo.offset)
                            decOutBuffer.limit(decInfo.offset + decInfo.size)

                            val chunk = ByteArray(decInfo.size)
                            decOutBuffer.get(chunk)

                            val effectiveGain = if (spec.effects.normalizeLoudness) {
                                val shortBuffer = ByteBuffer.wrap(chunk).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
                                val samples = ShortArray(shortBuffer.limit())
                                shortBuffer.get(samples)
                                val currentLufs = com.example.dsp.LoudnessNormalizer.calculateLufs(samples)
                                com.example.dsp.LoudnessNormalizer.calculateGainMultiplier(currentLufs) * spec.effects.gainMultiplier
                            } else {
                                spec.effects.gainMultiplier
                            }

                            if (effectiveGain != 1.0f || spec.effects.fadeInMs > 0 || spec.effects.fadeOutMs > 0) {
                                applyGainAndFade(
                                    chunk = chunk,
                                    startSample = processedSamples,
                                    totalSamples = totalExpectedSamples,
                                    sampleRate = sampleRate,
                                    channels = channels,
                                    gain = effectiveGain,
                                    fadeInMs = spec.effects.fadeInMs,
                                    fadeOutMs = spec.effects.fadeOutMs
                                )
                            }
                            processedSamples += (chunk.size / 2)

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

                            // Chunked feed to prevent BufferOverflowException if decoded buffer > encoder buffer
                            var offset = 0
                            val relTimeUs = (decInfo.presentationTimeUs - startUs).coerceAtLeast(0L)
                            while (offset < chunk.size) {
                                val encInIndex = encoder.dequeueInputBuffer(5000L)
                                if (encInIndex >= 0) {
                                    val encInBuffer = encoder.getInputBuffer(encInIndex)!!
                                    encInBuffer.clear()
                                    val sliceLen = minOf(encInBuffer.capacity(), chunk.size - offset)
                                    encInBuffer.put(chunk, offset, sliceLen)
                                    val isLastSlice = (offset + sliceLen >= chunk.size)
                                    val flags = if (isEos && isLastSlice) {
                                        encInputEosSent = true
                                        MediaCodec.BUFFER_FLAG_END_OF_STREAM
                                    } else 0
                                    val sliceTimeUs = relTimeUs + ((offset.toLong() * 1_000_000L) / (sampleRate * channels * 2L).coerceAtLeast(1L))
                                    encoder.queueInputBuffer(encInIndex, 0, sliceLen, sliceTimeUs, flags)
                                    offset += sliceLen
                                } else {
                                    drainEncoder()
                                }
                            }
                        }

                        if (isEos) {
                            decOutputDone = true
                            if (!encInputEosSent) {
                                pendingEncoderEos = true
                            }
                        }

                        decoder.releaseOutputBuffer(decOutIndex, false)
                        if (decOutputDone) break
                        decOutIndex = decoder.dequeueOutputBuffer(decInfo, 0L)
                    }
                }

                if (pendingEncoderEos && !encInputEosSent) {
                    val encInIndex = encoder.dequeueInputBuffer(5000L)
                    if (encInIndex >= 0) {
                        encoder.queueInputBuffer(encInIndex, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                        encInputEosSent = true
                        pendingEncoderEos = false
                    }
                }

                drainEncoder()
                if (encInputEosSent && !encDone) {
                    postEosDrainSpins++
                    if (postEosDrainSpins > 250) {
                        encDone = true
                    }
                }
            }

            emit(EngineEvent.Stage("Finalizing media container"))
            val durationMs = rangeUs / 1000L

            val maxPeak = peakSamples.maxOrNull() ?: 1.0f
            val scale = if (maxPeak > 0f) 1.0f / maxPeak else 1.0f
            val step = if (peakSamples.isNotEmpty()) peakSamples.size.toFloat() / 64f else 1f
            val waveform = (0 until 64).map { i ->
                val idx = (i * step).toInt().coerceIn(0, (peakSamples.size - 1).coerceAtLeast(0))
                val raw = if (peakSamples.isNotEmpty()) peakSamples[idx] * scale else 0.2f
                String.format(java.util.Locale.US, "%.2f", raw.coerceIn(0.08f, 1.0f))
            }.joinToString(",")

            emit(EngineEvent.Progress(1.0f))
            emit(
                EngineEvent.Finished(
                    tempFile = tempFile,
                    durationMs = durationMs,
                    sampleRate = sampleRate,
                    channels = channels,
                    bitrateKbps = spec.bitrateKbps ?: 192,
                    waveformPoints = waveform
                )
            )
        } finally {
            try { decoder?.stop() } catch (_: Exception) {}
            try { decoder?.release() } catch (_: Exception) {}
            try { encoder?.stop() } catch (_: Exception) {}
            try { encoder?.release() } catch (_: Exception) {}
            try { if (muxerStarted) muxer?.stop() } catch (_: Exception) {}
            try { muxer?.release() } catch (_: Exception) {}
            try { extractor.release() } catch (_: Exception) {}
            try { pfd.close() } catch (_: Exception) {}
        }
    }.flowOn(Dispatchers.IO)

    private fun applyGainAndFade(
        chunk: ByteArray,
        startSample: Long,
        totalSamples: Long,
        sampleRate: Int,
        channels: Int,
        gain: Float,
        fadeInMs: Long,
        fadeOutMs: Long
    ) {
        val fadeSamplesIn = if (fadeInMs > 0) (sampleRate * channels * (fadeInMs / 1000f)).toLong() else 0L
        val fadeSamplesOut = if (fadeOutMs > 0) (sampleRate * channels * (fadeOutMs / 1000f)).toLong() else 0L

        val buffer = ByteBuffer.wrap(chunk).order(ByteOrder.LITTLE_ENDIAN)
        var idx = startSample

        while (buffer.hasRemaining()) {
            val s = buffer.getShort().toFloat()
            var factor = gain

            if (fadeSamplesIn > 0 && idx < fadeSamplesIn) {
                factor *= (idx.toFloat() / fadeSamplesIn.toFloat()).coerceIn(0f, 1f)
            } else if (fadeSamplesOut > 0 && totalSamples > fadeSamplesOut && idx > totalSamples - fadeSamplesOut) {
                val rem = (totalSamples - idx).coerceAtLeast(0L)
                factor *= (rem.toFloat() / fadeSamplesOut.toFloat()).coerceIn(0f, 1f)
            }

            val limited = (s * factor).coerceIn(-32768f, 32767f).toInt().toShort()
            buffer.position(buffer.position() - 2)
            buffer.putShort(limited)
            idx++
        }
    }
}
