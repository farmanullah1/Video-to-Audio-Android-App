package com.example.export

import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.ByteArrayOutputStream
import java.io.EOFException
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Embedded container metadata tagger for WAV (RIFF LIST INFO), MP3 (ID3v2.3),
 * M4A/MP4 (iTunes udta/meta/ilst atoms), FLAC (VorbisComment + PICTURE), and
 * OGG Opus/Vorbis (OpusTags / VorbisComment with full Ogg page CRC-32) without native dependencies.
 */
object AudioTagger {

    private const val STREAM_BUF_SIZE = 64 * 1024
    private const val MAX_MOOV_BYTES = 32 * 1024 * 1024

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

    private fun replaceFileFromTemp(tmp: File, target: File) {
        if (!tmp.renameTo(target)) {
            tmp.copyTo(target, overwrite = true)
            tmp.delete()
        }
    }

    private fun copyExactBytes(raf: RandomAccessFile, out: OutputStream, count: Long, buf: ByteArray) {
        var remaining = count
        while (remaining > 0L) {
            val toRead = minOf(buf.size.toLong(), remaining).toInt()
            val read = raf.read(buf, 0, toRead)
            if (read <= 0) throw EOFException("Unexpected end of file while copying bytes")
            out.write(buf, 0, read)
            remaining -= read
        }
    }

    private fun readFullyOrFalse(input: InputStream, dst: ByteArray, offset: Int = 0, len: Int = dst.size): Boolean {
        var total = 0
        while (total < len) {
            val r = input.read(dst, offset + total, len - total)
            if (r <= 0) return false
            total += r
        }
        return true
    }

    private fun skipExact(input: InputStream, count: Long): Boolean {
        var remaining = count
        val discard = ByteArray(minOf(8192L, maxOf(1L, count)).toInt())
        while (remaining > 0L) {
            val r = input.read(discard, 0, minOf(discard.size.toLong(), remaining).toInt())
            if (r <= 0) return false
            remaining -= r
        }
        return true
    }

    internal fun writeWavInfoTags(
        file: File,
        title: String,
        artist: String,
        album: String,
        genre: String,
        year: String
    ): Boolean {
        val tmp = File(file.parentFile, "${file.name}.tag.tmp")
        return runCatching {
            val fileLen = file.length()
            if (fileLen < 44L) return false

            val infoSubChunks = ByteArrayOutputStream()
            infoSubChunks.write("INFO".toByteArray(Charsets.US_ASCII))
            fun addInfoField(id: String, value: String) {
                val clean = value.trim()
                if (clean.isEmpty()) return
                val strBytes = clean.toByteArray(Charsets.UTF_8) + byteArrayOf(0)
                infoSubChunks.write(id.toByteArray(Charsets.US_ASCII))
                infoSubChunks.write(ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(strBytes.size).array())
                infoSubChunks.write(strBytes)
                if ((strBytes.size and 1) != 0) infoSubChunks.write(0)
            }
            addInfoField("INAM", title)
            addInfoField("IART", artist)
            addInfoField("IPRD", album)
            addInfoField("IGNR", genre)
            addInfoField("ICRD", year)
            val infoPayload = infoSubChunks.toByteArray()

            var writtenTotal = 0L
            RandomAccessFile(file, "r").use { raf ->
                val header12 = ByteArray(12)
                raf.readFully(header12)
                val riffTag = String(header12, 0, 4, Charsets.US_ASCII)
                val waveTag = String(header12, 8, 4, Charsets.US_ASCII)
                if (riffTag != "RIFF" || waveTag != "WAVE") return false

                BufferedOutputStream(FileOutputStream(tmp), STREAM_BUF_SIZE).use { os ->
                    os.write(header12)
                    writtenTotal += 12L

                    val chunkHdr = ByteArray(8)
                    val fourBytes = ByteArray(4)
                    val copyBuf = ByteArray(STREAM_BUF_SIZE)
                    var pos = 12L

                    while (pos + 8L <= fileLen) {
                        raf.seek(pos)
                        raf.readFully(chunkHdr)
                        val chunkId = String(chunkHdr, 0, 4, Charsets.US_ASCII)
                        val chunkSize = ByteBuffer.wrap(chunkHdr, 4, 4).order(ByteOrder.LITTLE_ENDIAN).int
                        if (chunkSize < 0 || pos + 8L + chunkSize.toLong() > fileLen) break

                        val paddedSize = chunkSize.toLong() + (chunkSize and 1).toLong()
                        val totalChunkLen = minOf(8L + paddedSize, fileLen - pos)

                        val isInfoList = if (chunkId == "LIST" && totalChunkLen >= 12L) {
                            raf.readFully(fourBytes)
                            String(fourBytes, 0, 4, Charsets.US_ASCII) == "INFO"
                        } else {
                            false
                        }

                        if (!isInfoList) {
                            os.write(chunkHdr)
                            if (chunkId == "LIST" && totalChunkLen >= 12L) {
                                os.write(fourBytes)
                                copyExactBytes(raf, os, totalChunkLen - 12L, copyBuf)
                            } else {
                                copyExactBytes(raf, os, totalChunkLen - 8L, copyBuf)
                            }
                            writtenTotal += totalChunkLen
                        }
                        pos += totalChunkLen
                    }

                    if (infoPayload.size > 4) {
                        os.write("LIST".toByteArray(Charsets.US_ASCII))
                        os.write(ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(infoPayload.size).array())
                        os.write(infoPayload)
                        writtenTotal += 8L + infoPayload.size
                        if ((infoPayload.size and 1) != 0) {
                            os.write(0)
                            writtenTotal += 1L
                        }
                    }
                    os.flush()
                }
            }

            RandomAccessFile(tmp, "rw").use { outRaf ->
                outRaf.seek(4L)
                outRaf.write(ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt((writtenTotal - 8L).toInt()).array())
            }

            replaceFileFromTemp(tmp, file)
            true
        }.getOrElse {
            runCatching { tmp.delete() }
            false
        }
    }

