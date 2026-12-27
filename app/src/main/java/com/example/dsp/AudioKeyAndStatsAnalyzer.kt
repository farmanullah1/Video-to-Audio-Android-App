package com.example.dsp

import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.log10
import kotlin.math.log2
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

data class KeyEstimate(
    val root: String,
    val mode: String,
    val confidence: Float
) {
    val label: String get() = "$root $mode"
}

data class SilenceRegion(
    val startMs: Long,
    val endMs: Long
)

data class FullAudioAnalysis(
    val bpm: BpmEstimate,
    val key: KeyEstimate,
    val silencePercent: Float,
    val dynamicRangeDb: Float,
    val peakDbfs: Float,
    val rmsDbfs: Float,
    val stereoMetrics: StereoMetrics? = null
)

/**
 * Pure-Kotlin musical key estimator (Krumhansl-Schmuckler chromagram correlation),
 * silence-percentage/dynamic-range stats, and waveform silent-region finder.
 */
object AudioKeyAndStatsAnalyzer {

    private val PITCH_NAMES = arrayOf("C", "C#", "D", "Eb", "E", "F", "F#", "G", "Ab", "A", "Bb", "B")

    // Krumhansl-Kessler major and minor key profiles
    private val MAJOR_PROFILE = doubleArrayOf(6.35, 2.23, 3.48, 2.33, 4.38, 4.09, 2.52, 5.19, 2.39, 3.66, 2.29, 2.88)
    private val MINOR_PROFILE = doubleArrayOf(6.33, 2.68, 3.52, 5.38, 2.60, 3.53, 2.54, 4.75, 3.98, 2.69, 3.34, 3.17)

    fun estimateKeyFromSamples(samples: ShortArray, sampleRateHz: Int): KeyEstimate {
        if (samples.size < 2048 || sampleRateHz <= 0) {
            return KeyEstimate("C", "Major", 0f)
        }
        val fftSize = 2048
        val chroma = DoubleArray(12)
        val hop = (samples.size / 12).coerceAtLeast(fftSize)
        val real = DoubleArray(fftSize)
        val imag = DoubleArray(fftSize)
        var frames = 0
        var offset = 0
        while (offset + fftSize <= samples.size && frames < 16) {
            for (i in 0 until fftSize) {
                val w = 0.5 * (1.0 - cos(2.0 * PI * i / (fftSize - 1)))
                real[i] = (samples[offset + i] / 32768.0) * w
                imag[i] = 0.0
            }
            fftInPlace(real, imag)
            for (bin in 1 until fftSize / 2) {
                val freq = bin.toDouble() * sampleRateHz / fftSize
                if (freq < 65.0 || freq > 2200.0) continue
                val mag = sqrt(real[bin] * real[bin] + imag[bin] * imag[bin])
                val midi = 69.0 + 12.0 * log2(freq / 440.0)
                val pc = ((midi.roundToInt() % 12) + 12) % 12
                chroma[pc] += mag * mag
            }
            frames++
            offset += hop
        }

        val totalEnergy = chroma.sum()
        if (totalEnergy <= 1e-9) return KeyEstimate("C", "Major", 0f)
        for (i in 0 until 12) chroma[i] /= totalEnergy

        var bestRoot = 0
        var bestMode = "Major"
        var bestCorr = -2.0
        var secondCorr = -2.0
        for (shift in 0 until 12) {
            val rotatedMajor = DoubleArray(12) { i -> MAJOR_PROFILE[(i - shift + 12) % 12] }
            val rotatedMinor = DoubleArray(12) { i -> MINOR_PROFILE[(i - shift + 12) % 12] }
            val cMaj = pearson(chroma, rotatedMajor)
            val cMin = pearson(chroma, rotatedMinor)
            if (cMaj > bestCorr) {
                secondCorr = bestCorr
                bestCorr = cMaj
                bestRoot = shift
                bestMode = "Major"
            } else if (cMaj > secondCorr) {
                secondCorr = cMaj
            }
            if (cMin > bestCorr) {
                secondCorr = bestCorr
                bestCorr = cMin
                bestRoot = shift
                bestMode = "Minor"
            } else if (cMin > secondCorr) {
                secondCorr = cMin
            }
        }
        val confidence = ((bestCorr - secondCorr).coerceAtLeast(0.0) * 3.0 + (bestCorr.coerceAtLeast(0.0) * 0.45))
            .toFloat()
            .coerceIn(0f, 1f)
        return KeyEstimate(PITCH_NAMES[bestRoot], bestMode, confidence)
    }

