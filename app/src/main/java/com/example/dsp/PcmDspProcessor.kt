package com.example.dsp

import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

object PcmDspProcessor {

    private val EQ_CENTER_FREQUENCIES = floatArrayOf(60f, 230f, 910f, 3600f, 14000f)

    private class BiquadStage(
        private val b0: Double,
        private val b1: Double,
        private val b2: Double,
        private val a1: Double,
        private val a2: Double
    ) {
        private var x1L = 0.0
        private var x2L = 0.0
        private var y1L = 0.0
        private var y2L = 0.0
        private var x1R = 0.0
        private var x2R = 0.0
        private var y1R = 0.0
        private var y2R = 0.0

        fun processSample(x: Double, channel: Int): Double {
            return if (channel == 0) {
                val y = b0 * x + b1 * x1L + b2 * x2L - a1 * y1L - a2 * y2L
                x2L = x1L
                x1L = x
                y2L = y1L
                y1L = y
                y
            } else {
                val y = b0 * x + b1 * x1R + b2 * x2R - a1 * y1R - a2 * y2R
                x2R = x1R
                x1R = x
                y2R = y1R
                y1R = y
                y
            }
        }
    }

    /**
     * Pure-Kotlin 5-band RBJ parametric EQ (peaking/low-shelf/high-shelf) + bass boost & vocal stages.
     */
    class BiquadEqFilterChain(
        sampleRate: Int,
        bandLevelsDb: List<Int>,
        bassBoostStrength: Int = 0,
        vocalEnhancer: Boolean = false,
        qFactors: List<Float> = emptyList(),
        filterTypes: List<EqFilterType> = emptyList()
    ) {
        private val stages: List<BiquadStage>

        init {
            val fs = sampleRate.coerceIn(8000, 192000).toDouble()
            val built = mutableListOf<BiquadStage>()
            val bassBonusDb0 = (bassBoostStrength.coerceIn(0, 1000) / 1000.0) * 6.0
            val bassBonusDb1 = (bassBoostStrength.coerceIn(0, 1000) / 1000.0) * 3.0

            EQ_CENTER_FREQUENCIES.forEachIndexed { idx, freq ->
                var db = bandLevelsDb.getOrElse(idx) { 0 }.toDouble().coerceIn(-12.0, 12.0)
                if (idx == 0) db = (db + bassBonusDb0).coerceIn(-12.0, 15.0)
                if (idx == 1) db = (db + bassBonusDb1).coerceIn(-12.0, 15.0)
                if (vocalEnhancer && idx == 0) db = (db - 2.0).coerceIn(-12.0, 12.0)
                if (vocalEnhancer && idx == 3) db = (db + 3.0).coerceIn(-12.0, 15.0)
                if (abs(db) >= 0.25 && freq.toDouble() < fs * 0.45) {
                    val q = qFactors.getOrElse(idx) { EqualizerState.DEFAULT_Q_FACTOR }
                        .coerceIn(EqualizerState.MIN_Q_FACTOR, EqualizerState.MAX_Q_FACTOR)
                        .toDouble()
                    val fType = filterTypes.getOrElse(idx) { EqFilterType.PEAKING }
                    val stage = when (fType) {
                        EqFilterType.PEAKING -> createPeakingBiquad(fs, freq.toDouble(), q, db)
                        EqFilterType.LOW_SHELF -> createLowShelfBiquad(fs, freq.toDouble(), q, db)
                        EqFilterType.HIGH_SHELF -> createHighShelfBiquad(fs, freq.toDouble(), q, db)
                    }
                    built.add(stage)
                }
            }
            if (vocalEnhancer && 2800.0 < fs * 0.45) {
                built.add(createPeakingBiquad(fs, 2800.0, q = 1.2, gainDb = 2.5))
            }
            stages = built
        }

        val isActive: Boolean get() = stages.isNotEmpty()

        fun processInPlace(pcmBytes: ByteArray, channels: Int): ByteArray {
            if (!isActive || pcmBytes.size < 2) return pcmBytes
            val chCount = channels.coerceIn(1, 2)
            val shortBuf = ByteBuffer.wrap(pcmBytes).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
            val count = shortBuf.remaining()
            if (count == 0) return pcmBytes
            val samples = ShortArray(count)
            shortBuf.get(samples)

            val outBuf = ByteBuffer.wrap(pcmBytes).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
            for (i in 0 until count) {
                val ch = i % chCount
                var v = samples[i].toDouble()
                for (stage in stages) {
                    v = stage.processSample(v, ch)
                }
                outBuf.put(LoudnessNormalizer.softLimit(v.toFloat()))
            }
            return pcmBytes
        }

        private fun createPeakingBiquad(fs: Double, f0: Double, q: Double, gainDb: Double): BiquadStage {
            val a = 10.0.pow(gainDb / 40.0)
            val w0 = 2.0 * PI * f0 / fs
            val cosW0 = cos(w0)
            val alpha = sin(w0) / (2.0 * q)

            val b0 = 1.0 + alpha * a
            val b1 = -2.0 * cosW0
            val b2 = 1.0 - alpha * a
            val a0 = 1.0 + alpha / a
            val a1 = -2.0 * cosW0
            val a2 = 1.0 - alpha / a

            return BiquadStage(b0 / a0, b1 / a0, b2 / a0, a1 / a0, a2 / a0)
        }

        private fun createLowShelfBiquad(fs: Double, f0: Double, q: Double, gainDb: Double): BiquadStage {
            val a = 10.0.pow(gainDb / 40.0)
            val w0 = 2.0 * PI * f0 / fs
            val cosW0 = cos(w0)
            val sinW0 = sin(w0)
            val slope = q.coerceIn(0.4, 2.5)
            val alpha = sinW0 / 2.0 * kotlin.math.sqrt((a + 1.0 / a) * (1.0 / slope - 1.0) + 2.0).let {
                if (it.isFinite()) it else sinW0 / (2.0 * 0.707)
            }
            val twoSqrtAAlpha = 2.0 * kotlin.math.sqrt(a) * alpha

            val b0 = a * ((a + 1.0) - (a - 1.0) * cosW0 + twoSqrtAAlpha)
            val b1 = 2.0 * a * ((a - 1.0) - (a + 1.0) * cosW0)
            val b2 = a * ((a + 1.0) - (a - 1.0) * cosW0 - twoSqrtAAlpha)
            val a0 = (a + 1.0) + (a - 1.0) * cosW0 + twoSqrtAAlpha
            val a1 = -2.0 * ((a - 1.0) + (a + 1.0) * cosW0)
            val a2 = (a + 1.0) + (a - 1.0) * cosW0 - twoSqrtAAlpha

            return BiquadStage(b0 / a0, b1 / a0, b2 / a0, a1 / a0, a2 / a0)
        }

        private fun createHighShelfBiquad(fs: Double, f0: Double, q: Double, gainDb: Double): BiquadStage {
            val a = 10.0.pow(gainDb / 40.0)
            val w0 = 2.0 * PI * f0 / fs
            val cosW0 = cos(w0)
            val sinW0 = sin(w0)
            val slope = q.coerceIn(0.4, 2.5)
            val alpha = sinW0 / 2.0 * kotlin.math.sqrt((a + 1.0 / a) * (1.0 / slope - 1.0) + 2.0).let {
                if (it.isFinite()) it else sinW0 / (2.0 * 0.707)
            }
            val twoSqrtAAlpha = 2.0 * kotlin.math.sqrt(a) * alpha

            val b0 = a * ((a + 1.0) + (a - 1.0) * cosW0 + twoSqrtAAlpha)
            val b1 = -2.0 * a * ((a - 1.0) + (a + 1.0) * cosW0)
            val b2 = a * ((a + 1.0) + (a - 1.0) * cosW0 - twoSqrtAAlpha)
            val a0 = (a + 1.0) - (a - 1.0) * cosW0 + twoSqrtAAlpha
            val a1 = 2.0 * ((a - 1.0) - (a + 1.0) * cosW0)
            val a2 = (a + 1.0) - (a - 1.0) * cosW0 - twoSqrtAAlpha

            return BiquadStage(b0 / a0, b1 / a0, b2 / a0, a1 / a0, a2 / a0)
        }
    }

