package com.example

import com.example.data.AudioEntity
import com.example.data.AudioRepository
import com.example.extractor.WavWriter
import com.example.naming.NamingEngine
import com.example.naming.Sanitizer
import com.example.text.LrcCodec
import com.example.text.SrtCodec
import com.example.text.TranscriptSegment
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class ExampleUnitTest {

    @Test
    fun addition_isCorrect() {
        assertEquals(4, 2 + 2)
    }

    @Test
    fun formatDuration_formatsMinutesAndSeconds() {
        assertEquals("00:00", AudioRepository.formatDuration(0L))
        assertEquals("01:05", AudioRepository.formatDuration(65000L))
        assertEquals("04:30", AudioRepository.formatDuration(270000L))
    }

    @Test
    fun formatFileSize_formatsHumanReadable() {
        assertEquals("0 B", AudioRepository.formatFileSize(0L))
        assertEquals("512 B", AudioRepository.formatFileSize(512L))
        assertTrue(AudioRepository.formatFileSize(2048L).contains("KB"))
        assertTrue(AudioRepository.formatFileSize(5 * 1024 * 1024L).contains("MB"))
    }

    @Test
    fun wavWriter_generatesValidHeader() {
        val tempWav = File.createTempFile("test_audio", ".wav")
        try {
            tempWav.writeBytes(ByteArray(44))
            WavWriter.writeWavHeader(
                file = tempWav,
                sampleRate = 44100,
                channels = 2,
                pcmDataLength = 176400L
            )
            val bytes = tempWav.readBytes()
            assertEquals(44, bytes.size)
            assertEquals("RIFF", String(bytes.sliceArray(0..3)))
            assertEquals("WAVE", String(bytes.sliceArray(8..11)))
            assertEquals("fmt ", String(bytes.sliceArray(12..15)))
            assertEquals("data", String(bytes.sliceArray(36..39)))
        } finally {
            tempWav.delete()
        }
    }

    @Test
    fun sanitizer_removesCameraPrefixes() {
        val cleaned = Sanitizer.sanitize("VID_20241018_WA0001.mp4")
        assertTrue(!cleaned.startsWith("VID_"))
        assertEquals("20241018_WA0001.mp4", cleaned)
    }

    @Test
    fun namingEngine_resolvesTemplate() {
        val resolved = NamingEngine.applyTemplate(
            template = "{source_name_clean}.{format}",
            sourceName = "My Concert Video.mp4",
            format = "mp3"
        )
        assertEquals("My Concert Video.mp3", resolved)
    }

    @Test
    fun lrcCodec_formatsAndParsesTimestamps() {
        val ms = 65_430L // 01:05.43
        val tag = LrcCodec.formatTimestamp(ms)
        assertEquals("[01:05.43]", tag)

        val lrcContent = "[01:05.43] Hello World"
        val parsed = LrcCodec.parse(lrcContent)
        assertEquals(1, parsed.size)
        assertEquals("Hello World", parsed[0].text)
        assertEquals(65430L, parsed[0].startMs)
    }

    @Test
    fun srtCodec_formatsAndParsesSegments() {
        val segments = listOf(
            TranscriptSegment(id = 1, startMs = 0L, endMs = 5000L, text = "First line of speech")
        )
        val srtText = SrtCodec.formatSrt(segments)
        assertTrue(srtText.contains("00:00:00,000 --> 00:00:05,000"))
        assertTrue(srtText.contains("First line of speech"))
    }

    @Test
    fun audioEntity_waveformListParsing() {
        val entity = AudioEntity(
            id = 1L,
            title = "Theme Song",
            artist = "Video to Audio Tool",
            album = "Concert Live",
            genre = "Rock",
            albumArtUri = null,
            originalFileName = "theme.mp4",
            outputFileName = "theme.mp3",
            filePath = "/path/to/theme.mp3",
            uriString = "content://path/to/theme.mp3",
            format = "mp3",
            bitrateKbps = 320,
            sampleRateHz = 44100,
            channels = 2,
            durationMs = 120_000L,
            fileSizeBytes = 4_800_000L,
            waveformPoints = "0.10,0.55,0.88,0.32"
        )

        val peaks = entity.waveformList
        assertEquals(4, peaks.size)
        assertEquals(0.88f, peaks[2], 0.01f)
        assertEquals("Video to Audio Tool", entity.artist)
        assertEquals("Rock", entity.genre)
    }

    @Test
    fun equalizerPresets_haveFiveBands() {
        val presets = com.example.dsp.AudioEqualizerHelper.PRESETS
        assertTrue(presets.containsKey("Bass Boost"))
        assertEquals(5, presets["Bass Boost"]?.size)
        assertEquals(5, presets["Flat"]?.size)
    }

    @Test
    fun silenceDetector_detectsIntervalChapters() {
        val tempFile = File.createTempFile("sample_chapter", ".wav")
        try {
            val chapters = com.example.dsp.SilenceDetector.detectChapters(tempFile, 180_000L) // 3 mins
            assertTrue(chapters.isNotEmpty())
            assertEquals(1, chapters[0].index)
        } finally {
            tempFile.delete()
        }
    }

    @Test
    fun storageStats_storesBreakdownMetrics() {
        val stats = com.example.domain.StorageStats(
            libraryBytes = 5_000_000L,
            cacheBytes = 1_200_000L,
            availableBytes = 10_000_000_000L,
            trackCount = 4
        )
        assertEquals(5_000_000L, stats.libraryBytes)
        assertEquals(1_200_000L, stats.cacheBytes)
        assertEquals(4, stats.trackCount)
        assertEquals(5, com.example.ui.library.LibrarySortOrder.entries.size)
    }

    @Test
    fun presetsAndFormats_exposeExpectedDefaults() {
        assertEquals(6, com.example.domain.Preset.entries.size)
        assertEquals("Music", com.example.domain.Preset.MUSIC.label)
        assertEquals("Lossless", com.example.domain.Preset.LOSSLESS.label)
        assertTrue(!com.example.domain.OutputFormat.WAV.hasBitrate)
        assertTrue(com.example.domain.OutputFormat.M4A.hasBitrate)
        assertEquals("m4a", com.example.domain.OutputFormat.ORIGINAL.resolvedExt("audio/mp4a-latm"))
        assertEquals("audio/mp4", com.example.domain.OutputFormat.ORIGINAL.resolvedMime("audio/mp4a-latm"))
    }

    @Test
    fun errorBannerAndCapabilities_storeDiagnosticDetails() {
        val banner = com.example.ui.ErrorBannerState(
            title = "Conversion failed",
            message = "Inspect details below.",
            detail = "• clip.mp4: Decoder error",
            canRetry = true
        )
        assertEquals("• clip.mp4: Decoder error", banner.detail)
        assertTrue(banner.canRetry)

        val caps = com.example.engine.ProbedCapabilities(
            hasAac = true,
            hasFlac = false,
            hasOpus = true,
            hasMp3 = true,
            hardwareEncoderCount = 3,
            softwareEncoderCount = 2,
            decoderCount = 8,
            supportedFormats = listOf(
                com.example.domain.OutputFormat.ORIGINAL,
                com.example.domain.OutputFormat.M4A
            )
        )
        assertEquals(3, caps.hardwareEncoderCount)
        assertEquals(2, caps.softwareEncoderCount)
        assertEquals(8, caps.decoderCount)
        assertTrue(caps.hasMp3)
        assertEquals(2, caps.supportedFormats.size)
    }

    @Test
    fun duplicateDetector_ranksHighestQualityAsOriginalAndCalculatesReclaimableBytes() {
        val base = AudioEntity(
            id = 1L,
            title = "Live Jam",
            artist = "Studio",
            album = "Session",
            genre = "Acoustic",
            albumArtUri = null,
            originalFileName = "jam.mp4",
            outputFileName = "jam_low.m4a",
            filePath = "/tmp/jam_low.m4a",
            uriString = "content://jam_low",
            format = "m4a",
            bitrateKbps = 128,
            sampleRateHz = 44100,
            channels = 2,
            durationMs = 90_000L,
            fileSizeBytes = 1_500_000L,
            waveformPoints = "0.2,0.5",
            favorite = false,
            timestamp = 100L
        )
        val losslessFav = base.copy(
            id = 2L,
            outputFileName = "jam_lossless.wav",
            format = "wav",
            bitrateKbps = 1411,
            fileSizeBytes = 15_000_000L,
            favorite = true,
            timestamp = 50L
        )
        val withLyrics = base.copy(
            id = 3L,
            outputFileName = "jam_lyrics.m4a",
            bitrateKbps = 256,
            fileSizeBytes = 2_800_000L,
            lyricsText = "[00:05.00] First chorus",
            timestamp = 200L
        )

        val groups = com.example.data.DuplicateDetector.findDuplicates(listOf(base, losslessFav, withLyrics))
        assertEquals(1, groups.size)
        assertEquals(2L, groups[0].originalRecord.id)
        assertEquals(2, groups[0].duplicates.size)
        assertEquals(4_300_000L, com.example.data.DuplicateDetector.reclaimableBytes(groups))
    }

    @Test
    fun textImportTargetAndCleanDuplicates_storeExpectedState() {
        assertEquals(2, com.example.ui.TextImportTarget.entries.size)
        val action = com.example.ui.ConfirmationAction.CleanDuplicates(count = 3, bytesToFree = 4_096_000L)
        assertEquals(3, action.count)
        assertEquals(4_096_000L, action.bytesToFree)
    }

    @Test
    fun loudnessNormalizer_mixesChannelsAndSmoothsGain() {
        // Stereo [1000, 3000, -2000, -4000] -> Mono [2000, -3000]
        val stereoBuf = java.nio.ByteBuffer.allocate(8).order(java.nio.ByteOrder.LITTLE_ENDIAN)
        stereoBuf.putShort(1000).putShort(3000).putShort(-2000).putShort(-4000)
        val monoBytes = com.example.dsp.LoudnessNormalizer.mixChannels(stereoBuf.array(), 2, 1)
        assertEquals(4, monoBytes.size)
        val monoShorts = java.nio.ByteBuffer.wrap(monoBytes).order(java.nio.ByteOrder.LITTLE_ENDIAN).asShortBuffer()
        assertEquals(2000.toShort(), monoShorts.get(0))
        assertEquals((-3000).toShort(), monoShorts.get(1))

        // Mono -> Stereo duplicates each sample
        val stereoOut = com.example.dsp.LoudnessNormalizer.mixChannels(monoBytes, 1, 2)
        assertEquals(8, stereoOut.size)

        val env = com.example.dsp.LoudnessNormalizer.SmoothedGainEnvelope()
        val silent = ShortArray(200) { 0 }
        assertEquals(1.0f, env.nextGain(silent), 0.001f)
    }

    @Test
    fun conversionEstimator_computesAccurateWavFlacAndCompressedEstimates() {
        val wavBytes = com.example.domain.ConversionEstimator.estimateAudioBytes(
            durationMs = 60_000L,
            format = com.example.domain.OutputFormat.WAV,
            bitrateKbps = 192,
            sampleRateHz = 44100,
            channels = 2
        )
        // 60s * 44100 * 2ch * 2 bytes + 44 header = 10,584,044 bytes
        assertEquals(10_584_044L, wavBytes)

        val m4aBytes = com.example.domain.ConversionEstimator.estimateAudioBytes(
            durationMs = 30_000L,
            format = com.example.domain.OutputFormat.M4A,
            bitrateKbps = 192,
            sampleRateHz = 44100,
            channels = 2
        )
        // 30s * 192_000 / 8 = 720,000 bytes
        assertEquals(720_000L, m4aBytes)

        val flacBytes = com.example.domain.ConversionEstimator.estimateAudioBytes(
            durationMs = 60_000L,
            format = com.example.domain.OutputFormat.FLAC,
            bitrateKbps = 0,
            sampleRateHz = 44100,
            channels = 2
        )
        assertEquals((10_584_000L * 0.55).toLong(), flacBytes)
    }

    @Test
    fun subtitleExtractor_cleansMarkupAndFormatsLrc() {
        val cleaned = com.example.text.SubtitleExtractor.cleanCueText("<i>{\\an8}Hello</i>\nWorld!")
        assertEquals("Hello World!", cleaned)

        val segs = listOf(
            TranscriptSegment(1, 5_000L, 8_000L, "Hello World!"),
            TranscriptSegment(2, 12_500L, 15_000L, "Second line")
        )
        val lrc = com.example.text.SubtitleExtractor.segmentsToLrc(segs)
        assertTrue(lrc.contains("[00:05.00] Hello World!"))
        assertTrue(lrc.contains("[00:12.50] Second line"))
    }

    @Test
    fun pcmDspProcessor_resamplesUpAndDownAccurately() {
        // 100 stereo frames @ 22050 Hz -> 400 bytes -> @ 44100 Hz should produce 200 frames -> 800 bytes
        val inBuf = java.nio.ByteBuffer.allocate(100 * 4).order(java.nio.ByteOrder.LITTLE_ENDIAN)
        for (i in 0 until 100) {
            val v = (i * 100).toShort()
            inBuf.putShort(v).putShort(v)
        }
        val upBytes = com.example.dsp.PcmDspProcessor.resample16BitPcm(
            pcmBytes = inBuf.array(),
            channels = 2,
            inRate = 22050,
            outRate = 44100
        )
        assertEquals(200 * 4, upBytes.size)

        // Downsample 200 stereo frames @ 48000 Hz -> @ 24000 Hz -> 100 frames
        val downBytes = com.example.dsp.PcmDspProcessor.resample16BitPcm(
            pcmBytes = upBytes,
            channels = 2,
            inRate = 48000,
            outRate = 24000
        )
        assertEquals(100 * 4, downBytes.size)
    }

    @Test
    fun pcmDspProcessor_noiseGateAttenuatesQuietFloorAndPreservesSignal() {
        val sampleRate = 44100
        val channels = 1
        val samplesCount = 1024
        val state = com.example.dsp.PcmDspProcessor.NoiseGateState()

        // Low-level noise floor (~ -60 dBFS, amplitude ~ 30)
        val quietBuf = java.nio.ByteBuffer.allocate(samplesCount * 2).order(java.nio.ByteOrder.LITTLE_ENDIAN)
        for (i in 0 until samplesCount) {
            quietBuf.putShort(if (i % 2 == 0) 30 else -30)
        }
        var gatedQuiet = quietBuf.array()
        repeat(6) {
            gatedQuiet = com.example.dsp.PcmDspProcessor.applyHighPassAndNoiseGate(
                pcmBytes = gatedQuiet,
                sampleRate = sampleRate,
                channels = channels,
                state = state
            )
        }
        assertTrue(state.gateGain < 0.6f)

        // Loud 1kHz signal (~ -6 dBFS, amplitude ~ 16000) opens gate back up
        val loudBuf = java.nio.ByteBuffer.allocate(samplesCount * 2).order(java.nio.ByteOrder.LITTLE_ENDIAN)
        for (i in 0 until samplesCount) {
            val angle = 2.0 * Math.PI * 1000.0 * i / sampleRate
            loudBuf.putShort((kotlin.math.sin(angle) * 16000.0).toInt().toShort())
        }
        repeat(6) {
            com.example.dsp.PcmDspProcessor.applyHighPassAndNoiseGate(
                pcmBytes = loudBuf.array(),
                sampleRate = sampleRate,
                channels = channels,
                state = state
            )
        }
        assertTrue(state.gateGain > 0.9f)
    }

    @Test
    fun playbackQueueHelper_shufflesWithPinnedActiveTrackAndReorders() {
        val ids = listOf(10L, 20L, 30L, 40L, 50L)
        val shuffled = com.example.ui.PlaybackQueueHelper.buildShuffledQueue(ids, activeId = 30L)
        assertEquals(5, shuffled.size)
        assertEquals(30L, shuffled.first())
        assertEquals(ids.toSet(), shuffled.toSet())

        val reordered = com.example.ui.PlaybackQueueHelper.moveItem(ids, fromIndex = 1, toIndex = 3)
        assertEquals(listOf(10L, 30L, 40L, 20L, 50L), reordered)
    }

    @Test
    fun engineRouterAndMergeEstimator_handleMimeAndMergeBytes() {
        assertEquals("audio/flac", com.example.engine.EngineRouter.mimeForExtension("flac"))
        assertEquals("audio/ogg", com.example.engine.EngineRouter.mimeForExtension("ogg"))
        assertEquals("audio/wav", com.example.engine.EngineRouter.mimeForExtension("wav"))
        assertEquals("audio/mpeg", com.example.engine.EngineRouter.mimeForExtension("mp3"))
        assertEquals("audio/mp4", com.example.engine.EngineRouter.mimeForExtension("m4a"))

        val mergedEstimate = com.example.domain.ConversionEstimator.estimateMergeBytes(
            totalDurationMs = 120_000L,
            format = com.example.domain.OutputFormat.M4A,
            bitrateKbps = 192
        )
        assertEquals(2_880_000L, mergedEstimate)
    }
}

