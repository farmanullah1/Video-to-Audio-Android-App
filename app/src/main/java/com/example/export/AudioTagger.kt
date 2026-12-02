package com.example.export

import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Embedded container metadata tagger for WAV (RIFF LIST INFO), MP3 (ID3v2.3),
 * M4A/MP4 (iTunes udta/meta/ilst atoms), FLAC (VorbisComment + PICTURE), and
 * OGG Opus/Vorbis (OpusTags / VorbisComment with full Ogg page CRC-32) without native dependencies.
 */
object AudioTagger {

    fun writeTags(
        file: File,
        formatExt: String,
        title: String,
        artist: String,
        album: String = "",
        genre: String = "",
        year: String = "",
        coverBytes: ByteArray? = null
    ): Boolean {
        if (!file.exists() || !file.canWrite()) return false
        return when (formatExt.lowercase()) {
            "wav" -> writeWavInfoTags(file, title, artist, album, genre, year)
            "mp3" -> writeMp3Id3v23(file, title, artist, album, genre, year, coverBytes)
            "m4a", "mp4", "aac" -> writeMp4IlstTags(file, title, artist, album, genre, year, coverBytes)
            "flac" -> writeFlacTags(file, title, artist, album, genre, year, coverBytes)
            "ogg", "opus" -> writeOggTags(file, title, artist, album, genre, year, coverBytes)
            else -> false
        }
    }

    internal fun writeWavInfoTags(
        file: File,
        title: String,
        artist: String,
        album: String,
        genre: String,
        year: String
    ): Boolean = runCatching {
        val raw = file.readBytes()
        if (raw.size < 44) return false
        val riffTag = String(raw, 0, 4, Charsets.US_ASCII)
        val waveTag = String(raw, 8, 4, Charsets.US_ASCII)
        if (riffTag != "RIFF" || waveTag != "WAVE") return false

        // Walk chunks starting at offset 12, stripping any previous LIST(INFO) chunk
        val keptChunks = ByteArrayOutputStream()
        keptChunks.write(raw, 0, 12)
        var pos = 12
        while (pos + 8 <= raw.size) {
            val chunkId = String(raw, pos, 4, Charsets.US_ASCII)
            val chunkSize = ByteBuffer.wrap(raw, pos + 4, 4).order(ByteOrder.LITTLE_ENDIAN).int
            if (chunkSize < 0 || pos + 8L + chunkSize > raw.size) break
            val paddedSize = chunkSize + (chunkSize and 1)
            val totalChunkLen = (8 + paddedSize).coerceAtMost(raw.size - pos)
            val isInfoList = chunkId == "LIST" &&
                totalChunkLen >= 12 &&
                String(raw, pos + 8, 4, Charsets.US_ASCII) == "INFO"
            if (!isInfoList) {
                keptChunks.write(raw, pos, totalChunkLen)
            }
            pos += totalChunkLen
        }

        val infoSubChunks = ByteArrayOutputStream()
        infoSubChunks.write("INFO".toByteArray(Charsets.US_ASCII))

        fun addInfoField(id: String, value: String) {
            val clean = value.trim()
            if (clean.isEmpty()) return
            val strBytes = clean.toByteArray(Charsets.UTF_8) + byteArrayOf(0)
            infoSubChunks.write(id.toByteArray(Charsets.US_ASCII))
            val lenBuf = ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(strBytes.size).array()
            infoSubChunks.write(lenBuf)
            infoSubChunks.write(strBytes)
            if ((strBytes.size and 1) != 0) infoSubChunks.write(0)
        }

        addInfoField("INAM", title)
        addInfoField("IART", artist)
        addInfoField("IPRD", album)
        addInfoField("IGNR", genre)
        addInfoField("ICRD", year)

        val infoPayload = infoSubChunks.toByteArray()
        if (infoPayload.size > 4) {
            keptChunks.write("LIST".toByteArray(Charsets.US_ASCII))
            keptChunks.write(ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(infoPayload.size).array())
            keptChunks.write(infoPayload)
            if ((infoPayload.size and 1) != 0) keptChunks.write(0)
        }

        val outBytes = keptChunks.toByteArray()
        val riffSizeBytes = ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(outBytes.size - 8).array()
        System.arraycopy(riffSizeBytes, 0, outBytes, 4, 4)

        val tmp = File(file.parentFile, "${file.name}.tag.tmp")
        tmp.writeBytes(outBytes)
        if (!tmp.renameTo(file)) {
            tmp.copyTo(file, overwrite = true)
            tmp.delete()
        }
        true
    }.getOrDefault(false)

