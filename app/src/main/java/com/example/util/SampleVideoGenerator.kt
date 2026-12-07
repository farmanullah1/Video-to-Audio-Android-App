package com.example.util

import android.content.Context
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.Uri
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.ByteBuffer
import kotlin.math.sin

object SampleVideoGenerator {

    /**
     * Generates a small valid MP4 video clip with a synthetic melodic audio track
     * so users can immediately test video-to-audio extraction without needing external files.
     */
    suspend fun createSampleVideo(context: Context): Uri = withContext(Dispatchers.IO) {
        val sampleDir = File(context.cacheDir, "samples").apply { if (!exists()) mkdirs() }
        val sampleFile = File(sampleDir, "sample_clip_${System.currentTimeMillis()}.mp4")

        val sampleRate = 44100
        val channels = 2
        val durationSeconds = 4
        val numSamples = sampleRate * durationSeconds

        var muxer: MediaMuxer? = null
        var audioEncoder: MediaCodec? = null
        var audioTrackIndex = -1
        var muxerStarted = false
        val bufferInfo = MediaCodec.BufferInfo()

        // Generate melodic tone PCM (C-major triad chord)
        val pcmBytes = ByteArray(numSamples * channels * 2)
        val freq1 = 440.0 // A4
        val freq2 = 554.37 // C#5
        val freq3 = 659.25 // E5
        for (i in 0 until numSamples) {
            val t = i.toDouble() / sampleRate
            val sampleVal = ((sin(2 * Math.PI * freq1 * t) + sin(2 * Math.PI * freq2 * t) + sin(2 * Math.PI * freq3 * t)) / 3.0 * 24000).toInt().toShort()
            val offset = i * channels * 2
            // Left channel
            pcmBytes[offset] = (sampleVal.toInt() and 0xFF).toByte()
            pcmBytes[offset + 1] = ((sampleVal.toInt() shr 8) and 0xFF).toByte()
            // Right channel
            pcmBytes[offset + 2] = (sampleVal.toInt() and 0xFF).toByte()
            pcmBytes[offset + 3] = ((sampleVal.toInt() shr 8) and 0xFF).toByte()
        }

        var pcmOffset = 0
        var isPcmDone = false
        var isEncoderDone = false
        var spinCount = 0

        try {
            muxer = MediaMuxer(sampleFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)

            // Setup AAC Audio Encoder
            val audioFormat = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, sampleRate, channels).apply {
                setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
                setInteger(MediaFormat.KEY_BIT_RATE, 192000)
                setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 16384)
            }
            audioEncoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC)
            audioEncoder.configure(audioFormat, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            audioEncoder.start()

            while (!isEncoderDone && spinCount < 8000) {
                spinCount++
                if (!isPcmDone) {
                    val inIndex = audioEncoder.dequeueInputBuffer(5000L)
                    if (inIndex >= 0) {
                        val inBuffer = audioEncoder.getInputBuffer(inIndex)
                        if (inBuffer == null) {
                            audioEncoder.queueInputBuffer(inIndex, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            isPcmDone = true
                        } else {
                            inBuffer.clear()
                            val frameBytes = channels * 2
                            val bytesRemaining = pcmBytes.size - pcmOffset
                            val rawToPut = minOf(inBuffer.capacity(), bytesRemaining)
                            val bytesToPut = if (rawToPut >= frameBytes) (rawToPut / frameBytes) * frameBytes else rawToPut

                            if (bytesToPut > 0) {
                                val presentationTimeUs = (pcmOffset.toLong() * 1_000_000L) / (sampleRate * channels * 2)
                                inBuffer.put(pcmBytes, pcmOffset, bytesToPut)
                                pcmOffset += bytesToPut
                                audioEncoder.queueInputBuffer(inIndex, 0, bytesToPut, presentationTimeUs, 0)
                            } else {
                                val endPtsUs = (pcmOffset.toLong() * 1_000_000L) / (sampleRate * channels * 2)
                                isPcmDone = true
                                audioEncoder.queueInputBuffer(inIndex, 0, 0, endPtsUs, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            }
                        }
                    }
                }

                var outIndex = audioEncoder.dequeueOutputBuffer(bufferInfo, 5000L)
                while (outIndex >= 0 || outIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    if (outIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                        if (!muxerStarted) {
                            audioTrackIndex = muxer.addTrack(audioEncoder.outputFormat)
                            muxer.start()
                            muxerStarted = true
                        }
                    } else if (outIndex >= 0) {
                        if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                            isEncoderDone = true
                        }
                        if (bufferInfo.size > 0 && muxerStarted && (bufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0) {
                            val outBuffer = audioEncoder.getOutputBuffer(outIndex)
                            if (outBuffer != null) {
                                outBuffer.position(bufferInfo.offset)
                                outBuffer.limit(bufferInfo.offset + bufferInfo.size)
                                muxer.writeSampleData(audioTrackIndex, outBuffer, bufferInfo)
                            }
                        }
                        audioEncoder.releaseOutputBuffer(outIndex, false)
                    }
                    if (isEncoderDone) break
                    outIndex = audioEncoder.dequeueOutputBuffer(bufferInfo, 0L)
                }
            }
        } catch (t: Throwable) {
            try { sampleFile.delete() } catch (_: Exception) {}
            throw t
        } finally {
            try { audioEncoder?.stop() } catch (_: Exception) {}
            try { audioEncoder?.release() } catch (_: Exception) {}
            try { if (muxerStarted) muxer?.stop() } catch (_: Exception) {}
            try { muxer?.release() } catch (_: Exception) {}
        }

        FileProvider.getUriForFile(context, "${context.packageName}.provider", sampleFile)
    }
}
