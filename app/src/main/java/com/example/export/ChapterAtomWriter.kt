package com.example.export

import com.example.dsp.ChapterMarker
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.charset.StandardCharsets

/**
 * Pure-Kotlin chapter marker framing helpers:
 * - ID3v2.3 `CHAP` + `CTOC` frames for MP3 files.
 * - Nero `chpl` atom payload for MP4/M4A files (100-nanosecond timestamps).
 */
object ChapterAtomWriter {

    fun buildId3ChapterFrames(chapters: List<ChapterMarker>, totalDurationMs: Long): ByteArray {
        val valid = chapters
            .filter { it.title.isNotBlank() }
            .sortedBy { it.startMs }
        if (valid.isEmpty()) return ByteArray(0)

        val out = ByteArrayOutputStream()
        val ids = mutableListOf<String>()

        // CTOC frame referencing all CHAP element IDs
        valid.forEachIndexed { idx, _ -> ids.add("chp${idx + 1}") }
        val ctocBody = ByteArrayOutputStream().apply {
            write("toc".toByteArray(StandardCharsets.ISO_8859_1))
            write(0x00)
            write(0x03) // top-level + ordered flags
            write(ids.size.coerceAtMost(255))
            ids.take(255).forEach { id ->
                write(id.toByteArray(StandardCharsets.ISO_8859_1))
                write(0x00)
            }
        }.toByteArray()
        writeId3Frame(out, "CTOC", ctocBody)

        // Individual CHAP frames
        val safeTotal = totalDurationMs.coerceAtLeast(1L)
        valid.take(255).forEachIndexed { idx, chapter ->
            val start = chapter.startMs.coerceIn(0L, safeTotal)
            val end = if (idx < valid.lastIndex) {
                valid[idx + 1].startMs.coerceIn(start, safeTotal)
            } else {
                safeTotal
            }
            val tit2Payload = encodeId3TextFrame("TIT2", chapter.title.take(120))
            val chapBody = ByteArrayOutputStream().apply {
                write(ids[idx].toByteArray(StandardCharsets.ISO_8859_1))
                write(0x00)
                write(be32(start.toInt()))
                write(be32(end.toInt()))
                write(be32(0xFFFFFFFF.toInt())) // start offset unused
                write(be32(0xFFFFFFFF.toInt())) // end offset unused
                write(tit2Payload)
            }.toByteArray()
            writeId3Frame(out, "CHAP", chapBody)
        }
        return out.toByteArray()
    }

    /**
     * Injects ID3v2.3 chapter frames into an MP3 file by appending them inside the existing ID3v2
     * tag (or creating a new minimal ID3v2.3 header). Returns true if updated successfully.
     */
    fun embedChaptersInMp3(file: File, chapters: List<ChapterMarker>, totalDurationMs: Long): Boolean {
        if (!file.exists() || chapters.isEmpty()) return false
        val frames = buildId3ChapterFrames(chapters, totalDurationMs)
        if (frames.isEmpty()) return false
        return runCatching {
            val original = file.readBytes()
            val hasId3 = original.size >= 10 &&
                original[0] == 'I'.code.toByte() &&
                original[1] == 'D'.code.toByte() &&
                original[2] == '3'.code.toByte()
            val audioOffset = if (hasId3) {
                val tagSize = decodeSyncSafe(original, 6)
                (10 + tagSize).coerceAtMost(original.size)
            } else 0

            val existingFrames = if (hasId3 && audioOffset > 10) {
                original.copyOfRange(10, audioOffset)
            } else ByteArray(0)

            val mergedFrames = existingFrames + frames
            val header = ByteArray(10)
            header[0] = 'I'.code.toByte()
            header[1] = 'D'.code.toByte()
            header[2] = '3'.code.toByte()
            header[3] = 0x03 // ID3v2.3
            header[4] = 0x00
            header[5] = 0x00
            val sync = encodeSyncSafe(mergedFrames.size)
            System.arraycopy(sync, 0, header, 6, 4)

            val tmp = File(file.parentFile, "${file.name}.chap.tmp")
            tmp.outputStream().use { fos ->
                fos.write(header)
                fos.write(mergedFrames)
                fos.write(original, audioOffset, original.size - audioOffset)
            }
            if (tmp.length() > original.size) {
                tmp.copyTo(file, overwrite = true)
            }
            tmp.delete()
            true
        }.getOrDefault(false)
    }

