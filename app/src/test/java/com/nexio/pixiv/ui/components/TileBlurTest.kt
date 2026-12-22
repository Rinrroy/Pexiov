package com.nexio.pixiv.ui.components

import kotlin.random.Random
import org.junit.Assert.assertArrayEquals
import org.junit.Test

class TileBlurTest {
    @Test
    fun alternatingBuffersMatchClampedReference() {
        val random = Random(311)
        for ((w, h) in listOf(1 to 1, 1 to 19, 31 to 2, 64 to 37, 96 to 96)) {
            for (radius in listOf(1, 8)) {
                val actual = IntArray(w * h) { random.nextInt() }
                val temp = IntArray(w * h)
                var expected = actual.copyOf()
                repeat(3) {
                    for (horizontal in listOf(true, false)) {
                        val src = if (horizontal) actual else temp
                        val dst = if (horizontal) temp else actual
                        boxBlurPass(src, dst, w, h, radius, horizontal)
                        expected = IntArray(w * h) { index ->
                            var color = 0
                            for (shift in 0..24 step 8) {
                                var sum = 0
                                for (offset in -radius..radius) {
                                    val x = (index % w + if (horizontal) offset else 0).coerceIn(0, w - 1)
                                    val y = (index / w + if (horizontal) 0 else offset).coerceIn(0, h - 1)
                                    sum += (expected[y * w + x] ushr shift) and 255
                                }
                                color = color or ((sum / (2 * radius + 1)) shl shift)
                            }
                            color
                        }
                        assertArrayEquals(expected, dst)
                    }
                }
            }
        }
    }
}
