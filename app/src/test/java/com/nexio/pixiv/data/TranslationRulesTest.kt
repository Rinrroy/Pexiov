package com.nexio.pixiv.data

import com.google.gson.JsonParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TranslationRulesTest : LocalizedTest() {
    private fun read(value: String) = TranslationRules.read(value.byteInputStream())

    @Test
    fun importsMarkdownAndNormalizesLineEndings() {
        assertEquals("# 人名\nまこと → 真琴", read("\uFEFF# 人名\r\nまこと → 真琴\r\n"))
    }

    @Test
    fun importsOnlyTheVisibleOverrideAndFallsBackToDefault() {
        val json = """{"ok":true,"content":"用敬语","defaultContent":"旧规则","path":"/private/info"}"""
        assertEquals("用敬语", read(json))
        assertEquals("旧规则", read(json.replace("用敬语", "")))
        assertEquals("本地词表", read("""{"content":"本地词表"}"""))
    }

    @Test
    fun rejectsEmptyOversizedBinaryAndInvalidOverrides() {
        val bad = listOf(
            " \n",
            "\u0000binary",
            "a".repeat(TranslationRules.MAX_CHARS + 1),
            "{broken",
            """{"ok":false,"content":"failed"}""",
            """{"content":12}""",
            """{"path":"/private"}""",
        )
        bad.forEach { assertTrue(runCatching { read(it) }.isFailure) }
        assertTrue(runCatching { TranslationRules.read(byteArrayOf(0xc3.toByte(), 0x28).inputStream()) }.isFailure)
    }

    @Test
    fun disabledPreservesLegacyRequestAndCache() {
        val json = AiTranslator.buildJson("本文", "demo", noThinking = true, rules = "")
        val messages = JsonParser.parseString(json).asJsonObject.getAsJsonArray("messages")
        assertEquals(1, messages.size())
        assertEquals("user", messages[0].asJsonObject["role"].asString)
        assertEquals("", TranslationRules.cacheSuffix(""))
    }

    @Test
    fun sendsRulesOnceEvenOnThinkingFallback() {
        val source = "彼女は笑った。\n[[P]]\nまたね。"
        val rules = "人名统一译为\"真琴\"。\n保留敬称。"
        for (flag in listOf(true, false)) {
            val json = AiTranslator.buildJson(source, "demo", noThinking = flag, rules = rules)
            val root = JsonParser.parseString(json).asJsonObject
            val messages = root.getAsJsonArray("messages")
            assertEquals(2, messages.size())
            assertEquals(flag, root.has("enable_thinking"))
            assertEquals("system", messages[0].asJsonObject["role"].asString)
            assertTrue(messages[0].asJsonObject["content"].asString.endsWith(rules))
            assertEquals(source, messages[1].asJsonObject["content"].asString)
        }
    }

    @Test
    fun cacheDoesNotMixRulesOrEmbedRuleText() {
        val suffix = TranslationRules.cacheSuffix("保留敬语")
        assertNotEquals(suffix, TranslationRules.cacheSuffix("省略敬语"))
        assertEquals(suffix, TranslationRules.cacheSuffix("保留敬语"))
        assertFalse(suffix.contains("保留敬语"))
    }

    @Test
    fun doesNotCacheMisalignedParagraphs() {
        assertTrue(runCatching { AiTranslator.parseTranslation("只返回一段", 2, "规则") }.isFailure)
        assertTrue(runCatching { AiTranslator.parseTranslation("[[P]]第一段[[P]]第二段", 2, "规则") }.isFailure)
        assertEquals(listOf("第一 段", "第二段"), AiTranslator.parseTranslation("第一\n段[[P]]第二段", 2, "规则"))
    }
}
