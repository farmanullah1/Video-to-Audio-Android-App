package com.example.export

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.content.FileProvider
import androidx.core.content.res.ResourcesCompat
import com.example.R
import com.example.data.AudioEntity
import com.example.data.AudioRepository
import com.example.data.CoverArtManager
import com.example.text.SrtCodec
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.coroutines.coroutineContext
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

enum class AudiogramAspect(val label: String, val width: Int, val height: Int) {
    SQUARE_1_1("1:1 Square", 720, 720),
    PORTRAIT_9_16("9:16 Reels", 720, 1280),
    LANDSCAPE_16_9("16:9 Wide", 1280, 720)
}

object AudiogramVideoExporter {

    private const val FPS = 24
    private const val VIDEO_BITRATE = 2_400_000
    private const val MAX_DURATION_MS = 180_000L // Cap social audiograms cleanly at 3 minutes

    suspend fun exportMp4(
        context: Context,
        record: AudioEntity,
        aspect: AudiogramAspect,
        accentColorInt: Int,
        includeCaptions: Boolean,
        styleConfig: AudiogramStyleConfig = AudiogramStyleConfig(),
        onProgress: (Float) -> Unit
    ): Result<File> = withContext(Dispatchers.IO) {
        val outDir = File(context.cacheDir, "audiograms").apply { if (!exists()) mkdirs() }
        val safeTitle = record.title.replace(Regex("""[^\w.-]"""), "_").ifBlank { "audiogram" }
        val outFile = File(outDir, "${safeTitle}_${aspect.width}x${aspect.height}.mp4")
        val aacTemp = File(outDir, "tmp_audio_${System.currentTimeMillis()}.m4a")

        var videoEncoder: MediaCodec? = null
        var muxer: MediaMuxer? = null
        var audioExtractor: MediaExtractor? = null
        var inputSurface: android.view.Surface? = null
        var muxerStarted = false

        try {
            val audioFile = File(record.filePath)
            if (!audioFile.exists()) error("Source audio file not found.")

            val targetDurationMs = record.durationMs.coerceIn(1000L, MAX_DURATION_MS)
            val totalFrames = ((targetDurationMs * FPS) / 1000L).toInt().coerceAtLeast(FPS)
            val srtCues = if (includeCaptions && record.transcriptText.isNotBlank()) {
                SrtCodec.parse(record.transcriptText)
            } else emptyList()

            onProgress(0.05f)

            // Ensure audio is AAC inside MP4 container for guaranteed MediaMuxer MP4 compatibility
            val preparedAudioFile = ensureAacM4aAudio(audioFile, aacTemp, targetDurationMs)
            audioExtractor = MediaExtractor().apply { setDataSource(preparedAudioFile.absolutePath) }
            var audioTrackIdx = -1
            var audioFormat: MediaFormat? = null
            for (i in 0 until audioExtractor.trackCount) {
                val fmt = audioExtractor.getTrackFormat(i)
                val mime = fmt.getString(MediaFormat.KEY_MIME) ?: continue
                if (mime.startsWith("audio/")) {
                    audioTrackIdx = i
                    audioFormat = fmt
                    break
                }
            }
            if (audioTrackIdx < 0 || audioFormat == null) error("Unable to prepare audio stream.")
            audioExtractor.selectTrack(audioTrackIdx)

            val w = aspect.width
            val h = aspect.height
            val videoFormat = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, w, h).apply {
                setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
                setInteger(MediaFormat.KEY_BIT_RATE, VIDEO_BITRATE)
                setInteger(MediaFormat.KEY_FRAME_RATE, FPS)
                setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 2)
            }

            videoEncoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
            videoEncoder.configure(videoFormat, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            inputSurface = videoEncoder.createInputSurface()
            videoEncoder.start()

            muxer = MediaMuxer(outFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)

            val coverBitmap = CoverArtManager.loadBitmapForSession(context, record.albumArtUri)
                ?: runCatching {
                    CoverArtManager.decodeSampledResource(context, R.drawable.img_studio_cover, 512)
                }.getOrNull()
            val backgroundBitmap = if (styleConfig.backgroundMode != AudiogramBackgroundMode.THEME) {
                AudiogramBackgroundHelper.loadBackgroundBitmap(context, record, styleConfig, w, h)
            } else {
                null
            }

            val waveform = record.waveformList.ifEmpty { List(48) { 0.35f } }
            val info = MediaCodec.BufferInfo()
            var muxVideoTrack = -1
            var muxAudioTrack = -1
            var encodedVideoFrames = 0L
            var videoOutputDone = false

            fun drainVideo(endOfStream: Boolean) {
                var outIdx = videoEncoder.dequeueOutputBuffer(info, if (endOfStream) 8000L else 1000L)
                while (outIdx >= 0 || outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    if (outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                        if (!muxerStarted) {
                            muxVideoTrack = muxer.addTrack(videoEncoder.outputFormat)
                            muxAudioTrack = muxer.addTrack(audioFormat)
                            muxer.start()
                            muxerStarted = true
                        }
                    } else if (outIdx >= 0) {
                        if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                            videoOutputDone = true
                        }
                        if (info.size > 0 && muxerStarted && (info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0) {
                            val outBuf = videoEncoder.getOutputBuffer(outIdx)
                            if (outBuf != null) {
                                outBuf.position(info.offset)
                                outBuf.limit(info.offset + info.size)
                                info.presentationTimeUs = (encodedVideoFrames * 1_000_000L) / FPS
                                muxer.writeSampleData(muxVideoTrack, outBuf, info)
                                encodedVideoFrames++
                            }
                        }
                        videoEncoder.releaseOutputBuffer(outIdx, false)
                    }
                    if (videoOutputDone) break
                    outIdx = videoEncoder.dequeueOutputBuffer(info, if (endOfStream) 4000L else 0L)
                }
            }

            val renderer = AudiogramFrameRenderer(
                context = context,
                width = w,
                height = h,
                record = record,
                coverBitmap = coverBitmap,
                backgroundBitmap = backgroundBitmap,
                waveform = waveform,
                accentColor = accentColorInt,
                styleConfig = styleConfig
            )

            try {
                for (frame in 0 until totalFrames) {
                coroutineContext.ensureActive()
                val timeMs = (frame * 1000L) / FPS
                val activeCaption = srtCues.firstOrNull { timeMs in it.startMs..it.endMs }?.text ?: ""

                val canvas = inputSurface.lockCanvas(null)
                try {
                    renderer.drawFrame(canvas, timeMs, targetDurationMs, activeCaption)
                } finally {
                    inputSurface.unlockCanvasAndPost(canvas)
                }
                drainVideo(false)
                if (frame % 4 == 0) {
                    onProgress(0.08f + (frame.toFloat() / totalFrames) * 0.78f)
                }
            }
            } finally {
                if (backgroundBitmap != null && backgroundBitmap !== coverBitmap && !backgroundBitmap.isRecycled) {
                    runCatching { backgroundBitmap.recycle() }
                }
            }

            videoEncoder.signalEndOfInputStream()
            var guard = 0
            while (!videoOutputDone && guard++ < 400) {
                drainVideo(true)
            }

            // Copy audio frames up to targetDurationMs into muxer
            if (muxerStarted && muxAudioTrack >= 0) {
                val maxAudioBufSize = (if (audioFormat.containsKey(MediaFormat.KEY_MAX_INPUT_SIZE)) {
                    audioFormat.getInteger(MediaFormat.KEY_MAX_INPUT_SIZE)
                } else {
                    256 * 1024
                }).coerceIn(256 * 1024, 2 * 1024 * 1024)
                val audioBuf = ByteBuffer.allocateDirect(maxAudioBufSize)
                val audioInfo = MediaCodec.BufferInfo()
                val maxAudioUs = targetDurationMs * 1000L
                while (true) {
                    coroutineContext.ensureActive()
                    audioBuf.clear()
                    val sampleSize = audioExtractor.readSampleData(audioBuf, 0)
                    val pts = audioExtractor.sampleTime
                    if (sampleSize < 0 || pts > maxAudioUs) break
                    audioInfo.offset = 0
                    audioInfo.size = sampleSize
                    audioInfo.presentationTimeUs = pts.coerceAtLeast(0L)
                    val sampleFlags = audioExtractor.sampleFlags
                    var codecFlags = 0
                    if ((sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC) != 0) {
                        codecFlags = codecFlags or MediaCodec.BUFFER_FLAG_KEY_FRAME
                    }
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
                        (sampleFlags and MediaExtractor.SAMPLE_FLAG_PARTIAL_FRAME) != 0
                    ) {
                        codecFlags = codecFlags or MediaCodec.BUFFER_FLAG_PARTIAL_FRAME
                    }
                    audioInfo.flags = codecFlags
                    muxer.writeSampleData(muxAudioTrack, audioBuf, audioInfo)
                    audioExtractor.advance()
                }
            }

