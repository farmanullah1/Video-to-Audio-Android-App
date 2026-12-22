package com.example.dsp

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.audiofx.Visualizer
import androidx.core.content.ContextCompat
import kotlin.math.hypot
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.sin

/**
 * Hybrid real-time frequency visualizer feed:
 * Uses Android's hardware [Visualizer] FFT when RECORD_AUDIO permission is granted,
 * and gracefully derives responsive multi-band energy levels from the track's real
 * waveform envelope otherwise without requesting extra permissions during playback.
 */
class PlaybackSpectrumFeed {

    private val lock = Any()
    private var visualizer: Visualizer? = null
    @Volatile
    private var isReleased: Boolean = false
    @Volatile
    var isLiveFftActive: Boolean = false
        private set
    @Volatile
    private var calibration: FftCalibration = FftCalibration()
    @Volatile
    private var lastSmoothedBands: List<Float>? = null

    fun updateCalibration(next: FftCalibration) {
        calibration = next.clamped()
    }

    fun attach(
        context: Context,
        audioSessionId: Int,
        bandCount: Int = DEFAULT_BAND_COUNT,
        onBands: (List<Float>) -> Unit
    ) {
        synchronized(lock) {
            releaseInternal()
            if (audioSessionId <= 0) return
            val hasPermission = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.RECORD_AUDIO
            ) == PackageManager.PERMISSION_GRANTED
            if (!hasPermission) return

            isReleased = false
            runCatching {
                val range = Visualizer.getCaptureSizeRange()
                val captureSize = if (range.size >= 2) {
                    minOf(512, range[1]).coerceAtLeast(range[0])
                } else {
                    256
                }
                val viz = Visualizer(audioSessionId).apply {
                    this.captureSize = captureSize
                    setDataCaptureListener(
                        object : Visualizer.OnDataCaptureListener {
                            override fun onWaveFormDataCapture(
                                visualizer: Visualizer?,
                                waveform: ByteArray?,
                                samplingRate: Int
                            ) = Unit

                            override fun onFftDataCapture(
                                visualizer: Visualizer?,
                                fft: ByteArray?,
                                samplingRate: Int
                            ) {
                                if (isReleased || fft == null || fft.size < 4) return
                                isLiveFftActive = true
                                val raw = fftBytesToBands(fft, bandCount)
                                val calibrated = calibration.apply(raw, lastSmoothedBands)
                                lastSmoothedBands = calibrated
                                onBands(calibrated)
                            }
                        },
                        (Visualizer.getMaxCaptureRate() / 2).coerceIn(4000, 20000),
                        false,
                        true
                    )
                    enabled = true
                }
                visualizer = viz
            }.onFailure {
                isLiveFftActive = false
                releaseInternal()
            }
        }
    }

    fun release() {
        synchronized(lock) {
            releaseInternal()
        }
    }

    private fun releaseInternal() {
        isReleased = true
        isLiveFftActive = false
        lastSmoothedBands = null
        val viz = visualizer
        visualizer = null
        if (viz != null) {
            runCatching { viz.setDataCaptureListener(null, 0, false, false) }
            runCatching { viz.enabled = false }
            runCatching { viz.release() }
        }
    }

    companion object {
        const val DEFAULT_BAND_COUNT = 28

        internal fun fftBytesToBands(fft: ByteArray, bandCount: Int = DEFAULT_BAND_COUNT): List<Float> {
            val numBins = fft.size / 2
            if (numBins <= 1 || bandCount <= 0) return List(bandCount.coerceAtLeast(1)) { 0.08f }

            val result = ArrayList<Float>(bandCount)
            for (b in 0 until bandCount) {
                val frac0 = (b.toDouble() / bandCount.toDouble()).pow(1.45)
                val frac1 = ((b + 1).toDouble() / bandCount.toDouble()).pow(1.45)
                val startBin = (1 + (frac0 * (numBins - 2)).toInt()).coerceIn(1, numBins - 1)
                val endBin = (1 + (frac1 * (numBins - 2)).toInt()).coerceIn(startBin, numBins - 1)

                var peakMag = 0.0
                for (k in startBin..endBin) {
                    val rfk = fft[2 * k].toDouble()
                    val ifk = if (2 * k + 1 < fft.size) fft[2 * k + 1].toDouble() else 0.0
                    val mag = hypot(rfk, ifk)
                    if (mag > peakMag) peakMag = mag
                }
                // Log compress FFT magnitude into [0.06f, 1.0f]
                val db = if (peakMag <= 0.5) 0.0 else log10(1.0 + peakMag) / 2.2
                result.add(db.toFloat().coerceIn(0.06f, 1.0f))
            }
            return result
        }

        fun sampleWaveformBands(
            waveform: List<Float>,
            progress: Float,
            isPlaying: Boolean,
            phaseRad: Double,
            bandCount: Int = DEFAULT_BAND_COUNT,
            calibration: FftCalibration = FftCalibration(),
            prevBands: List<Float>? = null
        ): List<Float> {
            if (!isPlaying) return List(bandCount) { 0.06f }
            val safeProgress = progress.coerceIn(0f, 1f)
            val centerEnv = if (waveform.isNotEmpty()) {
                val idx = (safeProgress * (waveform.size - 1)).toInt().coerceIn(0, waveform.lastIndex)
                val prev = waveform[(idx - 1).coerceAtLeast(0)]
                val cur = waveform[idx]
                val next = waveform[(idx + 1).coerceAtMost(waveform.lastIndex)]
                ((prev * 0.25f) + (cur * 0.50f) + (next * 0.25f)).coerceIn(0.12f, 1.0f)
            } else {
                0.55f
            }

            val raw = List(bandCount) { i ->
                val normIdx = i.toDouble() / bandCount.coerceAtLeast(1).toDouble()
                val contour = 1.0 - (normIdx * 0.32)
                val w1 = (sin(phaseRad + normIdx * 5.2) + 1.0) * 0.5
                val w2 = (sin(phaseRad * 1.65 - normIdx * 3.7) + 1.0) * 0.5
                val harmonic = (w1 * 0.58 + w2 * 0.42).toFloat()
                (centerEnv * contour.toFloat() * (0.45f + harmonic * 0.65f)).coerceIn(0.08f, 0.98f)
            }
            return calibration.apply(raw, prevBands)
        }
    }
}
