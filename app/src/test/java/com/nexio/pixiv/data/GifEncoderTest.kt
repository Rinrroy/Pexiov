package com.nexio.pixiv.data

import java.io.ByteArrayOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** GIF 编码器的结构 + 像素回读测试（测试里带一个最小 LZW 解码器，不依赖 Android）。 */
class GifEncoderTest {

    private data class DecodedFrame(val width: Int, val height: Int, val delayCs: Int, val argb: IntArray)

    @Test
    fun writesValidGif89aWithLoopAndDelays() {
        val w = 12
        val h = 8
        val red = 0xFFE84545.toInt()
        val blue = 0xFF2D5BFF.toInt()
        val frameA = IntArray(w * h) { if (it % 2 == 0) red else blue }
        val frameB = IntArray(w * h) { if (it % 3 == 0) blue else red }

        val bytes = ByteArrayOutputStream().also { out ->
            GifEncoder(w, h, out, loopCount = 0).use { encoder ->
                encoder.addFrame(frameA, delayMs = 80)
                encoder.addFrame(frameB, delayMs = 120)
            }
        }.toByteArray()

        assertTrue("文件头", bytes.copyOfRange(0, 6).toString(Charsets.US_ASCII) == "GIF89a")
        assertEquals(0x3B, bytes.last().toInt() and 0xFF)
        // NETSCAPE2.0 循环次数为 0
        val ascii = bytes.toString(Charsets.ISO_8859_1)
        val ns = ascii.indexOf("NETSCAPE2.0")
        assertTrue("NETSCAPE 扩展", ns > 0)
        assertEquals(0, (bytes[ns + 13].toInt() and 0xFF) or ((bytes[ns + 14].toInt() and 0xFF) shl 8))

        val frames = decode(bytes)
        assertEquals(2, frames.size)
        assertEquals(8, frames[0].delayCs)
        assertEquals(12, frames[1].delayCs)
        assertTrue("第一帧像素还原", frames[0].argb.contentEquals(frameA))
        assertTrue("第二帧像素还原", frames[1].argb.contentEquals(frameB))
    }

    @Test
    fun reusingBuffersPreservesFramesAcrossDictionaryResets() {
        val random = java.util.Random(753)
        val palette = IntArray(256) { i ->
            (0xff shl 24) or ((i and 7) shl 21) or (((i shr 3) and 7) shl 13) or ((i shr 6) shl 6)
        }
        val noise = IntArray(256 * 128) { palette[random.nextInt(palette.size)] }
        val solid = IntArray(noise.size) { 0xff010203.toInt() }
        val frames = listOf(noise, solid, noise)
        val out = ByteArrayOutputStream()
        GifEncoder(256, 128, out).use { encoder ->
            frames.forEach { encoder.addFrame(it, 50) }
        }
        val decoded = decode(out.toByteArray())
        assertEquals(3, decoded.size)
        frames.forEachIndexed { i, expected ->
            assertTrue("第 $i 帧解码后应与原图相同", expected.contentEquals(decoded[i].argb))
        }
    }

    @Test
    fun manyColorsAndTinyDelaysStillProduceFrames() {
        val w = 32
        val h = 24
        val gradient = IntArray(w * h) { i ->
            val x = i % w
            val y = i / w
            (0xFF shl 24) or ((x * 8) shl 16) or ((y * 10) shl 8) or ((x + y) * 3)
        }
        val bytes = ByteArrayOutputStream().also { out ->
            GifEncoder(w, h, out).use { encoder ->
                encoder.addFrame(gradient, delayMs = 0)
            }
        }.toByteArray()
        val frames = decode(bytes)
        assertEquals(1, frames.size)
        assertEquals("延迟过短补到 2 个 1/100 秒", 2, frames[0].delayCs)
        assertEquals(w, frames[0].width)
        assertEquals(h, frames[0].height)
    }

    // ── 测试用最小 GIF 解码器：只读本编码器写出的单帧 / 多帧格式 ──────────