    internal fun writeMp3Id3v23(
        file: File,
        title: String,
        artist: String,
        album: String,
        genre: String,
        year: String,
        coverBytes: ByteArray?
    ): Boolean = runCatching {
        val raw = file.readBytes()
        if (raw.size < 16) return false

        var audioOffset = 0
        if (raw.size >= 10 && raw[0] == 'I'.code.toByte() && raw[1] == 'D'.code.toByte() && raw[2] == '3'.code.toByte()) {
            val tagSize = ((raw[6].toInt() and 0x7F) shl 21) or
                ((raw[7].toInt() and 0x7F) shl 14) or
                ((raw[8].toInt() and 0x7F) shl 7) or
                (raw[9].toInt() and 0x7F)
            val endOffset = 10 + tagSize
            if (endOffset in 10 until raw.size) {
                audioOffset = endOffset
            }
        }

        val frames = ByteArrayOutputStream()

        fun writeTextFrame(frameId: String, value: String) {
            val clean = value.trim()
            if (clean.isEmpty()) return
            // Encoding 0x01 = UTF-16 with BOM (UTF-16LE BOM 0xFF 0xFE)
            val textBytes = clean.toByteArray(Charsets.UTF_16LE)
            val payload = ByteArray(3 + textBytes.size)
            payload[0] = 0x01
            payload[1] = 0xFF.toByte()
            payload[2] = 0xFE.toByte()
            System.arraycopy(textBytes, 0, payload, 3, textBytes.size)

            frames.write(frameId.toByteArray(Charsets.US_ASCII))
            frames.write(ByteBuffer.allocate(4).order(ByteOrder.BIG_ENDIAN).putInt(payload.size).array())
            frames.write(byteArrayOf(0, 0)) // flags
            frames.write(payload)
        }

        writeTextFrame("TIT2", title)
        writeTextFrame("TPE1", artist)
        writeTextFrame("TALB", album)
        writeTextFrame("TCON", genre)
        writeTextFrame("TYER", year)

        if (coverBytes != null && coverBytes.isNotEmpty()) {
            val apicPayload = ByteArrayOutputStream()
            apicPayload.write(0x00) // ISO-8859-1 MIME + description
            apicPayload.write("image/jpeg".toByteArray(Charsets.US_ASCII))
            apicPayload.write(0x00)
            apicPayload.write(0x03) // Cover (front)
            apicPayload.write(0x00) // Empty description
            apicPayload.write(coverBytes)
            val payload = apicPayload.toByteArray()
            frames.write("APIC".toByteArray(Charsets.US_ASCII))
            frames.write(ByteBuffer.allocate(4).order(ByteOrder.BIG_ENDIAN).putInt(payload.size).array())
            frames.write(byteArrayOf(0, 0))
            frames.write(payload)
        }

        val frameBytes = frames.toByteArray()
        val tagSize = frameBytes.size
        val synchsafe = byteArrayOf(
            ((tagSize ushr 21) and 0x7F).toByte(),
            ((tagSize ushr 14) and 0x7F).toByte(),
            ((tagSize ushr 7) and 0x7F).toByte(),
            (tagSize and 0x7F).toByte()
        )

        val tmp = File(file.parentFile, "${file.name}.tag.tmp")
        tmp.outputStream().use { os ->
            os.write("ID3".toByteArray(Charsets.US_ASCII))
            os.write(byteArrayOf(0x03, 0x00, 0x00)) // v2.3.0, flags=0
            os.write(synchsafe)
            os.write(frameBytes)
            os.write(raw, audioOffset, raw.size - audioOffset)
        }
        if (!tmp.renameTo(file)) {
            tmp.copyTo(file, overwrite = true)
            tmp.delete()
        }
        true
    }.getOrDefault(false)