    /**
     * Stateful Hann overlap-add time-stretcher so speed changes preserve pitch cleanly.
     */
    class TimeStretchState(
        sampleRate: Int,
        private val channels: Int,
        private val speedFactor: Float
    ) {
        private val winFrames = ((sampleRate * 0.030f).toInt()).coerceIn(256, 2048).let { it - (it % 2) }
        private val halfWin = winFrames / 2
        private val hann = FloatArray(winFrames) { idx ->
            (0.5 * (1.0 - cos(2.0 * PI * idx / (winFrames - 1).coerceAtLeast(1)))).toFloat()
        }
        private val safeCh = channels.coerceIn(1, 2)
        private val inputQueue = ArrayList<Short>(winFrames * safeCh * 2)
        private val prevTail = FloatArray(halfWin * safeCh)
        private var hasPrevTail = false

        fun process(pcmBytes: ByteArray): ByteArray {
            if (abs(speedFactor - 1.0f) < 0.01f || pcmBytes.size < safeCh * 2) return pcmBytes
            val shortBuf = ByteBuffer.wrap(pcmBytes).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
            while (shortBuf.hasRemaining()) {
                inputQueue.add(shortBuf.get())
            }

            val analysisHop = (halfWin * speedFactor).toInt().coerceAtLeast(16)
            val neededShorts = winFrames * safeCh
            val hopShorts = analysisHop * safeCh
            val outShorts = ArrayList<Short>()

            var readPos = 0
            while (readPos + neededShorts <= inputQueue.size) {
                for (f in 0 until halfWin) {
                    val w0 = hann[f]
                    val w1 = hann[f + halfWin]
                    for (ch in 0 until safeCh) {
                        val sNow = inputQueue[readPos + f * safeCh + ch].toFloat() * w0
                        val mixed = if (hasPrevTail) {
                            prevTail[f * safeCh + ch] + sNow
                        } else {
                            inputQueue[readPos + f * safeCh + ch].toFloat()
                        }
                        outShorts.add(LoudnessNormalizer.softLimit(mixed))
                        prevTail[f * safeCh + ch] = inputQueue[readPos + (f + halfWin) * safeCh + ch].toFloat() * w1
                    }
                }
                hasPrevTail = true
                readPos += hopShorts
            }

            if (readPos > 0) {
                inputQueue.subList(0, readPos).clear()
            }

            if (outShorts.isEmpty()) return ByteArray(0)
            val outBytes = ByteArray(outShorts.size * 2)
            val outBuf = ByteBuffer.wrap(outBytes).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
            for (s in outShorts) outBuf.put(s)
            return outBytes
        }

        fun flush(): ByteArray {
            if (inputQueue.isEmpty()) return ByteArray(0)
            val outBytes = ByteArray(inputQueue.size * 2)
            val outBuf = ByteBuffer.wrap(outBytes).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
            for (s in inputQueue) outBuf.put(s)
            inputQueue.clear()
            return outBytes
        }
    }

