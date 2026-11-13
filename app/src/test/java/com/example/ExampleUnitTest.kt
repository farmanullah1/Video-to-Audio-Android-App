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
}