    internal fun writeMp4IlstTags(
        file: File,
        title: String,
        artist: String,
        album: String,
        genre: String,
        year: String,
        coverBytes: ByteArray?
    ): Boolean = runCatching {
        val raw = file.readBytes()
        if (raw.size < 24) return false

        // Find top-level moov and mdat positions
        var pos = 0
        var moovStart = -1
        var moovSize = 0
        var mdatStart = -1
        while (pos + 8 <= raw.size) {
            val boxSize = ByteBuffer.wrap(raw, pos, 4).order(ByteOrder.BIG_ENDIAN).int
            val boxType = String(raw, pos + 4, 4, Charsets.US_ASCII)
            if (boxSize < 8 || pos + boxSize.toLong() > raw.size) return false
            if (boxType == "moov") {
                moovStart = pos
                moovSize = boxSize
            } else if (boxType == "mdat") {
                mdatStart = pos
            }
            pos += boxSize
        }
        if (moovStart == -1 || moovSize < 16) return false

        // Parse existing children inside moov, filtering out existing udta
        val moovChildrenWithoutUdta = ByteArrayOutputStream()
        var childPos = moovStart + 8
        val moovEnd = moovStart + moovSize
        while (childPos + 8 <= moovEnd) {
            val childSize = ByteBuffer.wrap(raw, childPos, 4).order(ByteOrder.BIG_ENDIAN).int
            val childType = String(raw, childPos + 4, 4, Charsets.US_ASCII)
            if (childSize < 8 || childPos + childSize > moovEnd) return false
            if (childType != "udta") {
                moovChildrenWithoutUdta.write(raw, childPos, childSize)
            }
            childPos += childSize
        }

        val udtaAtom = buildMp4UdtaAtom(title, artist, album, genre, year, coverBytes)
        val newMoovBody = moovChildrenWithoutUdta.toByteArray() + udtaAtom
        val newMoovSize = 8 + newMoovBody.size
        val sizeDelta = newMoovSize - moovSize

        val newMoovBytes = ByteArray(newMoovSize)
        System.arraycopy(ByteBuffer.allocate(4).order(ByteOrder.BIG_ENDIAN).putInt(newMoovSize).array(), 0, newMoovBytes, 0, 4)
        System.arraycopy("moov".toByteArray(Charsets.US_ASCII), 0, newMoovBytes, 4, 4)
        System.arraycopy(newMoovBody, 0, newMoovBytes, 8, newMoovBody.size)

        // If moov precedes mdat, shift chunk offsets (stco / co64) cleanly inside newMoovBytes
        if (mdatStart > moovStart && sizeDelta != 0) {
            shiftMp4ChunkOffsets(newMoovBytes, 8, newMoovBytes.size, sizeDelta.toLong())
        }

        val tmp = File(file.parentFile, "${file.name}.tag.tmp")
        tmp.outputStream().use { os ->
            os.write(raw, 0, moovStart)
            os.write(newMoovBytes)
            os.write(raw, moovEnd, raw.size - moovEnd)
        }
        if (!tmp.renameTo(file)) {
            tmp.copyTo(file, overwrite = true)
            tmp.delete()
        }
        true
    }.getOrDefault(false)

