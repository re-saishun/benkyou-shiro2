package ua.syt0r.kanji.core.multiplayer

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import kotlin.math.abs

/**
 * Pure-Kotlin QR Code generator (Byte mode, ECC Level L, Versions 1..6)
 * so room links can be scanned cleanly without external dependencies.
 */
object QrCodeGenerator {

    private data class VersionSpec(
        val version: Int,
        val size: Int,
        val totalCodewords: Int,
        val eccCodewordsPerBlock: Int,
        val blockCount: Int,
        val alignments: IntArray
    ) {
        val dataCodewords: Int get() = totalCodewords - (eccCodewordsPerBlock * blockCount)
    }

    private val versions = listOf(
        VersionSpec(1, 21, 26, 7, 1, intArrayOf()),
        VersionSpec(2, 25, 44, 10, 1, intArrayOf(6, 18)),
        VersionSpec(3, 29, 70, 15, 1, intArrayOf(6, 22)),
        VersionSpec(4, 33, 100, 20, 1, intArrayOf(6, 26)),
        VersionSpec(5, 37, 134, 26, 1, intArrayOf(6, 30)),
        VersionSpec(6, 41, 172, 18, 2, intArrayOf(6, 34))
    )

    private val gfExp = IntArray(512)
    private val gfLog = IntArray(256)

    init {
        var x = 1
        for (i in 0 until 255) {
            gfExp[i] = x
            gfLog[x] = i
            x = x shl 1
            if ((x and 0x100) != 0) x = x xor 0x11D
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
            val factor = intArrayOf(1, gfExp[i])
            val next = IntArray(poly.size + 1)
            for (j in poly.indices) {
                for (k in factor.indices) {
                    next[j + k] = next[j + k] xor gfMul(poly[j], factor[k])
                }
            }
            poly = next
        }
        return poly
    }

    private fun computeEcc(data: IntArray, eccLen: Int): IntArray {
        val gen = rsGeneratorPoly(eccLen)
        val rem = IntArray(eccLen)
        for (b in data) {
            val factor = b xor rem[0]
            for (i in 0 until eccLen - 1) {
                rem[i] = rem[i + 1]
            }
            rem[eccLen - 1] = 0
            for (i in 0 until eccLen) {
                rem[i] = rem[i] xor gfMul(gen[i + 1], factor)
            }
        }
        return rem
    }

