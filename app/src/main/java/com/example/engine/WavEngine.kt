package com.example.engine

import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import com.example.domain.EngineEvent
import com.example.domain.JobSpec
import com.example.domain.MediaProbe
import com.example.domain.OutputFormat
import com.example.dsp.LoudnessNormalizer
import com.example.dsp.PcmDspProcessor
import com.example.extractor.WavWriter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.max

class WavEngine(
    private val extractorFactory: () -> MediaExtractor = { MediaExtractor() }
) : AudioEngine {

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

        val extractor = extractorFactory()
        var pfd: android.os.ParcelFileDescriptor? = null

        var decoder: MediaCodec? = null
        var fos: FileOutputStream? = null

        try {
            pfd = context.contentResolver.openFileDescriptor(probe.uri, "r")
                ?: throw IllegalStateException("Cannot access source file")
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
                throw IllegalStateException("No audio track detected in source file")
            }

            val totalDurationUs = if (inputFormat.containsKey(MediaFormat.KEY_DURATION)) {
                inputFormat.getLong(MediaFormat.KEY_DURATION)
            } else {
                (probe.durationMs ?: 0L) * 1000L
            }

            val initialStartMs = spec.trim?.startMs ?: 0L
            val initialEndMs = spec.trim?.endMs?.takeIf { it > 0L } ?: (totalDurationUs / 1000L)
            val (effectiveStartMs, effectiveEndMs) = if (spec.effects.trimSilence) {
                emit(EngineEvent.Stage("Detecting leading & trailing silence"))
                PcmDspProcessor.findSilenceBounds(
                    context = context,
                    uri = probe.uri,
                    selectedTrackIndex = spec.selectedAudioTrackIndex,
                    trimStartMs = initialStartMs,
                    trimEndMs = initialEndMs
                )
            } else {
                initialStartMs to initialEndMs
            }

            val startUs = (effectiveStartMs * 1000L).coerceIn(0L, totalDurationUs)
            val endUs = if (effectiveEndMs > effectiveStartMs) {
                (effectiveEndMs * 1000L).coerceIn(startUs, totalDurationUs)
            } else {
                totalDurationUs
            }
            val rangeUs = (endUs - startUs).coerceAtLeast(100_000L)

            extractor.selectTrack(audioTrackIndex)
            if (startUs > 0) {
                extractor.seekTo(startUs, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
            }

            val mime = inputFormat.getString(MediaFormat.KEY_MIME)
                ?: throw IllegalStateException("Missing audio MIME type")
            decoder = MediaCodec.createDecoderByType(mime)
            decoder.configure(inputFormat, null, null, 0)
            decoder.start()

            var sampleRate = if (inputFormat.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                inputFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE).coerceIn(8000, 192000)
            } else 44100
            var channels = if (inputFormat.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                inputFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceIn(1, 8)
            } else 2
            var outChannels = (spec.channels ?: channels).coerceIn(1, 2)
            var outSampleRate = (spec.sampleRateHz?.takeIf { it > 0 } ?: sampleRate).coerceIn(8000, 192000)
            val speedFactor = spec.effects.bakeSpeed.coerceIn(0.5f, 2.5f)
            val pitchFactor = spec.effects.bakePitch.coerceIn(0.5f, 2.0f)
            var totalExpectedSamples = ((rangeUs * outSampleRate * outChannels) / (1_000_000L * speedFactor)).toLong()

            fos = FileOutputStream(tempFile)
            fos.write(ByteArray(44)) // 44-byte placeholder

            emit(EngineEvent.Stage("Extracting uncompressed PCM"))

            val bufferInfo = MediaCodec.BufferInfo()
            val gainEnvelope = LoudnessNormalizer.SmoothedGainEnvelope(targetLufs = spec.effects.targetLufs)
            val noiseGateState = PcmDspProcessor.NoiseGateState()
            val compressorState = PcmDspProcessor.SoftKneeCompressorState()
            val vocalRemoverState = PcmDspProcessor.VocalRemoverState()
            var eqChain: PcmDspProcessor.BiquadEqFilterChain? = if (spec.effects.hasBakedEq()) {
                PcmDspProcessor.BiquadEqFilterChain(
                    sampleRate = outSampleRate,
                    bandLevelsDb = spec.effects.eqBands,
                    bassBoostStrength = spec.effects.bassBoostStrength,
                    vocalEnhancer = spec.effects.vocalEnhancer,
                    qFactors = spec.effects.eqQFactors,
                    filterTypes = spec.effects.eqFilterTypes,
                    humNotchPreset = spec.effects.humNotchPreset
                )
            } else null
            val clarityCfg = spec.effects.clarityDynamics
            var noiseGateProc: com.example.dsp.NoiseGateProcessor? = if (clarityCfg.noiseGate.enabled) {
                com.example.dsp.NoiseGateProcessor(outSampleRate, clarityCfg.noiseGate)
            } else null
            var deEsserProc: com.example.dsp.DeEsserProcessor? = if (clarityCfg.deEsser.enabled) {
                com.example.dsp.DeEsserProcessor(outSampleRate, clarityCfg.deEsser)
            } else null
            var vocalClarityProc: com.example.dsp.VocalClarityProcessor? = if (clarityCfg.vocalClarity.enabled) {
                com.example.dsp.VocalClarityProcessor(outSampleRate, clarityCfg.vocalClarity)
            } else null
            val timeStretchRatio = speedFactor / pitchFactor
            var timeStretchState: PcmDspProcessor.TimeStretchState? = if (kotlin.math.abs(timeStretchRatio - 1.0f) >= 0.01f) {
                PcmDspProcessor.TimeStretchState(outSampleRate, outChannels, timeStretchRatio)
            } else null
            var isEOS = false
            var inputEOS = false
            var totalPcmBytes = 0L
            var processedSamples = 0L

            val peakSamples = mutableListOf<Float>()
            var currentBlockMax = 0
            var sampleCountInBlock = 0
            var samplesPerBlock = max(1000, (outSampleRate * outChannels / 10))

            var postEosDrainSpins = 0
            while (!isEOS && postEosDrainSpins < 300) {
                currentCoroutineContext().ensureActive()
                if (!inputEOS) {
                    val inIndex = decoder.dequeueInputBuffer(10000L)
                    if (inIndex >= 0) {
                        val inBuffer = decoder.getInputBuffer(inIndex)
                        if (inBuffer == null) {
                            decoder.queueInputBuffer(inIndex, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputEOS = true
                        } else {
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
                }

                var outIndex = decoder.dequeueOutputBuffer(bufferInfo, 10000L)
                if (inputEOS && outIndex == MediaCodec.INFO_TRY_AGAIN_LATER) {
                    postEosDrainSpins++
                }
                if (outIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    val outFmt = decoder.outputFormat
                    if (outFmt.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                        sampleRate = outFmt.getInteger(MediaFormat.KEY_SAMPLE_RATE).coerceIn(8000, 192000)
                    }
                    if (outFmt.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                        channels = outFmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceIn(1, 8)
                    }
                    outChannels = (spec.channels ?: channels).coerceIn(1, 2)
                    outSampleRate = (spec.sampleRateHz?.takeIf { it > 0 } ?: sampleRate).coerceIn(8000, 192000)
                    totalExpectedSamples = ((rangeUs * outSampleRate * outChannels) / (1_000_000L * speedFactor)).toLong()
                    samplesPerBlock = max(1000, (outSampleRate * outChannels / 10))
                    if (spec.effects.hasBakedEq()) {
                        eqChain = PcmDspProcessor.BiquadEqFilterChain(
                            sampleRate = outSampleRate,
                            bandLevelsDb = spec.effects.eqBands,
                            bassBoostStrength = spec.effects.bassBoostStrength,
                            vocalEnhancer = spec.effects.vocalEnhancer,
                            qFactors = spec.effects.eqQFactors,
                            filterTypes = spec.effects.eqFilterTypes,
                            humNotchPreset = spec.effects.humNotchPreset
                        )
                    }
                    if (clarityCfg.noiseGate.enabled) {
                        noiseGateProc = com.example.dsp.NoiseGateProcessor(outSampleRate, clarityCfg.noiseGate)
                    }
                    if (clarityCfg.deEsser.enabled) {
                        deEsserProc = com.example.dsp.DeEsserProcessor(outSampleRate, clarityCfg.deEsser)
                    }
                    if (clarityCfg.vocalClarity.enabled) {
                        vocalClarityProc = com.example.dsp.VocalClarityProcessor(outSampleRate, clarityCfg.vocalClarity)
                    }
                    if (kotlin.math.abs(timeStretchRatio - 1.0f) >= 0.01f) {
                        timeStretchState = PcmDspProcessor.TimeStretchState(outSampleRate, outChannels, timeStretchRatio)
                    }
                    outIndex = decoder.dequeueOutputBuffer(bufferInfo, 0L)
                }
                while (outIndex >= 0) {
                    if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                        isEOS = true
                    }

                    val outBuffer = decoder.getOutputBuffer(outIndex)
                    val isPastStart = bufferInfo.presentationTimeUs >= startUs || startUs == 0L

                    if (outBuffer != null && bufferInfo.size > 0 && isPastStart) {
                        outBuffer.position(bufferInfo.offset)
                        outBuffer.limit(bufferInfo.offset + bufferInfo.size)

                        val rawChunk = ByteArray(bufferInfo.size)
                        outBuffer.get(rawChunk)

                        var chunk = LoudnessNormalizer.mixChannels(rawChunk, channels, outChannels)
                        if (spec.effects.noiseReduction) {
                            chunk = PcmDspProcessor.applyHighPassAndNoiseGate(
                                pcmBytes = chunk,
                                sampleRate = sampleRate,
                                channels = outChannels,
                                state = noiseGateState
                            )
                        }
                        if (outSampleRate != sampleRate) {
                            chunk = PcmDspProcessor.resample16BitPcm(
                                pcmBytes = chunk,
                                channels = outChannels,
                                inRate = sampleRate,
                                outRate = outSampleRate
                            )
                        }
                        if (spec.effects.vocalRemover) {
                            chunk = PcmDspProcessor.applyStereoVocalRemover(
                                pcmBytes = chunk,
                                sampleRate = outSampleRate,
                                channels = outChannels,
                                state = vocalRemoverState,
                                strength = spec.effects.vocalRemoverStrength
                            )
                        }
                        if (spec.effects.compressDynamics) {
                            chunk = PcmDspProcessor.applyDynamicCompressor(
                                pcmBytes = chunk,
                                sampleRate = outSampleRate,
                                channels = outChannels,
                                state = compressorState
                            )
                        }
                        if (spec.effects.hasBakedSpeedOrPitch()) {
                            chunk = PcmDspProcessor.processSpeedAndPitch(
                                pcmBytes = chunk,
                                sampleRate = outSampleRate,
                                channels = outChannels,
                                speedFactor = speedFactor,
                                pitchFactor = pitchFactor,
                                timeStretchState = timeStretchState
                            )
                        }
                        if (chunk.isNotEmpty()) {
                            eqChain?.processInPlace(chunk, outChannels)

                            val effectiveGain = if (spec.effects.normalizeLoudness) {
                                val shortBuf = ByteBuffer.wrap(chunk).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
                                val samples = ShortArray(shortBuf.limit())
                                shortBuf.get(samples)
                                gainEnvelope.nextGain(samples) * spec.effects.gainMultiplier
                            } else {
                                spec.effects.gainMultiplier
                            }

                            if (effectiveGain != 1.0f || spec.effects.fadeInMs > 0 || spec.effects.fadeOutMs > 0) {
                                applyGainAndFade(
                                    chunk = chunk,
                                    startSample = processedSamples,
                                    totalSamples = totalExpectedSamples,
                                    sampleRate = outSampleRate,
                                    channels = outChannels,
                                    gain = effectiveGain,
                                    fadeInMs = spec.effects.fadeInMs,
                                    fadeOutMs = spec.effects.fadeOutMs
                                )
                            }

                            if (noiseGateProc != null || deEsserProc != null || vocalClarityProc != null) {
                                com.example.dsp.ClarityDynamicsPipeline.processPcmInPlace(
                                    pcmBytes = chunk,
                                    channels = outChannels,
                                    gate = noiseGateProc,
                                    deEsser = deEsserProc,
                                    clarity = vocalClarityProc
                                )
                            }
                            if (spec.effects.spatialReverb.isActive) {
                                com.example.dsp.SpatialReverbDsp.processPcmInPlace(
                                    pcmBytes = chunk,
                                    channels = outChannels,
                                    sampleRateHz = outSampleRate,
                                    state = spec.effects.spatialReverb
                                )
                            }
                            if (spec.effects.gainEnvelope.hasActiveEnvelope) {
                                com.example.dsp.GainEnvelopeMath.applyInPlace(
                                    pcmBytes = chunk,
                                    channels = outChannels,
                                    startFrame = processedSamples / outChannels.coerceAtLeast(1),
                                    totalFrames = (totalExpectedSamples / outChannels.coerceAtLeast(1)).coerceAtLeast(1L),
                                    sampleRate = outSampleRate,
                                    config = spec.effects.gainEnvelope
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
                    }

                    decoder.releaseOutputBuffer(outIndex, false)
                    outIndex = decoder.dequeueOutputBuffer(bufferInfo, 0L)
                }
            }

            val tailChunk = timeStretchState?.flush() ?: ByteArray(0)
            if (tailChunk.isNotEmpty()) {
                eqChain?.processInPlace(tailChunk, outChannels)
                val effectiveGain = if (spec.effects.normalizeLoudness) {
                    val shortBuf = ByteBuffer.wrap(tailChunk).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
                    val samples = ShortArray(shortBuf.limit())
                    shortBuf.get(samples)
                    gainEnvelope.nextGain(samples) * spec.effects.gainMultiplier
                } else {
                    spec.effects.gainMultiplier
                }
                if (effectiveGain != 1.0f || spec.effects.fadeInMs > 0 || spec.effects.fadeOutMs > 0) {
                    applyGainAndFade(
                        chunk = tailChunk,
                        startSample = processedSamples,
                        totalSamples = totalExpectedSamples,
                        sampleRate = outSampleRate,
                        channels = outChannels,
                        gain = effectiveGain,
                        fadeInMs = spec.effects.fadeInMs,
                        fadeOutMs = spec.effects.fadeOutMs
                    )
                }
                fos.write(tailChunk)
                totalPcmBytes += tailChunk.size
                processedSamples += (tailChunk.size / 2)
                val tailPeaks = ByteBuffer.wrap(tailChunk).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
                while (tailPeaks.hasRemaining()) {
                    val s = abs(tailPeaks.get().toInt())
                    if (s > currentBlockMax) currentBlockMax = s
                    sampleCountInBlock++
                    if (sampleCountInBlock >= samplesPerBlock) {
                        peakSamples.add((currentBlockMax / 32768f).coerceIn(0.05f, 1.0f))
                        currentBlockMax = 0
                        sampleCountInBlock = 0
                    }
                }
            }

            fos.flush()
            fos.close()
            fos = null

            WavWriter.writeWavHeader(
                file = tempFile,
                sampleRate = outSampleRate,
                channels = outChannels,
                pcmDataLength = totalPcmBytes
            )

            emit(EngineEvent.Stage("WAV header finalized"))
            val durationMs = if (outSampleRate > 0 && outChannels > 0) {
                (totalPcmBytes * 1000L) / (outSampleRate * outChannels * 2L)
            } else {
                rangeUs / 1000L
            }

            val waveformString = normalizeWaveform(peakSamples, 64)
            emit(EngineEvent.Progress(1.0f))
            emit(EngineEvent.Finished(
                tempFile = tempFile,
                durationMs = durationMs,
                sampleRate = outSampleRate,
                channels = outChannels,
                bitrateKbps = (outSampleRate * outChannels * 16) / 1000,
                waveformPoints = waveformString
            ))
        } finally {
            try { decoder?.stop() } catch (_: Exception) {}
            try { decoder?.release() } catch (_: Exception) {}
            try { fos?.close() } catch (_: Exception) {}
            try { extractor.release() } catch (_: Exception) {}
            try { pfd?.close() } catch (_: Exception) {}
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

            val limited = LoudnessNormalizer.softLimit(s * factor)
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
