package com.example.util

/**
 * Pure-Kotlin ISO-18004 Byte-mode QR Code Generator (Versions 1..6, Error Correction Level L)
 * Zero external dependencies; generates standard scannable QR matrices for UPI links.
 */
object QrCodeGenerator {

    private data class VersionSpec(
        val version: Int,
        val size: Int,
        val totalCodewords: Int,
        val ecCodewordsPerBlock: Int,
        val blocks: Int,
        val alignmentCenters: IntArray
    ) {
        val dataCodewords: Int get() = totalCodewords - ecCodewordsPerBlock * blocks
    }

    private val versions = listOf(
        VersionSpec(1, 21, 26, 7, 1, intArrayOf()),
        VersionSpec(2, 25, 44, 10, 1, intArrayOf(6, 18)),
        VersionSpec(3, 29, 70, 15, 1, intArrayOf(6, 22)),
        VersionSpec(4, 33, 100, 20, 1, intArrayOf(6, 26)),
        VersionSpec(5, 37, 134, 26, 1, intArrayOf(6, 30)),
        VersionSpec(6, 41, 172, 18, 2, intArrayOf(6, 34))
    )

    // GF(256) tables with primitive polynomial 0x11D
    private val gfExp = IntArray(512)
    private val gfLog = IntArray(256)

    init {
        var x = 1
        for (i in 0 until 255) {
            gfExp[i] = x
            gfLog[x] = i
            x = x shl 1
            if (x and 0x100 != 0) x = x xor 0x11D
        }
        for (i in 255 until 512) {
            gfExp[i] = gfExp[i - 255]
        }
    }

    private fun gfMul(a: Int, b: Int): Int {
        if (a == 0 || b == 0) return 0
        return gfExp[gfLog[a] + gfLog[b]]
    }

    private fun rsGeneratorPoly(degree: Int): IntArray {
        var poly = intArrayOf(1)
        for (i in 0 until degree) {
            val next = IntArray(poly.size + 1)
            val root = gfExp[i]
            for (j in poly.indices) {
                next[j] = next[j] xor poly[j]
                next[j + 1] = next[j + 1] xor gfMul(poly[j], root)
            }
            poly = next
        }
        return poly
    }

    private fun rsComputeRemainder(data: IntArray, ecLen: Int): IntArray {
        val gen = rsGeneratorPoly(ecLen)
        val res = IntArray(ecLen)
        for (b in data) {
            val factor = b xor res[0]
            System.arraycopy(res, 1, res, 0, ecLen - 1)
            res[ecLen - 1] = 0
            for (j in 0 until ecLen) {
                res[j] = res[j] xor gfMul(gen[j + 1], factor)
            }
        }
        return res
    }