    fun generateMatrix(text: String): Array<BooleanArray> {
        val bytes = text.encodeToByteArray()
        val spec = versions.firstOrNull { spec ->
            val maxBytes = ((spec.dataCodewords * 8) - 12) / 8
            bytes.size <= maxBytes
        } ?: versions.last()

        val maxPayload = ((spec.dataCodewords * 8) - 12) / 8
        val trimmed = if (bytes.size > maxPayload) bytes.copyOf(maxPayload) else bytes

        val bitBuffer = ArrayList<Int>(spec.dataCodewords * 8)
        fun appendBits(value: Int, count: Int) {
            for (shift in count - 1 downTo 0) {
                bitBuffer.add((value ushr shift) and 1)
            }
        }

        // Byte mode = 0100, length indicator = 8 bits for versions 1..9
        appendBits(0b0100, 4)
        appendBits(trimmed.size, 8)
        for (b in trimmed) {
            appendBits(b.toInt() and 0xFF, 8)
        }

        val totalDataBits = spec.dataCodewords * 8
        val terminatorLen = minOf(4, totalDataBits - bitBuffer.size)
        repeat(terminatorLen) { bitBuffer.add(0) }
        while (bitBuffer.size % 8 != 0) bitBuffer.add(0)

        val padBytes = intArrayOf(0xEC, 0x11)
        var padIdx = 0
        while (bitBuffer.size < totalDataBits) {
            appendBits(padBytes[padIdx % 2], 8)
            padIdx++
        }

        val dataCodewords = IntArray(spec.dataCodewords) { idx ->
            var v = 0
            for (bit in 0 until 8) {
                v = (v shl 1) or bitBuffer[idx * 8 + bit]
            }
            v
        }

        // Split into blocks (versions 1..5 have 1 block; version 6 has 2 equal blocks)
        val blockSize = spec.dataCodewords / spec.blockCount
        val dataBlocks = Array(spec.blockCount) { blockIdx ->
            dataCodewords.copyOfRange(blockIdx * blockSize, (blockIdx + 1) * blockSize)
        }
        val eccBlocks = Array(spec.blockCount) { blockIdx ->
            computeEcc(dataBlocks[blockIdx], spec.eccCodewordsPerBlock)
        }

        val finalBits = ArrayList<Int>(spec.totalCodewords * 8 + 8)
        for (i in 0 until blockSize) {
            for (b in 0 until spec.blockCount) {
                val cw = dataBlocks[b][i]
                for (shift in 7 downTo 0) finalBits.add((cw ushr shift) and 1)
            }
        }
        for (i in 0 until spec.eccCodewordsPerBlock) {
            for (b in 0 until spec.blockCount) {
                val cw = eccBlocks[b][i]
                for (shift in 7 downTo 0) finalBits.add((cw ushr shift) and 1)
            }
        }
        // Version 2..6 remainder = 7 bits
        if (spec.version >= 2) repeat(7) { finalBits.add(0) }

        val size = spec.size
        val modules = Array(size) { BooleanArray(size) }
        val isFunction = Array(size) { BooleanArray(size) }

        fun setFunction(row: Int, col: Int, dark: Boolean) {
            modules[row][col] = dark
            isFunction[row][col] = true
        }

        fun drawFinder(top: Int, left: Int) {
            for (dy in -1..7) {
                for (dx in -1..7) {
                    val r = top + dy
                    val c = left + dx
                    if (r !in 0 until size || c !in 0 until size) continue
                    val dist = maxOf(abs(dy - 3), abs(dx - 3))
                    val dark = (dy in 0..6 && dx in 0..6) && (dist == 0 || dist == 2 || dist == 3)
                    setFunction(r, c, dark)
                }
            }
        }

        drawFinder(0, 0)
        drawFinder(0, size - 7)
        drawFinder(size - 7, 0)

        // Timing patterns
        for (i in 8 until size - 8) {
            val dark = (i % 2 == 0)
            if (!isFunction[6][i]) setFunction(6, i, dark)
            if (!isFunction[i][6]) setFunction(i, 6, dark)
        }

        // Alignment patterns
        val coords = spec.alignments
        for (rCenter in coords) {
            for (cCenter in coords) {
                if ((rCenter == 6 && cCenter == 6) ||
                    (rCenter == 6 && cCenter == size - 7) ||
                    (rCenter == size - 7 && cCenter == 6)
                ) continue
                for (dy in -2..2) {
                    for (dx in -2..2) {
                        val dist = maxOf(abs(dy), abs(dx))
                        setFunction(rCenter + dy, cCenter + dx, dist == 0 || dist == 2)
                    }
                }
            }
        }

        // Dark module
        setFunction(size - 8, 8, true)

        // Reserve format info strips
        for (i in 0..8) {
            if (i != 6) {
                isFunction[8][i] = true
                isFunction[i][8] = true
            }
        }
        for (i in size - 8 until size) isFunction[8][i] = true
        for (i in size - 7 until size) isFunction[i][8] = true

        // Place data bits in zig-zag columns
        var bitIndex = 0
        var col = size - 1
        var upward = true
        while (col > 0) {
            if (col == 6) col--
            val rows = if (upward) (size - 1 downTo 0) else (0 until size)
            for (r in rows) {
                for (dc in 0..1) {
                    val c = col - dc
                    if (!isFunction[r][c]) {
                        val dark = if (bitIndex < finalBits.size) finalBits[bitIndex] == 1 else false
                        modules[r][c] = dark
                        bitIndex++
                    }
                }
            }
            col -= 2
            upward = !upward
        }

        // Pick best mask (0..7)
        var bestMask = 0
        var bestPenalty = Int.MAX_VALUE
        for (mask in 0..7) {
            val masked = applyMask(modules, isFunction, mask, size)
            writeFormatBits(masked, mask, size)
            val penalty = computePenalty(masked, size)
            if (penalty < bestPenalty) {
                bestPenalty = penalty
                bestMask = mask
            }
        }

        val finalMatrix = applyMask(modules, isFunction, bestMask, size)
        writeFormatBits(finalMatrix, bestMask, size)
        return finalMatrix
    }