    /**
     * Given a base key root (e.g. "A") and a pitch factor (0.5..2.0), returns semitone offset and target root.
     */
    fun shiftedKeyLabel(root: String, mode: String, pitchFactor: Float): Pair<Int, String> {
        val safePitch = pitchFactor.coerceIn(0.5f, 2.0f)
        val semitones = (12.0 * log2(safePitch.toDouble())).roundToInt()
        val idx = PITCH_NAMES.indexOf(root).takeIf { it >= 0 } ?: 0
        val targetIdx = ((idx + semitones) % 12 + 12) % 12
        return semitones to "${PITCH_NAMES[targetIdx]} $mode"
    }

    fun analyzeSamples(samples: ShortArray, sampleRateHz: Int): FullAudioAnalysis {
        if (samples.isEmpty()) {
            return FullAudioAnalysis(
                bpm = BpmEstimate(120, 0f, "Unknown"),
                key = KeyEstimate("C", "Major", 0f),
                silencePercent = 100f,
                dynamicRangeDb = 0f,
                peakDbfs = -60f,
                rmsDbfs = -60f
            )
        }
        var sumSq = 0.0
        var maxAbs = 0
        var silentCount = 0
        val silenceThreshold = 327 // ~ -40 dBFS
        for (s in samples) {
            val a = abs(s.toInt())
            if (a > maxAbs) maxAbs = a
            if (a <= silenceThreshold) silentCount++
            val norm = s / 32768.0
            sumSq += norm * norm
        }
        val rms = sqrt(sumSq / samples.size).coerceAtLeast(1e-6)
        val peak = (maxAbs / 32768.0).coerceAtLeast(1e-6)
        val rmsDb = (20.0 * log10(rms)).toFloat().coerceIn(-60f, 0f)
        val peakDb = (20.0 * log10(peak)).toFloat().coerceIn(-60f, 0f)
        val dynamicRange = (peakDb - rmsDb).coerceIn(0f, 40f)
        val silencePct = (silentCount * 100f / samples.size).coerceIn(0f, 100f)

        return FullAudioAnalysis(
            bpm = AudioInsightsMath.estimateBpmFromSamples(samples, sampleRateHz),
            key = estimateKeyFromSamples(samples, sampleRateHz),
            silencePercent = silencePct,
            dynamicRangeDb = dynamicRange,
            peakDbfs = peakDb,
            rmsDbfs = rmsDb
        )
    }

    /**
     * Quick waveform-only silent region detection for instant trimmer jump chips.
     */
    fun findSilentRegionsFromWaveform(
        waveform: List<Float>,
        durationMs: Long,
        threshold: Float = 0.06f,
        minBins: Int = 2
    ): List<SilenceRegion> {
        if (waveform.isEmpty() || durationMs <= 0L) return emptyList()
        val regions = mutableListOf<SilenceRegion>()
        var runStart = -1
        for (i in waveform.indices) {
            if (waveform[i] <= threshold) {
                if (runStart < 0) runStart = i
            } else if (runStart >= 0) {
                if (i - runStart >= minBins) {
                    val s = (runStart.toLong() * durationMs) / waveform.size
                    val e = (i.toLong() * durationMs) / waveform.size
                    regions.add(SilenceRegion(s, e))
                }
                runStart = -1
            }
        }
        if (runStart >= 0 && waveform.size - runStart >= minBins) {
            val s = (runStart.toLong() * durationMs) / waveform.size
            regions.add(SilenceRegion(s, durationMs))
        }
        return regions.take(8)
    }

    fun waveformSilencePercent(waveform: List<Float>, threshold: Float = 0.06f): Float {
        if (waveform.isEmpty()) return 0f
        return waveform.count { it <= threshold } * 100f / waveform.size
    }

