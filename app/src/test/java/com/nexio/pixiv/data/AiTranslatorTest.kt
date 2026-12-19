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
    fun mangaPrompt_keepsReadingOrderAndNoTextRule() {
        val prompt = AiTranslator.mangaPrompt("简体中文")
        assertTrue(prompt.contains("简体中文"))
        assertTrue(prompt.contains("从右到左"))
        assertTrue(prompt.contains("[]"))
        assertTrue(prompt.contains("\"box\""))
    }

    @Test
    fun visionUrl_convertsOriginalToMaster1200() {
        assertEquals(
            "https://i.pximg.net/img-master/img/2026/04/19/14/47/29/143737665_p0_master1200.jpg",
            AiTranslator.visionUrl("https://i.pximg.net/img-original/img/2026/04/19/14/47/29/143737665_p0.png"),
        )
        val master = "https://i.pximg.net/img-master/img/2026/04/19/14/47/29/143737665_p0_master1200.jpg"
        assertEquals(master, AiTranslator.visionUrl(master))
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

    @Test
    fun splitTranslation_splits_on_marker_and_cleans_marker_leftovers() {
        val content = "第一段[[P]]第二段\\u0000第三段[[P]]  第四段  "
        assertEquals(
            listOf("第一段", "第二段第三段", "第四段"),
            AiTranslator.splitTranslation(content),
        )
    }

    @Test
    fun splitTranslation_drops_blank_pieces() {
        assertEquals(listOf("只有一段"), AiTranslator.splitTranslation("[[P]]只有一段[[P]]"))
    }
}
