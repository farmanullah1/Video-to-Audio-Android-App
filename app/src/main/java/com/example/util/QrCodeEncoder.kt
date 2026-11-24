package com.example.util

import kotlin.math.abs

/**
 * Self-contained pure-Kotlin ISO/IEC 18004 Byte-mode QR Code encoder (Versions 1–6, ECC-M)
 * with GF(256) Reed-Solomon error correction and 8-mask penalty evaluation.
 */
object QrCodeEncoder {

    private data class VersionSpec(
        val version: Int,
        val size: Int,
        val totalCodewords: Int,
        val dataCodewords: Int,
        val ecCodewordsPerBlock: Int,
        val blocks: Int,
        val alignmentCenters: IntArray
    )

    private val VERSIONS_ECC_M = listOf(
        VersionSpec(1, 21, 26, 16, 10, 1, intArrayOf()),
        VersionSpec(2, 25, 44, 28, 16, 1, intArrayOf(6, 18)),
        VersionSpec(3, 29, 70, 44, 26, 1, intArrayOf(6, 22)),
        VersionSpec(4, 33, 100, 64, 18, 2, intArrayOf(6, 26)),
        VersionSpec(5, 37, 134, 86, 24, 2, intArrayOf(6, 30)),
        VersionSpec(6, 41, 172, 108, 16, 4, intArrayOf(6, 34))
    )

    private val GF_EXP = IntArray(512)
    private val GF_LOG = IntArray(256)

    init {
        var x = 1
        for (i in 0 until 255) {
            GF_EXP[i] = x
            GF_LOG[x] = i
            x = x shl 1
            if ((x and 0x100) != 0) {
                x = x xor 0x11D
            }
        }
        for (i in 255 until 512) {
            GF_EXP[i] = GF_EXP[i - 255]
        }
    }

    fun encode(text: String): Array<BooleanArray>? {
        val payload = text.toByteArray(Charsets.UTF_8)
        if (payload.isEmpty()) return null

        val spec = VERSIONS_ECC_M.firstOrNull { payload.size + 2 <= it.dataCodewords } ?: return null
        val dataCodewords = buildDataCodewords(payload, spec)
        val interleaved = buildInterleavedStream(dataCodewords, spec)

        val size = spec.size
        val modules = Array(size) { BooleanArray(size) }
        val isFunction = Array(size) { BooleanArray(size) }

        drawFunctionPatterns(modules, isFunction, spec)
        drawCodewords(modules, isFunction, interleaved, size)

        var bestMask = 0
        var bestPenalty = Int.MAX_VALUE
        for (mask in 0 until 8) {
            applyMask(modules, isFunction, size, mask)
            drawFormatBits(modules, size, mask)
            val penalty = computePenalty(modules, size)
            if (penalty < bestPenalty) {
                bestPenalty = penalty
                bestMask = mask
            }
            applyMask(modules, isFunction, size, mask) // revert XOR
        }

        applyMask(modules, isFunction, size, bestMask)
        drawFormatBits(modules, size, bestMask)
        return modules
    }

    private fun buildDataCodewords(payload: ByteArray, spec: VersionSpec): IntArray {
        val bitList = ArrayList<Int>(spec.dataCodewords * 8)

        fun appendBits(value: Int, count: Int) {
            for (i in count - 1 downTo 0) {
                bitList.add((value ushr i) and 1)
            }
        }

        // Byte mode indicator (0100) + 8-bit character count (versions 1..9)
        appendBits(0b0100, 4)
        appendBits(payload.size, 8)
        for (b in payload) {
            appendBits(b.toInt() and 0xFF, 8)
        }

        val maxBits = spec.dataCodewords * 8
        val terminatorBits = minOf(4, maxBits - bitList.size)
        repeat(terminatorBits) { bitList.add(0) }
        while (bitList.size % 8 != 0) {
            bitList.add(0)
        }

        val result = IntArray(spec.dataCodewords)
        var byteIdx = 0
        var i = 0
        while (i < bitList.size && byteIdx < result.size) {
            var v = 0
            for (b in 0 until 8) {
                v = (v shl 1) or bitList[i + b]
            }
            result[byteIdx++] = v
            i += 8
        }

        var padSwitch = true
        while (byteIdx < result.size) {
            result[byteIdx++] = if (padSwitch) 0xEC else 0x11
            padSwitch = !padSwitch
        }
        return result
    }