    internal fun writeMp3Id3v23(
        file: File,
        title: String,
        artist: String,
        album: String,
        genre: String,
        year: String,
        coverBytes: ByteArray?
    ): Boolean {
        val tmp = File(file.parentFile, "${file.name}.tag.tmp")
        return runCatching {
            val fileLen = file.length()
            if (fileLen < 16L) return false

            var audioOffset = 0L
            BufferedInputStream(FileInputStream(file), STREAM_BUF_SIZE).use { bis ->
                val head10 = ByteArray(10)
                if (readFullyOrFalse(bis, head10, 0, 10) &&
                    head10[0] == 'I'.code.toByte() &&
                    head10[1] == 'D'.code.toByte() &&
                    head10[2] == '3'.code.toByte()
                ) {
                    val tagSize = ((head10[6].toInt() and 0x7F) shl 21) or
                        ((head10[7].toInt() and 0x7F) shl 14) or
                        ((head10[8].toInt() and 0x7F) shl 7) or
                        (head10[9].toInt() and 0x7F)
                    val endOffset = 10L + tagSize.toLong()
                    if (endOffset in 10L until fileLen) {
                        audioOffset = endOffset
                    }
                }
            }

            val frames = ByteArrayOutputStream()
            fun writeTextFrame(frameId: String, value: String) {
                val clean = value.trim()
                if (clean.isEmpty()) return
                val textBytes = clean.toByteArray(Charsets.UTF_16LE)
                val payload = ByteArray(3 + textBytes.size)
                payload[0] = 0x01
                payload[1] = 0xFF.toByte()
                payload[2] = 0xFE.toByte()
                System.arraycopy(textBytes, 0, payload, 3, textBytes.size)

                frames.write(frameId.toByteArray(Charsets.US_ASCII))
                frames.write(ByteBuffer.allocate(4).order(ByteOrder.BIG_ENDIAN).putInt(payload.size).array())
                frames.write(byteArrayOf(0, 0))
                frames.write(payload)
            }

            writeTextFrame("TIT2", title)
            writeTextFrame("TPE1", artist)
            writeTextFrame("TALB", album)
            writeTextFrame("TCON", genre)
            writeTextFrame("TYER", year)

            if (coverBytes != null && coverBytes.isNotEmpty()) {
                val apicPayload = ByteArrayOutputStream()
                apicPayload.write(0x00)
                apicPayload.write("image/jpeg".toByteArray(Charsets.US_ASCII))
                apicPayload.write(0x00)
                apicPayload.write(0x03)
                apicPayload.write(0x00)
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

            FileInputStream(file).use { fis ->
                if (audioOffset > 0L && !skipExact(fis, audioOffset)) return false
                BufferedOutputStream(FileOutputStream(tmp), STREAM_BUF_SIZE).use { os ->
                    os.write("ID3".toByteArray(Charsets.US_ASCII))
                    os.write(byteArrayOf(0x03, 0x00, 0x00))
                    os.write(synchsafe)
                    os.write(frameBytes)
                    val copyBuf = ByteArray(STREAM_BUF_SIZE)
                    while (true) {
                        val r = fis.read(copyBuf)
                        if (r <= 0) break
                        os.write(copyBuf, 0, r)
                    }
                    os.flush()
                }
            }

            replaceFileFromTemp(tmp, file)
            true
        }.getOrElse {
            runCatching { tmp.delete() }
            false
        }
    }

    internal fun writeMp4IlstTags(
        file: File,
        title: String,
        artist: String,
        album: String,
        genre: String,
        year: String,
        coverBytes: ByteArray?
    ): Boolean {
        val tmp = File(file.parentFile, "${file.name}.tag.tmp")
        return runCatching {
            val fileLen = file.length()
            if (fileLen < 24L) return false

            RandomAccessFile(file, "r").use { raf ->
                var pos = 0L
                var moovStart = -1L
                var moovSize = 0
                var mdatStart = -1L
                val hdr8 = ByteArray(8)
                val size64 = ByteArray(8)

                while (pos + 8L <= fileLen) {
                    raf.seek(pos)
                    raf.readFully(hdr8)
                    val rawSize = ByteBuffer.wrap(hdr8, 0, 4).order(ByteOrder.BIG_ENDIAN).int.toLong() and 0xFFFFFFFFL
                    val boxType = String(hdr8, 4, 4, Charsets.US_ASCII)
                    val boxSize = when {
                        rawSize == 0L -> fileLen - pos
                        rawSize == 1L -> {
                            if (pos + 16L > fileLen) return false
                            raf.readFully(size64)
                            ByteBuffer.wrap(size64).order(ByteOrder.BIG_ENDIAN).long
                        }
                        else -> rawSize
                    }
                    if (boxSize < 8L || pos + boxSize > fileLen) return false
                    if (boxType == "moov") {
                        if (boxSize > MAX_MOOV_BYTES) return false
                        moovStart = pos
                        moovSize = boxSize.toInt()
                    } else if (boxType == "mdat") {
                        mdatStart = pos
                    }
                    pos += boxSize
                }
                if (moovStart < 0L || moovSize < 16) return false

                val moovRaw = ByteArray(moovSize)
                raf.seek(moovStart)
                raf.readFully(moovRaw)

                val moovChildrenWithoutUdta = ByteArrayOutputStream()
                var childPos = 8
                while (childPos + 8 <= moovRaw.size) {
                    val childSize = ByteBuffer.wrap(moovRaw, childPos, 4).order(ByteOrder.BIG_ENDIAN).int
                    val childType = String(moovRaw, childPos + 4, 4, Charsets.US_ASCII)
                    if (childSize < 8 || childPos + childSize > moovRaw.size) return false
                    if (childType != "udta") {
                        moovChildrenWithoutUdta.write(moovRaw, childPos, childSize)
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

                if (mdatStart > moovStart && sizeDelta != 0) {
                    shiftMp4ChunkOffsets(newMoovBytes, 8, newMoovBytes.size, sizeDelta.toLong())
                }

                val moovEnd = moovStart + moovSize.toLong()
                val copyBuf = ByteArray(STREAM_BUF_SIZE)
                BufferedOutputStream(FileOutputStream(tmp), STREAM_BUF_SIZE).use { os ->
                    raf.seek(0L)
                    if (moovStart > 0L) {
                        copyExactBytes(raf, os, moovStart, copyBuf)
                    }
                    os.write(newMoovBytes)
                    raf.seek(moovEnd)
                    val trailing = fileLen - moovEnd
                    if (trailing > 0L) {
                        copyExactBytes(raf, os, trailing, copyBuf)
                    }
                    os.flush()
                }
            }

            replaceFileFromTemp(tmp, file)
            true
        }.getOrElse {
            runCatching { tmp.delete() }
            false
        }
    }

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
            covrPayload[3] = 13
            System.arraycopy(coverBytes, 0, covrPayload, 8, coverBytes.size)
            ilstBody.write(wrapAtom("covr", wrapAtom("data", covrPayload)))
        }

        val hdlrPayload = ByteArray(25)
        System.arraycopy("mdir".toByteArray(Charsets.US_ASCII), 0, hdlrPayload, 4, 4)
        System.arraycopy("appl".toByteArray(Charsets.US_ASCII), 0, hdlrPayload, 8, 4)
        val hdlrAtom = wrapAtom("hdlr", hdlrPayload)
        val ilstAtom = wrapAtom("ilst", ilstBody.toByteArray())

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
    ): Boolean {
        val tmp = File(file.parentFile, "${file.name}.tag.tmp")
        return runCatching {
            val fileLen = file.length()
            if (fileLen < 42L) return false

            BufferedInputStream(FileInputStream(file), STREAM_BUF_SIZE).use { bis ->
                val sig = ByteArray(4)
                if (!readFullyOrFalse(bis, sig, 0, 4) || String(sig, Charsets.US_ASCII) != "fLaC") {
                    return false
                }

                val keptBlocks = mutableListOf<Pair<Int, ByteArray>>()
                var pos = 4L
                var sawStreamInfo = false
                var parsedEnd = false
                val hdr4 = ByteArray(4)

                while (pos + 4L <= fileLen) {
                    if (!readFullyOrFalse(bis, hdr4, 0, 4)) return false
                    val headerByte = hdr4[0].toInt() and 0xFF
                    val isLast = (headerByte and 0x80) != 0
                    val blockType = headerByte and 0x7F
                    val length = ((hdr4[1].toInt() and 0xFF) shl 16) or
                        ((hdr4[2].toInt() and 0xFF) shl 8) or
                        (hdr4[3].toInt() and 0xFF)
                    pos += 4L
                    if (pos + length.toLong() > fileLen) return false

                    if (blockType == 0) sawStreamInfo = true
                    val dropBlock = blockType == 4 ||
                        blockType == 1 ||
                        (blockType == 6 && coverBytes != null && coverBytes.isNotEmpty())
                    if (dropBlock) {
                        if (!skipExact(bis, length.toLong())) return false
                    } else {
                        if (length > 16 * 1024 * 1024) return false
                        val blockPayload = ByteArray(length)
                        if (length > 0 && !readFullyOrFalse(bis, blockPayload, 0, length)) return false
                        keptBlocks.add(blockType to blockPayload)
                    }
                    pos += length.toLong()
                    if (isLast) {
                        parsedEnd = true
                        break
                    }
                }
                if (!sawStreamInfo || !parsedEnd) return false

                val finalBlocks = mutableListOf<Pair<Int, ByteArray>>()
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

                BufferedOutputStream(FileOutputStream(tmp), STREAM_BUF_SIZE).use { os ->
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
                    val copyBuf = ByteArray(STREAM_BUF_SIZE)
                    while (true) {
                        val r = bis.read(copyBuf)
                        if (r <= 0) break
                        os.write(copyBuf, 0, r)
                    }
                    os.flush()
                }
            }

            replaceFileFromTemp(tmp, file)
            true
        }.getOrElse {
            runCatching { tmp.delete() }
            false
        }
    }

    internal fun writeOggTags(
        file: File,
        title: String,
        artist: String,
        album: String,
        genre: String,
        year: String,
        coverBytes: ByteArray?
    ): Boolean {
        val tmp = File(file.parentFile, "${file.name}.tag.tmp")
        return runCatching {
            if (file.length() < 28L) return false

            BufferedInputStream(FileInputStream(file), STREAM_BUF_SIZE).use { bis ->
                val page0 = readNextOggPage(bis) as? OggReadResult.Page ?: return false
                val page0Packets = extractOggPagePackets(page0.page).packets
                if (page0Packets.isEmpty()) return false
                val idHeader = page0Packets[0]
                val isOpus = idHeader.size >= 8 && String(idHeader, 0, 8, Charsets.US_ASCII) == "OpusHead"
                val isVorbis = idHeader.size >= 7 &&
                    idHeader[0] == 0x01.toByte() &&
                    String(idHeader, 1, 6, Charsets.US_ASCII) == "vorbis"
                if (!isOpus && !isVorbis) return false

                val neededPacketsFromPage1 = if (isVorbis) 2 else 1
                val collectedPackets = mutableListOf<ByteArray>()
                val pendingChunk = ByteArrayOutputStream()

                while (true) {
                    val next = readNextOggPage(bis)
                    if (next !is OggReadResult.Page) return false
                    val page = next.page
                    var payloadOff = 0
                    for (segLen in page.segmentTable) {
                        pendingChunk.write(page.payload, payloadOff, segLen)
                        payloadOff += segLen
                        if (segLen < 255) {
                            collectedPackets.add(pendingChunk.toByteArray())
                            pendingChunk.reset()
                        }
                    }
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
                        write(0x01)
                    }
                }.toByteArray()

                val rebuiltPackets = mutableListOf(commentOut)
                for (i in 1 until collectedPackets.size) {
                    rebuiltPackets.add(collectedPackets[i])
                }

                val serialNo = page0.page.serialNo
                val rebuiltHeaderPages = buildOggPagesFromPackets(
                    packets = rebuiltPackets,
                    serialNo = serialNo,
                    startSeqNo = 1
                )
                var nextSeqNo = 1 + rebuiltHeaderPages.size

                BufferedOutputStream(FileOutputStream(tmp), STREAM_BUF_SIZE).use { os ->
                    os.write(page0.page.rawPage)
                    for (hp in rebuiltHeaderPages) {
                        os.write(hp)
                    }
                    while (true) {
                        when (val res = readNextOggPage(bis)) {
                            is OggReadResult.Eof -> break
                            is OggReadResult.Invalid -> return false
                            is OggReadResult.Page -> {
                                val updatedPage = res.page.rawPage
                                writeIntLe(updatedPage, 18, nextSeqNo++)
                                val crc = computeOggCrc32(updatedPage)
                                writeIntLe(updatedPage, 22, crc)
                                os.write(updatedPage)
                            }
                        }
                    }
                    os.flush()
                }
            }

            replaceFileFromTemp(tmp, file)
            true
        }.getOrElse {
            runCatching { tmp.delete() }
            false
        }
    }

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
        out.write(intBeBytes(3))
        out.write(intBeBytes(mime.size))
        out.write(mime)
        out.write(intBeBytes(0))
        out.write(intBeBytes(0))
        out.write(intBeBytes(0))
        out.write(intBeBytes(0))
        out.write(intBeBytes(0))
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

