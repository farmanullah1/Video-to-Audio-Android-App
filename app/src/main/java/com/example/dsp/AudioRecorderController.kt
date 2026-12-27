package com.example.dsp

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import android.media.MediaRecorder
import com.example.domain.OutputFormat
import com.example.extractor.WavWriter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Locale
import kotlin.math.abs
import kotlin.math.sqrt

data class RecorderState(
    val isRecording: Boolean = false,
    val isPaused: Boolean = false,
    val elapsedMs: Long = 0L,
    val amplitudeBars: List<Float> = List(32) { 0.08f },
    val markersMs: List<Long> = emptyList(),
    val inputGainDb: Float = 0f,
    val isClipping: Boolean = false,
    val peakDbfs: Float = -60f
)

data class RecorderFinalizeResult(
    val tempFile: File,
    val formatExt: String,
    val mimeType: String,
    val sampleRate: Int,
    val channels: Int,
    val bitrateKbps: Int,
    val durationMs: Long,
    val waveformPoints: String,
    val markersMs: List<Long> = emptyList()
)

class AudioRecorderController {

    private val _state = MutableStateFlow(RecorderState())
    val state: StateFlow<RecorderState> = _state.asStateFlow()

    private var audioRecord: AudioRecord? = null
    private var captureJob: Job? = null
    private var rawPcmFile: File? = null
    @Volatile
    private var isPausedFlag = false
    @Volatile
    private var inputGainLinear = 1.0f
    private var totalPcmBytesWritten = 0L

    @SuppressLint("MissingPermission")
    fun start(
        context: Context,
        scope: CoroutineScope,
        onError: (String) -> Unit
    ): Boolean {
        if (_state.value.isRecording) return true

        val sampleRate = 44100
        val channelConfig = AudioFormat.CHANNEL_IN_MONO
        val encoding = AudioFormat.ENCODING_PCM_16BIT
        val minBuf = AudioRecord.getMinBufferSize(sampleRate, channelConfig, encoding)
        if (minBuf <= 0) {
            onError("Microphone capture configuration is unavailable on this device.")
            return false
        }

        val bufferSize = maxOf(minBuf * 2, 8192)
        val recorder = try {
            AudioRecord(
                MediaRecorder.AudioSource.MIC,
                sampleRate,
                channelConfig,
                encoding,
                bufferSize
            )
        } catch (se: SecurityException) {
            onError("Microphone permission is required to record audio.")
            return false
        } catch (e: Exception) {
            onError(e.localizedMessage ?: "Unable to initialize microphone recorder.")
            return false
        }

        if (recorder.state != AudioRecord.STATE_INITIALIZED) {
            runCatching { recorder.release() }
            onError("Microphone recorder failed to initialize.")
            return false
        }

        val dir = File(context.cacheDir, "recordings").apply { if (!exists()) mkdirs() }
        val pcmFile = File(dir, "rec_${System.currentTimeMillis()}.pcm")
        rawPcmFile = pcmFile
        audioRecord = recorder
        isPausedFlag = false
        totalPcmBytesWritten = 0L

        _state.value = RecorderState(
            isRecording = true,
            isPaused = false,
            elapsedMs = 0L,
            amplitudeBars = List(32) { 0.08f }
        )

        captureJob = scope.launch(Dispatchers.IO) {
            val readShorts = ShortArray(2048)
            val byteBuf = ByteArray(readShorts.size * 2)
            var out: FileOutputStream? = null
            try {
                out = FileOutputStream(pcmFile)
                recorder.startRecording()
                while (isActive && _state.value.isRecording) {
                    val count = recorder.read(readShorts, 0, readShorts.size)
                    if (count > 0 && !isPausedFlag) {
                        var sumSq = 0.0
                        var chunkPeak = 0
                        var clipped = false
                        val gain = inputGainLinear
                        for (i in 0 until count) {
                            val raw = readShorts[i].toInt()
                            val boosted = if (gain > 1.001f) {
                                (raw * gain).toInt()
                            } else raw
                            if (abs(boosted) >= 32700) clipped = true
                            val s = boosted.coerceIn(-32768, 32767)
                            val absS = abs(s)
                            if (absS > chunkPeak) chunkPeak = absS
                            val norm = s.toDouble() / 32768.0
                            sumSq += norm * norm
                            byteBuf[i * 2] = (s and 0xFF).toByte()
                            byteBuf[i * 2 + 1] = ((s shr 8) and 0xFF).toByte()
                        }
                        out.write(byteBuf, 0, count * 2)
                        totalPcmBytesWritten += (count * 2L)

                        val rms = sqrt(sumSq / count).toFloat()
                        val bar = (rms * 3.8f).coerceIn(0.08f, 1.0f)
                        val peakNorm = (chunkPeak / 32768.0).coerceAtLeast(1e-4)
                        val peakDbfs = (20.0 * kotlin.math.log10(peakNorm)).toFloat().coerceIn(-60f, 0f)
                        val elapsed = (totalPcmBytesWritten * 1000L) / (sampleRate * 2L)

                        _state.update { prev ->
                            val shifted = (prev.amplitudeBars.drop(1) + bar)
                            prev.copy(
                                elapsedMs = elapsed,
                                amplitudeBars = shifted,
                                isClipping = clipped,
                                peakDbfs = peakDbfs
                            )
                        }
                    } else if (count < 0) {
                        break
                    }
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    onError(e.localizedMessage ?: "Recording interrupted.")
                }
            } finally {
                runCatching { out?.flush() }
                runCatching { out?.close() }
                runCatching {
                    if (recorder.recordingState == AudioRecord.RECORDSTATE_RECORDING) {
                        recorder.stop()
                    }
                }
                runCatching { recorder.release() }
                audioRecord = null
            }
        }
        return true
    }