    suspend fun scanFile(file: File, maxSamples: Int = 240_000): Result<FullAudioAnalysis> =
        withContext(Dispatchers.IO) {
            runCatching {
                require(file.exists()) { "Audio file not found." }
                val extractor = MediaExtractor()
                var codec: MediaCodec? = null
                try {
                    extractor.setDataSource(file.absolutePath)
                    var trackIdx = -1
                    var format: MediaFormat? = null
                    for (i in 0 until extractor.trackCount) {
                        val f = extractor.getTrackFormat(i)
                        val mime = f.getString(MediaFormat.KEY_MIME).orEmpty()
                        if (mime.startsWith("audio/")) {
                            trackIdx = i
                            format = f
                            break
                        }
                    }
                    require(trackIdx >= 0 && format != null) { "No audio track found." }
                    extractor.selectTrack(trackIdx)
                    val sampleRate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE).coerceAtLeast(8000)
                    val channels = if (format.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                        format.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceAtLeast(1)
                    } else 1
                    val mime = format.getString(MediaFormat.KEY_MIME)!!
                    codec = MediaCodec.createDecoderByType(mime).apply {
                        configure(format, null, null, 0)
                        start()
                    }
                    val bufferInfo = MediaCodec.BufferInfo()
                    val collected = ShortArray(maxSamples)
                    val stereoCap = if (channels >= 2) 64_000 else 0
                    val stereoCollected = if (stereoCap > 0) ShortArray(stereoCap) else null
                    var stereoWritten = 0
                    var written = 0
                    var inputDone = false
                    var outputDone = false
                    while (!outputDone && written < maxSamples) {
                        if (!inputDone) {
                            val inIdx = codec.dequeueInputBuffer(10_000L)
                            if (inIdx >= 0) {
                                val inBuf = codec.getInputBuffer(inIdx)!!
                                val read = extractor.readSampleData(inBuf, 0)
                                if (read < 0) {
                                    codec.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                    inputDone = true
                                } else {
                                    codec.queueInputBuffer(inIdx, 0, read, extractor.sampleTime, 0)
                                    extractor.advance()
                                }
                            }
                        }
                        val outIdx = codec.dequeueOutputBuffer(bufferInfo, 10_000L)
                        if (outIdx >= 0) {
                            val outBuf = codec.getOutputBuffer(outIdx)
                            if (outBuf != null && bufferInfo.size > 0) {
                                outBuf.position(bufferInfo.offset)
                                outBuf.limit(bufferInfo.offset + bufferInfo.size)
                                val sb = outBuf.order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
                                while (sb.remaining() >= channels && written < maxSamples) {
                                    var sum = 0
                                    val first = sb.get().toInt()
                                    sum += first
                                    var second = first
                                    for (ch in 1 until channels) {
                                        val s = sb.get().toInt()
                                        if (ch == 1) second = s
                                        sum += s
                                    }
                                    if (stereoCollected != null && stereoWritten + 1 < stereoCap) {
                                        stereoCollected[stereoWritten++] = first.toShort()
                                        stereoCollected[stereoWritten++] = second.toShort()
                                    }
                                    collected[written++] = (sum / channels).toShort()
                                }
                            }
                            codec.releaseOutputBuffer(outIdx, false)
                            if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) outputDone = true
                        } else if (outIdx == MediaCodec.INFO_TRY_AGAIN_LATER && inputDone) {
                            break
                        }
                    }
                    val trimmed = if (written == maxSamples) collected else collected.copyOf(written)
                    val stereoMetrics = if (stereoCollected != null && stereoWritten >= 2) {
                        AutoFadeAndTrimMath.computeStereoMetrics(stereoCollected.copyOf(stereoWritten), 2)
                    } else {
                        AutoFadeAndTrimMath.computeStereoMetrics(trimmed, 1)
                    }
                    analyzeSamples(trimmed, sampleRate).copy(stereoMetrics = stereoMetrics)
                } finally {
                    runCatching { codec?.stop() }
                    runCatching { codec?.release() }
                    runCatching { extractor.release() }
                }
            }
        }

    private fun pearson(a: DoubleArray, b: DoubleArray): Double {
        val meanA = a.average()
        val meanB = b.average()
        var num = 0.0
        var denA = 0.0
        var denB = 0.0
        for (i in a.indices) {
            val da = a[i] - meanA
            val db = b[i] - meanB
            num += da * db
            denA += da * da
            denB += db * db
        }
        val den = sqrt(denA * denB)
        return if (den > 1e-12) num / den else 0.0
    }

    private fun fftInPlace(real: DoubleArray, imag: DoubleArray) {
        val n = real.size
        var j = 0
        for (i in 1 until n) {
            var bit = n shr 1
            while (j and bit != 0) {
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
            val ang = -2.0 * PI / len
            val wLenR = cos(ang)
            val wLenI = sin(ang)
            var i = 0
            while (i < n) {
                var wr = 1.0
                var wi = 0.0
                for (k in 0 until len / 2) {
                    val ur = real[i + k]
                    val ui = imag[i + k]
                    val vr = real[i + k + len / 2] * wr - imag[i + k + len / 2] * wi
                    val vi = real[i + k + len / 2] * wi + imag[i + k + len / 2] * wr
                    real[i + k] = ur + vr
                    imag[i + k] = ui + vi
                    real[i + k + len / 2] = ur - vr
                    imag[i + k + len / 2] = ui - vi
                    val nextWr = wr * wLenR - wi * wLenI
                    wi = wr * wLenI + wi * wLenR
                    wr = nextWr
                }
                i += len
            }
            len = len shl 1
        }
    }
}
