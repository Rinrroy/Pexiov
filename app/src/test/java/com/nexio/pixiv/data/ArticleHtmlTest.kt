package com.nexio.pixiv.data

import org.junit.Assert.assertEquals
import org.junit.Test

/** [ArticleHtml.parseTags] 单测：特辑「本文标签」解析。 */
class ArticleHtmlTest {

    private val sample = """
        <div class="am__tags" data-gtm-category="Article"><h3>本文标签</h3>
        <ul class="_tag-list">
        <li><a href="/zh/t/86" class="tls__list-item">同人创作</a></li>
        <li><a href="/zh/t/887" class="tls__list-item">药屋少女的呢喃</a></li>
        <li><a href="/zh/t/86" class="tls__list-item">同人创作</a></li>
        <li><a href="/zh/a/123">无关链接</a></li>
        </ul></div>
    """.trimIndent()

    @Test
    fun parseTags_readsTagAnchorsAndDedupes() {
        assertEquals(listOf("同人创作", "药屋少女的呢喃"), ArticleHtml.parseTags(sample))
    }

    @Test
    fun parseTags_emptyWithoutTagBlock() {
        assertEquals(
            emptyList<String>(),
            ArticleHtml.parseTags("""<html><body><a href="/zh/t/1">x</a></body></html>"""),
        )
    }

    @Test
    fun parseTags_stripsNestedMarkup() {
        val html = """<div class="am__tags"><ul><li><a href="/zh/t/9"><b>漫画</b>特辑</a></li></ul></div>"""
        assertEquals(listOf("漫画特辑"), ArticleHtml.parseTags(html))
    }

    @Test
    fun parseTags_skipsNavTagListWithoutArticleLinks() {
        // 顶部导航的 _tag-list 在正文标签之前，且只有分类链接：不能当成空结果返回。
        val html = """
            <nav><div class="gnv__tag-list-button-container"><ul class="_tag-list">
            <li><a href="/zh/c/illustration">插画</a></li></ul></div></nav>
            <div class="am__tags"><ul class="_tag-list">
            <li><a href="/zh/t/86">同人创作</a></li></ul></div>
        """.trimIndent()
        assertEquals(listOf("同人创作"), ArticleHtml.parseTags(html))
    }
}