    fun togglePause() {
        val next = !isPausedFlag
        isPausedFlag = next
        _state.update { it.copy(isPaused = next) }
    }

    fun setInputGainDb(db: Float) {
        val clamped = db.coerceIn(0f, 12f)
        inputGainLinear = Math.pow(10.0, clamped / 20.0).toFloat()
        _state.update { it.copy(inputGainDb = clamped) }
    }

    fun addMarker() {
        val current = _state.value
        if (!current.isRecording) return
        val ts = current.elapsedMs.coerceAtLeast(0L)
        if (current.markersMs.any { abs(it - ts) < 500L }) return
        _state.update { it.copy(markersMs = (it.markersMs + ts).sorted()) }
    }

    suspend fun cancel() {
        _state.update { it.copy(isRecording = false, isPaused = false) }
        captureJob?.join()
        captureJob = null
        rawPcmFile?.delete()
        rawPcmFile = null
        totalPcmBytesWritten = 0L
        _state.value = RecorderState()
    }

    suspend fun stopAndFinalize(
        targetFormat: OutputFormat,
        outFile: File
    ): Result<RecorderFinalizeResult> = withContext(Dispatchers.IO) {
        runCatching {
            _state.update { it.copy(isRecording = false, isPaused = false) }
            captureJob?.join()
            captureJob = null

            val pcmFile = rawPcmFile ?: error("No active recording buffer found.")
            if (!pcmFile.exists() || pcmFile.length() < 1600L) {
                pcmFile.delete()
                error("Recording is too short to save.")
            }

            val sampleRate = 44100
            val channels = 1
            val pcmLength = pcmFile.length()
            val durationMs = ((pcmLength * 1000L) / (sampleRate * channels * 2L)).coerceAtLeast(100L)
            val waveform = computeWaveformFromPcm(pcmFile)

            val capturedMarkers = _state.value.markersMs
            try {
                if (targetFormat == OutputFormat.WAV) {
                    FileOutputStream(outFile).use { fos ->
                        fos.write(ByteArray(44))
                        FileInputStream(pcmFile).use { fis ->
                            fis.copyTo(fos)
                        }
                    }
                    WavWriter.writeWavHeader(
                        file = outFile,
                        sampleRate = sampleRate,
                        channels = channels,
                        pcmDataLength = pcmLength
                    )
                    RecorderFinalizeResult(
                        tempFile = outFile,
                        formatExt = "wav",
                        mimeType = "audio/wav",
                        sampleRate = sampleRate,
                        channels = channels,
                        bitrateKbps = 705,
                        durationMs = durationMs,
                        waveformPoints = waveform,
                        markersMs = capturedMarkers
                    )
                } else {
                    val bitrateKbps = 128
                    encodePcmToAacM4a(pcmFile, outFile, sampleRate, channels, bitrateKbps * 1000)
                    RecorderFinalizeResult(
                        tempFile = outFile,
                        formatExt = "m4a",
                        mimeType = "audio/mp4",
                        sampleRate = sampleRate,
                        channels = channels,
                        bitrateKbps = bitrateKbps,
                        durationMs = durationMs,
                        waveformPoints = waveform,
                        markersMs = capturedMarkers
                    )
                }
            } finally {
                runCatching { pcmFile.delete() }
                rawPcmFile = null
                totalPcmBytesWritten = 0L
                _state.value = RecorderState()
            }
        }
    }

