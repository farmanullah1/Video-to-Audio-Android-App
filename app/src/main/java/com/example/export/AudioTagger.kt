package com.example.export

import java.io.ByteArrayOutputStream
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Embedded container metadata tagger for WAV (RIFF LIST INFO), MP3 (ID3v2.3),
 * and M4A/MP4 (iTunes udta/meta/ilst atoms) without external native dependencies.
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
}