    private fun applyMask(
        base: Array<BooleanArray>,
        isFunction: Array<BooleanArray>,
        mask: Int,
        size: Int
    ): Array<BooleanArray> {
        return Array(size) { r ->
            BooleanArray(size) { c ->
                val invert = !isFunction[r][c] && when (mask) {
                    0 -> (r + c) % 2 == 0
                    1 -> r % 2 == 0
                    2 -> c % 3 == 0
                    3 -> (r + c) % 3 == 0
                    4 -> ((r / 2) + (c / 3)) % 2 == 0
                    5 -> ((r * c) % 2) + ((r * c) % 3) == 0
                    6 -> ((((r * c) % 2) + ((r * c) % 3)) % 2) == 0
                    else -> ((((r + c) % 2) + ((r * c) % 3)) % 2) == 0
                }
                base[r][c] xor invert
            }
        }
    }

    private fun writeFormatBits(modules: Array<BooleanArray>, mask: Int, size: Int) {
        // ECC Level L = 01
        val data = (0b01 shl 3) or mask
        var rem = data shl 10
        val poly = 0b10100110111
        for (i in 4 downTo 0) {
            if (((rem ushr (i + 10)) and 1) != 0) {
                rem = rem xor (poly shl i)
            }
        }
        val bits = ((data shl 10) or rem) xor 0b101010000010010

        for (i in 0..5) modules[8][i] = ((bits ushr (14 - i)) and 1) != 0
        modules[8][7] = ((bits ushr 8) and 1) != 0
        modules[8][8] = ((bits ushr 7) and 1) != 0
        modules[7][8] = ((bits ushr 6) and 1) != 0
        for (i in 9..14) modules[14 - i][8] = ((bits ushr (14 - i)) and 1) != 0

        for (i in 0..6) modules[size - 1 - i][8] = ((bits ushr (14 - i)) and 1) != 0
        for (i in 7..14) modules[8][size - 15 + i] = ((bits ushr (14 - i)) and 1) != 0
    }

    private fun computePenalty(modules: Array<BooleanArray>, size: Int): Int {
        var penalty = 0
        for (r in 0 until size) {
            var runColor = modules[r][0]
            var runLen = 1
            for (c in 1 until size) {
                if (modules[r][c] == runColor) {
                    runLen++
                } else {
                    if (runLen >= 5) penalty += 3 + (runLen - 5)
                    runColor = modules[r][c]
                    runLen = 1
                }
            }
            if (runLen >= 5) penalty += 3 + (runLen - 5)
        }
        for (c in 0 until size) {
            var runColor = modules[0][c]
            var runLen = 1
            for (r in 1 until size) {
                if (modules[r][c] == runColor) {
                    runLen++
                } else {
                    if (runLen >= 5) penalty += 3 + (runLen - 5)
                    runColor = modules[r][c]
                    runLen = 1
                }
            }
            if (runLen >= 5) penalty += 3 + (runLen - 5)
        }
        return penalty
    }

}

@Composable
fun QrCodeCanvas(
    data: String,
    modifier: Modifier = Modifier
) {
    val matrix = remember(data) { QrCodeGenerator.generateMatrix(data) }
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = Color.White,
        modifier = modifier.aspectRatio(1f)
    ) {
        Box(modifier = Modifier.fillMaxSize().padding(12.dp)) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val count = matrix.size
                if (count == 0) return@Canvas
                val cellSize = size.minDimension / count
                val offsetX = (size.width - cellSize * count) / 2f
                val offsetY = (size.height - cellSize * count) / 2f
                for (r in 0 until count) {
                    for (c in 0 until count) {
                        if (matrix[r][c]) {
                            drawRect(
                                color = Color(0xFF111111),
                                topLeft = Offset(offsetX + c * cellSize, offsetY + r * cellSize),
                                size = Size(cellSize + 0.35f, cellSize + 0.35f)
                            )
                        }
                    }
                }
            }
        }
    }
}
