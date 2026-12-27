package com.example.dsp

import android.content.Context
import com.example.domain.OutputFormat
import com.example.extractor.WavWriter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.coroutines.coroutineContext
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

enum class MixLaneRole(val label: String) {
    VOICE("Voice"),
    MUSIC("Music Bed"),
    SFX("SFX / Accent")
}

data class MixLane(
    val id: String,
    val title: String,
    val filePath: String,
    val durationMs: Long,
    val role: MixLaneRole = MixLaneRole.MUSIC,
    val volumeDb: Float = 0f,
    val pan: Float = 0f, // -1f Left .. 0f Center .. +1f Right
    val offsetMs: Long = 0L,
    val loop: Boolean = false,
    val muted: Boolean = false,
    val solo: Boolean = false,
    val duckAgainstVoice: Boolean = false
) {
    val clampedVolumeDb: Float get() = volumeDb.coerceIn(-36f, 12f)
    val clampedPan: Float get() = pan.coerceIn(-1f, 1f)
    val clampedOffsetMs: Long get() = offsetMs.coerceIn(0L, 3_600_000L)
}

data class MultiTrackMixSpec(
    val lanes: List<MixLane>,
    val outFile: File,
    val outputFormat: OutputFormat = OutputFormat.M4A,
    val duckDepthDb: Float = -12f,
    val duckThreshold: Float = 0.04f,
    val masterGainDb: Float = 0f
)

/**
 * Pure-Kotlin gain/pan/mute/solo math for the 4-lane multi-track mixer, independently JVM-testable.
 */
object MultiTrackMixMath {

    fun activeLanes(lanes: List<MixLane>): List<MixLane> {
        val anySolo = lanes.any { it.solo && !it.muted }
        return lanes.filter { lane ->
            if (lane.muted) false
            else if (anySolo) lane.solo
            else true
        }
    }

    /** Equal-power stereo pan law (-3 dB at center). */
    fun panGains(pan: Float): Pair<Float, Float> {
        val norm = ((pan.coerceIn(-1f, 1f) + 1f) * 0.5f) * (Math.PI.toFloat() * 0.5f)
        return cos(norm) to sin(norm)
    }

    fun dbToLinear(db: Float): Float = 10f.pow(db.coerceIn(-48f, 18f) / 20f)

    fun estimateTotalDurationMs(lanes: List<MixLane>): Long {
        val active = activeLanes(lanes)
        if (active.isEmpty()) return 0L
        val nonLoopingMax = active.filter { !it.loop }.maxOfOrNull { it.clampedOffsetMs + it.durationMs.coerceAtLeast(0L) }
        if (nonLoopingMax != null && nonLoopingMax > 0L) return nonLoopingMax
        return active.maxOfOrNull { it.clampedOffsetMs + it.durationMs.coerceAtLeast(0L) } ?: 0L
    }

    fun mixSampleFrame(
        laneSamples: List<Triple<Float, Float, MixLane>>, // (left, right, lane)
        voiceEnergy: Float,
        duckDepthDb: Float,
        duckThreshold: Float,
        masterLinear: Float
    ): Pair<Float, Float> {
        var sumL = 0f
        var sumR = 0f
        val duckFactor = if (voiceEnergy >= duckThreshold) dbToLinear(duckDepthDb.coerceIn(-30f, 0f)) else 1f
        for ((l, r, lane) in laneSamples) {
            val vol = dbToLinear(lane.clampedVolumeDb)
            val (pL, pR) = panGains(lane.clampedPan)
            val d = if (lane.duckAgainstVoice && lane.role != MixLaneRole.VOICE) duckFactor else 1f
            sumL += l * vol * pL * d
            sumR += r * vol * pR * d
        }
        return (sumL * masterLinear).coerceIn(-1f, 1f) to (sumR * masterLinear).coerceIn(-1f, 1f)
    }
}

object MultiTrackMixEngine {
    private const val TARGET_SAMPLE_RATE = 44100
    private const val TARGET_CHANNELS = 2
    private const val MAX_LANES = 4
    private const val BLOCK_FRAMES = 4096