    private fun buildInterleavedStream(data: IntArray, spec: VersionSpec): ByteArray {
        val blockCount = spec.blocks
        val blockDataLen = spec.dataCodewords / blockCount
        val ecLen = spec.ecCodewordsPerBlock
        val gen = rsGeneratorPoly(ecLen)

        val dataBlocks = Array(blockCount) { b ->
            data.copyOfRange(b * blockDataLen, (b + 1) * blockDataLen)
        }
        val ecBlocks = Array(blockCount) { b ->
            rsComputeRemainder(dataBlocks[b], gen, ecLen)
        }

        val out = ByteArray(spec.totalCodewords)
        var pos = 0
        for (i in 0 until blockDataLen) {
            for (b in 0 until blockCount) {
                out[pos++] = dataBlocks[b][i].toByte()
            }
        }
        for (i in 0 until ecLen) {
            for (b in 0 until blockCount) {
                out[pos++] = ecBlocks[b][i].toByte()
            }
        }
        return out
    }

    private fun gfMul(a: Int, b: Int): Int {
        if (a == 0 || b == 0) return 0
        return GF_EXP[GF_LOG[a] + GF_LOG[b]]
    }

    private fun rsGeneratorPoly(degree: Int): IntArray {
        var result = IntArray(degree)
        result[degree - 1] = 1
        var root = 1
        for (i in 0 until degree) {
            val next = IntArray(degree)
            for (j in 0 until degree) {
                val term = gfMul(result[j], root)
                val shifted = if (j + 1 < degree) result[j + 1] else 0
                next[j] = shifted xor term
            }
            result = next
            root = gfMul(root, 0x02)
        }
        return result
    }

    private fun rsComputeRemainder(data: IntArray, gen: IntArray, ecLen: Int): IntArray {
        val rem = IntArray(ecLen)
        for (b in data) {
            val factor = b xor rem[0]
            System.arraycopy(rem, 1, rem, 0, ecLen - 1)
            rem[ecLen - 1] = 0
            for (j in 0 until ecLen) {
                rem[j] = rem[j] xor gfMul(gen[j], factor)
            }
        }
        return rem
    }

    private fun drawFunctionPatterns(
        modules: Array<BooleanArray>,
        isFunction: Array<BooleanArray>,
        spec: VersionSpec
    ) {
        val size = spec.size

        fun setFunc(x: Int, y: Int, dark: Boolean) {
            if (x in 0 until size && y in 0 until size) {
                modules[y][x] = dark
                isFunction[y][x] = true
            }
        }

        fun drawFinder(cx: Int, cy: Int) {
            for (dy in -4..4) {
                for (dx in -4..4) {
                    val dist = maxOf(abs(dx), abs(dy))
                    val dark = dist != 2 && dist != 4
                    setFunc(cx + dx, cy + dy, dark)
                }
            }
        }

        // 3 Finder patterns + separators
        drawFinder(3, 3)
        drawFinder(size - 4, 3)
        drawFinder(3, size - 4)

        // Timing patterns
        for (i in 0 until size) {
            if (!isFunction[6][i]) setFunc(i, 6, i % 2 == 0)
            if (!isFunction[i][6]) setFunc(6, i, i % 2 == 0)
        }

        // Alignment patterns
        val centers = spec.alignmentCenters
        for (cy in centers) {
            for (cx in centers) {
                if ((cx == 6 && cy == 6) ||
                    (cx == 6 && cy == centers.last()) ||
                    (cy == 6 && cx == centers.last())
                ) {
                    continue
                }
                for (dy in -2..2) {
                    for (dx in -2..2) {
                        val dark = maxOf(abs(dx), abs(dy)) != 1
                        setFunc(cx + dx, cy + dy, dark)
                    }
                }
            }
        }

        // Reserve format info cells & dark module
        for (i in 0..8) {
            if (i != 6) {
                isFunction[8][i] = true
                isFunction[i][8] = true
            }
        }
        for (i in size - 8 until size) {
            isFunction[8][i] = true
            isFunction[i][8] = true
        }
        setFunc(8, size - 8, true)
    }

