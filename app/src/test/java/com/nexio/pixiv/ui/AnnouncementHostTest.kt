package com.nexio.pixiv.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.style.TextDecoration
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AnnouncementHostTest {
    private val linkColor = Color(0xFFD87A56)

    @Test
    fun turnsAnnouncementUrlIntoOfficialDefaultUriHandlerLinkAnnotation() {
        val content = "已建telegram群组，欢迎大家加入，若无法复制请截图手动输入到浏览器中\nhttps://t.me/PexiovChat"
        val annotated = announcementAnnotatedContent(content, linkColor)

        assertEquals(content, annotated.text)
        val links = annotated.getLinkAnnotations(0, annotated.length)
        assertEquals(1, links.size)

        val range = links.single()
        assertEquals("https://t.me/PexiovChat", annotated.text.substring(range.start, range.end))
        val annotation = range.item as LinkAnnotation.Url
        assertEquals("https://t.me/PexiovChat", annotation.url)
        // 不设自定义 listener，交由 Compose Text 内置的 LocalUriHandler 用系统默认浏览器打开。
        assertNull(annotation.linkInteractionListener)
        assertEquals(linkColor, annotation.styles?.style?.color)
        assertEquals(TextDecoration.Underline, annotation.styles?.style?.textDecoration)
        assertEquals(linkColor.copy(alpha = 0.65f), annotation.styles?.pressedStyle?.color)
    }

    @Test
    fun supportsMultipleLinksWithChinesePunctuationAndWwwPrefix() {
        val content = "群组：https://t.me/PexiovChat，官网（www.pexiov.top）。"
        val annotated = announcementAnnotatedContent(content, linkColor)

        assertEquals(content, annotated.text)
        val links = annotated.getLinkAnnotations(0, annotated.length)
        assertEquals(2, links.size)

        val first = links[0].item as LinkAnnotation.Url
        val second = links[1].item as LinkAnnotation.Url
        assertEquals("https://t.me/PexiovChat", first.url)
        assertEquals("https://www.pexiov.top", second.url)
        assertEquals("www.pexiov.top", annotated.text.substring(links[1].start, links[1].end))
    }

    @Test
    fun plainAnnouncementContainsNoLinkAnnotations() {
        val content = "今晚 12 点例行维护，预计 30 分钟。"
        val annotated = announcementAnnotatedContent(content, linkColor)

        assertEquals(content, annotated.text)
        assertTrue(annotated.getLinkAnnotations(0, annotated.length).isEmpty())
    }
}