    suspend fun renderMix(
        context: Context,
        spec: MultiTrackMixSpec,
        onProgress: (Float, String) -> Unit
    ): Result<VoiceoverDuckingResult> = withContext(Dispatchers.IO) {
        val workDir = File(context.cacheDir, "mtmix_${System.currentTimeMillis()}").apply { mkdirs() }
        val pcmFiles = mutableListOf<File>()
        val rafs = mutableListOf<RandomAccessFile>()
        val mixPcm = File(workDir, "mix_out.pcm")

        try {
            val active = MultiTrackMixMath.activeLanes(spec.lanes).take(MAX_LANES)
            if (active.isEmpty()) error("Enable or unmute at least one lane before bouncing.")

            val decoded = mutableListOf<Triple<MixLane, File, Long>>()
            active.forEachIndexed { idx, lane ->
                coroutineContext.ensureActive()
                val f = File(lane.filePath)
                if (!f.exists()) error("Lane \"${lane.title}\" audio file is missing.")
                val pcmOut = File(workDir, "lane_$idx.pcm")
                pcmFiles.add(pcmOut)
                val pct = 0.05f + (idx.toFloat() / active.size) * 0.40f
                onProgress(pct, "Decoding ${lane.title} (${idx + 1}/${active.size})...")
                val frames = VoiceoverDuckingEngine.decodeToStereo44kPcm(f, pcmOut)
                if (frames > 0L) {
                    decoded.add(Triple(lane, pcmOut, frames))
                }
            }
            if (decoded.isEmpty()) error("No decodable audio frames across selected lanes.")

            val maxNonLoopFrames = decoded
                .filter { !it.first.loop }
                .maxOfOrNull { (it.first.clampedOffsetMs * TARGET_SAMPLE_RATE / 1000L) + it.third }
            val totalFrames = (maxNonLoopFrames ?: decoded.maxOf {
                (it.first.clampedOffsetMs * TARGET_SAMPLE_RATE / 1000L) + it.third
            }).coerceAtLeast(TARGET_SAMPLE_RATE.toLong() / 10L)

            val laneHandles = decoded.map { (lane, file, frames) ->
                val raf = RandomAccessFile(file, "r")
                rafs.add(raf)
                val offsetFrames = (lane.clampedOffsetMs * TARGET_SAMPLE_RATE) / 1000L
                val (pL, pR) = MultiTrackMixMath.panGains(lane.clampedPan)
                val vol = MultiTrackMixMath.dbToLinear(lane.clampedVolumeDb)
                LaneReader(lane, raf, frames, offsetFrames, vol * pL, vol * pR)
            }

            onProgress(0.48f, "Mixing ${laneHandles.size} lanes...")
            val masterLin = MultiTrackMixMath.dbToLinear(spec.masterGainDb)
            val duckLin = MultiTrackMixMath.dbToLinear(spec.duckDepthDb.coerceIn(-30f, 0f))
            val attack = exp(-1f / (0.015f * TARGET_SAMPLE_RATE))
            val release = exp(-1f / (0.280f * TARGET_SAMPLE_RATE))
            var voiceEnv = 0f
            var currentDuck = 1f

            val outBlock = ByteArray(BLOCK_FRAMES * TARGET_CHANNELS * 2)
            val outShort = ByteBuffer.wrap(outBlock).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
            val laneBuffers = Array(laneHandles.size) { ShortArray(BLOCK_FRAMES * TARGET_CHANNELS) }
            val rawByteBuf = ByteArray(BLOCK_FRAMES * TARGET_CHANNELS * 2)

            BufferedOutputStream(FileOutputStream(mixPcm), 64 * 1024).use { bos ->
                var frameCursor = 0L
                while (frameCursor < totalFrames) {
                    coroutineContext.ensureActive()
                    val count = minOf(BLOCK_FRAMES.toLong(), totalFrames - frameCursor).toInt()
                    laneHandles.forEachIndexed { idx, reader ->
                        reader.readBlock(frameCursor, count, laneBuffers[idx], rawByteBuf)
                    }
                    outShort.clear()
                    for (i in 0 until count) {
                        var voicePeak = 0f
                        for (idx in laneHandles.indices) {
                            val r = laneHandles[idx]
                            if (r.lane.role == MixLaneRole.VOICE) {
                                val sL = abs(laneBuffers[idx][i * 2] / 32768f) * r.gainL
                                val sR = abs(laneBuffers[idx][i * 2 + 1] / 32768f) * r.gainR
                                val p = maxOf(sL, sR)
                                if (p > voicePeak) voicePeak = p
                            }
                        }
                        val vCoeff = if (voicePeak > voiceEnv) attack else release
                        voiceEnv = vCoeff * voiceEnv + (1f - vCoeff) * voicePeak
                        val targetDuck = if (voiceEnv >= spec.duckThreshold) duckLin else 1f
                        val dCoeff = if (targetDuck < currentDuck) attack else release
                        currentDuck = dCoeff * currentDuck + (1f - dCoeff) * targetDuck

                        var mixL = 0f
                        var mixR = 0f
                        for (idx in laneHandles.indices) {
                            val r = laneHandles[idx]
                            val d = if (r.lane.duckAgainstVoice && r.lane.role != MixLaneRole.VOICE) currentDuck else 1f
                            mixL += (laneBuffers[idx][i * 2] / 32768f) * r.gainL * d
                            mixR += (laneBuffers[idx][i * 2 + 1] / 32768f) * r.gainR * d
                        }
                        outShort.put(LoudnessNormalizer.softLimit(mixL * masterLin * 32767f))
                        outShort.put(LoudnessNormalizer.softLimit(mixR * masterLin * 32767f))
                    }
                    bos.write(outBlock, 0, count * TARGET_CHANNELS * 2)
                    frameCursor += count
                    onProgress(0.48f + (frameCursor.toFloat() / totalFrames) * 0.28f, "Mixing ${laneHandles.size} lanes...")
                }
            }

            val waveform = computeWaveform(mixPcm)
            val durationMs = ((totalFrames * 1000L) / TARGET_SAMPLE_RATE).coerceAtLeast(100L)
            onProgress(0.78f, "Encoding bounced mix...")

            val finalExt: String
            val finalMime: String
            val finalBitrate: Int
            if (spec.outputFormat == OutputFormat.WAV) {
                FileOutputStream(spec.outFile).use { fos ->
                    fos.write(ByteArray(44))
                    FileInputStream(mixPcm).use { it.copyTo(fos) }
                }
                WavWriter.writeWavHeader(spec.outFile, TARGET_SAMPLE_RATE, TARGET_CHANNELS, mixPcm.length())
                finalExt = "wav"
                finalMime = "audio/wav"
                finalBitrate = 1411
            } else {
                finalExt = "m4a"
                finalMime = "audio/mp4"
                finalBitrate = 192
                VoiceoverDuckingEngine.encodeStereoPcmToAacM4a(mixPcm, spec.outFile, finalBitrate * 1000) { frac ->
                    onProgress(0.78f + frac * 0.20f, "Encoding bounced mix...")
                }
            }
            onProgress(1f, "Mix ready")
            Result.success(
                VoiceoverDuckingResult(
                    file = spec.outFile,
                    formatExt = finalExt,
                    mimeType = finalMime,
                    sampleRateHz = TARGET_SAMPLE_RATE,
                    channels = TARGET_CHANNELS,
                    bitrateKbps = finalBitrate,
                    durationMs = durationMs,
                    waveformPoints = waveform
                )
            )
        } catch (e: Exception) {
            runCatching { spec.outFile.delete() }
            Result.failure(e)
        } finally {
            rafs.forEach { runCatching { it.close() } }
            runCatching { workDir.deleteRecursively() }
        }
    }

