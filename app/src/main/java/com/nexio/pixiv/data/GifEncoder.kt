package com.nexio.pixiv.data

import java.io.Closeable
import java.io.OutputStream

/**
 * 纯 Kotlin 的动画 GIF89a 编码器（只做 Pixiv 动图 ugoira 保存用，不引第三方库）。
 *
 * - 每帧自带局部调色板：先做 5 bit/通道直方图，再用中位切分压到最多 256 色（平涂 / 渐变都还行）；
 * - LZW 压缩按 GIF89a 规范写，码长 9→12 bit，满表就先发 Clear Code 再重来；
 * - 帧延迟按 1/100 秒写（小于 20ms 的补到 2，避免相册 / 浏览器把 0~1 当 100ms）；
 * - 循环次数写 0（无限循环）。
 *
 * 宽高取自第一帧；ugoira 各帧同尺寸，调用方按 [UgoiraDecoder] 解出来的 Bitmap 尺寸传进来即可。
 */
internal class GifEncoder(
    private val width: Int,
    private val height: Int,
    private val out: OutputStream,
    private val loopCount: Int = 0,
) : Closeable {

    private var finished = false

    init {
        require(width in 1..65535 && height in 1..65535) { "GIF 尺寸超出范围" }
        writeByteString("GIF89a")
        writeShortLe(width)
        writeShortLe(height)
        out.write(0x70) // 无全局色表、8 位色深
        out.write(0)
        out.write(0)
        // NETSCAPE2.0 循环扩展
        out.write(0x21)
        out.write(0xFF)
        out.write(11)
        writeByteString("NETSCAPE2.0")
        out.write(3)
        out.write(1)
        writeShortLe(loopCount)
        out.write(0)
    }

    /**
     * 追加一帧。[pixels] 是 ARGB_8888 的 `bitmap.getPixels(...)` 结果（忽略透明度，铺到不透明底上）。
     */
    fun addFrame(pixels: IntArray, delayMs: Int) {
        check(!finished) { "GIF 已经写完了" }
        require(pixels.size == width * height) { "帧尺寸和 GIF 尺寸不一致" }

        val palette = quantize(pixels)
        val indices = mapToIndices(pixels, palette)

        // 图形控制扩展：delay（1/100s）、不做透明 / 不处置
        val delayCs = ((delayMs + 5) / 10).coerceIn(2, 65535)
        out.write(0x21)
        out.write(0xF9)
        out.write(4)
        out.write(0x04) // disposal = 1（保留上一帧），无透明色
        writeShortLe(delayCs)
        out.write(0)
        out.write(0)

        // 图像描述符：整幅、带局部色表（256 色）
        out.write(0x2C)
        writeShortLe(0)
        writeShortLe(0)
        writeShortLe(width)
        writeShortLe(height)
        out.write(0x80 or 0x07)

        // 局部色表：256 * 3 字节
        for (i in 0 until 256) {
            val color = if (i < palette.size) palette[i] else 0
            out.write((color shr 16) and 0xFF)
            out.write((color shr 8) and 0xFF)
            out.write(color and 0xFF)
        }

        // LZW 数据
        out.write(8) // 最小码长：256 色 = 8 bit
        val lzw = LzwBlockWriter(out, 8)
        lzw.compress(indices)
        lzw.finish()
        out.write(0) // 块结束符
    }

    fun finish() {
        if (finished) return
        finished = true
        out.write(0x3B)
        out.flush()
    }

    override fun close() {
        finish()
    }

    private fun writeByteString(text: String) {
        out.write(text.toByteArray(Charsets.US_ASCII))
    }

    private fun writeShortLe(value: Int) {
        out.write(value and 0xFF)
        out.write((value shr 8) and 0xFF)
    }

    // ── 调色板：中位切分 ─────────────────────────────────────────────

    private fun quantize(pixels: IntArray): IntArray {
        val count = IntArray(1 shl 15)
        val sumR = LongArray(1 shl 15)
        val sumG = LongArray(1 shl 15)
        val sumB = LongArray(1 shl 15)
        for (p in pixels) {
            val r = (p shr 16) and 0xFF
            val g = (p shr 8) and 0xFF
            val b = p and 0xFF
            val key = ((r shr 3) shl 10) or ((g shr 3) shl 5) or (b shr 3)
            count[key]++
            sumR[key] += r.toLong()
            sumG[key] += g.toLong()
            sumB[key] += b.toLong()
        }
        val keys = ArrayList<Int>(1024)
        for (key in 0 until (1 shl 15)) if (count[key] > 0) keys.add(key)
        if (keys.isEmpty()) return intArrayOf(0)

        data class Box(val keys: List<Int>, val rMin: Int, val rMax: Int, val gMin: Int, val gMax: Int, val bMin: Int, val bMax: Int, val total: Long) {
            val range: Int get() = maxOf(rMax - rMin, gMax - gMin, bMax - bMin)
        }

        fun makeBox(list: List<Int>): Box {
            var rMin = 31; var rMax = 0; var gMin = 31; var gMax = 0; var bMin = 31; var bMax = 0
            var total = 0L
            for (k in list) {
                val r = (k shr 10) and 31
                val g = (k shr 5) and 31
                val b = k and 31
                if (r < rMin) rMin = r
                if (r > rMax) rMax = r
                if (g < gMin) gMin = g
                if (g > gMax) gMax = g
                if (b < bMin) bMin = b
                if (b > bMax) bMax = b
                total += count[k]
            }
            return Box(list, rMin, rMax, gMin, gMax, bMin, bMax, total)
        }

        val boxes = ArrayList<Box>()
        boxes.add(makeBox(keys))
        while (boxes.size < 256) {
            // 挑「色域范围最广」的盒子先切（平涂多的图会优先把细节分出来）
            var pick = -1
            var best = 0
            for (i in boxes.indices) {
                val box = boxes[i]
                if (box.keys.size > 1 && box.range > best) {
                    best = box.range
                    pick = i
                }
            }
            if (pick < 0) break
            val box = boxes.removeAt(pick)
            val channel = when (box.range) {
                box.rMax - box.rMin -> 0
                box.gMax - box.gMin -> 1
                else -> 2
            }
            val sorted = box.keys.sortedBy { k ->
                when (channel) {
                    0 -> (k shr 10) and 31
                    1 -> (k shr 5) and 31
                    else -> k and 31
                }
            }
            // 按像素数量找中位，尽量让两边的「面积」相近
            val half = box.total / 2
            var acc = 0L
            var split = 1
            for (i in sorted.indices) {
                acc += count[sorted[i]]
                if (acc >= half && i in 1 until sorted.lastIndex) {
                    split = i + 1
                    break
                }
            }
            boxes.add(makeBox(sorted.subList(0, split)))
            boxes.add(makeBox(sorted.subList(split, sorted.size)))
        }

        val palette = IntArray(boxes.size)
        for (i in boxes.indices) {
            val box = boxes[i]
            var r = 0L; var g = 0L; var b = 0L
            for (k in box.keys) { r += sumR[k]; g += sumG[k]; b += sumB[k] }
            val total = box.total.coerceAtLeast(1)
            val cr = (r / total).toInt().coerceIn(0, 255)
            val cg = (g / total).toInt().coerceIn(0, 255)
            val cb = (b / total).toInt().coerceIn(0, 255)
            palette[i] = (0xFF shl 24) or (cr shl 16) or (cg shl 8) or cb
        }
        return palette
    }

    /** 5 bit 颜色空间 → 最近调色板项，映射表只算一次。 */
    private fun mapToIndices(pixels: IntArray, palette: IntArray): ByteArray {
        val lookup = IntArray(1 shl 15) { -1 }
        val done = BooleanArray(1 shl 15)
        val indices = ByteArray(pixels.size)
        val size = palette.size
        for (i in pixels.indices) {
            val p = pixels[i]
            val r = (p shr 16) and 0xFF
            val g = (p shr 8) and 0xFF
            val b = p and 0xFF
            val key = ((r shr 3) shl 10) or ((g shr 3) shl 5) or (b shr 3)
            if (!done[key]) {
                var best = 0
                var bestDist = Long.MAX_VALUE
                for (j in 0 until size) {
                    val c = palette[j]
                    val dr = r - ((c shr 16) and 0xFF)
                    val dg = g - ((c shr 8) and 0xFF)
                    val db = b - (c and 0xFF)
                    val dist = dr.toLong() * dr + dg.toLong() * dg + db.toLong() * db
                    if (dist < bestDist) {
                        bestDist = dist
                        best = j
                    }
                }
                lookup[key] = best
                done[key] = true
            }
            indices[i] = lookup[key].toByte()
        }
        return indices
    }

    /** GIF 的 LZW 输出：9→12 bit 变长码，LSB 优先，数据切成 ≤255 字节的子块。 */
    private class LzwBlockWriter(private val out: OutputStream, private val minCodeSize: Int) {
        private val clearCode = 1 shl minCodeSize
        private val eoiCode = clearCode + 1
        private var codeSize = minCodeSize + 1
        private var nextCode = eoiCode + 1
        private val dict = HashMap<Int, Int>(1 shl 13)
        private val block = ByteArray(255)
        private var blockLen = 0
        private var bitBuffer = 0
        private var bitCount = 0

        fun compress(indices: ByteArray) {
            emit(clearCode)
            if (indices.isEmpty()) return
            var prefix = indices[0].toInt() and 0xFF
            for (i in 1 until indices.size) {
                val k = indices[i].toInt() and 0xFF
                val key = (prefix shl 8) or k
                val existing = dict[key]
                if (existing != null) {
                    prefix = existing
                } else {
                    emit(prefix)
                    if (nextCode < 4096) {
                        dict[key] = nextCode
                        nextCode++
                        // 解码方的表比编码方慢一项：编码方的下一个可用码超过 2^codeSize 才升位宽
                        if (nextCode > (1 shl codeSize) && codeSize < 12) codeSize++
                    } else {
                        emit(clearCode)
                        dict.clear()
                        codeSize = minCodeSize + 1
                        nextCode = eoiCode + 1
                    }
                    prefix = k
                }
            }
            emit(prefix)
            emit(eoiCode)
        }

        fun finish() {
            if (bitCount > 0) {
                putByte((bitBuffer and 0xFF).toByte())
                bitBuffer = 0
                bitCount = 0
            }
            flushBlock()
        }

        private fun emit(code: Int) {
            bitBuffer = bitBuffer or (code shl bitCount)
            bitCount += codeSize
            while (bitCount >= 8) {
                putByte((bitBuffer and 0xFF).toByte())
                bitBuffer = bitBuffer ushr 8
                bitCount -= 8
            }
        }

        private fun putByte(b: Byte) {
            block[blockLen++] = b
            if (blockLen == 255) flushBlock()
        }

        private fun flushBlock() {
            if (blockLen == 0) return
            out.write(blockLen)
            out.write(block, 0, blockLen)
            blockLen = 0
        }
    }
}

/** 动图下载页的伪 URL 前缀：队列里用它标记「这一条要编码成 GIF 存相册」。 */
internal const val UgoiraGifUrlPrefix = "ugoira-gif:"
