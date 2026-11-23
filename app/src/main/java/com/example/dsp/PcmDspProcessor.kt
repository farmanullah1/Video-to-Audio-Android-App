package com.example.dsp

import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.min
import kotlin.math.sqrt

object PcmDspProcessor {

    class NoiseGateState(
        var prevInL: Float = 0f,
        var prevOutL: Float = 0f,
        var prevInR: Float = 0f,
        var prevOutR: Float = 0f,
        var gateGain: Float = 1.0f
    )

    /**
     * Applies an 80 Hz 1st-order high-pass rumble filter and a smooth RMS noise gate
     * to a 16-bit little-endian interleaved PCM chunk.
     */
    fun applyHighPassAndNoiseGate(
        pcmBytes: ByteArray,
        sampleRate: Int,
        channels: Int,
        state: NoiseGateState,
        thresholdDb: Double = -42.0,
        floorGain: Float = 0.08f
    ): ByteArray {
        if (pcmBytes.size < 2 || sampleRate <= 0) return pcmBytes
        val safeChannels = channels.coerceIn(1, 2)
        val dt = 1.0f / sampleRate.toFloat()
        val rc = 1.0f / (2.0f * PI.toFloat() * 80.0f)
        val alpha = rc / (rc + dt)

        val shortBuf = ByteBuffer.wrap(pcmBytes).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
        val sampleCount = shortBuf.remaining()
        if (sampleCount == 0) return pcmBytes
        val samples = ShortArray(sampleCount)
        shortBuf.get(samples)

        // First pass: 80 Hz high-pass filter & RMS calculation
        val filtered = FloatArray(sampleCount)
        var sumSq = 0.0
        for (i in 0 until sampleCount) {
            val ch = i % safeChannels
            val x = samples[i].toFloat()
            val y = if (ch == 0) {
                val out = alpha * (state.prevOutL + x - state.prevInL)
                state.prevInL = x
                state.prevOutL = out
                out
            } else {
                val out = alpha * (state.prevOutR + x - state.prevInR)
                state.prevInR = x
                state.prevOutR = out
                out
            }
            filtered[i] = y
            val norm = y.toDouble() / 32768.0
            sumSq += norm * norm
        }

        val rms = sqrt(sumSq / sampleCount)
        val chunkDb = if (rms <= 1e-6) -90.0 else 20.0 * log10(rms)
        val targetGate = if (chunkDb >= thresholdDb) 1.0f else floorGain
        val smoothCoeff = if (targetGate > state.gateGain) 0.35f else 0.12f
        state.gateGain = state.gateGain + (targetGate - state.gateGain) * smoothCoeff

        val outBytes = ByteArray(pcmBytes.size)
        val outBuf = ByteBuffer.wrap(outBytes).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
        for (i in 0 until sampleCount) {
            outBuf.put(LoudnessNormalizer.softLimit(filtered[i] * state.gateGain))
        }
        return outBytes
    }

    /**
     * Linearly resamples 16-bit little-endian interleaved PCM between input and output sample rates.
     */
    fun resample16BitPcm(
        pcmBytes: ByteArray,
        channels: Int,
        inRate: Int,
        outRate: Int
    ): ByteArray {
        val safeChannels = channels.coerceIn(1, 2)
        if (inRate == outRate || inRate <= 0 || outRate <= 0 || pcmBytes.size < safeChannels * 2) {
            return pcmBytes
        }

        val bytesPerFrame = safeChannels * 2
        val inFrames = pcmBytes.size / bytesPerFrame
        if (inFrames <= 1) return pcmBytes

        val inBuf = ByteBuffer.wrap(pcmBytes).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
        val inSamples = ShortArray(inFrames * safeChannels)
        inBuf.get(inSamples)

        val outFrames = ((inFrames.toLong() * outRate.toLong()) / inRate.toLong()).toInt().coerceAtLeast(1)
        val outBytes = ByteArray(outFrames * bytesPerFrame)
        val outBuf = ByteBuffer.wrap(outBytes).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()

        val ratio = inRate.toDouble() / outRate.toDouble()
        for (outIdx in 0 until outFrames) {
            val srcPos = outIdx * ratio
            val idx0 = floor(srcPos).toInt().coerceIn(0, inFrames - 1)
            val idx1 = min(idx0 + 1, inFrames - 1)
            val frac = (srcPos - idx0).toFloat()

            for (ch in 0 until safeChannels) {
                val s0 = inSamples[idx0 * safeChannels + ch].toFloat()
                val s1 = inSamples[idx1 * safeChannels + ch].toFloat()
                val interpolated = s0 + (s1 - s0) * frac
                outBuf.put(
                    interpolated
                        .coerceIn(Short.MIN_VALUE.toFloat(), Short.MAX_VALUE.toFloat())
                        .toInt()
                        .toShort()
                )
            }
        }
        return outBytes
    }