    private sealed interface OggReadResult {
        data object Eof : OggReadResult
        data object Invalid : OggReadResult
        data class Page(val page: OggPage) : OggReadResult
    }

    private class OggPacketExtraction(
        val packets: List<ByteArray>
    )

    private fun readNextOggPage(input: InputStream): OggReadResult {
        val hdr = ByteArray(27)
        val firstByte = input.read()
        if (firstByte == -1) return OggReadResult.Eof
        hdr[0] = firstByte.toByte()
        if (!readFullyOrFalse(input, hdr, 1, 26)) return OggReadResult.Invalid
        if (hdr[0] != 'O'.code.toByte() ||
            hdr[1] != 'g'.code.toByte() ||
            hdr[2] != 'g'.code.toByte() ||
            hdr[3] != 'S'.code.toByte()
        ) {
            return OggReadResult.Invalid
        }
        val serialNo = ByteBuffer.wrap(hdr, 14, 4).order(ByteOrder.LITTLE_ENDIAN).int
        val numSegs = hdr[26].toInt() and 0xFF
        val segBytes = ByteArray(numSegs)
        if (numSegs > 0 && !readFullyOrFalse(input, segBytes, 0, numSegs)) {
            return OggReadResult.Invalid
        }
        val segTable = IntArray(numSegs)
        var payloadLen = 0
        for (i in 0 until numSegs) {
            val len = segBytes[i].toInt() and 0xFF
            segTable[i] = len
            payloadLen += len
        }
        val payload = ByteArray(payloadLen)
        if (payloadLen > 0 && !readFullyOrFalse(input, payload, 0, payloadLen)) {
            return OggReadResult.Invalid
        }
        val rawPage = ByteArray(27 + numSegs + payloadLen)
        System.arraycopy(hdr, 0, rawPage, 0, 27)
        if (numSegs > 0) System.arraycopy(segBytes, 0, rawPage, 27, numSegs)
        if (payloadLen > 0) System.arraycopy(payload, 0, rawPage, 27 + numSegs, payloadLen)
        return OggReadResult.Page(
            OggPage(
                serialNo = serialNo,
                segmentTable = segTable,
                payload = payload,
                rawPage = rawPage
            )
        )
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