    /**
     * Applies pitch shifting via sample-rate scaling followed by pitch-preserving time stretch
     * so target speed = [speedFactor] and target pitch = [pitchFactor].
     */
    fun processSpeedAndPitch(
        pcmBytes: ByteArray,
        sampleRate: Int,
        channels: Int,
        speedFactor: Float,
        pitchFactor: Float,
        timeStretchState: TimeStretchState?
    ): ByteArray {
        if (pcmBytes.isEmpty()) return pcmBytes
        var working = pcmBytes
        if (abs(pitchFactor - 1.0f) >= 0.01f) {
            val virtualOutRate = (sampleRate.toFloat() / pitchFactor.coerceIn(0.5f, 2.0f)).toInt().coerceIn(4000, 192000)
            working = resample16BitPcm(
                pcmBytes = working,
                channels = channels,
                inRate = sampleRate,
                outRate = virtualOutRate
            )
        }
        return if (timeStretchState != null) {
            timeStretchState.process(working)
        } else {
            working
        }
    }

    class SoftKneeCompressorState(
        var envelope: Float = 0f
    )

    /**
     * Soft-knee RMS dynamic range compressor (-18 dBFS threshold, 3.5:1 ratio, auto makeup).
     */
    fun applyDynamicCompressor(
        pcmBytes: ByteArray,
        sampleRate: Int,
        channels: Int,
        state: SoftKneeCompressorState,
        thresholdDb: Float = -18f,
        ratio: Float = 3.5f,
        kneeDb: Float = 6f,
        makeupGainDb: Float = 3.5f
    ): ByteArray {
        if (pcmBytes.size < 2 || sampleRate <= 0) return pcmBytes
        val safeCh = channels.coerceIn(1, 2)
        val shortBuf = ByteBuffer.wrap(pcmBytes).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
        val count = shortBuf.remaining()
        if (count == 0) return pcmBytes
        val samples = ShortArray(count)
        shortBuf.get(samples)

        val attackCoeff = kotlin.math.exp(-1.0 / (0.010 * sampleRate)).toFloat()
        val releaseCoeff = kotlin.math.exp(-1.0 / (0.120 * sampleRate)).toFloat()
        val makeupLinear = 10.0.pow(makeupGainDb / 20.0).toFloat()
        val halfKnee = kneeDb / 2f

        val outBytes = ByteArray(pcmBytes.size)
        val outBuf = ByteBuffer.wrap(outBytes).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()

        var i = 0
        while (i < count) {
            val framePeak = if (safeCh == 2 && i + 1 < count) {
                maxOf(abs(samples[i].toFloat()), abs(samples[i + 1].toFloat())) / 32768f
            } else {
                abs(samples[i].toFloat()) / 32768f
            }
            val coeff = if (framePeak > state.envelope) attackCoeff else releaseCoeff
            state.envelope = coeff * state.envelope + (1f - coeff) * framePeak

            val envDb = if (state.envelope <= 1e-6f) -100f else (20f * log10(state.envelope.toDouble()).toFloat())
            val over = envDb - thresholdDb
            val targetDb = when {
                over <= -halfKnee -> envDb
                over >= halfKnee -> thresholdDb + over / ratio
                else -> {
                    val x = over + halfKnee
                    envDb + ((1f / ratio) - 1f) * (x * x) / (2f * kneeDb)
                }
            }
            val gainDb = (targetDb - envDb)
            val linearGain = 10.0.pow(gainDb / 20.0).toFloat() * makeupLinear

            for (c in 0 until safeCh) {
                if (i + c < count) {
                    outBuf.put(LoudnessNormalizer.softLimit(samples[i + c].toFloat() * linearGain))
                }
            }
            i += safeCh
        }
        return outBytes
    }

