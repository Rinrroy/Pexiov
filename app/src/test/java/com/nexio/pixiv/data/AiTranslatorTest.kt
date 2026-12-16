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
}
