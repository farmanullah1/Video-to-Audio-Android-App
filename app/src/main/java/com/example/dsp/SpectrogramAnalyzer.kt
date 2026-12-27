package com.example.dsp

import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Compact time-frequency spectrogram matrix normalized to `[0f..1f]`.
 * `columns[timeIndex][freqBandIndex]` ordered from low frequency (0) to high frequency.
 */
data class SpectrogramData(
    val columns: List<FloatArray>,
    val frequencyBands: Int,
    val sampleRateHz: Int,
    val durationMs: Long,
    val peakFrequencyHz: Int
)

/**
 * Pure-Kotlin radix-2 FFT spectrogram analyzer with bounded memory allocation.
 */
object SpectrogramAnalyzer {

    private const val FFT_SIZE = 512
    private const val DEFAULT_BANDS = 28
    private const val DEFAULT_COLUMNS = 64
    private const val MAX_SCAN_DURATION_MS = 120_000L
    private const val MAX_SAMPLES = 220_000

    fun computeFromSamples(
        samples: ShortArray,
        sampleRateHz: Int,
        targetColumns: Int = DEFAULT_COLUMNS,
        frequencyBands: Int = DEFAULT_BANDS
    ): SpectrogramData {
        if (samples.size < FFT_SIZE || sampleRateHz <= 0) {
            return SpectrogramData(
                columns = emptyList(),
                frequencyBands = frequencyBands,
                sampleRateHz = sampleRateHz.coerceAtLeast(1),
                durationMs = if (sampleRateHz > 0) (samples.size * 1000L) / sampleRateHz else 0L,
                peakFrequencyHz = 0
            )
        }

        val cols = targetColumns.coerceIn(8, 128)
        val bands = frequencyBands.coerceIn(8, 64)
        val maxStart = (samples.size - FFT_SIZE).coerceAtLeast(0)
        val hop = if (cols > 1) maxStart.toFloat() / (cols - 1).toFloat() else 0f

        val hann = FloatArray(FFT_SIZE) { i ->
            (0.5 - 0.5 * cos(2.0 * PI * i / (FFT_SIZE - 1))).toFloat()
        }
        val real = DoubleArray(FFT_SIZE)
        val imag = DoubleArray(FFT_SIZE)
        val halfBins = FFT_SIZE / 2

        val rawDbColumns = ArrayList<FloatArray>(cols)
        val bandEnergyAccum = DoubleArray(halfBins)
        var maxDb = -90f
        var minDb = 0f

        for (c in 0 until cols) {
            val start = (c * hop).toInt().coerceIn(0, maxStart)
            for (i in 0 until FFT_SIZE) {
                real[i] = (samples[start + i] / 32768.0) * hann[i]
                imag[i] = 0.0
            }
            fftRadix2(real, imag)

            val colDb = FloatArray(bands)
            for (b in 0 until bands) {
                // Logarithmic bin grouping gives better musical frequency resolution
                val t0 = b.toDouble() / bands
                val t1 = (b + 1).toDouble() / bands
                val binStart = (1.0 * Math.pow(halfBins.toDouble(), t0)).toInt().coerceIn(1, halfBins - 1)
                val binEnd = (1.0 * Math.pow(halfBins.toDouble(), t1)).toInt().coerceIn(binStart + 1, halfBins)
                var magSum = 0.0
                var count = 0
                for (k in binStart until binEnd) {
                    val mag = sqrt(real[k] * real[k] + imag[k] * imag[k]) / (FFT_SIZE / 2.0)
                    bandEnergyAccum[k] += mag
                    if (mag > magSum) magSum = mag
                    count++
                }
                val db = if (magSum <= 1e-6) -80f else (20.0 * log10(magSum)).toFloat().coerceIn(-80f, 0f)
                colDb[b] = db
                if (db > maxDb) maxDb = db
                if (db < minDb) minDb = db
            }
            rawDbColumns.add(colDb)
        }

        val floorDb = (maxDb - 60f).coerceAtLeast(-80f)
        val range = (maxDb - floorDb).coerceAtLeast(12f)
        val normalized = rawDbColumns.map { col ->
            FloatArray(bands) { b -> ((col[b] - floorDb) / range).coerceIn(0f, 1f) }
        }

        var peakBin = 1
        var peakMag = -1.0
        for (k in 1 until halfBins) {
            if (bandEnergyAccum[k] > peakMag) {
                peakMag = bandEnergyAccum[k]
                peakBin = k
            }
        }
        val peakFreqHz = ((peakBin.toDouble() * sampleRateHz) / FFT_SIZE).toInt()
        val durationMs = (samples.size * 1000L) / sampleRateHz

        return SpectrogramData(
            columns = normalized,
            frequencyBands = bands,
            sampleRateHz = sampleRateHz,
            durationMs = durationMs,
            peakFrequencyHz = peakFreqHz
        )
    }

