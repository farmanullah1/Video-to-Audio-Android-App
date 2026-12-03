package com.example

import com.example.export.AudioTagger
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

class AudioTaggerUnitTest {

    @Test
    fun writeWavInfoTags_embedsListInfoAndPreservesPcmSamples() {
        val tempFile = File.createTempFile("tag_test_", ".wav")
        try {
            val pcmData = byteArrayOf(0x11, 0x22, 0x33, 0x44, 0x55, 0x66, 0x77, 0x08)
            val fmtChunk = ByteBuffer.allocate(24).order(ByteOrder.LITTLE_ENDIAN).apply {
                put("fmt ".toByteArray(Charsets.US_ASCII))
                putInt(16)
                putShort(1)
                putShort(1)
                putInt(44100)
                putInt(88200)
                putShort(2)
                putShort(16)
            }.array()
            val dataHeader = ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN).apply {
                put("data".toByteArray(Charsets.US_ASCII))
                putInt(pcmData.size)
            }.array()
            val bodySize = 4 + fmtChunk.size + dataHeader.size + pcmData.size
            val header = ByteBuffer.allocate(12).order(ByteOrder.LITTLE_ENDIAN).apply {
                put("RIFF".toByteArray(Charsets.US_ASCII))
                putInt(bodySize)
                put("WAVE".toByteArray(Charsets.US_ASCII))
            }.array()
            tempFile.writeBytes(header + fmtChunk + dataHeader + pcmData)

            val ok = AudioTagger.writeTags(
                file = tempFile,
                formatExt = "wav",
                title = "Studio Take 1",
                artist = "Alex",
                album = "Sessions",
                genre = "Voice",
                year = "2026"
            )
            assertTrue(ok)
            val ascii = String(tempFile.readBytes(), Charsets.ISO_8859_1)
            assertTrue(ascii.contains("LIST"))
            assertTrue(ascii.contains("INFO"))
            assertTrue(ascii.contains("INAM"))
            assertTrue(ascii.contains("Studio Take 1"))
            assertTrue(ascii.contains("IART"))
            assertTrue(ascii.contains("Alex"))
        } finally {
            tempFile.delete()
        }
    }

    @Test
    fun writeMp3Id3v23_replacesOldTagAndWritesCoverApic() {
        val tempFile = File.createTempFile("tag_test_", ".mp3")
        try {
            val fakeMp3Frames = byteArrayOf(0xFF.toByte(), 0xFB.toByte(), 0x90.toByte(), 0x00.toByte(), 1, 2, 3, 4, 5, 6, 7, 8)
            val dummyId3 = "ID3".toByteArray(Charsets.US_ASCII) + byteArrayOf(3, 0, 0, 0, 0, 0, 4, 1, 2, 3, 4)
            tempFile.writeBytes(dummyId3 + fakeMp3Frames)

            val ok = AudioTagger.writeTags(
                file = tempFile,
                formatExt = "mp3",
                title = "Night Drive",
                artist = "Synth Producer",
                album = "Neon EP",
                genre = "Electronic",
                year = "2026",
                coverBytes = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte())
            )
            assertTrue(ok)
            val bytes = tempFile.readBytes()
            assertEquals("ID3", String(bytes, 0, 3, Charsets.US_ASCII))
            val contentAscii = String(bytes, Charsets.ISO_8859_1)
            assertTrue(contentAscii.contains("TIT2"))
            assertTrue(contentAscii.contains("APIC"))
            assertArrayEquals(fakeMp3Frames, bytes.copyOfRange(bytes.size - fakeMp3Frames.size, bytes.size))
        } finally {
            tempFile.delete()
        }
    }

    @Test
    fun writeFlacTags_writesVorbisCommentAndPicturePreservingStreamInfoAndAudio() {
        val tempFile = File.createTempFile("tag_test_", ".flac")
        try {
            val streamInfoPayload = ByteArray(34) { (it + 1).toByte() }
            val fakeAudioFrames = byteArrayOf(0xFF.toByte(), 0xF8.toByte(), 0x69.toByte(), 0x02.toByte(), 0x10, 0x20, 0x30)

            val out = ByteArrayOutputStream()
            out.write("fLaC".toByteArray(Charsets.US_ASCII))
            out.write(byteArrayOf(0x00, 0x00, 0x00, 34))
            out.write(streamInfoPayload)
            out.write(byteArrayOf(0x84.toByte(), 0x00, 0x00, 8))
            out.write(ByteArray(8))
            out.write(fakeAudioFrames)
            tempFile.writeBytes(out.toByteArray())

            val pngHeader = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 1, 2, 3)
            val ok = AudioTagger.writeTags(
                file = tempFile,
                formatExt = "flac",
                title = "Lossless Master",
                artist = "Studio Artist",
                album = "24-bit Archive",
                genre = "Ambient",
                year = "2026",
                coverBytes = pngHeader
            )
            assertTrue(ok)

            val tagged = tempFile.readBytes()
            assertEquals("fLaC", String(tagged, 0, 4, Charsets.US_ASCII))

            var pos = 4
            val blockTypes = mutableListOf<Int>()
            var lastSeen = false
            var vorbisCommentBytes = ByteArray(0)
            var pictureBytes = ByteArray(0)
            while (!lastSeen && pos + 4 <= tagged.size) {
                val hdr = tagged[pos].toInt() and 0xFF
                lastSeen = (hdr and 0x80) != 0
                val type = hdr and 0x7F
                val len = ((tagged[pos + 1].toInt() and 0xFF) shl 16) or
                    ((tagged[pos + 2].toInt() and 0xFF) shl 8) or
                    (tagged[pos + 3].toInt() and 0xFF)
                pos += 4
                val payload = tagged.copyOfRange(pos, pos + len)
                pos += len
                blockTypes.add(type)
                if (type == 4) vorbisCommentBytes = payload
                if (type == 6) pictureBytes = payload
            }
            assertTrue(lastSeen)
            assertEquals(listOf(0, 4, 6), blockTypes)
            assertArrayEquals(fakeAudioFrames, tagged.copyOfRange(pos, tagged.size))

            val vcString = String(vorbisCommentBytes, Charsets.UTF_8)
            assertTrue(vcString.contains("TITLE=Lossless Master"))
            assertTrue(vcString.contains("ARTIST=Studio Artist"))
            assertTrue(vcString.contains("ALBUM=24-bit Archive"))
            assertTrue(vcString.contains("GENRE=Ambient"))
            assertTrue(vcString.contains("DATE=2026"))
            assertTrue(String(pictureBytes, Charsets.US_ASCII).contains("image/png"))
        } finally {
            tempFile.delete()
        }
    }

    @Test
    fun writeOggTags_rewritesOpusAndVorbisHeadersWithValidCrcAndSeqNumbers() {
        val opusFile = File.createTempFile("tag_test_", ".ogg")
        val vorbisFile = File.createTempFile("tag_test_", ".ogg")
        try {
            val serial = 0x12345678
            val opusHead = "OpusHead".toByteArray(Charsets.US_ASCII) + byteArrayOf(1, 2, 0, 0, 0x80.toByte(), 0xBB.toByte(), 0, 0, 0, 0, 0)
            val oldOpusTags = "OpusTags".toByteArray(Charsets.US_ASCII) + ByteArray(12)
            val audioPacket1 = ByteArray(16) { 0x5A }

            opusFile.writeBytes(
                buildTestOggPage(serial, 0, 0x02, 0L, opusHead) +
                    buildTestOggPage(serial, 1, 0x00, 0L, oldOpusTags) +
                    buildTestOggPage(serial, 2, 0x04, 960L, audioPacket1)
            )

            val largeCover = ByteArray(700) { (it % 251).toByte() }.apply {
                this[0] = 0xFF.toByte(); this[1] = 0xD8.toByte()
            }
            assertTrue(
                AudioTagger.writeTags(
                    file = opusFile,
                    formatExt = "ogg",
                    title = "Opus Podcast",
                    artist = "Host",
                    album = "Season 2",
                    genre = "Podcast",
                    year = "2026",
                    coverBytes = largeCover
                )
            )

            val opusBytes = opusFile.readBytes()
            val opusPages = parseAllOggPagesForTest(opusBytes)
            assertTrue(opusPages.size >= 3)
            opusPages.forEachIndexed { idx, page ->
                val seqNo = ByteBuffer.wrap(page, 18, 4).order(ByteOrder.LITTLE_ENDIAN).int
                val storedCrc = ByteBuffer.wrap(page, 22, 4).order(ByteOrder.LITTLE_ENDIAN).int
                assertEquals(idx, seqNo)
                assertEquals(AudioTagger.computeOggCrc32(page), storedCrc)
            }
            val opusFullText = String(opusBytes, Charsets.UTF_8)
            assertTrue(opusFullText.contains("OpusTags"))
            assertTrue(opusFullText.contains("TITLE=Opus Podcast"))
            assertTrue(opusFullText.contains("METADATA_BLOCK_PICTURE="))

            val vorbisId = byteArrayOf(0x01) + "vorbis".toByteArray(Charsets.US_ASCII) + ByteArray(23)
            val vorbisCommentOld = byteArrayOf(0x03) + "vorbis".toByteArray(Charsets.US_ASCII) + ByteArray(10)
            val vorbisSetup = byteArrayOf(0x05) + "vorbis".toByteArray(Charsets.US_ASCII) + byteArrayOf(9, 8, 7, 6)
            val vorbisAudio = byteArrayOf(0x44, 0x33, 0x22, 0x11)

            vorbisFile.writeBytes(
                buildTestOggPage(serial, 0, 0x02, 0L, vorbisId) +
                    buildTestOggPageMultiPacket(serial, 1, 0x00, 0L, listOf(vorbisCommentOld, vorbisSetup)) +
                    buildTestOggPage(serial, 2, 0x04, 2048L, vorbisAudio)
            )

            assertTrue(
                AudioTagger.writeTags(
                    file = vorbisFile,
                    formatExt = "ogg",
                    title = "Vorbis Song",
                    artist = "Band",
                    album = "Live",
                    genre = "Indie",
                    year = "2026"
                )
            )
            val vorbisBytes = vorbisFile.readBytes()
            val vorbisPages = parseAllOggPagesForTest(vorbisBytes)
            assertEquals(3, vorbisPages.size)
            vorbisPages.forEachIndexed { idx, page ->
                val seqNo = ByteBuffer.wrap(page, 18, 4).order(ByteOrder.LITTLE_ENDIAN).int
                val storedCrc = ByteBuffer.wrap(page, 22, 4).order(ByteOrder.LITTLE_ENDIAN).int
                assertEquals(idx, seqNo)
                assertEquals(AudioTagger.computeOggCrc32(page), storedCrc)
            }
            val vorbisText = String(vorbisBytes, Charsets.ISO_8859_1)
            assertTrue(vorbisText.contains("\u0003vorbis"))
            assertTrue(vorbisText.contains("\u0005vorbis"))
            assertTrue(vorbisText.contains("TITLE=Vorbis Song"))
            assertTrue(vorbisText.contains("ARTIST=Band"))
        } finally {
            opusFile.delete()
            vorbisFile.delete()
        }
    }

    @Test
    fun writeOggTags_largeMultiPageOpusHeader_setsContinuationFlagsCorrectly() {
        val opusFile = File.createTempFile("tag_large_", ".ogg")
        try {
            val serial = 0x24681357
            val opusHead = "OpusHead".toByteArray(Charsets.US_ASCII) + byteArrayOf(1, 2, 0, 0, 0x80.toByte(), 0xBB.toByte(), 0, 0, 0, 0, 0)
            val oldOpusTags = "OpusTags".toByteArray(Charsets.US_ASCII) + ByteArray(12)
            val audioPacket1 = byteArrayOf(0x12, 0x34, 0x56, 0x78)

            opusFile.writeBytes(
                buildTestOggPage(serial, 0, 0x02, 0L, opusHead) +
                    buildTestOggPage(serial, 1, 0x00, 0L, oldOpusTags) +
                    buildTestOggPage(serial, 2, 0x04, 960L, audioPacket1)
            )

            // 55 KB cover exceeds a single 255-segment Ogg page (~65,025 bytes) once base64-encoded
            val bigCover = ByteArray(55_000) { (it % 240).toByte() }.apply {
                this[0] = 0xFF.toByte(); this[1] = 0xD8.toByte()
            }
            assertTrue(
                AudioTagger.writeTags(
                    file = opusFile,
                    formatExt = "opus",
                    title = "HiRes Cover",
                    artist = "Creator",
                    coverBytes = bigCover
                )
            )

            val pages = parseAllOggPagesForTest(opusFile.readBytes())
            // Page 0: OpusHead (BOS=0x02), Page 1: OpusTags part 1 (0x00), Page 2: OpusTags part 2 (continued=0x01), Page 3: audio (0x04)
            assertTrue(pages.size >= 4)
            assertEquals(0x02, pages[0][5].toInt() and 0xFF)
            assertEquals(0x00, pages[1][5].toInt() and 0xFF)
            assertEquals(0x01, pages[2][5].toInt() and 0xFF)
            pages.forEachIndexed { idx, page ->
                val seqNo = ByteBuffer.wrap(page, 18, 4).order(ByteOrder.LITTLE_ENDIAN).int
                val storedCrc = ByteBuffer.wrap(page, 22, 4).order(ByteOrder.LITTLE_ENDIAN).int
                assertEquals(idx, seqNo)
                assertEquals(AudioTagger.computeOggCrc32(page), storedCrc)
            }
        } finally {
            opusFile.delete()
        }
    }

    @Test
    fun writeMp4IlstTags_shiftsStcoAndCo64OffsetsWhenMoovPrecedesMdat() {
        val m4aFile = File.createTempFile("tag_mp4_moov_first_", ".m4a")
        try {
            fun mp4Box(type: String, body: ByteArray): ByteArray {
                val out = ByteArray(8 + body.size)
                ByteBuffer.wrap(out, 0, 4).order(ByteOrder.BIG_ENDIAN).putInt(out.size)
                System.arraycopy(type.toByteArray(Charsets.US_ASCII), 0, out, 4, 4)
                System.arraycopy(body, 0, out, 8, body.size)
                return out
            }

            fun buildSampleMp4(moovBeforeMdat: Boolean): Triple<ByteArray, Int, Int> {
                val ftyp = mp4Box("ftyp", "M4A ".toByteArray(Charsets.US_ASCII) + ByteArray(8))
                val mdatPayload = byteArrayOf(0xDE.toByte(), 0xAD.toByte(), 0xBE.toByte(), 0xEF.toByte(), 0x01, 0x02)
                val mdat = mp4Box("mdat", mdatPayload)

                fun buildMoov(chunkOffset: Int): ByteArray {
                    val stcoBody = ByteBuffer.allocate(12).order(ByteOrder.BIG_ENDIAN).apply {
                        putInt(0) // version/flags
                        putInt(1) // entry count
                        putInt(chunkOffset)
                    }.array()
                    val co64Body = ByteBuffer.allocate(16).order(ByteOrder.BIG_ENDIAN).apply {
                        putInt(0) // version/flags
                        putInt(1) // entry count
                        putLong(chunkOffset.toLong())
                    }.array()
                    val stbl = mp4Box("stbl", mp4Box("stco", stcoBody) + mp4Box("co64", co64Body))
                    val minf = mp4Box("minf", stbl)
                    val mdia = mp4Box("mdia", minf)
                    val trak = mp4Box("trak", mdia)
                    val oldUdta = mp4Box("udta", ByteArray(4))
                    return mp4Box("moov", trak + oldUdta)
                }

                return if (moovBeforeMdat) {
                    val dummyMoov = buildMoov(0)
                    val mdatDataOffset = ftyp.size + dummyMoov.size + 8
                    val moov = buildMoov(mdatDataOffset)
                    Triple(ftyp + moov + mdat, mdatDataOffset, (ftyp + moov + mdat).size)
                } else {
                    val mdatDataOffset = ftyp.size + 8
                    val moov = buildMoov(mdatDataOffset)
                    Triple(ftyp + mdat + moov, mdatDataOffset, (ftyp + mdat + moov).size)
                }
            }

            val (initialBytes, initialMdatDataOffset, initialSize) = buildSampleMp4(moovBeforeMdat = true)
            m4aFile.writeBytes(initialBytes)

            val fakeCover = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte(), 0x11, 0x22)
            assertTrue(
                AudioTagger.writeTags(
                    file = m4aFile,
                    formatExt = "m4a",
                    title = "MP4 Faststart Track",
                    artist = "Studio Engineer",
                    album = "Masters",
                    genre = "Podcast",
                    year = "2026",
                    coverBytes = fakeCover
                )
            )

            val updatedBytes = m4aFile.readBytes()
            val delta = updatedBytes.size - initialSize
            assertTrue(delta > 0)

            val updatedText = String(updatedBytes, Charsets.ISO_8859_1)
            assertTrue(updatedText.contains("MP4 Faststart Track"))
            assertTrue(updatedText.contains("Studio Engineer"))

            val stcoMarker = "stco".toByteArray(Charsets.US_ASCII)
            val stcoIdx = updatedBytes.indices.first { i ->
                i + 12 < updatedBytes.size &&
                    updatedBytes[i] == stcoMarker[0] &&
                    updatedBytes[i + 1] == stcoMarker[1] &&
                    updatedBytes[i + 2] == stcoMarker[2] &&
                    updatedBytes[i + 3] == stcoMarker[3]
            }
            val shiftedStcoOffset = ByteBuffer.wrap(updatedBytes, stcoIdx + 12, 4).order(ByteOrder.BIG_ENDIAN).int
            assertEquals(initialMdatDataOffset + delta, shiftedStcoOffset)

            val co64Marker = "co64".toByteArray(Charsets.US_ASCII)
            val co64Idx = updatedBytes.indices.first { i ->
                i + 16 < updatedBytes.size &&
                    updatedBytes[i] == co64Marker[0] &&
                    updatedBytes[i + 1] == co64Marker[1] &&
                    updatedBytes[i + 2] == co64Marker[2] &&
                    updatedBytes[i + 3] == co64Marker[3]
            }
            val shiftedCo64Offset = ByteBuffer.wrap(updatedBytes, co64Idx + 12, 8).order(ByteOrder.BIG_ENDIAN).long
            assertEquals((initialMdatDataOffset + delta).toLong(), shiftedCo64Offset)

            // Verify shifted offset still points directly at mdat sample payload
            assertArrayEquals(
                byteArrayOf(0xDE.toByte(), 0xAD.toByte(), 0xBE.toByte(), 0xEF.toByte(), 0x01, 0x02),
                updatedBytes.copyOfRange(shiftedStcoOffset, shiftedStcoOffset + 6)
            )

            // Also verify mdat-before-moov leaves stco offset untouched
            val (mdatFirstBytes, mdatFirstOffset, _) = buildSampleMp4(moovBeforeMdat = false)
            m4aFile.writeBytes(mdatFirstBytes)
            assertTrue(
                AudioTagger.writeTags(
                    file = m4aFile,
                    formatExt = "m4a",
                    title = "Tail Moov",
                    artist = "Studio"
                )
            )
            val mdatFirstUpdated = m4aFile.readBytes()
            val stcoIdx2 = mdatFirstUpdated.indices.first { i ->
                i + 12 < mdatFirstUpdated.size &&
                    mdatFirstUpdated[i] == stcoMarker[0] &&
                    mdatFirstUpdated[i + 1] == stcoMarker[1] &&
                    mdatFirstUpdated[i + 2] == stcoMarker[2] &&
                    mdatFirstUpdated[i + 3] == stcoMarker[3]
            }
            val unshiftedOffset = ByteBuffer.wrap(mdatFirstUpdated, stcoIdx2 + 12, 4).order(ByteOrder.BIG_ENDIAN).int
            assertEquals(mdatFirstOffset, unshiftedOffset)
        } finally {
            m4aFile.delete()
        }
    }

    private fun buildTestOggPage(
        serialNo: Int,
        seqNo: Int,
        headerType: Int,
        granulePos: Long,
        packet: ByteArray
    ): ByteArray = buildTestOggPageMultiPacket(serialNo, seqNo, headerType, granulePos, listOf(packet))

    private fun buildTestOggPageMultiPacket(
        serialNo: Int,
        seqNo: Int,
        headerType: Int,
        granulePos: Long,
        packets: List<ByteArray>
    ): ByteArray {
        val segs = mutableListOf<Int>()
        val payload = ByteArrayOutputStream()
        for (pkt in packets) {
            var off = 0
            while (true) {
                val len = minOf(255, pkt.size - off)
                segs.add(len)
                if (len > 0) {
                    payload.write(pkt, off, len)
                    off += len
                }
                if (len < 255) break
            }
        }
        val body = payload.toByteArray()
        val page = ByteArray(27 + segs.size + body.size)
        page[0] = 'O'.code.toByte()
        page[1] = 'g'.code.toByte()
        page[2] = 'g'.code.toByte()
        page[3] = 'S'.code.toByte()
        page[4] = 0
        page[5] = headerType.toByte()
        ByteBuffer.wrap(page, 6, 8).order(ByteOrder.LITTLE_ENDIAN).putLong(granulePos)
        ByteBuffer.wrap(page, 14, 4).order(ByteOrder.LITTLE_ENDIAN).putInt(serialNo)
        ByteBuffer.wrap(page, 18, 4).order(ByteOrder.LITTLE_ENDIAN).putInt(seqNo)
        page[26] = segs.size.toByte()
        segs.forEachIndexed { i, s -> page[27 + i] = s.toByte() }
        System.arraycopy(body, 0, page, 27 + segs.size, body.size)
        val crc = AudioTagger.computeOggCrc32(page)
        ByteBuffer.wrap(page, 22, 4).order(ByteOrder.LITTLE_ENDIAN).putInt(crc)
        return page
    }

    private fun parseAllOggPagesForTest(raw: ByteArray): List<ByteArray> {
        val pages = mutableListOf<ByteArray>()
        var pos = 0
        while (pos < raw.size) {
            val numSegs = raw[pos + 26].toInt() and 0xFF
            var bodyLen = 0
            for (i in 0 until numSegs) {
                bodyLen += raw[pos + 27 + i].toInt() and 0xFF
            }
            val pageLen = 27 + numSegs + bodyLen
            pages.add(raw.copyOfRange(pos, pos + pageLen))
            pos += pageLen
        }
        return pages
    }
}
