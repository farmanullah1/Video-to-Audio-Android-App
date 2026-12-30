package com.example.dsp

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import com.example.domain.AmbientSoundscape
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random

/**
 * Pure procedural PCM synthesis helper (shared by live AudioTrack playback and unit tests).
 */
object ProceduralSynthMath {
    const val SAMPLE_RATE = 22_050

    fun fillAmbientBuffer(
        buffer: ShortArray,
        soundscape: AmbientSoundscape,
        gain: Float,
        brownState: FloatArray,
        rng: Random = Random.Default
    ) {
        val safeGain = gain.coerceIn(0f, 1f)
        if (soundscape == AmbientSoundscape.OFF || safeGain <= 0.001f) {
            buffer.fill(0)
            return
        }
        var last = if (brownState.isNotEmpty()) brownState[0] else 0f
        var fanPhase = if (brownState.size > 1) brownState[1] else 0f

        for (i in buffer.indices) {
            val white = rng.nextFloat() * 2f - 1f
            val sample = when (soundscape) {
                AmbientSoundscape.OFF -> 0f
                AmbientSoundscape.BROWN_NOISE -> {
                    last = ((last + 0.032f * white) / 1.032f).coerceIn(-1f, 1f)
                    last * 0.9f
                }
                AmbientSoundscape.RAIN -> {
                    last = ((last + 0.14f * white) / 1.14f).coerceIn(-1f, 1f)
                    val drop = if (rng.nextInt(900) == 0) (rng.nextFloat() * 0.35f) else 0f
                    (last * 0.48f + white * 0.09f + drop).coerceIn(-1f, 1f)
                }
                AmbientSoundscape.VINYL_CRACKLE -> {
                    last = ((last + 0.04f * white) / 1.04f).coerceIn(-1f, 1f)
                    val pop = if (rng.nextInt(1400) == 0) (white * 0.85f) else if (rng.nextInt(420) == 0) (white * 0.22f) else 0f
                    (last * 0.16f + pop).coerceIn(-1f, 1f)
                }
                AmbientSoundscape.STUDIO_FAN -> {
                    last = ((last + 0.055f * white) / 1.055f).coerceIn(-1f, 1f)
                    fanPhase = (fanPhase + (58.0 / SAMPLE_RATE).toFloat()) % 1f
                    val hum = sin(fanPhase * 2.0 * PI).toFloat() * 0.06f
                    (last * 0.55f + hum).coerceIn(-1f, 1f)
                }
            }
            buffer[i] = (sample * safeGain * 14_000f).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
        }
        if (brownState.isNotEmpty()) brownState[0] = last
        if (brownState.size > 1) brownState[1] = fanPhase
    }

    fun fillSineToneBuffer(
        buffer: ShortArray,
        frequencyHz: Double,
        sampleRate: Int,
        phaseRef: DoubleArray,
        gain: Float = 0.28f
    ) {
        val inc = (2.0 * PI * frequencyHz.coerceIn(40.0, 4000.0)) / sampleRate.toDouble()
        var phase = if (phaseRef.isNotEmpty()) phaseRef[0] else 0.0
        val amp = (gain.coerceIn(0f, 0.7f) * Short.MAX_VALUE).toDouble()
        for (i in buffer.indices) {
            buffer[i] = (sin(phase) * amp).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
            phase += inc
            if (phase >= 2.0 * PI) phase -= 2.0 * PI
        }
        if (phaseRef.isNotEmpty()) phaseRef[0] = phase
    }
}

/**
 * Lightweight on-device procedural AudioTrack player for ambient focus soundscapes.
 */
object AmbientSoundscapePlayer {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var playJob: Job? = null
    @Volatile
    private var currentSoundscape: AmbientSoundscape = AmbientSoundscape.OFF
    @Volatile
    private var currentGain: Float = 0.35f

    fun update(soundscape: AmbientSoundscape, gain: Float) {
        currentSoundscape = soundscape
        currentGain = gain.coerceIn(0f, 1f)
        if (soundscape == AmbientSoundscape.OFF || currentGain <= 0.001f) {
            stop()
            return
        }
        if (playJob?.isActive == true) return
        playJob = scope.launch {
            val sr = ProceduralSynthMath.SAMPLE_RATE
            val minBuf = AudioTrack.getMinBufferSize(sr, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT)
                .coerceAtLeast(2048)
            val track = runCatching {
                AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                            .build()
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setSampleRate(sr)
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build()
                    )
                    .setBufferSizeInBytes(minBuf * 2)
                    .setTransferMode(AudioTrack.MODE_STREAM)
                    .build()
            }.getOrNull() ?: return@launch

            val pcm = ShortArray(minBuf / 2)
            val state = FloatArray(2)
            try {
                track.play()
                while (isActive && currentSoundscape != AmbientSoundscape.OFF) {
                    ProceduralSynthMath.fillAmbientBuffer(pcm, currentSoundscape, currentGain, state)
                    track.write(pcm, 0, pcm.size)
                }
            } catch (_: Throwable) {
                // Safe release on audio routing interruption
            } finally {
                runCatching { track.stop() }
                runCatching { track.release() }
            }
        }
    }

    fun stop() {
        currentSoundscape = AmbientSoundscape.OFF
        playJob?.cancel()
        playJob = null
    }
}

/**
 * Click-free chromatic sine reference tone player for musicians.
 */
object ReferenceTonePlayer {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var toneJob: Job? = null
    @Volatile
    private var activeFreqHz: Double = 440.0
    @Volatile
    private var isActiveTone: Boolean = false

    fun startOrUpdate(frequencyHz: Double) {
        activeFreqHz = frequencyHz.coerceIn(40.0, 4000.0)
        isActiveTone = true
        if (toneJob?.isActive == true) return
        toneJob = scope.launch {
            val sr = 44_100
            val minBuf = AudioTrack.getMinBufferSize(sr, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT)
                .coerceAtLeast(2048)
            val track = runCatching {
                AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                            .build()
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setSampleRate(sr)
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build()
                    )
                    .setBufferSizeInBytes(minBuf * 2)
                    .setTransferMode(AudioTrack.MODE_STREAM)
                    .build()
            }.getOrNull() ?: return@launch

            val pcm = ShortArray(1024)
            val phase = DoubleArray(1)
            try {
                track.play()
                while (isActive && isActiveTone) {
                    ProceduralSynthMath.fillSineToneBuffer(pcm, activeFreqHz, sr, phase)
                    track.write(pcm, 0, pcm.size)
                }
            } catch (_: Throwable) {
                // Safe teardown on hardware audio interruption
            } finally {
                runCatching { track.stop() }
                runCatching { track.release() }
            }
        }
    }

    fun stop() {
        isActiveTone = false
        toneJob?.cancel()
        toneJob = null
    }
}
