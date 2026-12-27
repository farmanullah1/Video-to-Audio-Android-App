package com.example.export

import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Pure-Kotlin MP4/M4A iTunes `udta/meta/ilst` atom builder and chunk-offset (`stco`/`co64`) shifter.
 */
internal object Mp4TagHelpers {

    fun buildUdtaAtom(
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

    fun shiftChunkOffsets(buf: ByteArray, start: Int, end: Int, delta: Long) {
        var pos = start
        while (pos + 8 <= end) {
            val size = ByteBuffer.wrap(buf, pos, 4).order(ByteOrder.BIG_ENDIAN).int
            val type = String(buf, pos + 4, 4, Charsets.US_ASCII)
            if (size < 8 || pos + size > end) return
            when (type) {
                "trak", "mdia", "minf", "stbl" -> shiftChunkOffsets(buf, pos + 8, pos + size, delta)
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
