package com.example.engine

import android.content.Context
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.os.Build
import com.example.domain.EngineEvent
import com.example.domain.JobSpec
import com.example.domain.MediaProbe
import com.example.domain.OutputFormat
import com.example.dsp.LoudnessNormalizer
import com.example.dsp.PcmDspProcessor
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

class MuxedAudioEngine(
    private val extractorFactory: () -> MediaExtractor = { MediaExtractor() }
) : AudioEngine {

    override val id: String = "MuxedAudioEngine"

    override fun canHandle(spec: JobSpec, probe: MediaProbe): Boolean {
        return spec.format == OutputFormat.M4A ||
            spec.format == OutputFormat.MP3 ||
            spec.format == OutputFormat.FLAC ||
            spec.format == OutputFormat.OGG
    }

    override fun run(
        context: Context,
        spec: JobSpec,
        probe: MediaProbe,
        tempFile: File
    ): Flow<EngineEvent> = flow {
        emit(EngineEvent.Stage("Preparing audio decoder"))

        val extractor = extractorFactory()
        var pfd: android.os.ParcelFileDescriptor? = null

        var decoder: MediaCodec? = null
        var encoder: MediaCodec? = null
        var muxer: MediaMuxer? = null
        var rawOut: FileOutputStream? = null
        var muxerStarted = false
        var muxerTrack = -1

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

            var sampleRate = if (inputFormat.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                inputFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE).coerceIn(8000, 48000)
            } else 44100
            var channels = if (inputFormat.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                inputFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceIn(1, 8)
            } else 2
            var outChannels = (spec.channels ?: channels).coerceIn(1, 2)
            val requestedSampleRate = spec.sampleRateHz?.takeIf { it > 0 }?.coerceIn(8000, 48000)
            val targetBitrate = (spec.bitrateKbps ?: 192) * 1000

            val caps = CapabilityProber.probe()
            val useOggOpus = spec.format == OutputFormat.OGG &&
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
                caps.hasOpus
            val useFlacEncoder = spec.format == OutputFormat.FLAC && caps.hasFlac
            val useMp3Encoder = spec.format == OutputFormat.MP3 && caps.hasMp3
            val useRawStream = useFlacEncoder || useMp3Encoder

            fun resolveTargetRate(pcmRate: Int): Int {
                return when {
                    useOggOpus -> 48000
                    requestedSampleRate != null -> requestedSampleRate
                    else -> pcmRate.coerceIn(8000, 48000)
                }
            }

            var outSampleRate = resolveTargetRate(sampleRate)

            val inputMime = inputFormat.getString(MediaFormat.KEY_MIME)
                ?: throw IllegalStateException("Missing audio MIME type")
            decoder = MediaCodec.createDecoderByType(inputMime)
            decoder.configure(inputFormat, null, null, 0)
            decoder.start()

            fun ensureEncoderReady(pcmSampleRate: Int, pcmChannels: Int) {
                if (encoder != null) return
                val finalRate = resolveTargetRate(pcmSampleRate)
                val finalChannels = pcmChannels.coerceIn(1, 2)
                outSampleRate = finalRate

                when {
                    useFlacEncoder -> {
                        val flacMime = MediaFormat.MIMETYPE_AUDIO_FLAC
                        val encFormat = MediaFormat.createAudioFormat(flacMime, finalRate, finalChannels).apply {
                            setInteger(MediaFormat.KEY_FLAC_COMPRESSION_LEVEL, 5)
                            setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 64 * 1024)
                        }
                        encoder = MediaCodec.createEncoderByType(flacMime).apply {
                            configure(encFormat, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
                            start()
                        }
                        rawOut = FileOutputStream(tempFile)
                    }
                    useMp3Encoder -> {
                        val mp3Mime = MediaFormat.MIMETYPE_AUDIO_MPEG
                        val encFormat = MediaFormat.createAudioFormat(mp3Mime, finalRate, finalChannels).apply {
                            setInteger(MediaFormat.KEY_BIT_RATE, targetBitrate.coerceIn(32_000, 320_000))
                            setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 64 * 1024)
                        }
                        encoder = MediaCodec.createEncoderByType(mp3Mime).apply {
                            configure(encFormat, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
                            start()
                        }
                        rawOut = FileOutputStream(tempFile)
                    }
                    useOggOpus && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q -> {
                        val opusMime = MediaFormat.MIMETYPE_AUDIO_OPUS
                        val encFormat = MediaFormat.createAudioFormat(opusMime, finalRate, finalChannels).apply {
                            setInteger(MediaFormat.KEY_BIT_RATE, targetBitrate.coerceIn(24_000, 510_000))
                            setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 64 * 1024)
                        }
                        encoder = MediaCodec.createEncoderByType(opusMime).apply {
                            configure(encFormat, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
                            start()
                        }
                        muxer = MediaMuxer(tempFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_OGG)
                    }
                    else -> {
                        val aacMime = MediaFormat.MIMETYPE_AUDIO_AAC
                        val encFormat = MediaFormat.createAudioFormat(aacMime, finalRate, finalChannels).apply {
                            setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
                            setInteger(MediaFormat.KEY_BIT_RATE, targetBitrate)
                            setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 64 * 1024)
                        }
                        encoder = MediaCodec.createEncoderByType(aacMime).apply {
                            configure(encFormat, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
                            start()
                        }
                        muxer = MediaMuxer(tempFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
                    }
                }
            }

            val stageLabel = when {
                useFlacEncoder -> "Encoding lossless FLAC stream"
                useMp3Encoder -> "Encoding MP3 audio"
                useOggOpus -> "Encoding OGG Opus stream"
                else -> "Encoding M4A (AAC) audio"
            }
            emit(EngineEvent.Stage(stageLabel))

            val decInfo = MediaCodec.BufferInfo()
            val encInfo = MediaCodec.BufferInfo()
            val gainEnvelope = LoudnessNormalizer.SmoothedGainEnvelope(targetLufs = spec.effects.targetLufs)
            val noiseGateState = PcmDspProcessor.NoiseGateState()
            val compressorState = PcmDspProcessor.SoftKneeCompressorState()
            val vocalRemoverState = PcmDspProcessor.VocalRemoverState()
            val speedFactor = spec.effects.bakeSpeed.coerceIn(0.5f, 2.5f)
            val pitchFactor = spec.effects.bakePitch.coerceIn(0.5f, 2.0f)
            val timeStretchRatio = speedFactor / pitchFactor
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
            var timeStretchState: PcmDspProcessor.TimeStretchState? = if (kotlin.math.abs(timeStretchRatio - 1.0f) >= 0.01f) {
                PcmDspProcessor.TimeStretchState(outSampleRate, outChannels, timeStretchRatio)
            } else null
            var decInputDone = false
            var decOutputDone = false
            var pendingEncoderEos = false
            var encInputEosSent = false
            var encDone = false

            val peakSamples = mutableListOf<Float>()
            var currentBlockMax = 0
            var sampleCountInBlock = 0
            var samplesPerBlock = max(1000, (outSampleRate * outChannels / 10))
            var totalExpectedSamples = ((rangeUs * outSampleRate * outChannels) / (1_000_000L * speedFactor)).toLong()
            var processedSamples = 0L
            var encodedFrames = 0L

            fun drainEncoder() {
                val activeEncoder = encoder ?: return
                var encOutIndex = activeEncoder.dequeueOutputBuffer(encInfo, 2000L)
                while (encOutIndex >= 0 || encOutIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    if (encOutIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                        if (!useRawStream && !muxerStarted) {
                            val activeMuxer = muxer
                            if (activeMuxer != null) {
                                muxerTrack = activeMuxer.addTrack(activeEncoder.outputFormat)
                                activeMuxer.start()
                                muxerStarted = true
                            }
                        }
                    } else if (encOutIndex >= 0) {
                        if ((encInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                            encDone = true
                        }
                        if (encInfo.size > 0) {
                            val encOutBuffer = activeEncoder.getOutputBuffer(encOutIndex)
                            if (encOutBuffer != null) {
                                encOutBuffer.position(encInfo.offset)
                                encOutBuffer.limit(encInfo.offset + encInfo.size)
                                if (useRawStream) {
                                    // Write both CODEC_CONFIG (e.g. fLaC stream header) and audio frames
                                    val bytes = ByteArray(encInfo.size)
                                    encOutBuffer.get(bytes)
                                    rawOut?.write(bytes)
                                } else if (muxerStarted && (encInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0) {
                                    muxer?.writeSampleData(muxerTrack, encOutBuffer, encInfo)
                                }
                            }
                        }
                        activeEncoder.releaseOutputBuffer(encOutIndex, false)
                    }
                    encOutIndex = activeEncoder.dequeueOutputBuffer(encInfo, 0L)
                }
            }

            suspend fun feedChunkToEncoder(chunkBytes: ByteArray, sendEosAfter: Boolean) {
                val activeEncoder = encoder ?: return
                eqChain?.processInPlace(chunkBytes, outChannels)

                val effectiveGain = if (spec.effects.normalizeLoudness) {
                    val shortBuffer = ByteBuffer.wrap(chunkBytes).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
                    val samples = ShortArray(shortBuffer.limit())
                    shortBuffer.get(samples)
                    gainEnvelope.nextGain(samples) * spec.effects.gainMultiplier
                } else {
                    spec.effects.gainMultiplier
                }

                if (effectiveGain != 1.0f || spec.effects.fadeInMs > 0 || spec.effects.fadeOutMs > 0) {
                    applyGainAndFade(
                        chunk = chunkBytes,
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
                        pcmBytes = chunkBytes,
                        channels = outChannels,
                        gate = noiseGateProc,
                        deEsser = deEsserProc,
                        clarity = vocalClarityProc
                    )
                }
                if (spec.effects.spatialReverb.isActive) {
                    com.example.dsp.SpatialReverbDsp.processPcmInPlace(
                        pcmBytes = chunkBytes,
                        channels = outChannels,
                        sampleRateHz = outSampleRate,
                        state = spec.effects.spatialReverb
                    )
                }
                if (spec.effects.gainEnvelope.hasActiveEnvelope) {
                    com.example.dsp.GainEnvelopeMath.applyInPlace(
                        pcmBytes = chunkBytes,
                        channels = outChannels,
                        startFrame = processedSamples / outChannels.coerceAtLeast(1),
                        totalFrames = (totalExpectedSamples / outChannels.coerceAtLeast(1)).coerceAtLeast(1L),
                        sampleRate = outSampleRate,
                        config = spec.effects.gainEnvelope
                    )
                }
                processedSamples += (chunkBytes.size / 2)

                val shortBuffer = ByteBuffer.wrap(chunkBytes).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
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

                val bytesPerFrame = (outChannels * 2).coerceAtLeast(2)
                var offset = 0
                var feedSpins = 0
                while (offset < chunkBytes.size) {
                    currentCoroutineContext().ensureActive()
                    val encInIndex = activeEncoder.dequeueInputBuffer(5000L)
                    if (encInIndex >= 0) {
                        feedSpins = 0
                        val encInBuffer = activeEncoder.getInputBuffer(encInIndex)
                        if (encInBuffer == null) {
                            activeEncoder.queueInputBuffer(encInIndex, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            encInputEosSent = true
                            break
                        }
                        encInBuffer.clear()
                        val rawSlice = minOf(encInBuffer.capacity(), chunkBytes.size - offset)
                        val sliceLen = if (rawSlice >= bytesPerFrame) (rawSlice / bytesPerFrame) * bytesPerFrame else rawSlice
                        encInBuffer.put(chunkBytes, offset, sliceLen)
                        val isLastSlice = (offset + sliceLen >= chunkBytes.size)
                        val flags = if (sendEosAfter && isLastSlice) {
                            encInputEosSent = true
                            MediaCodec.BUFFER_FLAG_END_OF_STREAM
                        } else 0
                        val sliceTimeUs = (encodedFrames * 1_000_000L) / outSampleRate.coerceAtLeast(1)
                        activeEncoder.queueInputBuffer(encInIndex, 0, sliceLen, sliceTimeUs, flags)
                        encodedFrames += (sliceLen / bytesPerFrame)
                        offset += sliceLen
                    } else {
                        drainEncoder()
                        if (++feedSpins > 400) break
                    }
                }
            }

            var decPostEosSpins = 0
            var pendingEosSpins = 0
            var postEosDrainSpins = 0
            while (!encDone) {
                currentCoroutineContext().ensureActive()
                if (!decInputDone) {
                    val inIndex = decoder.dequeueInputBuffer(5000L)
                    if (inIndex >= 0) {
                        val inBuffer = decoder.getInputBuffer(inIndex)
                        if (inBuffer == null) {
                            decoder.queueInputBuffer(inIndex, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            decInputDone = true
                        } else {
                            inBuffer.clear()
                            val sampleSize = extractor.readSampleData(inBuffer, 0)
                            val timeUs = extractor.sampleTime

                            if (sampleSize < 0 || (endUs > 0 && timeUs > endUs)) {
                                decoder.queueInputBuffer(inIndex, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                decInputDone = true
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
                }

                if (!decOutputDone) {
                    var decOutIndex = decoder.dequeueOutputBuffer(decInfo, 5000L)
                    if (decInputDone && decOutIndex == MediaCodec.INFO_TRY_AGAIN_LATER) {
                        decPostEosSpins++
                        if (decPostEosSpins > 300) {
                            decOutputDone = true
                            val tail = timeStretchState?.flush() ?: ByteArray(0)
                            if (tail.isNotEmpty()) {
                                feedChunkToEncoder(tail, sendEosAfter = true)
                            } else if (!encInputEosSent) {
                                pendingEncoderEos = true
                            }
                        }
                    }
                    if (decOutIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                        val outFmt = decoder.outputFormat
                        if (outFmt.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                            sampleRate = outFmt.getInteger(MediaFormat.KEY_SAMPLE_RATE).coerceIn(8000, 48000)
                        }
                        if (outFmt.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                            channels = outFmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceIn(1, 8)
                        }
                        outChannels = (spec.channels ?: channels).coerceIn(1, 2)
                        outSampleRate = resolveTargetRate(sampleRate)
                        samplesPerBlock = max(1000, (outSampleRate * outChannels / 10))
                        totalExpectedSamples = ((rangeUs * outSampleRate * outChannels) / (1_000_000L * speedFactor)).toLong()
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
                        ensureEncoderReady(sampleRate, outChannels)
                        decOutIndex = decoder.dequeueOutputBuffer(decInfo, 0L)
                    }

                    while (decOutIndex >= 0) {
                        ensureEncoderReady(sampleRate, outChannels)
                        val decOutBuffer = decoder.getOutputBuffer(decOutIndex)
                        val isEos = (decInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0
                        val isPastStart = decInfo.presentationTimeUs >= startUs || startUs == 0L

                        if (decOutBuffer != null && decInfo.size > 0 && isPastStart) {
                            decOutBuffer.position(decInfo.offset)
                            decOutBuffer.limit(decInfo.offset + decInfo.size)

                            val rawChunk = ByteArray(decInfo.size)
                            decOutBuffer.get(rawChunk)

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
                                feedChunkToEncoder(chunk, sendEosAfter = isEos && timeStretchState == null)
                            }
                        }

                        if (isEos) {
                            decOutputDone = true
                            val tail = timeStretchState?.flush() ?: ByteArray(0)
                            if (tail.isNotEmpty()) {
                                feedChunkToEncoder(tail, sendEosAfter = true)
                            } else if (!encInputEosSent) {
                                pendingEncoderEos = true
                            }
                        }

                        decoder.releaseOutputBuffer(decOutIndex, false)
                        if (decOutputDone) break
                        decOutIndex = decoder.dequeueOutputBuffer(decInfo, 0L)
                    }
                }

                if (pendingEncoderEos && !encInputEosSent) {
                    ensureEncoderReady(sampleRate, outChannels)
                    val activeEncoder = encoder
                    if (activeEncoder != null) {
                        val encInIndex = activeEncoder.dequeueInputBuffer(5000L)
                        if (encInIndex >= 0) {
                            val eosTimeUs = (encodedFrames * 1_000_000L) / outSampleRate.coerceAtLeast(1)
                            activeEncoder.queueInputBuffer(encInIndex, 0, 0, eosTimeUs, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            encInputEosSent = true
                            pendingEncoderEos = false
                        } else if (++pendingEosSpins > 250) {
                            encInputEosSent = true
                            pendingEncoderEos = false
                            encDone = true
                        }
                    } else {
                        encInputEosSent = true
                        pendingEncoderEos = false
                        encDone = true
                    }
                }

                drainEncoder()
                if (encInputEosSent && !encDone) {
                    postEosDrainSpins++
                    if (postEosDrainSpins > 250) {
                        encDone = true
                    }
                }
            }

            rawOut?.flush()
            emit(EngineEvent.Stage("Finalizing media container"))
            val durationMs = if (encodedFrames > 0L && outSampleRate > 0) {
                (encodedFrames * 1000L) / outSampleRate
            } else {
                rangeUs / 1000L
            }

            val maxPeak = peakSamples.maxOrNull() ?: 1.0f
            val scale = if (maxPeak > 0f) 1.0f / maxPeak else 1.0f
            val step = if (peakSamples.isNotEmpty()) peakSamples.size.toFloat() / 64f else 1f
            val waveform = (0 until 64).map { i ->
                val idx = (i * step).toInt().coerceIn(0, (peakSamples.size - 1).coerceAtLeast(0))
                val raw = if (peakSamples.isNotEmpty()) peakSamples[idx] * scale else 0.2f
                String.format(java.util.Locale.US, "%.2f", raw.coerceIn(0.08f, 1.0f))
            }.joinToString(",")

            val reportedBitrate = if (useFlacEncoder) {
                ((outSampleRate * outChannels * 16 * 0.55) / 1000.0).toInt().coerceAtLeast(400)
            } else {
                spec.bitrateKbps ?: 192
            }

            emit(EngineEvent.Progress(1.0f))
            emit(
                EngineEvent.Finished(
                    tempFile = tempFile,
                    durationMs = durationMs,
                    sampleRate = outSampleRate,
                    channels = outChannels,
                    bitrateKbps = reportedBitrate,
                    waveformPoints = waveform
                )
            )
        } finally {
            try { decoder?.stop() } catch (_: Exception) {}
            try { decoder?.release() } catch (_: Exception) {}
            try { encoder?.stop() } catch (_: Exception) {}
            try { encoder?.release() } catch (_: Exception) {}
            try { if (muxerStarted) muxer?.stop() } catch (_: Exception) {}
            try { muxer?.release() } catch (_: Exception) {}
            try { rawOut?.close() } catch (_: Exception) {}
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
}