    private fun buildMp4UdtaAtom(
        title: String,
        artist: String,
        album: String,
        genre: String,
        year: String,
        coverBytes: ByteArray?
    ): ByteArray {
        fun wrapAtom(type: String, payload: ByteArray): ByteArray {
            val out = ByteArray(8 + payload.size)
            System.arraycopy(ByteBuffer.allocate(4).order(ByteOrder.BIG_ENDIAN).putInt(out.size).array(), 0, out, 0, 4)
            System.arraycopy(type.toByteArray(Charsets.ISO_8859_1), 0, out, 4, 4)
            System.arraycopy(payload, 0, out, 8, payload.size)
            return out
        }

        fun wrapTextItem(atomCode: String, text: String): ByteArray {
            val clean = text.trim()
            if (clean.isEmpty()) return ByteArray(0)
            val utf8 = clean.toByteArray(Charsets.UTF_8)
            val dataPayload = ByteArray(8 + utf8.size)
            // flags = 1 (UTF-8 text), locale = 0
            dataPayload[3] = 0x01
            System.arraycopy(utf8, 0, dataPayload, 8, utf8.size)
            return wrapAtom(atomCode, wrapAtom("data", dataPayload))
        }

        val ilstBody = ByteArrayOutputStream()
        ilstBody.write(wrapTextItem("\u00A9nam", title))
        ilstBody.write(wrapTextItem("\u00A9ART", artist))
        ilstBody.write(wrapTextItem("\u00A9alb", album))
        ilstBody.write(wrapTextItem("\u00A9gen", genre))
        ilstBody.write(wrapTextItem("\u00A9day", year))
        if (coverBytes != null && coverBytes.isNotEmpty()) {
            val covrPayload = ByteArray(8 + coverBytes.size)
            covrPayload[3] = 13 // JPEG image type
            System.arraycopy(coverBytes, 0, covrPayload, 8, coverBytes.size)
            ilstBody.write(wrapAtom("covr", wrapAtom("data", covrPayload)))
        }

        // hdlr (33 bytes)
        val hdlrPayload = ByteArray(25)
        System.arraycopy("mdir".toByteArray(Charsets.US_ASCII), 0, hdlrPayload, 4, 4)
        System.arraycopy("appl".toByteArray(Charsets.US_ASCII), 0, hdlrPayload, 8, 4)
        val hdlrAtom = wrapAtom("hdlr", hdlrPayload)
        val ilstAtom = wrapAtom("ilst", ilstBody.toByteArray())

        // meta is a FullBox (4-byte version/flags = 0)
        val metaPayload = ByteArray(4 + hdlrAtom.size + ilstAtom.size)
        System.arraycopy(hdlrAtom, 0, metaPayload, 4, hdlrAtom.size)
        System.arraycopy(ilstAtom, 0, metaPayload, 4 + hdlrAtom.size, ilstAtom.size)
        val metaAtom = wrapAtom("meta", metaPayload)

        return wrapAtom("udta", metaAtom)
    }

    private fun shiftMp4ChunkOffsets(buf: ByteArray, start: Int, end: Int, delta: Long) {
        var pos = start
        while (pos + 8 <= end) {
            val size = ByteBuffer.wrap(buf, pos, 4).order(ByteOrder.BIG_ENDIAN).int
            val type = String(buf, pos + 4, 4, Charsets.US_ASCII)
            if (size < 8 || pos + size > end) return
            when (type) {
                "trak", "mdia", "minf", "stbl" -> {
                    shiftMp4ChunkOffsets(buf, pos + 8, pos + size, delta)
                }
                "stco" -> {
                    if (size >= 16) {
                        val count = ByteBuffer.wrap(buf, pos + 12, 4).order(ByteOrder.BIG_ENDIAN).int
                        var entryPos = pos + 16
                        repeat(count) {
                            if (entryPos + 4 <= pos + size) {
                                val oldOff = ByteBuffer.wrap(buf, entryPos, 4).order(ByteOrder.BIG_ENDIAN).int.toLong() and 0xFFFFFFFFL
                                val updated = (oldOff + delta).toInt()
                                System.arraycopy(
                                    ByteBuffer.allocate(4).order(ByteOrder.BIG_ENDIAN).putInt(updated).array(),
                                    0,
                                    buf,
                                    entryPos,
                                    4
                                )
                                entryPos += 4
                            }
                        }
                    }
                }
                "co64" -> {
                    if (size >= 16) {
                        val count = ByteBuffer.wrap(buf, pos + 12, 4).order(ByteOrder.BIG_ENDIAN).int
                        var entryPos = pos + 16
                        repeat(count) {
                            if (entryPos + 8 <= pos + size) {
                                val oldOff = ByteBuffer.wrap(buf, entryPos, 8).order(ByteOrder.BIG_ENDIAN).long
                                val updated = oldOff + delta
                                System.arraycopy(
                                    ByteBuffer.allocate(8).order(ByteOrder.BIG_ENDIAN).putLong(updated).array(),
                                    0,
                                    buf,
                                    entryPos,
                                    8
                                )
                                entryPos += 8
                            }
                        }
                    }
                }
            }
            pos += size
        }
    }

