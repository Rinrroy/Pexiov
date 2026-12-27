package com.nexio.pixiv.data

import java.io.IOException
import org.junit.Assert.assertTrue
import org.junit.Test

/** 错误提示单测：PixShaft 接口的 403 不再套 pixiv 的文案。 */
class ErrorTextTest : LocalizedTest() {

    @Test
    fun pixshaft403MentionsCloudflareAndNetwork() {
        val text = ErrorText.of(IOException("PixShaft HTTP 403"))
        assertTrue(text.contains("Cloudflare"))
        assertTrue(text.contains("403"))
    }

    @Test
    fun pixshaft429IsRateLimit() {
        val text = ErrorText.of(IOException("PixShaft HTTP 429"))
        assertTrue(text.contains("429"))
    }

    @Test
    fun pixiv403KeepsOldText() {
        val text = ErrorText.of(IOException("HTTP 403"))
        assertTrue(text.contains("pixiv"))
    }
}
