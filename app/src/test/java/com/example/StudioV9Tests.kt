package com.example

import com.example.data.AudioEntity
import com.example.data.TrackStateCodecs
import com.example.domain.EditHistoryStack
import com.example.domain.EditSnapshot
import com.example.dsp.ChapterMarker
import com.example.dsp.RecorderState
import com.example.export.ChapterAtomWriter
import com.example.export.ZipPackager
import com.example.ui.components.RecorderPostAction
import com.example.ui.library.SmartAutoPlaylist
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.zip.ZipInputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class StudioV9Tests {

    private fun box(type: String, payload: ByteArray): ByteArray {
        val total = 8 + payload.size
        val buf = ByteBuffer.allocate(total).order(ByteOrder.BIG_ENDIAN)
        buf.putInt(total)
        buf.put(type.toByteArray(Charsets.ISO_8859_1))
        buf.put(payload)
        return buf.array()
    }

    private fun buildMinimalMp4(initialChunkOffset: Int): ByteArray {
        val ftyp = box("ftyp", "M4A ".toByteArray() + ByteArray(4) + "M4A ".toByteArray())
        val stcoPayload = ByteBuffer.allocate(12).order(ByteOrder.BIG_ENDIAN).apply {
            putInt(0) // version + flags
            putInt(1) // entry count
            putInt(initialChunkOffset)
        }.array()
        val stco = box("stco", stcoPayload)
        val stbl = box("stbl", stco)
        val minf = box("minf", stbl)
        val mdia = box("mdia", minf)
        val trak = box("trak", mdia)
        val moov = box("moov", trak)
        val mdat = box("mdat", ByteArray(32) { 0x42 })
        return ftyp + moov + mdat
    }

    private fun findStcoOffset(bytes: ByteArray): Int? {
        for (i in 0..bytes.size - 16) {
            if (bytes[i + 4] == 's'.code.toByte() &&
                bytes[i + 5] == 't'.code.toByte() &&
                bytes[i + 6] == 'c'.code.toByte() &&
                bytes[i + 7] == 'o'.code.toByte()
            ) {
                return ByteBuffer.wrap(bytes, i + 16, 4).order(ByteOrder.BIG_ENDIAN).int
            }
        }
        return null
    }

    private fun findTopLevelOffset(bytes: ByteArray, targetType: String): Int? {
        var pos = 0
        while (pos + 8 <= bytes.size) {
            val size = ByteBuffer.wrap(bytes, pos, 4).order(ByteOrder.BIG_ENDIAN).int
            if (size < 8 || pos + size > bytes.size) return null
            val type = String(bytes, pos + 4, 4, Charsets.ISO_8859_1)
            if (type == targetType) return pos
            pos += size
        }
        return null
    }

    @Test
    fun m4aChapterEmbeddingInsertsChplShiftsStcoAndIsIdempotent() {
        val tempFile = File.createTempFile("v9_test_", ".m4a")
        try {
            // Compute exact initial mdat payload offset before writing
            val placeholder = buildMinimalMp4(0)
            val mdatStart = findTopLevelOffset(placeholder, "mdat")!!
            val initialChunkOffset = mdatStart + 8
            tempFile.writeBytes(buildMinimalMp4(initialChunkOffset))

            val chapters = listOf(
                ChapterMarker(1, 0L, 10_000L, "Intro"),
                ChapterMarker(2, 10_000L, 25_000L, "Main Topic")
            )
            val ok = ChapterAtomWriter.embedChaptersInM4a(tempFile, chapters)
            assertTrue(ok)

            val updated = tempFile.readBytes()
            val updatedText = String(updated, Charsets.ISO_8859_1)
            assertTrue(updatedText.contains("udta"))
            assertTrue(updatedText.contains("chpl"))
            assertTrue(updatedText.contains("Main Topic"))

            val newMdatOffset = findTopLevelOffset(updated, "mdat")!! + 8
            val newStco = findStcoOffset(updated)
            assertNotNull(newStco)
            assertEquals(newMdatOffset, newStco)

            // Re-embed with different titles — must replace idempotently and keep stco exact
            val updatedChapters = listOf(
                ChapterMarker(1, 0L, 12_000L, "Opening"),
                ChapterMarker(2, 12_000L, 30_000L, "Deep Dive")
            )
            assertTrue(ChapterAtomWriter.embedChaptersInM4a(tempFile, updatedChapters))
            val twice = tempFile.readBytes()
            val twiceText = String(twice, Charsets.ISO_8859_1)
            assertTrue(twiceText.contains("Deep Dive"))
            assertFalse(twiceText.contains("Main Topic"))
            assertEquals(findTopLevelOffset(twice, "mdat")!! + 8, findStcoOffset(twice))
        } finally {
            tempFile.delete()
        }
    }

    @Test
    fun zipPackagerIncludesChaptersAndShowNotes() {
        val record = AudioEntity(
            id = 1L,
            title = "Studio Episode 9",
            artist = "Host",
            album = "Show",
            genre = "Podcast",
            originalFileName = "ep9.m4a",
            outputFileName = "ep9.m4a",
            filePath = "/nonexistent/ep9.m4a",
            uriString = "content://test/ep9",
            format = "m4a",
            bitrateKbps = 192,
            sampleRateHz = 44100,
            channels = 2,
            durationMs = 120_000L,
            fileSizeBytes = 1024L,
            waveformPoints = "0.2,0.5,0.4",
            transcriptText = "1\n00:00:00,000 --> 00:00:05,000\nWelcome everyone"
        )
        val chapters = listOf(
            ChapterMarker(1, 0L, 45_000L, "Intro"),
            ChapterMarker(2, 45_000L, 120_000L, "Interview")
        )
        val out = ByteArrayOutputStream()
        ZipPackager.writeBundleToStream(record, out, chapters)

        val entries = mutableMapOf<String, String>()
        ZipInputStream(ByteArrayInputStream(out.toByteArray())).use { zis ->
            while (true) {
                val entry = zis.nextEntry ?: break
                entries[entry.name] = zis.readBytes().toString(Charsets.UTF_8)
                zis.closeEntry()
            }
        }
        assertTrue(entries.containsKey("metadata.txt"))
        assertTrue(entries.containsKey("Studio_Episode_9_chapters.txt"))
        assertTrue(entries.containsKey("Studio_Episode_9_shownotes.md"))
        assertTrue(entries["Studio_Episode_9_chapters.txt"]!!.contains("00:45 Interview"))
        assertTrue(entries["Studio_Episode_9_shownotes.md"]!!.contains("Studio Episode 9"))
    }

    @Test
    fun trackStateCodecsRoundTripAndHandleMalformedInput() {
        val posMap = mapOf(1L to 12_345L, 42L to 98_765L)
        val encodedPos = TrackStateCodecs.encodeLongMap(posMap)
        assertEquals(posMap, TrackStateCodecs.decodeLongMap(encodedPos))
        assertTrue(TrackStateCodecs.decodeLongMap("{not json").isEmpty())
        assertTrue(TrackStateCodecs.decodeLongMap("").isEmpty())

        val chaptersMap = mapOf(
            7L to mapOf(0L to "Intro", 30_000L to "Outro"),
            9L to mapOf(10_000L to "Segment A")
        )
        val encodedChapters = TrackStateCodecs.encodeNestedStringMap(chaptersMap)
        assertEquals(chaptersMap, TrackStateCodecs.decodeNestedStringMap(encodedChapters))
        assertTrue(TrackStateCodecs.decodeNestedStringMap("corrupt").isEmpty())
    }

    @Test
    fun editHistoryStackRestoresTrimStartAndEnd() {
        val stack = EditHistoryStack()
        val initial = EditSnapshot(actionLabel = "Initial", trimStartMs = 0L, trimEndMs = 60_000L)
        val trimmed = initial.copy(actionLabel = "Trim", trimStartMs = 5_000L, trimEndMs = 50_000L)
        val nudged = trimmed.copy(actionLabel = "Trim", trimStartMs = 5_100L, trimEndMs = 49_900L)
        stack.reset(initial)
        stack.push(trimmed)
        stack.push(nudged)

        val undo1 = stack.undo()
        assertEquals(5_000L, undo1?.trimStartMs)
        assertEquals(50_000L, undo1?.trimEndMs)

        val undo2 = stack.undo()
        assertEquals(0L, undo2?.trimStartMs)
        assertEquals(60_000L, undo2?.trimEndMs)

        val redo1 = stack.redo()
        assertEquals(5_000L, redo1?.trimStartMs)
        assertEquals(50_000L, redo1?.trimEndMs)
    }

    @Test
    fun recorderMarkersAndPostActionsExposeExpectedDefaults() {
        val state = RecorderState()
        assertTrue(state.markersMs.isEmpty())
        assertEquals(
            listOf(RecorderPostAction.SAVE, RecorderPostAction.CLEAN_PODCAST, RecorderPostAction.OPEN_MIXER),
            RecorderPostAction.entries
        )
    }

    @Test
    fun smartAutoPlaylistsMatchPodcastAndLongClipsAccurately() {
        val podcast = AudioEntity(
            id = 1L,
            title = "Daily Show - Clean Podcast",
            artist = "Host",
            album = "",
            genre = "Podcast",
            originalFileName = "p.m4a",
            outputFileName = "p.m4a",
            filePath = "/tmp/p.m4a",
            uriString = "u1",
            format = "m4a",
            bitrateKbps = 128,
            sampleRateHz = 44100,
            channels = 1,
            durationMs = 900_000L,
            fileSizeBytes = 100L,
            waveformPoints = "0.2"
        )
        assertTrue(SmartAutoPlaylist.PODCAST_MASTERS.matches(podcast))
        assertTrue(SmartAutoPlaylist.LONG_CLIPS.matches(podcast))
        assertFalse(SmartAutoPlaylist.FAVORITES.matches(podcast))
    }
}
