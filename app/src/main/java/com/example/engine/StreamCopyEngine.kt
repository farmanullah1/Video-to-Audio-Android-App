package com.example.engine

import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.os.Build
import com.example.domain.EngineEvent
import com.example.domain.JobSpec
import com.example.domain.MediaProbe
import com.example.domain.OutputFormat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs

class StreamCopyEngine(
    private val extractorFactory: () -> MediaExtractor = { MediaExtractor() }
) : AudioEngine {

    override val id: String = "StreamCopyEngine"

    override fun canHandle(spec: JobSpec, probe: MediaProbe): Boolean {
        if (spec.format != OutputFormat.ORIGINAL) return false
        if (spec.effects.any()) return false
        val track = probe.track(spec.selectedAudioTrackIndex) ?: probe.audioTracks.firstOrNull() ?: return false
        val codec = track.codec?.lowercase() ?: return false
        return codec.contains("mp4a") || codec.contains("aac") || (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && (codec.contains("opus") || codec.contains("vorbis")))
    }

    override fun run(
        context: Context,
        spec: JobSpec,
        probe: MediaProbe,
        tempFile: File
    ): Flow<EngineEvent> = flow {
        emit(EngineEvent.Stage("Preparing stream copy"))

        val extractor = extractorFactory()
        var pfd: android.os.ParcelFileDescriptor? = null

        var muxer: MediaMuxer? = null
        try {
            pfd = context.contentResolver.openFileDescriptor(probe.uri, "r")
                ?: throw IllegalStateException("Cannot access source file")
            extractor.setDataSource(pfd.fileDescriptor)
            var audioTrackIndex = -1
            var trackFormat: MediaFormat? = null
            var audioRelativeIdx = 0

            for (i in 0 until extractor.trackCount) {
                val f = extractor.getTrackFormat(i)
                val mime = f.getString(MediaFormat.KEY_MIME) ?: ""
                if (mime.startsWith("audio/")) {
                    if (audioTrackIndex == -1 || audioRelativeIdx == spec.selectedAudioTrackIndex) {
                        audioTrackIndex = i
                        trackFormat = f
                        if (audioRelativeIdx == spec.selectedAudioTrackIndex) break
                    }
                    audioRelativeIdx++
                }
            }

            if (audioTrackIndex == -1 || trackFormat == null) {
                throw IllegalStateException("No audio track found in video")
            }

            val totalDurationUs = if (trackFormat.containsKey(MediaFormat.KEY_DURATION)) {
                trackFormat.getLong(MediaFormat.KEY_DURATION)
            } else {
                0L
            }

            val startUs = (spec.trim?.startMs?.times(1000L) ?: 0L).coerceIn(0L, totalDurationUs)
            val endUs = if (spec.trim?.endMs != null && spec.trim.endMs > 0) {
                (spec.trim.endMs * 1000L).coerceIn(startUs, totalDurationUs)
            } else {
                totalDurationUs
            }
            val rangeUs = (endUs - startUs).coerceAtLeast(100_000L)

            extractor.selectTrack(audioTrackIndex)
            if (startUs > 0) {
                extractor.seekTo(startUs, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
            }

            val mime = trackFormat.getString(MediaFormat.KEY_MIME) ?: ""
            val muxerFormat = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && (mime.contains("opus") || mime.contains("vorbis"))) {
                MediaMuxer.OutputFormat.MUXER_OUTPUT_OGG
            } else {
                MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4
            }

            muxer = MediaMuxer(tempFile.absolutePath, muxerFormat)
            val muxerTrackIndex = muxer.addTrack(trackFormat)
            muxer.start()

            emit(EngineEvent.Stage("Copying audio frames"))

            val maxBufferSize = (if (trackFormat.containsKey(MediaFormat.KEY_MAX_INPUT_SIZE)) {
                trackFormat.getInteger(MediaFormat.KEY_MAX_INPUT_SIZE)
            } else {
                256 * 1024
            }).coerceIn(64 * 1024, 4 * 1024 * 1024)
            val buffer = ByteBuffer.allocate(maxBufferSize)
            val bufferInfo = MediaCodec.BufferInfo()

            while (true) {
                currentCoroutineContext().ensureActive()
                buffer.clear()
                val sampleSize = extractor.readSampleData(buffer, 0)
                if (sampleSize < 0) break

                val sampleTime = extractor.sampleTime
                if (endUs > 0 && sampleTime > endUs) break

                if (sampleTime >= startUs) {
                    bufferInfo.offset = 0
                    bufferInfo.size = sampleSize
                    bufferInfo.presentationTimeUs = (sampleTime - startUs).coerceAtLeast(0L)
                    bufferInfo.flags = mapExtractorFlagsToCodecFlags(extractor.sampleFlags)
                    muxer.writeSampleData(muxerTrackIndex, buffer, bufferInfo)

                    val progress = ((sampleTime - startUs).toFloat() / rangeUs.toFloat()).coerceIn(0f, 0.98f)
                    emit(EngineEvent.Progress(progress))
                }

                extractor.advance()
            }

            emit(EngineEvent.Stage("Sampling waveform"))
            val sampleRate = if (trackFormat.containsKey(MediaFormat.KEY_SAMPLE_RATE)) trackFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE) else 44100
            val channels = if (trackFormat.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) trackFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT) else 2
            val durationMs = rangeUs / 1000L

            try { muxer?.stop() } catch (_: Exception) {}
            try { muxer?.release() } catch (_: Exception) {}
            muxer = null

            val peaks = computeWaveformFromFile(tempFile, rangeUs, targetCount = 64)
            val waveform = peaks.joinToString(",") { String.format(java.util.Locale.US, "%.2f", it) }

            emit(EngineEvent.Progress(1.0f))
            emit(EngineEvent.Finished(
                tempFile = tempFile,
                durationMs = durationMs,
                sampleRate = sampleRate,
                channels = channels,
                bitrateKbps = 192,
                waveformPoints = waveform
            ))
        } finally {
            try { muxer?.stop() } catch (_: Exception) {}
            try { muxer?.release() } catch (_: Exception) {}
            try { extractor.release() } catch (_: Exception) {}
            try { pfd?.close() } catch (_: Exception) {}
        }
    }.flowOn(Dispatchers.IO)

    private fun computeWaveformFromFile(
        file: File,
        durationUs: Long,
        targetCount: Int = 64
    ): List<Float> {
        val buckets = FloatArray(targetCount)
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        try {
            extractor.setDataSource(file.absolutePath)
            var trackIndex = -1
            var format: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val fmt = extractor.getTrackFormat(i)
                val mime = fmt.getString(MediaFormat.KEY_MIME) ?: ""
                if (mime.startsWith("audio/")) {
                    trackIndex = i
                    format = fmt
                    break
                }
            }
            if (trackIndex == -1 || format == null) {
                return List(targetCount) { 0.35f }
            }
            val mime = format.getString(MediaFormat.KEY_MIME) ?: return List(targetCount) { 0.35f }
            extractor.selectTrack(trackIndex)
            val effectiveDurationUs = (if (format.containsKey(MediaFormat.KEY_DURATION)) {
                format.getLong(MediaFormat.KEY_DURATION)
            } else durationUs).coerceAtLeast(100_000L)

            codec = MediaCodec.createDecoderByType(mime)
            codec.configure(format, null, null, 0)
            codec.start()

            val info = MediaCodec.BufferInfo()
            val windowStepUs = (effectiveDurationUs / targetCount).coerceAtLeast(50_000L)
            for (bucketIdx in 0 until targetCount) {
                val targetTimeUs = (bucketIdx * windowStepUs).coerceIn(0L, effectiveDurationUs - 1L)
                extractor.seekTo(targetTimeUs, MediaExtractor.SEEK_TO_CLOSEST_SYNC)
                codec.flush()

                var localPeak = 0f
                var decodedFrames = 0
                var inputDone = false
                var loopIterations = 0
                while (decodedFrames < 2 && loopIterations++ < 150) {
                    if (!inputDone) {
                        val inIdx = codec.dequeueInputBuffer(5_000L)
                        if (inIdx >= 0) {
                            val inBuf = codec.getInputBuffer(inIdx)
                            if (inBuf == null) {
                                codec.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                inputDone = true
                            } else {
                                inBuf.clear()
                                val size = extractor.readSampleData(inBuf, 0)
                                if (size < 0) {
                                    codec.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                    inputDone = true
                                } else {
                                    codec.queueInputBuffer(
                                        inIdx,
                                        0,
                                        size,
                                        extractor.sampleTime,
                                        mapExtractorFlagsToCodecFlags(extractor.sampleFlags)
                                    )
                                    extractor.advance()
                                }
                            }
                        }
                    }

                    val outIdx = codec.dequeueOutputBuffer(info, 5_000L)
                    if (outIdx >= 0) {
                        val outBuf = codec.getOutputBuffer(outIdx)
                        if (outBuf != null && info.size > 1) {
                            val slice = outBuf.duplicate().order(ByteOrder.LITTLE_ENDIAN)
                            slice.position(info.offset)
                            slice.limit(info.offset + info.size)
                            val shorts = slice.asShortBuffer()
                            val count = shorts.remaining()
                            val step = (count / 64).coerceAtLeast(1)
                            var idx = 0
                            while (idx < count) {
                                val normalized = abs(shorts.get(idx).toInt()) / 32768f
                                if (normalized > localPeak) localPeak = normalized
                                idx += step
                            }
                        }
                        codec.releaseOutputBuffer(outIdx, false)
                        decodedFrames++
                        if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) break
                    } else if (outIdx == MediaCodec.INFO_TRY_AGAIN_LATER && inputDone) {
                        break
                    }
                }
                buckets[bucketIdx] = localPeak
            }

            val maxPeak = buckets.maxOrNull()?.coerceAtLeast(0.05f) ?: 1f
            return buckets.map { ((it / maxPeak) * 0.86f + 0.14f).coerceIn(0.14f, 1.0f) }
        } catch (_: Exception) {
            return List(targetCount) { 0.35f }
        } finally {
            try { codec?.stop() } catch (_: Exception) {}
            try { codec?.release() } catch (_: Exception) {}
            try { extractor.release() } catch (_: Exception) {}
        }
    }

    private fun mapExtractorFlagsToCodecFlags(sampleFlags: Int): Int {
        var flags = 0
        if ((sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC) != 0) {
            flags = flags or MediaCodec.BUFFER_FLAG_KEY_FRAME
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            (sampleFlags and MediaExtractor.SAMPLE_FLAG_PARTIAL_FRAME) != 0
        ) {
            flags = flags or MediaCodec.BUFFER_FLAG_PARTIAL_FRAME
        }
        return flags
    }
}
