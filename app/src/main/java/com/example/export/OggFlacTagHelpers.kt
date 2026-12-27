package com.example.export

import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Pure-Kotlin VorbisComment, FLAC PICTURE block, Ogg page framing, CRC-32, and Base64 helpers.
 */
internal object OggFlacTagHelpers {

    class OggPage(
        val serialNo: Int,
        val segmentTable: IntArray,
        val payload: ByteArray,
        val rawPage: ByteArray
    )

    sealed interface OggReadResult {
        data object Eof : OggReadResult
        data object Invalid : OggReadResult
        data class Page(val page: OggPage) : OggReadResult
    }

    class OggPacketExtraction(val packets: List<ByteArray>)

    fun buildVorbisCommentPayload(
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

    fun buildFlacPicturePayload(coverBytes: ByteArray): ByteArray {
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

    fun readNextOggPage(
        input: InputStream,
        readFully: (InputStream, ByteArray, Int, Int) -> Boolean
    ): OggReadResult {
        val hdr = ByteArray(27)
        val firstByte = input.read()
        if (firstByte == -1) return OggReadResult.Eof
        hdr[0] = firstByte.toByte()
        if (!readFully(input, hdr, 1, 26)) return OggReadResult.Invalid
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
        if (numSegs > 0 && !readFully(input, segBytes, 0, numSegs)) return OggReadResult.Invalid
        val segTable = IntArray(numSegs)
        var payloadLen = 0
        for (i in 0 until numSegs) {
            val len = segBytes[i].toInt() and 0xFF
            segTable[i] = len
            payloadLen += len
        }
        val payload = ByteArray(payloadLen)
        if (payloadLen > 0 && !readFully(input, payload, 0, payloadLen)) return OggReadResult.Invalid
        val rawPage = ByteArray(27 + numSegs + payloadLen)
        System.arraycopy(hdr, 0, rawPage, 0, 27)
        if (numSegs > 0) System.arraycopy(segBytes, 0, rawPage, 27, numSegs)
        if (payloadLen > 0) System.arraycopy(payload, 0, rawPage, 27 + numSegs, payloadLen)
        return OggReadResult.Page(OggPage(serialNo, segTable, payload, rawPage))
    }

    fun extractOggPagePackets(page: OggPage): OggPacketExtraction {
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

    fun buildOggPagesFromPackets(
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
            val page = ByteArray(27 + segs.size + payload.size)
            page[0] = 'O'.code.toByte()
            page[1] = 'g'.code.toByte()
            page[2] = 'g'.code.toByte()
            page[3] = 'S'.code.toByte()
            page[4] = 0
            page[5] = if (pageContinuation) 0x01 else 0x00
            writeIntLe(page, 14, serialNo)
            writeIntLe(page, 18, seqNo++)
            page[26] = segs.size.toByte()
            for (i in segs.indices) page[27 + i] = segs[i].toByte()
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
                val segLen = minOf(255, packet.size - offset)
                if (segs.size == 255) flushPage(continuedNext = offset > 0)
                segs.add(segLen)
                if (segLen > 0) {
                    payloadBuf.write(packet, offset, segLen)
                    offset += segLen
                }
                if (segLen < 255) break
            }
        }
        if (segs.isNotEmpty()) flushPage(continuedNext = false)
        return result
    }

    fun intLeBytes(value: Int): ByteArray =
        ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(value).array()

    fun intBeBytes(value: Int): ByteArray =
        ByteBuffer.allocate(4).order(ByteOrder.BIG_ENDIAN).putInt(value).array()

    fun writeIntLe(buf: ByteArray, offset: Int, value: Int) {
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

    fun computeOggCrc32(page: ByteArray): Int {
        var crc = 0
        for (i in page.indices) {
            val b = if (i in 22..25) 0 else (page[i].toInt() and 0xFF)
            crc = (crc shl 8) xor oggCrcTable[((crc ushr 24) xor b) and 0xFF]
        }
        return crc
    }

    fun encodeBase64(input: ByteArray): String {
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
