package com.example

import com.example.ai.AiAudioAssistant
import com.example.ai.AiTrackInsights
import com.example.ai.AudioAiPreparer
import com.example.data.AudioEntity
import com.example.dsp.ChapterMarker
import com.example.export.ZipPackager
import com.example.text.LrcCodec
import com.example.text.SrtCodec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FilterOutputStream
import java.util.zip.ZipInputStream

class AiChunkingAndStreamingZipTest {

    private fun sampleRecord(filePath: String = "/tmp/sample.m4a", durationMs: Long = 1_500_000L): AudioEntity =
        AudioEntity(
            id = 7L,
            title = "Long Podcast",
            artist = "Host",
            album = "Season 3",
            genre = "Podcast",
            originalFileName = "episode.mp4",
            outputFileName = "Long_Podcast.m4a",
            filePath = filePath,
            uriString = "file://$filePath",
            format = "m4a",
            bitrateKbps = 128,
            sampleRateHz = 44100,
            channels = 2,
            durationMs = durationMs,
            fileSizeBytes = 1024L,
            lyricsText = "[00:01.00] Intro line",
            transcriptText = "1\n00:00:01,000 --> 00:00:03,000\nWelcome everyone."
        )

    @Test
    fun computeChunkWindows_handlesSinglePassTailFoldingAndMultiChunk() {
        val shortTrack = AudioAiPreparer.computeChunkWindows(8 * 60_000L)
        assertEquals(listOf(0L to 480_000L), shortTrack)

        val twentyMinWithTinyTail = AudioAiPreparer.computeChunkWindows(20 * 60_000L + 9_000L)
        assertEquals(
            listOf(
                0L to 600_000L,
                600_000L to 1_209_000L
            ),
            twentyMinWithTinyTail
        )

        val twentyFiveMin = AudioAiPreparer.computeChunkWindows(25 * 60_000L)
        assertEquals(
            listOf(
                0L to 600_000L,
                600_000L to 1_200_000L,
                1_200_000L to 1_500_000L
            ),
            twentyFiveMin
        )
    }

    @Test
    fun mergeChunkSrts_shiftsTimestampsDropsInstrumentalFillerAndRenumbers() {
        val chunk1 = """
            1
            00:00:05,000 --> 00:00:09,500
            Opening remarks.

            2
            00:05:10,000 --> 00:05:14,000
            First guest joins.
        """.trimIndent()

        val chunk2 = """
            1
            00:00:00,000 --> 00:00:04,000
            [Instrumental Music]
        """.trimIndent()

        val chunk3 = """
            1
            00:01:02,250 --> 00:01:06,750
            Closing Q&A begins.
        """.trimIndent()

        val merged = SrtCodec.mergeChunkSrts(
            listOf(
                0L to chunk1,
                600_000L to chunk2,
                1_200_000L to chunk3
            )
        )

        val parsed = SrtCodec.parse(merged)
        assertEquals(3, parsed.size)
        assertEquals(listOf(1, 2, 3), parsed.map { it.id })
        assertEquals(5_000L, parsed[0].startMs)
        assertEquals(310_000L, parsed[1].startMs)
        assertEquals(1_262_250L, parsed[2].startMs)
        assertEquals("Closing Q&A begins.", parsed[2].text)
        assertFalse(merged.contains("[Instrumental Music]"))
    }

    @Test
    fun mergeChunkLrcs_shiftsTimestampsAndDeduplicatesHeaders() {
        val chunk1 = """
            [ti:Ignored Title]
            [ar:Ignored Artist]
            [00:12.50] First verse line
        """.trimIndent()

        val chunk2 = """
            [ti:Another Title]
            [01:05.20] Second segment chorus
        """.trimIndent()

        val merged = LrcCodec.mergeChunkLrcs(
            chunks = listOf(0L to chunk1, 600_000L to chunk2),
            title = "My Track",
            artist = "Studio"
        )

        assertTrue(merged.startsWith("[ti:My Track]\n[ar:Studio]\n"))
        assertFalse(merged.contains("Ignored Title"))
        val lines = LrcCodec.parse(merged)
        assertEquals(2, lines.size)
        assertEquals(12_500L, lines[0].startMs)
        assertEquals(665_200L, lines[1].startMs)
        assertEquals("Second segment chorus", lines[1].text)
    }