    /**
     * Scans decoded PCM RMS levels across [trimStartMs, trimEndMs] to locate leading & trailing
     * silence and return tightened [startMs, endMs] bounds. Falls back to input bounds if needed.
     */
    fun findSilenceBounds(
        context: Context,
        uri: Uri,
        selectedTrackIndex: Int,
        trimStartMs: Long,
        trimEndMs: Long,
        silenceDb: Double = -42.0
    ): Pair<Long, Long> {
        val fallbackEnd = trimEndMs.coerceAtLeast(trimStartMs)
        val extractor = MediaExtractor()
        val pfd = try {
            context.contentResolver.openFileDescriptor(uri, "r")
        } catch (_: Exception) {
            null
        } ?: return trimStartMs to fallbackEnd

        var decoder: MediaCodec? = null
        try {
            extractor.setDataSource(pfd.fileDescriptor)
            var audioTrackIndex = -1
            var inputFormat: MediaFormat? = null
            var audioRelativeIdx = 0

            for (i in 0 until extractor.trackCount) {
                val f = extractor.getTrackFormat(i)
                val mime = f.getString(MediaFormat.KEY_MIME) ?: ""
                if (mime.startsWith("audio/")) {
                    if (audioTrackIndex == -1 || audioRelativeIdx == selectedTrackIndex) {
                        audioTrackIndex = i
                        inputFormat = f
                        if (audioRelativeIdx == selectedTrackIndex) break
                    }
                    audioRelativeIdx++
                }
            }
            if (audioTrackIndex == -1 || inputFormat == null) return trimStartMs to fallbackEnd

            val totalDurationMs = if (inputFormat.containsKey(MediaFormat.KEY_DURATION)) {
                (inputFormat.getLong(MediaFormat.KEY_DURATION) / 1000L).coerceAtLeast(0L)
            } else {
                fallbackEnd
            }

            val boundStartMs = trimStartMs.coerceIn(0L, totalDurationMs)
            val boundEndMs = if (trimEndMs > boundStartMs) trimEndMs.coerceAtMost(totalDurationMs) else totalDurationMs
            if (boundEndMs - boundStartMs < 600L) return boundStartMs to boundEndMs

            val startUs = boundStartMs * 1000L
            val endUs = boundEndMs * 1000L
            extractor.selectTrack(audioTrackIndex)
            if (startUs > 0L) {
                extractor.seekTo(startUs, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
            }

            val mime = inputFormat.getString(MediaFormat.KEY_MIME) ?: return boundStartMs to boundEndMs
            var sampleRate = if (inputFormat.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                inputFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE).coerceIn(8000, 192000)
            } else 44100
            var channels = if (inputFormat.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                inputFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceIn(1, 2)
            } else 2

            decoder = MediaCodec.createDecoderByType(mime).apply {
                configure(inputFormat, null, null, 0)
                start()
            }

            val info = MediaCodec.BufferInfo()
            var inputDone = false
            var outputDone = false
            var firstActiveMs: Long? = null
            var lastActiveMs: Long? = null

            var accumSq = 0.0
            var accumSamples = 0
            var windowStartMs = boundStartMs
            var windowSamples = ((sampleRate / 40) * channels).coerceAtLeast(200) // ~25ms windows

            while (!outputDone) {
                if (!inputDone) {
                    val inIdx = decoder.dequeueInputBuffer(3000L)
                    if (inIdx >= 0) {
                        val inBuf = decoder.getInputBuffer(inIdx)!!
                        inBuf.clear()
                        val size = extractor.readSampleData(inBuf, 0)
                        val timeUs = extractor.sampleTime
                        if (size < 0 || (endUs > 0L && timeUs > endUs)) {
                            decoder.queueInputBuffer(inIdx, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputDone = true
                        } else {
                            decoder.queueInputBuffer(inIdx, 0, size, timeUs, 0)
                            extractor.advance()
                        }
                    }
                }

                var outIdx = decoder.dequeueOutputBuffer(info, 3000L)
                if (outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    val fmt = decoder.outputFormat
                    if (fmt.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                        sampleRate = fmt.getInteger(MediaFormat.KEY_SAMPLE_RATE).coerceIn(8000, 192000)
                    }
                    if (fmt.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                        channels = fmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceIn(1, 2)
                    }
                    windowSamples = ((sampleRate / 40) * channels).coerceAtLeast(200)
                    outIdx = decoder.dequeueOutputBuffer(info, 0L)
                }

                while (outIdx >= 0) {
                    val outBuf = decoder.getOutputBuffer(outIdx)
                    val ptsMs = info.presentationTimeUs / 1000L
                    if (outBuf != null && info.size > 0 && ptsMs >= boundStartMs) {
                        outBuf.position(info.offset)
                        outBuf.limit(info.offset + info.size)
                        val shortBuf = outBuf.order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
                        if (accumSamples == 0) {
                            windowStartMs = ptsMs
                        }
                        while (shortBuf.hasRemaining()) {
                            val norm = shortBuf.get().toDouble() / 32768.0
                            accumSq += norm * norm
                            accumSamples++
                            if (accumSamples >= windowSamples) {
                                val rms = sqrt(accumSq / accumSamples)
                                val db = if (rms <= 1e-6) -90.0 else 20.0 * log10(rms)
                                val winEndMs = windowStartMs + ((accumSamples * 1000L) / (sampleRate * channels).coerceAtLeast(1))
                                if (db >= silenceDb) {
                                    if (firstActiveMs == null) firstActiveMs = windowStartMs
                                    lastActiveMs = winEndMs
                                }
                                accumSq = 0.0
                                accumSamples = 0
                                windowStartMs = winEndMs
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

            val startActive = firstActiveMs ?: return boundStartMs to boundEndMs
            val endActive = lastActiveMs ?: return boundStartMs to boundEndMs
            val paddedStart = (startActive - 60L).coerceIn(boundStartMs, boundEndMs)
            val paddedEnd = (endActive + 120L).coerceIn(paddedStart, boundEndMs)
            return if (paddedEnd - paddedStart >= 300L) {
                paddedStart to paddedEnd
            } else {
                boundStartMs to boundEndMs
            }
        } catch (_: Exception) {
            return trimStartMs to fallbackEnd
        } finally {
            try { decoder?.stop() } catch (_: Exception) {}
            try { decoder?.release() } catch (_: Exception) {}
            try { extractor.release() } catch (_: Exception) {}
            try { pfd.close() } catch (_: Exception) {}
        }
    }
}
