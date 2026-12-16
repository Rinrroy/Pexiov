package com.nexio.pixiv.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** [AiTranslator.extractContent] 单测：解析 chat/completions 的响应。 */
class AiTranslatorTest {

    @Test
    fun extractContent_reads_first_choice() {
        val body = """
            {"choices":[{"message":{"role":"assistant","content":"译文第一段\n\u0000\n译文第二段"}}]}
        """.trimIndent()
        assertEquals("译文第一段\n\u0000\n译文第二段", AiTranslator.extractContent(body))
    }

    @Test
    fun extractContent_surfaces_api_error() {
        val result = runCatching { AiTranslator.extractContent("""{"error":{"message":"invalid api key"}}""") }
        assertTrue(result.isFailure)
        assertEquals("invalid api key", result.exceptionOrNull()?.message)
    }

    @Test
    fun extractContent_rejects_non_json() {
        assertTrue(runCatching { AiTranslator.extractContent("<html>502</html>") }.isFailure)
    }

    @Test
    fun parseModels_reads_ids() {
        val body = """{"data":[{"id":"gpt-4o-mini"},{"id":"deepseek-chat"}]}"""
        assertEquals(listOf("deepseek-chat", "gpt-4o-mini"), AiTranslator.parseModels(body))
    }

    @Test
    fun parseModels_returns_empty_for_unexpected_shape() {
        assertEquals(emptyList<String>(), AiTranslator.parseModels("""{"object":"list"}"""))
        assertTrue(runCatching { AiTranslator.parseModels("nope") }.isFailure)
    }

    @Test
    fun buildJson_keeps_prompt_intact() {
        // 段落分隔符 \u0000 和引号、反斜杠都要能原样还原，否则服务端会报「非法 JSON」
        val prompt = "第一段\u0000第二段 \"引号\" \\ 反斜杠"
        val json = AiTranslator.buildJson(prompt, "test-model")
        val root = com.google.gson.JsonParser.parseString(json).asJsonObject
        assertEquals("test-model", root.get("model").asString)
        val content = root.getAsJsonArray("messages")[0].asJsonObject.get("content").asString
        assertEquals(prompt, content)
    }
}
