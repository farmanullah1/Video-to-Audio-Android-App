package com.example.engine

import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import com.example.domain.EngineEvent
import com.example.domain.JobSpec
import com.example.domain.MediaProbe
import com.example.domain.OutputFormat
import com.example.extractor.WavWriter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.max

class WavEngine : AudioEngine {

    override val id: String = "WavEngine"

    override fun canHandle(spec: JobSpec, probe: MediaProbe): Boolean {
        return spec.format == OutputFormat.WAV
    }

    override fun run(
        context: Context,
        spec: JobSpec,
        probe: MediaProbe,
        tempFile: File
    ): Flow<EngineEvent> = flow {
        emit(EngineEvent.Stage("Preparing WAV decoding"))

        val extractor = MediaExtractor()
        val pfd = context.contentResolver.openFileDescriptor(probe.uri, "r")
            ?: throw IllegalStateException("Cannot access source file")

        var decoder: MediaCodec? = null
        var fos: FileOutputStream? = null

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

            val mime = inputFormat.getString(MediaFormat.KEY_MIME)!!
            decoder = MediaCodec.createDecoderByType(mime)
            decoder.configure(inputFormat, null, null, 0)
            decoder.start()

            val sampleRate = if (inputFormat.containsKey(MediaFormat.KEY_SAMPLE_RATE)) inputFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE) else 44100
            val channels = if (inputFormat.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) inputFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT) else 2
            val totalExpectedSamples = (rangeUs * sampleRate * channels) / 1_000_000L

            fos = FileOutputStream(tempFile)
            fos.write(ByteArray(44)) // 44-byte placeholder

            emit(EngineEvent.Stage("Extracting uncompressed PCM"))

            val bufferInfo = MediaCodec.BufferInfo()
            var isEOS = false
            var inputEOS = false
            var totalPcmBytes = 0L
            var processedSamples = 0L

            val peakSamples = mutableListOf<Float>()
            var currentBlockMax = 0
            var sampleCountInBlock = 0
            val samplesPerBlock = max(1000, (sampleRate * channels / 10))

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

                            if (rangeUs > 0) {
                                val progress = ((presentationTimeUs - startUs).toFloat() / rangeUs.toFloat()).coerceIn(0f, 0.95f)
                                emit(EngineEvent.Progress(progress))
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
                    val isPastStart = bufferInfo.presentationTimeUs >= startUs || startUs == 0L

                    if (outBuffer != null && bufferInfo.size > 0 && isPastStart) {
                        outBuffer.position(bufferInfo.offset)
                        outBuffer.limit(bufferInfo.offset + bufferInfo.size)

                        val chunk = ByteArray(bufferInfo.size)
                        outBuffer.get(chunk)

                        // Gain and Fade processing
                        if (spec.effects.gainMultiplier != 1.0f || spec.effects.fadeInMs > 0 || spec.effects.fadeOutMs > 0) {
                            applyGainAndFade(
                                chunk = chunk,
                                startSample = processedSamples,
                                totalSamples = totalExpectedSamples,
                                sampleRate = sampleRate,
                                channels = channels,
                                gain = spec.effects.gainMultiplier,
                                fadeInMs = spec.effects.fadeInMs,
                                fadeOutMs = spec.effects.fadeOutMs
                            )
                        }

                        fos.write(chunk)
                        totalPcmBytes += chunk.size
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
                    }

                    decoder.releaseOutputBuffer(outIndex, false)
                    outIndex = decoder.dequeueOutputBuffer(bufferInfo, 0L)
                }
            }

            fos.flush()
            fos.close()
            fos = null

            WavWriter.writeWavHeader(
                file = tempFile,
                sampleRate = sampleRate,
                channels = channels,
                pcmDataLength = totalPcmBytes
            )

            emit(EngineEvent.Stage("WAV header finalized"))
            val durationMs = if (sampleRate > 0 && channels > 0) {
                (totalPcmBytes * 1000L) / (sampleRate * channels * 2L)
            } else {
                rangeUs / 1000L
            }

            val waveformString = normalizeWaveform(peakSamples, 64)
            emit(EngineEvent.Progress(1.0f))
            emit(EngineEvent.Finished(
                tempFile = tempFile,
                durationMs = durationMs,
                sampleRate = sampleRate,
                channels = channels,
                bitrateKbps = (sampleRate * channels * 16) / 1000,
                waveformPoints = waveformString
            ))
        } finally {
            try { decoder?.stop(); decoder?.release() } catch (_: Exception) {}
            try { fos?.close() } catch (_: Exception) {}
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
            } else if (fadeSamplesOut > 0 && idx > totalSamples - fadeSamplesOut) {
                val rem = totalSamples - idx
                factor *= (rem.toFloat() / fadeSamplesOut.toFloat()).coerceIn(0f, 1f)
            }

            val limited = (s * factor).coerceIn(-32768f, 32767f).toInt().toShort()
            buffer.position(buffer.position() - 2)
            buffer.putShort(limited)
            idx++
        }
    }

    private fun normalizeWaveform(peaks: List<Float>, targetCount: Int): String {
        if (peaks.isEmpty()) return (1..targetCount).joinToString(",") { "0.20" }
        val maxPeak = peaks.maxOrNull() ?: 1.0f
        val scale = if (maxPeak > 0f) 1.0f / maxPeak else 1.0f
        val step = peaks.size.toFloat() / targetCount.toFloat()
        val result = mutableListOf<Float>()
        for (i in 0 until targetCount) {
            val idx = (i * step).toInt().coerceIn(0, peaks.lastIndex)
            result.add(String.format(java.util.Locale.US, "%.2f", (peaks[idx] * scale).coerceIn(0.08f, 1.0f)).toFloat())
        }
        return result.joinToString(",")
    }
}
