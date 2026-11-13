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
        return spec.format == OutputFormat.M4A || spec.format == OutputFormat.MP3 || spec.format == OutputFormat.FLAC || spec.format == OutputFormat.OGG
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

            for (i in 0 until extractor.trackCount) {
                val f = extractor.getTrackFormat(i)
                val mime = f.getString(MediaFormat.KEY_MIME) ?: ""
                if (mime.startsWith("audio/")) {
                    if (audioTrackIndex == -1 || i == spec.selectedAudioTrackIndex) {
                        audioTrackIndex = i
                        inputFormat = f
                        if (i == spec.selectedAudioTrackIndex) break
                    }
                }
            }

            if (audioTrackIndex == -1 || inputFormat == null) {
                throw IllegalStateException("No audio track detected in source video")
            }

            val totalDurationUs = if (inputFormat.containsKey(MediaFormat.KEY_DURATION)) {
                inputFormat.getLong(MediaFormat.KEY_DURATION)
            } else {
                0L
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

            val sampleRate = spec.sampleRateHz ?: if (inputFormat.containsKey(MediaFormat.KEY_SAMPLE_RATE)) inputFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE) else 44100
            val channels = spec.channels ?: if (inputFormat.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) inputFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT) else 2
            val targetBitrate = (spec.bitrateKbps ?: 192) * 1000

            val inputMime = inputFormat.getString(MediaFormat.KEY_MIME)!!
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
            var decDone = false
            var encDone = false

            val peakSamples = mutableListOf<Float>()
            var currentBlockMax = 0
            var sampleCountInBlock = 0
            val samplesPerBlock = max(1000, (sampleRate * channels / 10))

            while (!encDone) {
                if (!decDone) {
                    val inIndex = decoder.dequeueInputBuffer(5000L)
                    if (inIndex >= 0) {
                        val inBuffer = decoder.getInputBuffer(inIndex)!!
                        inBuffer.clear()
                        val sampleSize = extractor.readSampleData(inBuffer, 0)
                        val timeUs = extractor.sampleTime

                        if (sampleSize < 0 || (endUs > 0 && timeUs > endUs)) {
                            decoder.queueInputBuffer(inIndex, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            decDone = true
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

                        // Gain & EBU R128 Loudness Normalization processing
                        val effectiveGain = if (spec.effects.normalizeLoudness) {
                            val shortBuffer = ByteBuffer.wrap(chunk).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
                            val samples = ShortArray(shortBuffer.limit())
                            shortBuffer.get(samples)
                            val currentLufs = com.example.dsp.LoudnessNormalizer.calculateLufs(samples)
                            com.example.dsp.LoudnessNormalizer.calculateGainMultiplier(currentLufs) * spec.effects.gainMultiplier
                        } else {
                            spec.effects.gainMultiplier
                        }

                        if (effectiveGain != 1.0f) {
                            val shortBuffer = ByteBuffer.wrap(chunk).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
                            for (p in 0 until shortBuffer.limit()) {
                                val s = shortBuffer.get(p)
                                val amplified = (s * effectiveGain).toInt().coerceIn(-32768, 32767).toShort()
                                shortBuffer.put(p, amplified)
                            }
                        }

                        // Peaks for waveform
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
                            val relTimeUs = (decInfo.presentationTimeUs - startUs).coerceAtLeast(0L)
                            encoder.queueInputBuffer(encInIndex, 0, chunk.size, relTimeUs, flags)
                        }
                    } else if (isEos) {
                        val encInIndex = encoder.dequeueInputBuffer(5000L)
                        if (encInIndex >= 0) {
                            encoder.queueInputBuffer(encInIndex, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                        }
                    }

                    decoder.releaseOutputBuffer(decOutIndex, false)
                    decOutIndex = decoder.dequeueOutputBuffer(decInfo, 0L)
                }

                var encOutIndex = encoder.dequeueOutputBuffer(encInfo, 5000L)
                while (encOutIndex >= 0) {
                    if ((encInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                        encDone = true
                    }

                    if (encInfo.size > 0 && muxerStarted) {
                        val encOutBuffer = encoder.getOutputBuffer(encOutIndex)!!
                        encOutBuffer.position(encInfo.offset)
                        encOutBuffer.limit(encInfo.offset + encInfo.size)
                        muxer.writeSampleData(muxerTrack, encOutBuffer, encInfo)
                    }

                    encoder.releaseOutputBuffer(encOutIndex, false)
                    encOutIndex = encoder.dequeueOutputBuffer(encInfo, 0L)
                }

                if (encOutIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED && !muxerStarted) {
                    muxerTrack = muxer.addTrack(encoder.outputFormat)
                    muxer.start()
                    muxerStarted = true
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
            emit(EngineEvent.Finished(
                tempFile = tempFile,
                durationMs = durationMs,
                sampleRate = sampleRate,
                channels = channels,
                bitrateKbps = spec.bitrateKbps ?: 192,
                waveformPoints = waveform
            ))
        } finally {
            try { decoder?.stop(); decoder?.release() } catch (_: Exception) {}
            try { encoder?.stop(); encoder?.release() } catch (_: Exception) {}
            try { if (muxerStarted) muxer?.stop(); muxer?.release() } catch (_: Exception) {}
            try { extractor.release() } catch (_: Exception) {}
            try { pfd.close() } catch (_: Exception) {}
        }
    }.flowOn(Dispatchers.IO)
}