    suspend fun scanFile(
        file: File,
        targetColumns: Int = DEFAULT_COLUMNS,
        frequencyBands: Int = DEFAULT_BANDS
    ): Result<SpectrogramData> = withContext(Dispatchers.IO) {
        runCatching {
            require(file.exists() && file.length() > 0L) { "Audio file not found." }
            val extractor = MediaExtractor()
            var codec: MediaCodec? = null
            try {
                extractor.setDataSource(file.absolutePath)
                var audioTrackIndex = -1
                var format: MediaFormat? = null
                for (i in 0 until extractor.trackCount) {
                    val tf = extractor.getTrackFormat(i)
                    val mime = tf.getString(MediaFormat.KEY_MIME).orEmpty()
                    if (mime.startsWith("audio/")) {
                        audioTrackIndex = i
                        format = tf
                        break
                    }
                }
                require(audioTrackIndex >= 0 && format != null) { "No audio track found." }
                extractor.selectTrack(audioTrackIndex)
                val mime = format.getString(MediaFormat.KEY_MIME)!!
                val sampleRate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE).coerceAtLeast(8000)
                val channels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceAtLeast(1)

                codec = MediaCodec.createDecoderByType(mime)
                codec.configure(format, null, null, 0)
                codec.start()

                val collected = ShortArray(MAX_SAMPLES)
                var collectedCount = 0
                val info = MediaCodec.BufferInfo()
                var inputDone = false
                var outputDone = false
                var strideCounter = 0
                val approxStride = ((sampleRate * 60) / MAX_SAMPLES).coerceAtLeast(1)

                while (!outputDone && collectedCount < MAX_SAMPLES) {
                    if (!inputDone) {
                        val inIdx = codec.dequeueInputBuffer(5000L)
                        if (inIdx >= 0) {
                            val inBuf = codec.getInputBuffer(inIdx)
                            if (inBuf == null) {
                                codec.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                inputDone = true
                            } else {
                                val read = extractor.readSampleData(inBuf, 0)
                                val ptsUs = extractor.sampleTime
                                if (read < 0 || ptsUs > MAX_SCAN_DURATION_MS * 1000L) {
                                    codec.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                    inputDone = true
                                } else {
                                    codec.queueInputBuffer(inIdx, 0, read, ptsUs, 0)
                                    extractor.advance()
                                }
                            }
                        }
                    }

                    val outIdx = codec.dequeueOutputBuffer(info, 5000L)
                    if (outIdx >= 0) {
                        val outBuf = codec.getOutputBuffer(outIdx)
                        if (outBuf != null && info.size > 0) {
                            outBuf.position(info.offset)
                            outBuf.limit(info.offset + info.size)
                            val sb = outBuf.order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
                            while (sb.hasRemaining() && collectedCount < MAX_SAMPLES) {
                                var monoSum = 0
                                var chRead = 0
                                while (chRead < channels && sb.hasRemaining()) {
                                    monoSum += sb.get().toInt()
                                    chRead++
                                }
                                if (chRead > 0 && strideCounter % approxStride == 0) {
                                    collected[collectedCount++] = (monoSum / chRead).coerceIn(-32768, 32767).toShort()
                                }
                                strideCounter++
                            }
                        }
                        codec.releaseOutputBuffer(outIdx, false)
                        if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                            outputDone = true
                        }
                    }
                }

                val effectiveRate = (sampleRate / approxStride).coerceAtLeast(1000)
                val trimmed = if (collectedCount < collected.size) collected.copyOf(collectedCount) else collected
                computeFromSamples(trimmed, effectiveRate, targetColumns, frequencyBands)
            } finally {
                runCatching { codec?.stop() }
                runCatching { codec?.release() }
                runCatching { extractor.release() }
            }
        }
    }

    /**
     * In-place iterative Cooley-Tukey radix-2 FFT. Array length must be a power of 2.
     */
    internal fun fftRadix2(real: DoubleArray, imag: DoubleArray) {
        val n = real.size
        var j = 0
        for (i in 1 until n) {
            var bit = n shr 1
            while ((j and bit) != 0) {
                j = j xor bit
                bit = bit shr 1
            }
            j = j xor bit
            if (i < j) {
                val tr = real[i]; real[i] = real[j]; real[j] = tr
                val ti = imag[i]; imag[i] = imag[j]; imag[j] = ti
            }
        }
        var len = 2
        while (len <= n) {
            val angle = -2.0 * PI / len
            val wLenR = cos(angle)
            val wLenI = sin(angle)
            var i = 0
            while (i < n) {
                var wR = 1.0
                var wI = 0.0
                val half = len shr 1
                for (k in 0 until half) {
                    val uR = real[i + k]
                    val uI = imag[i + k]
                    val vR = real[i + k + half] * wR - imag[i + k + half] * wI
                    val vI = real[i + k + half] * wI + imag[i + k + half] * wR
                    real[i + k] = uR + vR
                    imag[i + k] = uI + vI
                    real[i + k + half] = uR - vR
                    imag[i + k + half] = uI - vI
                    val nextWR = wR * wLenR - wI * wLenI
                    wI = wR * wLenI + wI * wLenR
                    wR = nextWR
                }
                i += len
            }
            len = len shl 1
        }
    }
}
