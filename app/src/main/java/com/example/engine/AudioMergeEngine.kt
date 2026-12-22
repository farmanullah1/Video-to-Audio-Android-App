package com.example.engine

import android.content.Context
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.Uri
import android.os.Build
import com.example.domain.EngineEvent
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
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

data class MergeSource(
    val uri: Uri,
    val title: String,
    val trimStartMs: Long = 0L,
    val trimEndMs: Long? = null
)

data class MergeSpec(
    val jobId: String,
    val sources: List<MergeSource>,
    val format: OutputFormat = OutputFormat.M4A,
    val bitrateKbps: Int = 192,
    val sampleRateHz: Int = 44100,
    val channels: Int = 2,
    val gapMs: Long = 0L,
    val crossfadeMs: Long = 0L,
    val normalizeLoudness: Boolean = true,
    val noiseReduction: Boolean = false,
    val compressDynamics: Boolean = false,
    val vocalRemover: Boolean = false
)

/**
 * Concatenates multiple audio or video files sequentially into a single unified track
 * by decoding each source to 16-bit PCM, resampling + channel-matching to uniform parameters,
 * inserting optional silence gaps or equal-power crossfades, applying mastering DSP, and writing
 * to WAV, FLAC, MP3, OGG Opus, or AAC M4A.
 */
object AudioMergeEngine {

    /**
     * Equal-power crossfade overlap between outgoing track tail and incoming track head
     * in 16-bit little-endian interleaved PCM.
     */
    internal fun mixCrossfadeOverlap(
        tailSlice: ByteArray,
        headSlice: ByteArray,
        totalCrossfadeFrames: Int,
        frameOffset: Int,
        channels: Int
    ): ByteArray {
        val safeCh = channels.coerceIn(1, 2)
        val bytesPerFrame = safeCh * 2
        val frames = minOf(tailSlice.size, headSlice.size) / bytesPerFrame
        if (frames <= 0 || totalCrossfadeFrames <= 0) return headSlice

        val tailShorts = ByteBuffer.wrap(tailSlice).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
        val headShorts = ByteBuffer.wrap(headSlice).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
        val outBytes = ByteArray(frames * bytesPerFrame)
        val outShorts = ByteBuffer.wrap(outBytes).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()

        val denom = totalCrossfadeFrames.coerceAtLeast(1).toDouble()
        for (f in 0 until frames) {
            val t = ((frameOffset + f).toDouble() / denom).coerceIn(0.0, 1.0)
            val angle = t * (PI / 2.0)
            val fadeOutGain = cos(angle)
            val fadeInGain = sin(angle)
            for (c in 0 until safeCh) {
                val idx = f * safeCh + c
                val tailSample = tailShorts.get(idx).toDouble()
                val headSample = headShorts.get(idx).toDouble()
                val mixed = tailSample * fadeOutGain + headSample * fadeInGain
                outShorts.put(LoudnessNormalizer.softLimit(mixed.toFloat()))
            }
        }
        return outBytes
    }