    fun encode(text: String): Array<BooleanArray> {
        val bytes = text.toByteArray(Charsets.UTF_8)
        val spec = versions.firstOrNull { bytes.size + 2 <= it.dataCodewords } ?: versions.last()
        val payloadLen = bytes.size.coerceAtMost(spec.dataCodewords - 2)

        // Build bit stream in byte mode (0100)
        val bits = ArrayList<Int>(spec.dataCodewords * 8)
        fun appendBits(value: Int, count: Int) {
            for (i in count - 1 downTo 0) {
                bits.add((value ushr i) and 1)
            }
        }
        appendBits(0b0100, 4) // Byte mode
        appendBits(payloadLen, 8) // Char count (8 bits for V1..V9)
        for (i in 0 until payloadLen) {
            appendBits(bytes[i].toInt() and 0xFF, 8)
        }
        val maxDataBits = spec.dataCodewords * 8
        val terminator = (maxDataBits - bits.size).coerceAtMost(4)
        appendBits(0, terminator)
        while (bits.size % 8 != 0) bits.add(0)
        var padIndex = 0
        while (bits.size < maxDataBits) {
            appendBits(if (padIndex % 2 == 0) 0xEC else 0x11, 8)
            padIndex++
        }

        val dataCodewords = IntArray(spec.dataCodewords) { idx ->
            var v = 0
            for (b in 0 until 8) {
                v = (v shl 1) or bits[idx * 8 + b]
            }
            v
        }

        // Split into blocks and compute Reed-Solomon EC codewords
        val blockSize = spec.dataCodewords / spec.blocks
        val dataBlocks = Array(spec.blocks) { b ->
            dataCodewords.copyOfRange(b * blockSize, (b + 1) * blockSize)
        }
        val ecBlocks = Array(spec.blocks) { b ->
            rsComputeRemainder(dataBlocks[b], spec.ecCodewordsPerBlock)
        }

        // Interleave data and EC codewords
        val finalCodewords = ArrayList<Int>(spec.totalCodewords)
        for (i in 0 until blockSize) {
            for (b in 0 until spec.blocks) finalCodewords.add(dataBlocks[b][i])
        }
        for (i in 0 until spec.ecCodewordsPerBlock) {
            for (b in 0 until spec.blocks) finalCodewords.add(ecBlocks[b][i])
        }

        val size = spec.size
        val modules = Array(size) { BooleanArray(size) }
        val isFunction = Array(size) { BooleanArray(size) }

        fun setFunctionModule(r: Int, c: Int, black: Boolean) {
            modules[r][c] = black
            isFunction[r][c] = true
        }

        // Finder patterns + separators
        fun drawFinder(row: Int, col: Int) {
            for (dr in -1..7) {
                for (dc in -1..7) {
                    val rr = row + dr
                    val cc = col + dc
                    if (rr in 0 until size && cc in 0 until size) {
                        val dist = maxOf(kotlin.math.abs(dr - 3), kotlin.math.abs(dc - 3))
                        val black = dist != 2 && dist != 4
                        setFunctionModule(rr, cc, black)
                    }
                }
            }
        }
        drawFinder(0, 0)
        drawFinder(0, size - 7)
        drawFinder(size - 7, 0)

        // Alignment patterns
        for (r in spec.alignmentCenters) {
            for (c in spec.alignmentCenters) {
                if (isFunction[r][c]) continue
                for (dr in -2..2) {
                    for (dc in -2..2) {
                        val dist = maxOf(kotlin.math.abs(dr), kotlin.math.abs(dc))
                        setFunctionModule(r + dr, c + dc, dist != 1)
                    }
                }
            }
        }

        // Timing patterns
        for (i in 8 until size - 8) {
            if (!isFunction[6][i]) setFunctionModule(6, i, i % 2 == 0)
            if (!isFunction[i][6]) setFunctionModule(i, 6, i % 2 == 0)
        }

        // Dark module
        setFunctionModule(size - 8, 8, true)

        // Reserve format info areas
        for (i in 0 until 9) {
            if (i != 6) {
                isFunction[8][i] = true
                isFunction[i][8] = true
            }
        }
        for (i in 0 until 8) {
            isFunction[8][size - 1 - i] = true
            isFunction[size - 1 - i][8] = true
        }

        // Place data bits in zig-zag
        var bitIdx = 0
        val totalBits = finalCodewords.size * 8
        var right = size - 1
        while (right >= 1) {
            if (right == 6) right--
            for (vert in 0 until size) {
                val upward = ((right + 1) and 2) == 0
                val r = if (upward) size - 1 - vert else vert
                for (j in 0 until 2) {
                    val c = right - j
                    if (!isFunction[r][c]) {
                        val bit = if (bitIdx < totalBits) {
                            ((finalCodewords[bitIdx ushr 3] ushr (7 - (bitIdx and 7))) and 1) != 0
                        } else false
                        modules[r][c] = bit
                        bitIdx++
                    }
                }
            }
            right -= 2
        }

        // Apply Mask 0 ((r + c) % 2 == 0) and write Format Information (ECC L = 01, Mask 0 = 000)
        for (r in 0 until size) {
            for (c in 0 until size) {
                if (!isFunction[r][c] && (r + c) % 2 == 0) {
                    modules[r][c] = !modules[r][c]
                }
            }
        }

        // Format bits for ECC-L (01) + Mask 0 (000) -> 01000 -> BCH + mask 101010000010010 = 111011111000100 (0x77C4)
        val formatBits = 0x77C4
        for (i in 0..5) setFunctionModule(8, i, ((formatBits ushr (14 - i)) and 1) != 0)
        setFunctionModule(8, 7, ((formatBits ushr 8) and 1) != 0)
        setFunctionModule(8, 8, ((formatBits ushr 7) and 1) != 0)
        setFunctionModule(7, 8, ((formatBits ushr 6) and 1) != 0)
        for (i in 9..14) setFunctionModule(14 - i, 8, ((formatBits ushr (14 - i)) and 1) != 0)

        for (i in 0..7) setFunctionModule(size - 1 - i, 8, ((formatBits ushr (14 - i)) and 1) != 0)
        for (i in 8..14) setFunctionModule(8, size - 15 + i, ((formatBits ushr (14 - i)) and 1) != 0)

        return modules
    }
}
