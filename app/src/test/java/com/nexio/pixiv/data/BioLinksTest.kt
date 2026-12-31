package com.nexio.pixiv.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BioLinksTest {
    @Test
    fun plainTextStaysOneSegment() {
        val text = "心温まるかわいいものが好きです('ω')\nよろしくお願いします"
        assertEquals(listOf(BioSegment(text)), BioLinks.parse(text))
        assertEquals(emptyList<BioSegment>(), BioLinks.parse(""))
    }

    @Test
    fun findsHttpAndWwwLinksWithChinesePunctuation() {
        val text = "推特 https://twitter.com/daddymulk2013，主页 www.pixiv.net/users/123。"
        val parts = BioLinks.parse(text)
        assertEquals(BioSegment("推特 "), parts[0])
        assertEquals(BioSegment("https://twitter.com/daddymulk2013", "https://twitter.com/daddymulk2013"), parts[1])
        assertEquals(BioSegment("，主页 "), parts[2])
        assertEquals(BioSegment("www.pixiv.net/users/123", "https://www.pixiv.net/users/123"), parts[3])
        assertEquals(BioSegment("。"), parts[4])
        assertEquals(text, parts.joinToString("") { it.text })
    }

    @Test
    fun trimsTrailingParenthesesAndEnglishPunctuation() {
        val text = "(see https://example.com/a_(b)) and http://example.com/x."
        val links = BioLinks.parse(text).filter { it.url != null }
        assertEquals(listOf("https://example.com/a_(b)", "http://example.com/x"), links.map { it.url })
        val wrapped = BioLinks.parse("（https://example.com/y）")
        assertEquals("https://example.com/y", wrapped.first { it.url != null }.url)
        assertEquals(null, BioLinks.parse("没有链接的文字").firstOrNull()?.url)
        assertEquals(listOf(BioSegment("https://")), BioLinks.parse("https://"))
        assertNull(BioLinks.parse("https://")?.firstOrNull()?.url)
    }

    @Test
    fun normalizesUppercaseSchemesAndSkipsHostlessPrefixes() {
        val parts = BioLinks.parse("见 HTTPS://t.me/PexiovChat 和 WWW.pexiov.top")
        val links = parts.filter { it.url != null }
        assertEquals(
            listOf("https://t.me/PexiovChat", "https://www.pexiov.top"),
            links.map { it.url },
        )
        assertEquals(listOf(BioSegment("https://.")), BioLinks.parse("https://."))
        assertEquals(listOf(BioSegment("www..")), BioLinks.parse("www.."))
    }
}