    internal fun writeFlacTags(
        file: File,
        title: String,
        artist: String,
        album: String,
        genre: String,
        year: String,
        coverBytes: ByteArray?
    ): Boolean = runCatching {
        val raw = file.readBytes()
        if (raw.size < 42) return false
        if (String(raw, 0, 4, Charsets.US_ASCII) != "fLaC") return false

        val keptBlocks = mutableListOf<Pair<Int, ByteArray>>()
        var pos = 4
        var sawStreamInfo = false
        var parsedEnd = false

        while (pos + 4 <= raw.size) {
            val headerByte = raw[pos].toInt() and 0xFF
            val isLast = (headerByte and 0x80) != 0
            val blockType = headerByte and 0x7F
            val length = ((raw[pos + 1].toInt() and 0xFF) shl 16) or
                ((raw[pos + 2].toInt() and 0xFF) shl 8) or
                (raw[pos + 3].toInt() and 0xFF)
            pos += 4
            if (pos + length > raw.size) return false

            if (blockType == 0) sawStreamInfo = true
            val dropBlock = blockType == 4 || // existing VORBIS_COMMENT
                blockType == 1 || // existing PADDING
                (blockType == 6 && coverBytes != null && coverBytes.isNotEmpty())
            if (!dropBlock) {
                keptBlocks.add(blockType to raw.copyOfRange(pos, pos + length))
            }
            pos += length
            if (isLast) {
                parsedEnd = true
                break
            }
        }
        if (!sawStreamInfo || !parsedEnd) return false

        val finalBlocks = mutableListOf<Pair<Int, ByteArray>>()
        // STREAMINFO must remain first block (index 0) per FLAC specification
        val streamInfoIdx = keptBlocks.indexOfFirst { it.first == 0 }
        if (streamInfoIdx < 0) return false
        finalBlocks.add(keptBlocks[streamInfoIdx])

        val vorbisPayload = buildVorbisCommentPayload(
            title = title,
            artist = artist,
            album = album,
            genre = genre,
            year = year,
            pictureBase64 = null
        )
        if (vorbisPayload.isNotEmpty()) {
            finalBlocks.add(4 to vorbisPayload)
        }
        if (coverBytes != null && coverBytes.isNotEmpty()) {
            finalBlocks.add(6 to buildFlacPicturePayload(coverBytes))
        }
        keptBlocks.forEachIndexed { idx, block ->
            if (idx != streamInfoIdx) {
                finalBlocks.add(block)
            }
        }

        val tmp = File(file.parentFile, "${file.name}.tag.tmp")
        tmp.outputStream().use { os ->
            os.write("fLaC".toByteArray(Charsets.US_ASCII))
            finalBlocks.forEachIndexed { idx, (type, payload) ->
                val lastFlag = if (idx == finalBlocks.lastIndex) 0x80 else 0x00
                val len = payload.size
                os.write(
                    byteArrayOf(
                        (lastFlag or (type and 0x7F)).toByte(),
                        ((len ushr 16) and 0xFF).toByte(),
                        ((len ushr 8) and 0xFF).toByte(),
                        (len and 0xFF).toByte()
                    )
                )
                os.write(payload)
            }
            os.write(raw, pos, raw.size - pos)
        }
        if (!tmp.renameTo(file)) {
            tmp.copyTo(file, overwrite = true)
            tmp.delete()
        }
        true
    }.getOrDefault(false)