    private fun decode(bytes: ByteArray): List<DecodedFrame> {
        var pos = 6
        fun u8(): Int = bytes[pos++].toInt() and 0xFF
        fun u16(): Int = u8() or (u8() shl 8)
        val width = u16()
        val height = u16()
        pos += 3 // packed + bg + aspect
        val frames = ArrayList<DecodedFrame>()
        while (pos < bytes.size) {
            when (val block = u8()) {
                0x3B -> return frames
                0x21 -> {
                    val label = u8()
                    if (label == 0xF9) {
                        val size = u8()
                        check(size == 4)
                        pos += 1 // packed
                        val delay = u16()
                        pos += 2 // transparent + terminator
                        // 接下来应该是图像描述符
                        assertEquals(0x2C, u8())
                        decodeImage(pos - 1, width, height, delay, bytes, frames).also { pos = it }
                    } else {
                        // 其它扩展：跳过子块（NETSCAPE 等）
                        while (true) {
                            val len = u8()
                            if (len == 0) break
                            pos += len
                        }
                    }
                }
                0x2C -> {
                    decodeImage(pos - 1, width, height, 0, bytes, frames).also { pos = it }
                }
                else -> error("意外的块 0x${block.toString(16)}")
            }
        }
        error("缺少 trailer")
    }

    private fun decodeImage(start: Int, screenW: Int, screenH: Int, delay: Int, bytes: ByteArray, out: MutableList<DecodedFrame>): Int {
        var pos = start + 1
        fun u8(): Int = bytes[pos++].toInt() and 0xFF
        fun u16(): Int = u8() or (u8() shl 8)
        val left = u16()
        val top = u16()
        val w = u16()
        val h = u16()
        val packed = u8()
        check(packed and 0x80 != 0) { "本测试只认带局部色表的帧" }
        val tableSize = 1 shl ((packed and 0x07) + 1)
        val palette = IntArray(tableSize)
        for (i in 0 until tableSize) {
            val r = u8()
            val g = u8()
            val b = u8()
            palette[i] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
        }
        val minCodeSize = u8()
        val data = ByteArrayOutputStream()
        while (true) {
            val len = u8()
            if (len == 0) break
            data.write(bytes, pos, len)
            pos += len
        }
        val indices = lzwDecode(data.toByteArray(), minCodeSize, w * h)
        val argb = IntArray(w * h) { palette[indices[it] and 0xFF] }
        if (left != 0 || top != 0 || w != screenW || h != screenH) error("本测试只认整幅帧")
        out.add(DecodedFrame(w, h, delay, argb))
        return pos
    }

    private fun lzwDecode(data: ByteArray, minCodeSize: Int, expected: Int): IntArray {
        val clear = 1 shl minCodeSize
        val eoi = clear + 1
        var codeSize = minCodeSize + 1
        var next = eoi + 1
        val prefix = IntArray(4096) { -1 }
        val suffix = IntArray(4096)
        for (i in 0 until clear) suffix[i] = i
        val out = IntArray(expected)
        var outPos = 0
        var bitPos = 0
        fun readCode(): Int {
            var code = 0
            for (i in 0 until codeSize) {
                val byte = data[bitPos shr 3].toInt() and 0xFF
                val bit = (byte shr (bitPos and 7)) and 1
                code = code or (bit shl i)
                bitPos++
            }
            return code
        }
        fun firstChar(code: Int): Int {
            var c = code
            while (c >= clear) c = prefix[c]
            return c
        }
        val stack = IntArray(4096)
        var prev = -1
        while (true) {
            val code = readCode()
            if (code == clear) {
                codeSize = minCodeSize + 1
                next = eoi + 1
                prev = -1
                continue
            }
            if (code == eoi) break
            var cur = code
            var sp = 0
            if (cur >= next) {
                check(cur == next) { "非法码 $cur ≥ $next" }
                stack[sp++] = firstChar(prev)
                cur = prev
            }
            while (cur >= clear) {
                stack[sp++] = suffix[cur]
                cur = prefix[cur]
            }
            stack[sp++] = cur
            for (i in sp - 1 downTo 0) {
                check(outPos < expected + 1)
                if (outPos < expected) out[outPos] = stack[i]
                outPos++
            }
            if (prev >= 0 && next < 4096) {
                prefix[next] = prev
                suffix[next] = stack[sp - 1]
                next++
                if (next == (1 shl codeSize) && codeSize < 12) codeSize++
            }
            prev = code
        }
        check(outPos == expected) { "解码像素数 $outPos ≠ $expected" }
        return out
    }
}