    private fun computeWaveformFromPcm(pcmFile: File): String {
        val totalSamples = (pcmFile.length() / 2L).coerceAtLeast(1L)
        val bucketSize = (totalSamples / 64L).coerceAtLeast(1L)
        val peaks = mutableListOf<Float>()
        var currentMax = 0
        var countInBucket = 0L

        val buf = ByteArray(8192)
        FileInputStream(pcmFile).use { fis ->
            var read = fis.read(buf)
            while (read > 0) {
                val sb = ByteBuffer.wrap(buf, 0, read - (read % 2)).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
                while (sb.hasRemaining()) {
                    val s = abs(sb.get().toInt())
                    if (s > currentMax) currentMax = s
                    countInBucket++
                    if (countInBucket >= bucketSize) {
                        peaks.add((currentMax / 32768f).coerceIn(0.06f, 1.0f))
                        currentMax = 0
                        countInBucket = 0L
                    }
                }
                read = fis.read(buf)
            }
        }
        val maxPeak = peaks.maxOrNull()?.coerceAtLeast(0.05f) ?: 1.0f
        return (0 until 64).joinToString(",") { i ->
            val idx = if (peaks.isEmpty()) 0 else ((i * peaks.size) / 64).coerceIn(0, peaks.lastIndex)
            val normalized = if (peaks.isEmpty()) 0.15f else (peaks[idx] / maxPeak).coerceIn(0.08f, 1.0f)
            String.format(Locale.US, "%.2f", normalized)
        }
    }

    private fun encodePcmToAacM4a(
        pcmFile: File,
        outFile: File,
        sampleRate: Int,
        channels: Int,
        bitrateBps: Int
    ) {
        val format = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, sampleRate, channels).apply {
            setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
            setInteger(MediaFormat.KEY_BIT_RATE, bitrateBps)
            setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 32 * 1024)
        }
        var encoder: MediaCodec? = null
        var muxer: MediaMuxer? = null
        var muxerStarted = false
        var trackIndex = -1

        try {
            encoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC)
            muxer = MediaMuxer(outFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            encoder.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            encoder.start()

            val info = MediaCodec.BufferInfo()
            val chunk = ByteArray(4096)
            var framesEncoded = 0L
            var inputDone = false
            var outputDone = false
            var postEosSpins = 0

            FileInputStream(pcmFile).use { fis ->
                while (!outputDone && postEosSpins < 300) {
                    if (!inputDone) {
                        val inIdx = encoder.dequeueInputBuffer(5000L)
                        if (inIdx >= 0) {
                            val inBuf = encoder.getInputBuffer(inIdx)
                            if (inBuf == null) {
                                val ptsUs = (framesEncoded * 1_000_000L) / sampleRate
                                encoder.queueInputBuffer(inIdx, 0, 0, ptsUs, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                inputDone = true
                            } else {
                                inBuf.clear()
                                val frameBytes = (channels * 2).coerceAtLeast(2)
                                val rawMax = minOf(chunk.size, inBuf.capacity())
                                val toRead = ((rawMax / frameBytes) * frameBytes).coerceAtLeast(frameBytes)
                                val read = fis.read(chunk, 0, toRead)
                                if (read <= 0) {
                                    val ptsUs = (framesEncoded * 1_000_000L) / sampleRate
                                    encoder.queueInputBuffer(inIdx, 0, 0, ptsUs, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                    inputDone = true
                                } else {
                                    inBuf.put(chunk, 0, read)
                                    val ptsUs = (framesEncoded * 1_000_000L) / sampleRate
                                    encoder.queueInputBuffer(inIdx, 0, read, ptsUs, 0)
                                    framesEncoded += (read / (channels * 2))
                                }
                            }
                        }
                    }

                    var outIdx = encoder.dequeueOutputBuffer(info, 5000L)
                    if (inputDone && outIdx == MediaCodec.INFO_TRY_AGAIN_LATER) {
                        postEosSpins++
                    }
                    while (outIdx >= 0 || outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                        if (outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                            if (!muxerStarted) {
                                trackIndex = muxer.addTrack(encoder.outputFormat)
                                muxer.start()
                                muxerStarted = true
                            }
                        } else if (outIdx >= 0) {
                            if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                                outputDone = true
                            }
                            if (info.size > 0 && muxerStarted && (info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0) {
                                val outBuf = encoder.getOutputBuffer(outIdx)
                                if (outBuf != null) {
                                    outBuf.position(info.offset)
                                    outBuf.limit(info.offset + info.size)
                                    muxer.writeSampleData(trackIndex, outBuf, info)
                                }
                            }
                            encoder.releaseOutputBuffer(outIdx, false)
                        }
                        if (outputDone) break
                        outIdx = encoder.dequeueOutputBuffer(info, 0L)
                    }
                }
            }
        } finally {
            runCatching { encoder?.stop() }
            runCatching { encoder?.release() }
            runCatching { if (muxerStarted) muxer?.stop() }
            runCatching { muxer?.release() }
        }
    }
}