    /**
     * Builds a Nero MP4 `chpl` atom box containing ordered chapter markers (100ns tick units).
     */
    fun buildMp4ChplAtom(chapters: List<ChapterMarker>): ByteArray {
        val valid = chapters.filter { it.title.isNotBlank() }.sortedBy { it.startMs }.take(255)
        if (valid.isEmpty()) return ByteArray(0)
        val body = ByteArrayOutputStream().apply {
            write(byteArrayOf(0x01, 0x00, 0x00, 0x00)) // version 1, flags 0
            write(byteArrayOf(0x00, 0x00, 0x00, 0x00)) // reserved
            write(valid.size)
            for (ch in valid) {
                val ticks100ns = ch.startMs.coerceAtLeast(0L) * 10_000L
                val titleBytes = ch.title.take(120).toByteArray(StandardCharsets.UTF_8)
                val len = titleBytes.size.coerceAtMost(255)
                write(be64(ticks100ns))
                write(len)
                write(titleBytes, 0, len)
            }
        }.toByteArray()
        val totalSize = 8 + body.size
        return ByteBuffer.allocate(totalSize)
            .order(ByteOrder.BIG_ENDIAN)
            .putInt(totalSize)
            .put("chpl".toByteArray(StandardCharsets.ISO_8859_1))
            .put(body)
            .array()
    }

    /**
     * Embeds Nero `chpl` chapters inside an MP4/M4A container's `moov/udta` box.
     * Safely adjusts `stco`/`co64` chunk offsets whenever `moov` appears before `mdat`.
     */
    fun embedChaptersInM4a(file: File, chapters: List<ChapterMarker>): Boolean {
        if (!file.exists() || chapters.isEmpty()) return false
        val chplAtom = buildMp4ChplAtom(chapters)
        if (chplAtom.isEmpty()) return false

        return runCatching {
            val original = file.readBytes()
            val boxes = parseTopLevelBoxes(original)
            val moovBox = boxes.firstOrNull { it.type == "moov" } ?: return false
            val mdatBox = boxes.firstOrNull { it.type == "mdat" }

            val moovBody = original.copyOfRange(moovBox.dataStart, moovBox.end)
            val updatedMoovBody = upsertUdtaChpl(moovBody, chplAtom)
            val delta = updatedMoovBody.size - moovBody.size

            val finalMoovBody = if (mdatBox != null && moovBox.start < mdatBox.start && delta != 0) {
                adjustChunkOffsets(updatedMoovBody, delta)
            } else {
                updatedMoovBody
            }
            val newMoov = wrapBox("moov", finalMoovBody)

            val tmp = File(file.parentFile, "${file.name}.m4a.tmp")
            tmp.outputStream().use { fos ->
                for (box in boxes) {
                    if (box.type == "moov") {
                        fos.write(newMoov)
                    } else {
                        fos.write(original, box.start, box.end - box.start)
                    }
                }
            }
            if (tmp.length() >= original.size) {
                tmp.copyTo(file, overwrite = true)
            }
            tmp.delete()
            true
        }.getOrDefault(false)
    }

    private data class Mp4Box(val type: String, val start: Int, val dataStart: Int, val end: Int)

    private fun parseTopLevelBoxes(bytes: ByteArray): List<Mp4Box> {
        val result = mutableListOf<Mp4Box>()
        var pos = 0
        while (pos + 8 <= bytes.size) {
            val rawSize = readU32BE(bytes, pos)
            val type = String(bytes, pos + 4, 4, StandardCharsets.ISO_8859_1)
            val (boxSize, headerSize) = when (rawSize) {
                0L -> (bytes.size - pos).toLong() to 8
                1L -> {
                    if (pos + 16 > bytes.size) break
                    readI64BE(bytes, pos + 8) to 16
                }
                else -> rawSize to 8
            }
            if (boxSize < headerSize || pos + boxSize > bytes.size) break
            result.add(Mp4Box(type, pos, pos + headerSize, (pos + boxSize).toInt()))
            pos += boxSize.toInt()
        }
        return result
    }

    private fun upsertUdtaChpl(moovBody: ByteArray, chplAtom: ByteArray): ByteArray {
        val children = parseTopLevelBoxes(moovBody)
        val out = ByteArrayOutputStream()
        var wroteUdta = false
        for (child in children) {
            if (child.type == "udta") {
                val udtaChildren = parseTopLevelBoxes(moovBody.copyOfRange(child.dataStart, child.end))
                val udtaBody = moovBody.copyOfRange(child.dataStart, child.end)
                val newUdtaOut = ByteArrayOutputStream()
                for (sub in udtaChildren) {
                    if (sub.type != "chpl") {
                        newUdtaOut.write(udtaBody, sub.start, sub.end - sub.start)
                    }
                }
                newUdtaOut.write(chplAtom)
                out.write(wrapBox("udta", newUdtaOut.toByteArray()))
                wroteUdta = true
            } else {
                out.write(moovBody, child.start, child.end - child.start)
            }
        }
        if (!wroteUdta) {
            out.write(wrapBox("udta", chplAtom))
        }
        return out.toByteArray()
    }

