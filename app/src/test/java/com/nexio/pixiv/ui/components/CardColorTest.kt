package com.nexio.pixiv.ui.components

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CardColorTest {
    @Test
    fun mutedCardColorLowersSaturationAndLiftsDarkColors() {
        val red = mutedCardColor(Color(0xFFFF0000))
        // 高饱和纯红会被压成低饱和灰红：红通道仍最高，但绿蓝抬起来且亮度不过暗
        assertTrue(red.red > red.green)
        assertEquals(red.green, red.blue, 0.02f)
        assertTrue(red.red in 0.42f..0.75f)
        assertTrue(red.green > 0.15f)

        val black = mutedCardColor(Color.Black)
        assertTrue("纯黑封面取色也要抬到中明度灰，不再压成黑块", black.red > 0.32f)
        assertTrue(black.red < 0.5f)

        val white = mutedCardColor(Color.White)
        assertTrue(white.red in 0.38f..0.5f)
    }
}