    class VocalRemoverState(
        var lowL: Float = 0f,
        var lowR: Float = 0f
    )

    /**
     * Stereo mid/side center vocal attenuation while preserving low-end bass (< 180 Hz).
     */
    fun applyStereoVocalRemover(
        pcmBytes: ByteArray,
        sampleRate: Int,
        channels: Int,
        state: VocalRemoverState,
        strength: Float = 0.92f
    ): ByteArray {
        if (channels != 2 || pcmBytes.size < 4 || sampleRate <= 0) return pcmBytes
        val dt = 1f / sampleRate.toFloat()
        val rc = 1f / (2f * PI.toFloat() * 180f)
        val alpha = dt / (rc + dt)
        val safeStrength = strength.coerceIn(0f, 1f)

        val shortBuf = ByteBuffer.wrap(pcmBytes).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
        val count = shortBuf.remaining()
        if (count < 2) return pcmBytes
        val samples = ShortArray(count)
        shortBuf.get(samples)

        val outBytes = ByteArray(pcmBytes.size)
        val outBuf = ByteBuffer.wrap(outBytes).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()

        var i = 0
        while (i + 1 < count) {
            val l = samples[i].toFloat()
            val r = samples[i + 1].toFloat()
            state.lowL += alpha * (l - state.lowL)
            state.lowR += alpha * (r - state.lowR)

            val highL = l - state.lowL
            val highR = r - state.lowR
            val centerHigh = 0.5f * (highL + highR)

            val outL = state.lowL + (highL - safeStrength * centerHigh)
            val outR = state.lowR + (highR - safeStrength * centerHigh)
            outBuf.put(LoudnessNormalizer.softLimit(outL))
            outBuf.put(LoudnessNormalizer.softLimit(outR))
            i += 2
        }
        if (i < count) {
            outBuf.put(samples[i])
        }
        return outBytes
    }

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
                inputFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceIn(1, 8)
            } else 2

            decoder = MediaCodec.createDecoderByType(mime).apply {
                configure(inputFormat, null, null, 0)
                start()
            }

            val info = MediaCodec.BufferInfo()
            var inputDone = false
            var outputDone = false
            var postEosSpins = 0
            var firstActiveMs: Long? = null
            var lastActiveMs: Long? = null

            var accumSq = 0.0
            var accumSamples = 0
            var windowStartMs = boundStartMs
            var windowSamples = ((sampleRate / 40) * channels).coerceAtLeast(200) // ~25ms windows

            while (!outputDone && postEosSpins < 300) {
                if (!inputDone) {
                    val inIdx = decoder.dequeueInputBuffer(3000L)
                    if (inIdx >= 0) {
                        val inBuf = decoder.getInputBuffer(inIdx)
                        if (inBuf == null) {
                            decoder.queueInputBuffer(inIdx, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputDone = true
                        } else {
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
                }

                var outIdx = decoder.dequeueOutputBuffer(info, 3000L)
                if (inputDone && outIdx == MediaCodec.INFO_TRY_AGAIN_LATER) {
                    postEosSpins++
                }
                if (outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    val fmt = decoder.outputFormat
                    if (fmt.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                        sampleRate = fmt.getInteger(MediaFormat.KEY_SAMPLE_RATE).coerceIn(8000, 192000)
                    }
                    if (fmt.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                        channels = fmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceIn(1, 8)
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