    private fun adjustChunkOffsets(moovBody: ByteArray, delta: Int): ByteArray {
        val copy = moovBody.copyOf()
        val containerTypes = setOf("trak", "mdia", "minf", "stbl")

        fun recurse(start: Int, end: Int) {
            var pos = start
            while (pos + 8 <= end) {
                val size = readU32BE(copy, pos).toInt()
                if (size < 8 || pos + size > end) break
                val type = String(copy, pos + 4, 4, StandardCharsets.ISO_8859_1)
                when (type) {
                    in containerTypes -> recurse(pos + 8, pos + size)
                    "stco" -> {
                        if (pos + 16 <= pos + size) {
                            val entryCount = readU32BE(copy, pos + 12).toInt()
                            for (i in 0 until entryCount) {
                                val off = pos + 16 + i * 4
                                if (off + 4 <= pos + size) {
                                    val nextVal = (readU32BE(copy, off) + delta).coerceAtLeast(0L)
                                    writeU32BE(copy, off, nextVal)
                                }
                            }
                        }
                    }
                    "co64" -> {
                        if (pos + 16 <= pos + size) {
                            val entryCount = readU32BE(copy, pos + 12).toInt()
                            for (i in 0 until entryCount) {
                                val off = pos + 16 + i * 8
                                if (off + 8 <= pos + size) {
                                    val nextVal = (readI64BE(copy, off) + delta).coerceAtLeast(0L)
                                    writeI64BE(copy, off, nextVal)
                                }
                            }
                        }
                    }
                }
                pos += size
            }
        }
        recurse(0, copy.size)
        return copy
    }

    private fun wrapBox(type: String, body: ByteArray): ByteArray =
        ByteBuffer.allocate(8 + body.size)
            .order(ByteOrder.BIG_ENDIAN)
            .putInt(8 + body.size)
            .put(type.toByteArray(StandardCharsets.ISO_8859_1), 0, 4)
            .put(body)
            .array()

    private fun readU32BE(bytes: ByteArray, offset: Int): Long =
        ((bytes[offset].toLong() and 0xFF) shl 24) or
            ((bytes[offset + 1].toLong() and 0xFF) shl 16) or
            ((bytes[offset + 2].toLong() and 0xFF) shl 8) or
            (bytes[offset + 3].toLong() and 0xFF)

    private fun readI64BE(bytes: ByteArray, offset: Int): Long =
        ByteBuffer.wrap(bytes, offset, 8).order(ByteOrder.BIG_ENDIAN).long

    private fun writeU32BE(bytes: ByteArray, offset: Int, value: Long) {
        bytes[offset] = ((value shr 24) and 0xFF).toByte()
        bytes[offset + 1] = ((value shr 16) and 0xFF).toByte()
        bytes[offset + 2] = ((value shr 8) and 0xFF).toByte()
        bytes[offset + 3] = (value and 0xFF).toByte()
    }

    private fun writeI64BE(bytes: ByteArray, offset: Int, value: Long) {
        val bb = ByteBuffer.allocate(8).order(ByteOrder.BIG_ENDIAN).putLong(value).array()
        System.arraycopy(bb, 0, bytes, offset, 8)
    }

    private fun writeId3Frame(out: ByteArrayOutputStream, id: String, body: ByteArray) {
        out.write(id.toByteArray(StandardCharsets.ISO_8859_1), 0, 4)
        out.write(be32(body.size))
        out.write(byteArrayOf(0x00, 0x00)) // flags
        out.write(body)
    }

    private fun encodeId3TextFrame(id: String, value: String): ByteArray {
        val text = value.toByteArray(StandardCharsets.ISO_8859_1)
        val body = ByteArray(1 + text.size)
        body[0] = 0x00 // ISO-8859-1
        System.arraycopy(text, 0, body, 1, text.size)
        val out = ByteArrayOutputStream()
        writeId3Frame(out, id, body)
        return out.toByteArray()
    }

    private fun be32(value: Int): ByteArray =
        ByteBuffer.allocate(4).order(ByteOrder.BIG_ENDIAN).putInt(value).array()

    private fun be64(value: Long): ByteArray =
        ByteBuffer.allocate(8).order(ByteOrder.BIG_ENDIAN).putLong(value).array()

    private fun encodeSyncSafe(value: Int): ByteArray = byteArrayOf(
        ((value shr 21) and 0x7F).toByte(),
        ((value shr 14) and 0x7F).toByte(),
        ((value shr 7) and 0x7F).toByte(),
        (value and 0x7F).toByte()
    )

    private fun decodeSyncSafe(bytes: ByteArray, offset: Int): Int =
        ((bytes[offset].toInt() and 0x7F) shl 21) or
            ((bytes[offset + 1].toInt() and 0x7F) shl 14) or
            ((bytes[offset + 2].toInt() and 0x7F) shl 7) or
            (bytes[offset + 3].toInt() and 0x7F)
}