    private class LaneReader(
        val lane: MixLane,
        private val raf: RandomAccessFile,
        private val totalFrames: Long,
        private val offsetFrames: Long,
        val gainL: Float,
        val gainR: Float
    ) {
        fun readBlock(globalStartFrame: Long, count: Int, out: ShortArray, byteTmp: ByteArray) {
            out.fill(0, 0, count * TARGET_CHANNELS)
            if (totalFrames <= 0L) return
            var outPos = 0
            var remaining = count
            var cursor = globalStartFrame

            while (remaining > 0) {
                if (cursor < offsetFrames) {
                    val skip = minOf(remaining.toLong(), offsetFrames - cursor).toInt()
                    outPos += skip
                    cursor += skip
                    remaining -= skip
                    continue
                }
                val relFrame = cursor - offsetFrames
                val srcFrame = if (lane.loop) relFrame % totalFrames else relFrame
                if (srcFrame >= totalFrames) break
                val canRead = minOf(remaining.toLong(), totalFrames - srcFrame).toInt()
                val byteCount = canRead * TARGET_CHANNELS * 2
                raf.seek(srcFrame * TARGET_CHANNELS * 2L)
                var totalRead = 0
                while (totalRead < byteCount) {
                    val r = raf.read(byteTmp, totalRead, byteCount - totalRead)
                    if (r <= 0) break
                    totalRead += r
                }
                val sb = ByteBuffer.wrap(byteTmp, 0, totalRead).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
                sb.get(out, outPos * TARGET_CHANNELS, totalRead / 2)
                outPos += canRead
                cursor += canRead
                remaining -= canRead
                if (!lane.loop && srcFrame + canRead >= totalFrames) break
            }
        }
    }

    private fun computeWaveform(pcmFile: File, points: Int = 80): String {
        if (!pcmFile.exists() || pcmFile.length() < 4L) return List(points) { "0.25" }.joinToString(",")
        val totalSamples = (pcmFile.length() / 2L).coerceAtLeast(1L)
        val bucket = (totalSamples / points).coerceAtLeast(1L)
        val out = FloatArray(points)
        var maxAmp = 0.01f
        val buf = ByteArray(16384)
        BufferedInputStream(FileInputStream(pcmFile), 32 * 1024).use { bis ->
            var sampleIdx = 0L
            while (true) {
                val read = bis.read(buf)
                if (read <= 0) break
                val sb = ByteBuffer.wrap(buf, 0, read).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
                while (sb.hasRemaining()) {
                    val amp = abs(sb.get() / 32768f)
                    val bi = (sampleIdx / bucket).toInt().coerceIn(0, points - 1)
                    if (amp > out[bi]) out[bi] = amp
                    if (amp > maxAmp) maxAmp = amp
                    sampleIdx++
                }
            }
        }
        return out.joinToString(",") { v -> "%.2f".format((v / maxAmp).coerceIn(0.05f, 1f)) }
    }
}