    fun run(
        context: Context,
        spec: MergeSpec,
        tempFile: File
    ): Flow<EngineEvent> = flow {
        require(spec.sources.size >= 2) { "At least two tracks are required to merge." }

        val caps = CapabilityProber.probe()
        val isWav = spec.format == OutputFormat.WAV
        val useOggOpus = spec.format == OutputFormat.OGG &&
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
            caps.hasOpus
        val useFlac = spec.format == OutputFormat.FLAC && caps.hasFlac
        val useMp3 = spec.format == OutputFormat.MP3 && caps.hasMp3
        val useRawStream = useFlac || useMp3

        val outSampleRate = when {
            useOggOpus -> 48000
            spec.sampleRateHz > 0 -> spec.sampleRateHz.coerceIn(8000, 48000)
            else -> 44100
        }
        val outChannels = spec.channels.coerceIn(1, 2)
        val targetBitrate = spec.bitrateKbps.coerceIn(64, 320) * 1000

        var encoder: MediaCodec? = null
        var muxer: MediaMuxer? = null
        var rawOut: FileOutputStream? = null
        var wavOut: FileOutputStream? = null
        var muxerStarted = false
        var muxerTrack = -1
        var encodedFrames = 0L
        var totalWavPcmBytes = 0L

        val peakSamples = mutableListOf<Float>()
        var currentBlockMax = 0
        var sampleCountInBlock = 0
        val samplesPerBlock = max(1000, (outSampleRate * outChannels / 8))

        val encInfo = MediaCodec.BufferInfo()
        val gainEnvelope = LoudnessNormalizer.SmoothedGainEnvelope()
        val noiseGateState = PcmDspProcessor.NoiseGateState()
        val compressorState = PcmDspProcessor.SoftKneeCompressorState()
        val vocalRemoverState = PcmDspProcessor.VocalRemoverState()
        val bytesPerOutFrame = (outChannels * 2).coerceAtLeast(2)

        val effectiveCrossfadeMs = if (spec.gapMs == 0L) spec.crossfadeMs.coerceIn(0L, 5000L) else 0L
        val crossfadeFrames = ((outSampleRate * effectiveCrossfadeMs) / 1000L).toInt()
        val crossfadeCapacityBytes = crossfadeFrames * bytesPerOutFrame

        var pendingTail = ByteArray(0)
        var pendingTailOffsetBytes = 0
        var crossfadeTotalFrames = 0
        var crossfadeFramePos = 0

        fun drainEncoder(markEosFlag: Boolean = false): Boolean {
            val activeEncoder = encoder ?: return true
            var sawEos = false
            var outIdx = activeEncoder.dequeueOutputBuffer(encInfo, if (markEosFlag) 5000L else 1500L)
            while (outIdx >= 0 || outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                if (outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    if (!useRawStream && !muxerStarted) {
                        muxer?.let { m ->
                            muxerTrack = m.addTrack(activeEncoder.outputFormat)
                            m.start()
                            muxerStarted = true
                        }
                    }
                } else if (outIdx >= 0) {
                    if ((encInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                        sawEos = true
                    }
                    if (encInfo.size > 0) {
                        val outBuf = activeEncoder.getOutputBuffer(outIdx)
                        if (outBuf != null) {
                            outBuf.position(encInfo.offset)
                            outBuf.limit(encInfo.offset + encInfo.size)
                            if (useRawStream) {
                                val bytes = ByteArray(encInfo.size)
                                outBuf.get(bytes)
                                rawOut?.write(bytes)
                            } else if (muxerStarted && (encInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0) {
                                muxer?.writeSampleData(muxerTrack, outBuf, encInfo)
                            }
                        }
                    }
                    activeEncoder.releaseOutputBuffer(outIdx, false)
                }
                outIdx = activeEncoder.dequeueOutputBuffer(encInfo, 0L)
            }
            return sawEos
        }

        fun emitPcmChunk(chunk: ByteArray) {
            if (chunk.isEmpty()) return
            if (spec.normalizeLoudness) {
                val shortBuf = ByteBuffer.wrap(chunk).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
                val samples = ShortArray(shortBuf.limit())
                shortBuf.get(samples)
                val g = gainEnvelope.nextGain(samples)
                if (g != 1.0f) {
                    LoudnessNormalizer.normalize(samples, g)
                    val outBuf = ByteBuffer.wrap(chunk).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
                    outBuf.put(samples)
                }
            }

            val peakBuf = ByteBuffer.wrap(chunk).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
            while (peakBuf.hasRemaining()) {
                val s = abs(peakBuf.get().toInt())
                if (s > currentBlockMax) currentBlockMax = s
                sampleCountInBlock++
                if (sampleCountInBlock >= samplesPerBlock) {
                    peakSamples.add((currentBlockMax / 32768f).coerceIn(0.05f, 1.0f))
                    currentBlockMax = 0
                    sampleCountInBlock = 0
                }
            }

            if (isWav) {
                wavOut?.write(chunk)
                totalWavPcmBytes += chunk.size
                encodedFrames += (chunk.size / bytesPerOutFrame)
            } else {
                val activeEncoder = encoder ?: return
                var offset = 0
                var feedSpins = 0
                while (offset < chunk.size) {
                    val encInIndex = activeEncoder.dequeueInputBuffer(5000L)
                    if (encInIndex >= 0) {
                        feedSpins = 0
                        val encInBuf = activeEncoder.getInputBuffer(encInIndex)
                        if (encInBuf == null) {
                            activeEncoder.queueInputBuffer(encInIndex, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            drainEncoder(markEosFlag = true)
                            break
                        }
                        encInBuf.clear()
                        val rawSlice = minOf(encInBuf.capacity(), chunk.size - offset)
                        val sliceLen = if (rawSlice >= bytesPerOutFrame) (rawSlice / bytesPerOutFrame) * bytesPerOutFrame else rawSlice
                        encInBuf.put(chunk, offset, sliceLen)
                        val ptsUs = (encodedFrames * 1_000_000L) / outSampleRate.coerceAtLeast(1)
                        activeEncoder.queueInputBuffer(encInIndex, 0, sliceLen, ptsUs, 0)
                        encodedFrames += (sliceLen / bytesPerOutFrame)
                        offset += sliceLen
                    } else {
                        drainEncoder()
                        if (++feedSpins > 400) break
                    }
                }
                drainEncoder()
            }
        }

        try {
            if (isWav) {
                wavOut = FileOutputStream(tempFile).apply { write(ByteArray(44)) }
            } else {
                when {
                    useFlac -> {
                        val encFmt = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_FLAC, outSampleRate, outChannels).apply {
                            setInteger(MediaFormat.KEY_FLAC_COMPRESSION_LEVEL, 5)
                            setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 64 * 1024)
                        }
                        encoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_FLAC).apply {
                            configure(encFmt, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
                            start()
                        }
                        rawOut = FileOutputStream(tempFile)
                    }
                    useMp3 -> {
                        val encFmt = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_MPEG, outSampleRate, outChannels).apply {
                            setInteger(MediaFormat.KEY_BIT_RATE, targetBitrate.coerceIn(32_000, 320_000))
                            setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 64 * 1024)
                        }
                        encoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_MPEG).apply {
                            configure(encFmt, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
                            start()
                        }
                        rawOut = FileOutputStream(tempFile)
                    }
                    useOggOpus && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q -> {
                        val encFmt = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_OPUS, outSampleRate, outChannels).apply {
                            setInteger(MediaFormat.KEY_BIT_RATE, targetBitrate.coerceIn(24_000, 510_000))
                            setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 64 * 1024)
                        }
                        encoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_OPUS).apply {
                            configure(encFmt, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
                            start()
                        }
                        muxer = MediaMuxer(tempFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_OGG)
                    }
                    else -> {
                        val encFmt = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, outSampleRate, outChannels).apply {
                            setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
                            setInteger(MediaFormat.KEY_BIT_RATE, targetBitrate)
                            setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 64 * 1024)
                        }
                        encoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC).apply {
                            configure(encFmt, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
                            start()
                        }
                        muxer = MediaMuxer(tempFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
                    }
                }
            }

            val totalSources = spec.sources.size
            for ((idx, source) in spec.sources.withIndex()) {
                currentCoroutineContext().ensureActive()
                emit(EngineEvent.Stage("Merging [${idx + 1}/$totalSources] ${source.title}"))

                val isLastSource = idx == spec.sources.lastIndex
                val holdChunks = ArrayDeque<ByteArray>()
                var heldByteCount = 0

                fun pushProcessedChunk(rawOutChunk: ByteArray) {
                    if (rawOutChunk.isEmpty()) return
                    var working = rawOutChunk

                    // Blend head against previous source's held tail if crossfade is active
                    if (crossfadeCapacityBytes > 0 && pendingTailOffsetBytes < pendingTail.size) {
                        val availOverlap = ((pendingTail.size - pendingTailOffsetBytes) / bytesPerOutFrame) * bytesPerOutFrame
                        val availChunk = (working.size / bytesPerOutFrame) * bytesPerOutFrame
                        val mixBytes = minOf(availOverlap, availChunk)
                        if (mixBytes > 0) {
                            val tailSlice = pendingTail.copyOfRange(pendingTailOffsetBytes, pendingTailOffsetBytes + mixBytes)
                            val headSlice = working.copyOfRange(0, mixBytes)
                            val mixed = mixCrossfadeOverlap(
                                tailSlice = tailSlice,
                                headSlice = headSlice,
                                totalCrossfadeFrames = crossfadeTotalFrames,
                                frameOffset = crossfadeFramePos,
                                channels = outChannels
                            )
                            pendingTailOffsetBytes += mixBytes
                            crossfadeFramePos += (mixBytes / bytesPerOutFrame)

                            val tailRemainderStart = mixBytes
                            val combined = if (tailRemainderStart < working.size) {
                                ByteArray(mixed.size + (working.size - tailRemainderStart)).also {
                                    System.arraycopy(mixed, 0, it, 0, mixed.size)
                                    System.arraycopy(working, tailRemainderStart, it, mixed.size, working.size - tailRemainderStart)
                                }
                            } else {
                                mixed
                            }
                            working = combined
                        }
                    }

                    if (crossfadeCapacityBytes > 0 && !isLastSource) {
                        holdChunks.addLast(working)
                        heldByteCount += working.size
                        while (heldByteCount > crossfadeCapacityBytes && holdChunks.isNotEmpty()) {
                            val excessRaw = heldByteCount - crossfadeCapacityBytes
                            val head = holdChunks.first()
                            if (head.size <= excessRaw) {
                                holdChunks.removeFirst()
                                heldByteCount -= head.size
                                emitPcmChunk(head)
                            } else {
                                val alignedEmit = (excessRaw / bytesPerOutFrame) * bytesPerOutFrame
                                if (alignedEmit <= 0) break
                                holdChunks.removeFirst()
                                emitPcmChunk(head.copyOfRange(0, alignedEmit))
                                val remainder = head.copyOfRange(alignedEmit, head.size)
                                holdChunks.addFirst(remainder)
                                heldByteCount -= alignedEmit
                                break
                            }
                        }
                    } else {
                        emitPcmChunk(working)
                    }
                }

                val extractor = MediaExtractor()
                var pfd: android.os.ParcelFileDescriptor? = null
                var decoder: MediaCodec? = null
                try {
                    pfd = context.contentResolver.openFileDescriptor(source.uri, "r")
                        ?: throw IllegalStateException("Cannot read ${source.title}")
                    extractor.setDataSource(pfd.fileDescriptor)
                    var trackIdx = -1
                    var inFmt: MediaFormat? = null
                    for (t in 0 until extractor.trackCount) {
                        val f = extractor.getTrackFormat(t)
                        val mime = f.getString(MediaFormat.KEY_MIME) ?: ""
                        if (mime.startsWith("audio/")) {
                            trackIdx = t
                            inFmt = f
                            break
                        }
                    }
                    if (trackIdx == -1 || inFmt == null) {
                        throw IllegalStateException("No audio track found in ${source.title}")
                    }

                    val totalDurUs = if (inFmt.containsKey(MediaFormat.KEY_DURATION)) {
                        inFmt.getLong(MediaFormat.KEY_DURATION)
                    } else 0L
                    val startUs = (source.trimStartMs * 1000L).coerceIn(0L, totalDurUs)
                    val endUs = if (source.trimEndMs != null && source.trimEndMs > source.trimStartMs) {
                        (source.trimEndMs * 1000L).coerceIn(startUs, totalDurUs)
                    } else totalDurUs
                    val rangeUs = (endUs - startUs).coerceAtLeast(100_000L)

                    extractor.selectTrack(trackIdx)
                    if (startUs > 0L) {
                        extractor.seekTo(startUs, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
                    }

                    var srcRate = if (inFmt.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                        inFmt.getInteger(MediaFormat.KEY_SAMPLE_RATE).coerceIn(8000, 192000)
                    } else 44100
                    var srcChannels = if (inFmt.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                        inFmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceIn(1, 8)
                    } else 2

                    val mime = inFmt.getString(MediaFormat.KEY_MIME)
                        ?: throw IllegalStateException("Missing audio MIME in ${source.title}")
                    decoder = MediaCodec.createDecoderByType(mime).apply {
                        configure(inFmt, null, null, 0)
                        start()
                    }

                    val decInfo = MediaCodec.BufferInfo()
                    var decInputDone = false
                    var decOutputDone = false
                    var decPostEosSpins = 0

                    while (!decOutputDone && decPostEosSpins < 300) {
                        currentCoroutineContext().ensureActive()
                        if (!decInputDone) {
                            val inIdx = decoder.dequeueInputBuffer(5000L)
                            if (inIdx >= 0) {
                                val inBuf = decoder.getInputBuffer(inIdx)
                                if (inBuf == null) {
                                    decoder.queueInputBuffer(inIdx, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                    decInputDone = true
                                } else {
                                    inBuf.clear()
                                    val sampleSize = extractor.readSampleData(inBuf, 0)
                                    val ptsUs = extractor.sampleTime
                                    if (sampleSize < 0 || (endUs > 0 && ptsUs > endUs)) {
                                        decoder.queueInputBuffer(inIdx, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                        decInputDone = true
                                    } else {
                                        decoder.queueInputBuffer(inIdx, 0, sampleSize, ptsUs, 0)
                                        extractor.advance()
                                        val itemFrac = ((ptsUs - startUs).toFloat() / rangeUs.toFloat()).coerceIn(0f, 1f)
                                        emit(EngineEvent.Progress(((idx + itemFrac) / totalSources.toFloat()).coerceIn(0f, 0.94f)))
                                    }
                                }
                            }
                        }

                        var decOutIdx = decoder.dequeueOutputBuffer(decInfo, 5000L)
                        if (decInputDone && decOutIdx == MediaCodec.INFO_TRY_AGAIN_LATER) {
                            decPostEosSpins++
                        }
                        if (decOutIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                            val fmt = decoder.outputFormat
                            if (fmt.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                                srcRate = fmt.getInteger(MediaFormat.KEY_SAMPLE_RATE).coerceIn(8000, 192000)
                            }
                            if (fmt.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                                srcChannels = fmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceIn(1, 8)
                            }
                            decOutIdx = decoder.dequeueOutputBuffer(decInfo, 0L)
                        }

                        while (decOutIdx >= 0) {
                            val outBuf = decoder.getOutputBuffer(decOutIdx)
                            val isPastStart = decInfo.presentationTimeUs >= startUs || startUs == 0L
                            if (outBuf != null && decInfo.size > 0 && isPastStart) {
                                outBuf.position(decInfo.offset)
                                outBuf.limit(decInfo.offset + decInfo.size)
                                val raw = ByteArray(decInfo.size)
                                outBuf.get(raw)

                                var chunk = LoudnessNormalizer.mixChannels(raw, srcChannels, outChannels)
                                if (spec.noiseReduction) {
                                    chunk = PcmDspProcessor.applyHighPassAndNoiseGate(
                                        pcmBytes = chunk,
                                        sampleRate = srcRate,
                                        channels = outChannels,
                                        state = noiseGateState
                                    )
                                }
                                if (srcRate != outSampleRate) {
                                    chunk = PcmDspProcessor.resample16BitPcm(
                                        pcmBytes = chunk,
                                        channels = outChannels,
                                        inRate = srcRate,
                                        outRate = outSampleRate
                                    )
                                }
                                if (spec.vocalRemover && outChannels == 2) {
                                    chunk = PcmDspProcessor.applyStereoVocalRemover(
                                        pcmBytes = chunk,
                                        sampleRate = outSampleRate,
                                        channels = outChannels,
                                        state = vocalRemoverState
                                    )
                                }
                                if (spec.compressDynamics) {
                                    chunk = PcmDspProcessor.applyDynamicCompressor(
                                        pcmBytes = chunk,
                                        sampleRate = outSampleRate,
                                        channels = outChannels,
                                        state = compressorState
                                    )
                                }
                                pushProcessedChunk(chunk)
                            }

                            if ((decInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                                decOutputDone = true
                            }
                            decoder.releaseOutputBuffer(decOutIdx, false)
                            if (decOutputDone) break
                            decOutIdx = decoder.dequeueOutputBuffer(decInfo, 0L)
                        }
                    }
                } finally {
                    try { decoder?.stop() } catch (_: Exception) {}
                    try { decoder?.release() } catch (_: Exception) {}
                    try { extractor.release() } catch (_: Exception) {}
                    try { pfd?.close() } catch (_: Exception) {}
                }

                // Flush any remaining crossfade tail from previous track if current track was shorter than crossfade
                if (crossfadeCapacityBytes > 0 && pendingTailOffsetBytes < pendingTail.size) {
                    val unmixedLen = ((pendingTail.size - pendingTailOffsetBytes) / bytesPerOutFrame) * bytesPerOutFrame
                    if (unmixedLen > 0) {
                        val unmixedSlice = pendingTail.copyOfRange(pendingTailOffsetBytes, pendingTailOffsetBytes + unmixedLen)
                        val fadedOut = mixCrossfadeOverlap(
                            tailSlice = unmixedSlice,
                            headSlice = ByteArray(unmixedSlice.size),
                            totalCrossfadeFrames = crossfadeTotalFrames,
                            frameOffset = crossfadeFramePos,
                            channels = outChannels
                        )
                        emitPcmChunk(fadedOut)
                    }
                    pendingTail = ByteArray(0)
                    pendingTailOffsetBytes = 0
                }

                // Hold back end tail for next track when crossfade is enabled
                if (crossfadeCapacityBytes > 0 && !isLastSource) {
                    val keepLen = ((minOf(heldByteCount, crossfadeCapacityBytes)) / bytesPerOutFrame) * bytesPerOutFrame
                    var toEmitPrefix = heldByteCount - keepLen
                    while (toEmitPrefix > 0 && holdChunks.isNotEmpty()) {
                        val head = holdChunks.first()
                        if (head.size <= toEmitPrefix) {
                            holdChunks.removeFirst()
                            emitPcmChunk(head)
                            toEmitPrefix -= head.size
                            heldByteCount -= head.size
                        } else {
                            holdChunks.removeFirst()
                            emitPcmChunk(head.copyOfRange(0, toEmitPrefix))
                            holdChunks.addFirst(head.copyOfRange(toEmitPrefix, head.size))
                            heldByteCount -= toEmitPrefix
                            toEmitPrefix = 0
                        }
                    }
                    pendingTail = if (keepLen > 0 && heldByteCount > 0) {
                        ByteArray(keepLen).also { dst ->
                            var pos = 0
                            for (chunk in holdChunks) {
                                val take = minOf(chunk.size, keepLen - pos)
                                if (take <= 0) break
                                System.arraycopy(chunk, 0, dst, pos, take)
                                pos += take
                            }
                        }
                    } else {
                        ByteArray(0)
                    }
                    holdChunks.clear()
                    heldByteCount = 0
                    pendingTailOffsetBytes = 0
                    crossfadeTotalFrames = pendingTail.size / bytesPerOutFrame
                    crossfadeFramePos = 0
                }

                // Optional silence gap between merged tracks (mutually exclusive with crossfade)
                if (crossfadeCapacityBytes == 0 && spec.gapMs > 0L && !isLastSource) {
                    val gapFrames = (outSampleRate * spec.gapMs) / 1000L
                    var remainingBytes = gapFrames * bytesPerOutFrame
                    val silenceBuf = ByteArray(4096)
                    while (remainingBytes > 0) {
                        val chunkLen = minOf(silenceBuf.size.toLong(), remainingBytes).toInt()
                        emitPcmChunk(if (chunkLen == silenceBuf.size) silenceBuf else ByteArray(chunkLen))
                        remainingBytes -= chunkLen
                    }
                }
            }

            if (isWav) {
                wavOut?.flush()
                wavOut?.close()
                wavOut = null
                WavWriter.writeWavHeader(
                    file = tempFile,
                    sampleRate = outSampleRate,
                    channels = outChannels,
                    pcmDataLength = totalWavPcmBytes
                )
            } else {
                val activeEncoder = encoder
                if (activeEncoder != null) {
                    var eosQueued = false
                    var eosTries = 0
                    while (!eosQueued && eosTries < 50) {
                        val inIdx = activeEncoder.dequeueInputBuffer(5000L)
                        if (inIdx >= 0) {
                            val ptsUs = (encodedFrames * 1_000_000L) / outSampleRate.coerceAtLeast(1)
                            activeEncoder.queueInputBuffer(inIdx, 0, 0, ptsUs, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            eosQueued = true
                        } else {
                            drainEncoder()
                        }
                        eosTries++
                    }
                    var encDone = false
                    var drainSpins = 0
                    while (!encDone && drainSpins < 250) {
                        encDone = drainEncoder(markEosFlag = true)
                        drainSpins++
                    }
                }
                rawOut?.flush()
            }

            emit(EngineEvent.Stage("Finalizing merged audio"))
            val durationMs = if (encodedFrames > 0L) {
                (encodedFrames * 1000L) / outSampleRate.coerceAtLeast(1)
            } else 0L

            val maxPeak = peakSamples.maxOrNull() ?: 1.0f
            val scale = if (maxPeak > 0f) 1.0f / maxPeak else 1.0f
            val step = if (peakSamples.isNotEmpty()) peakSamples.size.toFloat() / 64f else 1f
            val waveform = (0 until 64).map { i ->
                val idx = (i * step).toInt().coerceIn(0, (peakSamples.size - 1).coerceAtLeast(0))
                val raw = if (peakSamples.isNotEmpty()) peakSamples[idx] * scale else 0.2f
                String.format(java.util.Locale.US, "%.2f", raw.coerceIn(0.08f, 1.0f))
            }.joinToString(",")

            val reportedBitrate = when {
                isWav -> (outSampleRate * outChannels * 16) / 1000
                useFlac -> ((outSampleRate * outChannels * 16 * 0.55) / 1000.0).toInt().coerceAtLeast(400)
                else -> spec.bitrateKbps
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
            try { encoder?.stop() } catch (_: Exception) {}
            try { encoder?.release() } catch (_: Exception) {}
            try { if (muxerStarted) muxer?.stop() } catch (_: Exception) {}
            try { muxer?.release() } catch (_: Exception) {}
            try { rawOut?.close() } catch (_: Exception) {}
            try { wavOut?.close() } catch (_: Exception) {}
        }
    }.flowOn(Dispatchers.IO)
}