    internal fun writeOggTags(
        file: File,
        title: String,
        artist: String,
        album: String,
        genre: String,
        year: String,
        coverBytes: ByteArray?
    ): Boolean = runCatching {
        val raw = file.readBytes()
        if (raw.size < 28) return false

        val pages = parseOggPages(raw) ?: return false
        if (pages.size < 2) return false

        val page0Packets = extractOggPagePackets(pages[0]).packets
        if (page0Packets.isEmpty()) return false
        val idHeader = page0Packets[0]
        val isOpus = idHeader.size >= 8 && String(idHeader, 0, 8, Charsets.US_ASCII) == "OpusHead"
        val isVorbis = idHeader.size >= 7 &&
            idHeader[0] == 0x01.toByte() &&
            String(idHeader, 1, 6, Charsets.US_ASCII) == "vorbis"
        if (!isOpus && !isVorbis) return false

        // Collect complete header packets starting from page 1 until Packet 1 (and Packet 2 for Vorbis) finishes.
        val neededPacketsFromPage1 = if (isVorbis) 2 else 1
        val collectedPackets = mutableListOf<ByteArray>()
        val pendingChunk = ByteArrayOutputStream()
        var consumedPageCount = 1

        for (pIdx in 1 until pages.size) {
            val page = pages[pIdx]
            val segLengths = page.segmentTable
            var payloadOff = 0
            for (segLen in segLengths) {
                pendingChunk.write(page.payload, payloadOff, segLen)
                payloadOff += segLen
                if (segLen < 255) {
                    collectedPackets.add(pendingChunk.toByteArray())
                    pendingChunk.reset()
                }
            }
            consumedPageCount = pIdx + 1
            if (pendingChunk.size() == 0 && collectedPackets.size >= neededPacketsFromPage1) {
                break
            }
        }

        if (collectedPackets.isEmpty() || pendingChunk.size() != 0) return false
        val originalComment = collectedPackets[0]
        val commentHeaderValid = if (isOpus) {
            originalComment.size >= 8 && String(originalComment, 0, 8, Charsets.US_ASCII) == "OpusTags"
        } else {
            originalComment.size >= 7 &&
                originalComment[0] == 0x03.toByte() &&
                String(originalComment, 1, 6, Charsets.US_ASCII) == "vorbis"
        }
        if (!commentHeaderValid) return false

        val picBase64 = if (coverBytes != null && coverBytes.isNotEmpty()) {
            encodeBase64(buildFlacPicturePayload(coverBytes))
        } else null

        val vorbisBody = buildVorbisCommentPayload(
            title = title,
            artist = artist,
            album = album,
            genre = genre,
            year = year,
            pictureBase64 = picBase64
        )
        val commentOut = ByteArrayOutputStream().apply {
            if (isOpus) {
                write("OpusTags".toByteArray(Charsets.US_ASCII))
                write(vorbisBody)
            } else {
                write(0x03)
                write("vorbis".toByteArray(Charsets.US_ASCII))
                write(vorbisBody)
                write(0x01) // Vorbis framing bit
            }
        }.toByteArray()

        val rebuiltPackets = mutableListOf(commentOut)
        for (i in 1 until collectedPackets.size) {
            rebuiltPackets.add(collectedPackets[i])
        }

        val serialNo = pages[0].serialNo
        val rebuiltHeaderPages = buildOggPagesFromPackets(
            packets = rebuiltPackets,
            serialNo = serialNo,
            startSeqNo = 1
        )
        var nextSeqNo = 1 + rebuiltHeaderPages.size

        val tmp = File(file.parentFile, "${file.name}.tag.tmp")
        tmp.outputStream().use { os ->
            os.write(pages[0].rawPage)
            for (hp in rebuiltHeaderPages) {
                os.write(hp)
            }
            for (pIdx in consumedPageCount until pages.size) {
                val updatedPage = pages[pIdx].rawPage.copyOf()
                writeIntLe(updatedPage, 18, nextSeqNo++)
                val crc = computeOggCrc32(updatedPage)
                writeIntLe(updatedPage, 22, crc)
                os.write(updatedPage)
            }
        }
        if (!tmp.renameTo(file)) {
            tmp.copyTo(file, overwrite = true)
            tmp.delete()
        }
        true
    }.getOrDefault(false)

