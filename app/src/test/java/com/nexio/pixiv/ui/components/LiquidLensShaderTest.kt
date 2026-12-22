package com.nexio.pixiv.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LiquidLensShaderTest {
    @Test
    fun scaledVariantOnlyDiffersByPxScale() {
        val plain = liquidLensShader(scaled = false)
        val scaled = liquidLensShader(scaled = true)
        assertTrue(scaled.contains("uniform float pxScale;"))
        assertTrue(scaled.contains("posPx / pxScale"))
        assertTrue(scaled.contains("content.eval(p * pxScale)"))
        // 去掉 pxScale 的三处换算后必须与全尺寸版本逐字一致，避免两份 shader 漂移
        val normalized = scaled
            .replace("uniform float pxScale;\n", "")
            .replace(" / pxScale", "")
            .replace(" * pxScale", "")
        assertEquals(plain, normalized)
    }
}
