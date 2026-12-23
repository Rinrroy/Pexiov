package com.nexio.pixiv.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 谷歌翻译（非漫画 / 小说正文的短文本翻译）纯规则单测：语言码、分块与响应解析。 */
class GoogleTranslateTest {

    @Test
    fun languageCodeMapsAppNamesAndPassesThroughLocaleCodes() {
        assertEquals("zh-CN", GoogleTranslate.languageCode("简体中文"))
        assertEquals("zh-TW", GoogleTranslate.languageCode("繁體中文"))
        assertEquals("en", GoogleTranslate.languageCode("English"))
        assertEquals("ja", GoogleTranslate.languageCode("日本語"))
        assertEquals("zh-CN", GoogleTranslate.languageCode(""))
        assertEquals("ko", GoogleTranslate.languageCode("ko"))
        assertEquals("zh-CN", GoogleTranslate.languageCode("不认识的"))
    }

    @Test
    fun parseJoinsTranslatedSegmentsFromGtxResponse() {
        val body = """[[["你好，世界。","こんにちは、世界。",null,null,10],["这是测试。","これはテストです。",null,null,10]],null,"ja"]"""
        assertEquals("你好，世界。这是测试。", GoogleTranslate.parse(body))
    }

    @Test
    fun parseReturnsNullForGarbageOrEmpty() {
        assertNull(GoogleTranslate.parse("<html>429</html>"))
        assertNull(GoogleTranslate.parse(""))
        assertNull(GoogleTranslate.parse("[]"))
        assertNull(GoogleTranslate.parse("[[[]]]"))
    }

    @Test
    fun shortTextStaysOneChunk() {
        val text = "こんにちは\n世界"
        assertEquals(listOf(text), GoogleTranslate.chunk(text))
    }

    @Test
    fun longTextSplitsByLinesAndKeepsContent() {
        val lines = (1..300).map { "第${it}行 这是一个比较长的测试句子用来撑长度" }
        val text = lines.joinToString("\n")
        val parts = GoogleTranslate.chunk(text)
        assertTrue(parts.size > 1)
        assertTrue(parts.all { it.length <= 1600 })
        assertEquals(text, parts.joinToString("\n"))
    }

    @Test
    fun singleOverlongLineIsHardCut() {
        val text = "あ".repeat(4000)
        val parts = GoogleTranslate.chunk(text)
        assertEquals(3, parts.size)
        assertTrue(parts.all { it.length <= 1600 })
        assertEquals(text, parts.joinToString(""))
    }
}