            onProgress(1f)
            Result.success(outFile)
        } catch (t: Throwable) {
            if (t is kotlinx.coroutines.CancellationException) throw t
            runCatching { outFile.delete() }
            Result.failure(t)
        } finally {
            runCatching { inputSurface?.release() }
            runCatching { videoEncoder?.stop() }
            runCatching { videoEncoder?.release() }
            runCatching { audioExtractor?.release() }
            runCatching { if (muxerStarted) muxer?.stop() }
            runCatching { muxer?.release() }
            runCatching { aacTemp.delete() }
        }
    }

    fun saveToMovies(
        context: Context,
        mp4File: File,
        title: String,
        folderTemplate: String = com.example.domain.StudioCustomizationConfig.DEFAULT_MOVIES_FOLDER,
        artist: String = "",
        album: String = "",
        genre: String = "",
        format: String = "MP4"
    ): Result<Uri> = runCatching {
        val cleanName = title.replace(Regex("""[^\w.-]"""), "_").ifBlank { "audiogram" }
        val relPath = com.example.domain.ExportFolderSanitizer.resolveRelativeSubfolder(
            baseDirectory = Environment.DIRECTORY_MOVIES,
            template = folderTemplate,
            artist = artist,
            album = album,
            genre = genre,
            format = format,
            fallbackFolder = com.example.domain.StudioCustomizationConfig.DEFAULT_MOVIES_FOLDER
        )
        val values = ContentValues().apply {
            put(MediaStore.Video.Media.DISPLAY_NAME, "${cleanName}_audiogram.mp4")
            put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.Video.Media.RELATIVE_PATH, relPath)
                put(MediaStore.Video.Media.IS_PENDING, 1)
            }
        }
        val resolver = context.contentResolver
        val uri = resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
            ?: error("Unable to create MediaStore video entry.")
        resolver.openOutputStream(uri)?.use { out ->
            FileInputStream(mp4File).use { it.copyTo(out) }
        } ?: error("Failed to write audiogram to Movies.")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            values.clear()
            values.put(MediaStore.Video.Media.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
        }
        uri
    }

    fun createShareIntent(context: Context, mp4File: File, title: String): Intent {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.provider", mp4File)
        return Intent(Intent.ACTION_SEND).apply {
            type = "video/mp4"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, "$title — Audiogram")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    private suspend fun ensureAacM4aAudio(source: File, tempAac: File, maxDurationMs: Long): File {
        val probe = MediaExtractor()
        try {
            probe.setDataSource(source.absolutePath)
            for (i in 0 until probe.trackCount) {
                val fmt = probe.getTrackFormat(i)
                if (fmt.getString(MediaFormat.KEY_MIME) == MediaFormat.MIMETYPE_AUDIO_AAC &&
                    source.extension.lowercase() in setOf("m4a", "mp4")
                ) {
                    return source
                }
            }
        } finally {
            runCatching { probe.release() }
        }

        // Transcode non-AAC (WAV/MP3/OGG/FLAC) into AAC M4A for MP4 muxing via streaming PCM temp file
        val extractor = MediaExtractor()
        var decoder: MediaCodec? = null
        var encoder: MediaCodec? = null
        var muxer: MediaMuxer? = null
        var muxStarted = false
        val pcmTemp = File(tempAac.parentFile, "${tempAac.nameWithoutExtension}.pcm")
        try {
            extractor.setDataSource(source.absolutePath)
            var trackIdx = -1
            var inFmt: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val f = extractor.getTrackFormat(i)
                if (f.getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true) {
                    trackIdx = i
                    inFmt = f
                    break
                }
            }
            if (trackIdx < 0 || inFmt == null) error("No audio track found.")
            extractor.selectTrack(trackIdx)

            val inMime = inFmt.getString(MediaFormat.KEY_MIME) ?: error("Missing audio MIME.")
            var sampleRate = if (inFmt.containsKey(MediaFormat.KEY_SAMPLE_RATE)) inFmt.getInteger(MediaFormat.KEY_SAMPLE_RATE).coerceIn(8000, 192000) else 44100
            var channels = if (inFmt.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) inFmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceIn(1, 8) else 2

            decoder = MediaCodec.createDecoderByType(inMime).apply {
                configure(inFmt, null, null, 0)
                start()
            }
            val decInfo = MediaCodec.BufferInfo()
            var decInDone = false
            var decOutDone = false
            var decPostEosSpins = 0
            val maxUs = maxDurationMs * 1000L

            BufferedOutputStream(FileOutputStream(pcmTemp), 32 * 1024).use { pcmOut ->
                while (!decOutDone && decPostEosSpins < 300) {
                    coroutineContext.ensureActive()
                    if (!decInDone) {
                        val inIdx = decoder.dequeueInputBuffer(5000L)
                        if (inIdx >= 0) {
                            val buf = decoder.getInputBuffer(inIdx)
                            if (buf == null) {
                                decoder.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                decInDone = true
                            } else {
                                buf.clear()
                                val sz = extractor.readSampleData(buf, 0)
                                val pts = extractor.sampleTime
                                if (sz < 0 || pts > maxUs) {
                                    decoder.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                    decInDone = true
                                } else {
                                    decoder.queueInputBuffer(inIdx, 0, sz, pts, 0)
                                    extractor.advance()
                                }
                            }
                        }
                    }
                    val outIdx = decoder.dequeueOutputBuffer(decInfo, 5000L)
                    if (outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                        val of = decoder.outputFormat
                        if (of.containsKey(MediaFormat.KEY_SAMPLE_RATE)) sampleRate = of.getInteger(MediaFormat.KEY_SAMPLE_RATE).coerceIn(8000, 192000)
                        if (of.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) channels = of.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceIn(1, 8)
                    } else if (outIdx >= 0) {
                        if ((decInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) decOutDone = true
                        if (decInfo.size > 0) {
                            val b = decoder.getOutputBuffer(outIdx)
                            if (b != null) {
                                b.position(decInfo.offset)
                                b.limit(decInfo.offset + decInfo.size)
                                val bytes = ByteArray(decInfo.size)
                                b.get(bytes)
                                val stereo = com.example.dsp.LoudnessNormalizer.mixChannels(bytes, channels, 2)
                                pcmOut.write(stereo)
                            }
                        }
                        decoder.releaseOutputBuffer(outIdx, false)
                    } else if (decInDone && outIdx == MediaCodec.INFO_TRY_AGAIN_LATER) {
                        decPostEosSpins++
                    }
                }
                pcmOut.flush()
            }

            if (!pcmTemp.exists() || pcmTemp.length() <= 0L) error("Decoded audiogram audio was empty.")

            val safeChannels = 2
            val safeRate = sampleRate.coerceIn(8000, 48000)
            val encFmt = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, safeRate, safeChannels).apply {
                setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
                setInteger(MediaFormat.KEY_BIT_RATE, 192_000)
                setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 32 * 1024)
            }
            encoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC).apply {
                configure(encFmt, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
                start()
            }
            muxer = MediaMuxer(tempAac.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            var track = -1
            var frames = 0L
            var encInDone = false
            var encOutDone = false
            var encPostEosSpins = 0
            val encInfo = MediaCodec.BufferInfo()
            val frameBytes = safeChannels * 2
            val readBuf = ByteArray(8192)

            BufferedInputStream(FileInputStream(pcmTemp), 32 * 1024).use { pcmIn ->
                while (!encOutDone && encPostEosSpins < 300) {
                    coroutineContext.ensureActive()
                    if (!encInDone) {
                        val inIdx = encoder.dequeueInputBuffer(5000L)
                        if (inIdx >= 0) {
                            val buf = encoder.getInputBuffer(inIdx)
                            if (buf == null) {
                                encoder.queueInputBuffer(inIdx, 0, 0, (frames * 1_000_000L) / safeRate, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                encInDone = true
                            } else {
                                buf.clear()
                                val rawMax = minOf(readBuf.size, buf.capacity())
                                val toRead = ((rawMax / frameBytes) * frameBytes).coerceAtLeast(frameBytes)
                                val read = pcmIn.read(readBuf, 0, toRead)
                                if (read <= 0) {
                                    encoder.queueInputBuffer(inIdx, 0, 0, (frames * 1_000_000L) / safeRate, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                    encInDone = true
                                } else {
                                    buf.put(readBuf, 0, read)
                                    encoder.queueInputBuffer(inIdx, 0, read, (frames * 1_000_000L) / safeRate, 0)
                                    frames += read / frameBytes
                                }
                            }
                        }
                    }
                    var outIdx = encoder.dequeueOutputBuffer(encInfo, 5000L)
                    if (encInDone && outIdx == MediaCodec.INFO_TRY_AGAIN_LATER) {
                        encPostEosSpins++
                    }
                    while (outIdx >= 0 || outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                        if (outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                            if (!muxStartedSafe(muxStarted)) {
                                track = muxer.addTrack(encoder.outputFormat)
                                muxer.start()
                                muxStarted = true
                            }
                        } else if (outIdx >= 0) {
                            if ((encInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) encOutDone = true
                            if (encInfo.size > 0 && muxStarted && (encInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0) {
                                val ob = encoder.getOutputBuffer(outIdx)
                                if (ob != null) {
                                    ob.position(encInfo.offset)
                                    ob.limit(encInfo.offset + encInfo.size)
                                    muxer.writeSampleData(track, ob, encInfo)
                                }
                            }
                            encoder.releaseOutputBuffer(outIdx, false)
                        }
                        if (encOutDone) break
                        outIdx = encoder.dequeueOutputBuffer(encInfo, 0L)
                    }
                }
            }
            return tempAac
        } finally {
            runCatching { decoder?.stop() }
            runCatching { decoder?.release() }
            runCatching { encoder?.stop() }
            runCatching { encoder?.release() }
            runCatching { if (muxStarted) muxer?.stop() }
            runCatching { muxer?.release() }
            runCatching { extractor.release() }
            runCatching { pcmTemp.delete() }
        }
    }

    private fun muxStartedSafe(flag: Boolean): Boolean = flag
}