    private fun drawCodewords(
        modules: Array<BooleanArray>,
        isFunction: Array<BooleanArray>,
        data: ByteArray,
        size: Int
    ) {
        var bitIdx = 0
        val totalBits = data.size * 8
        var right = size - 1
        while (right >= 1) {
            if (right == 6) right = 5
            for (vert in 0 until size) {
                for (j in 0..1) {
                    val x = right - j
                    val upward = ((right + 1) and 2) == 0
                    val y = if (upward) size - 1 - vert else vert
                    if (!isFunction[y][x] && bitIdx < totalBits) {
                        val b = data[bitIdx ushr 3].toInt() and 0xFF
                        modules[y][x] = ((b ushr (7 - (bitIdx and 7))) and 1) != 0
                        bitIdx++
                    }
                }
            }
            right -= 2
        }
    }

    private fun applyMask(
        modules: Array<BooleanArray>,
        isFunction: Array<BooleanArray>,
        size: Int,
        mask: Int
    ) {
        for (y in 0 until size) {
            for (x in 0 until size) {
                if (!isFunction[y][x]) {
                    val invert = when (mask) {
                        0 -> (x + y) % 2 == 0
                        1 -> y % 2 == 0
                        2 -> x % 3 == 0
                        3 -> (x + y) % 3 == 0
                        4 -> ((y / 2) + (x / 3)) % 2 == 0
                        5 -> ((x * y) % 2) + ((x * y) % 3) == 0
                        6 -> (((x * y) % 2) + ((x * y) % 3)) % 2 == 0
                        else -> (((x + y) % 2) + ((x * y) % 3)) % 2 == 0
                    }
                    if (invert) modules[y][x] = !modules[y][x]
                }
            }
        }
    }

    private fun drawFormatBits(modules: Array<BooleanArray>, size: Int, mask: Int) {
        // ECC Level M = 00
        val data = mask and 0x07
        var rem = data
        repeat(10) {
            rem = (rem shl 1) xor (((rem ushr 9) and 1) * 0x537)
        }
        val bits = ((data shl 10) or rem) xor 0x5412

        for (i in 0..5) modules[8][i] = ((bits ushr i) and 1) != 0
        modules[8][7] = ((bits ushr 6) and 1) != 0
        modules[8][8] = ((bits ushr 7) and 1) != 0
        modules[7][8] = ((bits ushr 8) and 1) != 0
        for (i in 9..14) modules[14 - i][8] = ((bits ushr i) and 1) != 0

        for (i in 0..7) modules[size - 1 - i][8] = ((bits ushr i) and 1) != 0
        for (i in 8..14) modules[8][size - 15 + i] = ((bits ushr i) and 1) != 0
        modules[size - 8][8] = true
    }

    private fun computePenalty(modules: Array<BooleanArray>, size: Int): Int {
        var result = 0
        // Run lengths in rows and columns
        for (y in 0 until size) {
            var runColor = false
            var runX = 0
            for (x in 0 until size) {
                if (modules[y][x] == runColor) {
                    runX++
                    if (runX == 5) result += 3 else if (runX > 5) result++
                } else {
                    runColor = modules[y][x]
                    runX = 1
                }
            }
        }
        for (x in 0 until size) {
            var runColor = false
            var runY = 0
            for (y in 0 until size) {
                if (modules[y][x] == runColor) {
                    runY++
                    if (runY == 5) result += 3 else if (runY > 5) result++
                } else {
                    runColor = modules[y][x]
                    runY = 1
                }
            }
        }
        // 2x2 blocks
        for (y in 0 until size - 1) {
            for (x in 0 until size - 1) {
                val c = modules[y][x]
                if (c == modules[y][x + 1] && c == modules[y + 1][x] && c == modules[y + 1][x + 1]) {
                    result += 3
                }
            }
        }
        // Dark ratio
        var darkCount = 0
        for (y in 0 until size) {
            for (x in 0 until size) {
                if (modules[y][x]) darkCount++
            }
        }
        val total = size * size
        val k = (abs(darkCount * 20 - total * 10) + total - 1) / total - 1
        if (k > 0) result += k * 10
        return result
    }
}