    private fun buildVorbisCommentPayload(
        title: String,
        artist: String,
        album: String,
        genre: String,
        year: String,
        pictureBase64: String?
    ): ByteArray {
        val comments = mutableListOf<String>()
        fun addComment(key: String, value: String) {
            val clean = value.trim()
            if (clean.isNotEmpty()) comments.add("$key=$clean")
        }
        addComment("TITLE", title)
        addComment("ARTIST", artist)
        addComment("ALBUM", album)
        addComment("GENRE", genre)
        addComment("DATE", year)
        if (!pictureBase64.isNullOrBlank()) {
            comments.add("METADATA_BLOCK_PICTURE=$pictureBase64")
        }

        val vendor = "VideoToAudioTool".toByteArray(Charsets.UTF_8)
        val out = ByteArrayOutputStream()
        out.write(intLeBytes(vendor.size))
        out.write(vendor)
        out.write(intLeBytes(comments.size))
        for (comment in comments) {
            val bytes = comment.toByteArray(Charsets.UTF_8)
            out.write(intLeBytes(bytes.size))
            out.write(bytes)
        }
        return out.toByteArray()
    }

    private fun buildFlacPicturePayload(coverBytes: ByteArray): ByteArray {
        val isPng = coverBytes.size >= 8 &&
            coverBytes[0] == 0x89.toByte() &&
            coverBytes[1] == 0x50.toByte() &&
            coverBytes[2] == 0x4E.toByte() &&
            coverBytes[3] == 0x47.toByte()
        val mime = (if (isPng) "image/png" else "image/jpeg").toByteArray(Charsets.US_ASCII)

        val out = ByteArrayOutputStream()
        out.write(intBeBytes(3)) // Picture type 3: Cover (front)
        out.write(intBeBytes(mime.size))
        out.write(mime)
        out.write(intBeBytes(0)) // Description length = 0
        out.write(intBeBytes(0)) // Width
        out.write(intBeBytes(0)) // Height
        out.write(intBeBytes(0)) // Color depth
        out.write(intBeBytes(0)) // Indexed colors
        out.write(intBeBytes(coverBytes.size))
        out.write(coverBytes)
        return out.toByteArray()
    }

    private class OggPage(
        val serialNo: Int,
        val segmentTable: IntArray,
        val payload: ByteArray,
        val rawPage: ByteArray
    )

    private class OggPacketExtraction(
        val packets: List<ByteArray>
    )

    private fun parseOggPages(raw: ByteArray): List<OggPage>? {
        val list = mutableListOf<OggPage>()
        var pos = 0
        while (pos < raw.size) {
            if (pos + 27 > raw.size) return null
            if (raw[pos] != 'O'.code.toByte() ||
                raw[pos + 1] != 'g'.code.toByte() ||
                raw[pos + 2] != 'g'.code.toByte() ||
                raw[pos + 3] != 'S'.code.toByte()
            ) {
                return null
            }
            val serialNo = ByteBuffer.wrap(raw, pos + 14, 4).order(ByteOrder.LITTLE_ENDIAN).int
            val numSegs = raw[pos + 26].toInt() and 0xFF
            val tableStart = pos + 27
            if (tableStart + numSegs > raw.size) return null
            val segTable = IntArray(numSegs)
            var payloadLen = 0
            for (i in 0 until numSegs) {
                val len = raw[tableStart + i].toInt() and 0xFF
                segTable[i] = len
                payloadLen += len
            }
            val payloadStart = tableStart + numSegs
            val pageEnd = payloadStart + payloadLen
            if (pageEnd > raw.size) return null
            list.add(
                OggPage(
                    serialNo = serialNo,
                    segmentTable = segTable,
                    payload = raw.copyOfRange(payloadStart, pageEnd),
                    rawPage = raw.copyOfRange(pos, pageEnd)
                )
            )
            pos = pageEnd
        }
        return list
    }

    private fun extractOggPagePackets(page: OggPage): OggPacketExtraction {
        val packets = mutableListOf<ByteArray>()
        val acc = ByteArrayOutputStream()
        var off = 0
        for (len in page.segmentTable) {
            acc.write(page.payload, off, len)
            off += len
            if (len < 255) {
                packets.add(acc.toByteArray())
                acc.reset()
            }
        }
        if (acc.size() > 0) packets.add(acc.toByteArray())
        return OggPacketExtraction(packets)
    }