    @Test
    fun mergeInsightsChunks_combinesTagsMetadataAndChronologicalChapters() {
        val base = sampleRecord(durationMs = 1_500_000L)
        val c1 = AiTrackInsights(
            summary = "Part one introduces the project architecture.",
            suggestedTitle = "Long Podcast",
            suggestedArtist = "",
            suggestedGenre = "General",
            smartTags = listOf("podcast", "architecture", "mobile"),
            chapters = listOf(
                ChapterMarker(index = 1, startMs = 0L, endMs = 300_000L, title = "Intro"),
                ChapterMarker(index = 2, startMs = 300_000L, endMs = 600_000L, title = "Setup")
            )
        )
        val c2 = AiTrackInsights(
            summary = "Part two covers deployment benchmarks.",
            suggestedTitle = "Mobile Architecture Deep Dive",
            suggestedArtist = "Alex & Sam",
            suggestedGenre = "Tech Podcast",
            smartTags = listOf("architecture", "benchmarks", "android"),
            chapters = listOf(
                ChapterMarker(index = 1, startMs = 620_000L, endMs = 1_100_000L, title = "Benchmarks"),
                ChapterMarker(index = 2, startMs = 1_100_000L, endMs = 1_500_000L, title = "Wrap Up")
            )
        )

        val merged = AiAudioAssistant.mergeInsightsChunks(listOf(c1, c2), 1_500_000L, base)
        assertEquals("Mobile Architecture Deep Dive", merged.suggestedTitle)
        assertEquals("Alex & Sam", merged.suggestedArtist)
        assertEquals("Tech Podcast", merged.suggestedGenre)
        assertTrue(merged.summary.contains("Part one"))
        assertTrue(merged.summary.contains("Part two"))
        assertEquals("architecture", merged.smartTags.first())
        assertEquals(4, merged.chapters.size)
        assertEquals(listOf(1, 2, 3, 4), merged.chapters.map { it.index })
        assertEquals(1_500_000L, merged.chapters.last().endMs)
    }

    @Test
    fun writeBundleToStream_streamsValidZipWithoutClosingCallerStream() {
        val audioTmp = File.createTempFile("stream_zip_audio_", ".m4a")
        try {
            val payload = byteArrayOf(0x00, 0x01, 0x02, 0x03, 0x7F)
            audioTmp.writeBytes(payload)
            val record = sampleRecord(filePath = audioTmp.absolutePath)

            val backing = ByteArrayOutputStream()
            var streamClosed = false
            val guarded = object : FilterOutputStream(backing) {
                override fun write(b: ByteArray, off: Int, len: Int) = out.write(b, off, len)
                override fun close() {
                    streamClosed = true
                }
            }

            ZipPackager.writeBundleToStream(record, guarded)
            assertFalse(streamClosed)

            val entries = mutableMapOf<String, ByteArray>()
            ZipInputStream(ByteArrayInputStream(backing.toByteArray())).use { zis ->
                while (true) {
                    val entry = zis.nextEntry ?: break
                    entries[entry.name] = zis.readBytes()
                    zis.closeEntry()
                }
            }

            assertTrue(entries.containsKey("Long_Podcast.m4a"))
            assertTrue(entries.containsKey("Long_Podcast.lrc"))
            assertTrue(entries.containsKey("Long_Podcast.srt"))
            assertTrue(entries.containsKey("metadata.txt"))
            assertEquals(payload.toList(), entries.getValue("Long_Podcast.m4a").toList())
            assertTrue(String(entries.getValue("metadata.txt"), Charsets.UTF_8).contains("Title: Long Podcast"))
        } finally {
            audioTmp.delete()
        }
    }
}