    private fun buildOggPagesFromPackets(
        packets: List<ByteArray>,
        serialNo: Int,
        startSeqNo: Int
    ): List<ByteArray> {
        val result = mutableListOf<ByteArray>()
        var seqNo = startSeqNo

        val segs = mutableListOf<Int>()
        val payloadBuf = ByteArrayOutputStream()
        var pageContinuation = false

        fun flushPage(continuedNext: Boolean) {
            if (segs.isEmpty()) return
            val payload = payloadBuf.toByteArray()
            val pageLen = 27 + segs.size + payload.size
            val page = ByteArray(pageLen)
            page[0] = 'O'.code.toByte()
            page[1] = 'g'.code.toByte()
            page[2] = 'g'.code.toByte()
            page[3] = 'S'.code.toByte()
            page[4] = 0
            page[5] = if (pageContinuation) 0x01 else 0x00
            // granulePos bytes 6..13 remain 0L for header pages
            writeIntLe(page, 14, serialNo)
            writeIntLe(page, 18, seqNo++)
            page[26] = segs.size.toByte()
            for (i in segs.indices) {
                page[27 + i] = segs[i].toByte()
            }
            System.arraycopy(payload, 0, page, 27 + segs.size, payload.size)
            writeIntLe(page, 22, computeOggCrc32(page))
            result.add(page)

            segs.clear()
            payloadBuf.reset()
            pageContinuation = continuedNext
        }

        for (packet in packets) {
            var offset = 0
            while (true) {
                val remaining = packet.size - offset
                val segLen = minOf(255, remaining)
                if (segs.size == 255) {
                    flushPage(continuedNext = offset > 0)
                }
                segs.add(segLen)
                if (segLen > 0) {
                    payloadBuf.write(packet, offset, segLen)
                    offset += segLen
                }
                if (segLen < 255) {
                    break
                }
            }
        }
        if (segs.isNotEmpty()) {
            flushPage(continuedNext = false)
        }
        return result
    }

    private fun intLeBytes(value: Int): ByteArray =
        ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(value).array()

    private fun intBeBytes(value: Int): ByteArray =
        ByteBuffer.allocate(4).order(ByteOrder.BIG_ENDIAN).putInt(value).array()

    private fun writeIntLe(buf: ByteArray, offset: Int, value: Int) {
        buf[offset] = (value and 0xFF).toByte()
        buf[offset + 1] = ((value ushr 8) and 0xFF).toByte()
        buf[offset + 2] = ((value ushr 16) and 0xFF).toByte()
        buf[offset + 3] = ((value ushr 24) and 0xFF).toByte()
    }

    private val oggCrcTable = IntArray(256).apply {
        for (i in 0 until 256) {
            var r = i shl 24
            for (j in 0 until 8) {
                r = if ((r and Int.MIN_VALUE) != 0) (r shl 1) xor 0x04C11DB7 else (r shl 1)
            }
            this[i] = r
        }
    }

    internal fun computeOggCrc32(page: ByteArray): Int {
        var crc = 0
        for (i in page.indices) {
            val b = if (i in 22..25) 0 else (page[i].toInt() and 0xFF)
            crc = (crc shl 8) xor oggCrcTable[((crc ushr 24) xor b) and 0xFF]
        }
        return crc
    }

    private fun encodeBase64(input: ByteArray): String {
        if (input.isEmpty()) return ""
        val alphabet = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/"
        val sb = StringBuilder(((input.size + 2) / 3) * 4)
        var i = 0
        while (i < input.size) {
            val b0 = input[i].toInt() and 0xFF
            val hasB1 = i + 1 < input.size
            val hasB2 = i + 2 < input.size
            val b1 = if (hasB1) input[i + 1].toInt() and 0xFF else 0
            val b2 = if (hasB2) input[i + 2].toInt() and 0xFF else 0
            val triple = (b0 shl 16) or (b1 shl 8) or b2
            sb.append(alphabet[(triple ushr 18) and 0x3F])
            sb.append(alphabet[(triple ushr 12) and 0x3F])
            sb.append(if (hasB1) alphabet[(triple ushr 6) and 0x3F] else '=')
            sb.append(if (hasB2) alphabet[triple and 0x3F] else '=')
            i += 3
        }
        return sb.toString()
    }
}
