package com.nexio.pixiv.data

import com.sun.net.httpserver.HttpServer
import java.net.InetSocketAddress
import java.util.Locale
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.Assert.assertTrue

class TagInfoTest : LocalizedTest() {
    @Test
    fun webIllustKeepsTagTranslations() {
        val body = """
            {"body":{"id":"555","title":"详情","userId":"66","userName":"作者",
             "tags":{"tags":[
               {"tag":"初音ミク","translation":{"en":"初音未来"}},
               {"tag":"VOCALOID"},
               {"tag":"本家","translation":{"en":"原作"}},
               {"tag":"空译名","translation":{"en":"  "}}
             ]},"urls":{"thumb":"https://i.pximg.net/t.jpg"}}}
        """.trimIndent()
        val illust = PixivParsers.parseWebIllust(body)
        assertEquals(listOf("初音ミク", "VOCALOID", "本家", "空译名"), illust?.tags)
        assertEquals(mapOf("初音ミク" to "初音未来", "本家" to "原作"), illust?.tagTranslations)
    }

    @Test
    fun tagInfoCarriesTranslationReadingRelatedTagsAndDescription() {
        val body = """
            {"error":false,"body":{"tag":"初音ミク","word":"初音ミク",
             "pixpedia":{"abstract":"电子歌姬","image":"https://i.pximg.net/c.jpg",
               "yomigana":"はつねみく","siblingsTags":["KAITO","巡音ルカ"],
               "childrenTags":["桜ミク","雪ミク"],"parentTag":"VOCALOID",
               "description":{"ja":[
                 {"type":"text","content":"初音ミク（はつねみく）は"},
                 {"type":"tag","content":"VOCALOID"},
                 {"type":"text","content":"を代表する存在。"}
               ]}},
             "tagTranslation":{"初音ミク":{"en":"hatsune miku","zh":"初音未来","romaji":"hatsunemiku"}}}}
        """.trimIndent()
        val previous = I18n.locale
        I18n.applyLocale(Locale.SIMPLIFIED_CHINESE)
        val info = try {
            PixivParsers.parseTagInfo(body, "初音ミク")
        } finally {
            I18n.applyLocale(previous)
        }
        assertTrue(info?.hasPixpedia == true)
        assertEquals("zh", info?.translationLang)
        assertEquals("电子歌姬", info?.abstract)
        assertEquals("初音未来", info?.translation)
        assertEquals("はつねみく", info?.yomigana)
        assertEquals("hatsunemiku", info?.romaji)
        assertEquals(listOf("KAITO", "巡音ルカ"), info?.siblings)
        assertEquals(listOf("桜ミク", "雪ミク"), info?.children)
        assertEquals("VOCALOID", info?.parentTag)
        assertTrue(info?.description.orEmpty().contains("#VOCALOID"))
        assertTrue(info?.description.orEmpty().contains("初音ミク（はつねみく）は"))
    }

    @Test
    fun tagInfoFallsBackToBreadcrumbParentAndSearchTotal() {
        val prev = I18n.locale
        I18n.applyLocale(Locale.ENGLISH)
        try {
            val body = """
                {"error":false,"body":{"tag":"桜ミク",
                 "pixpedia":{"abstract":"a","image":"https://i.pximg.net/c.jpg"},
                 "breadcrumbs":{"successor":[{"tag":"初音ミク"},{"tag":"桜ミク"}],"current":[]},
                 "tagTranslation":{"桜ミク":{"en":"sakura miku","zh":"樱未来"}}}}
            """.trimIndent()
            val info = PixivParsers.parseTagInfo(body, "桜ミク")
            assertEquals("初音ミク", info?.parentTag)
            assertEquals("sakura miku", info?.translation)
            assertEquals("en", info?.translationLang)
            val search = """{"body":{"illustManga":{"total":10599,"data":[]}}}"""
            assertEquals(10599, PixivParsers.parseWebSearchTotal(search))
            assertEquals(0, PixivParsers.parseWebSearchTotal("{}"))
        } finally {
            I18n.applyLocale(prev)
        }
    }

    @Test
    fun tagWithoutPixpediaIsNotShownAsCard() {
        val body = """{"error":false,"body":{"tag":"無名","tagTranslation":{"無名":{"zh":"无名"}}}}"""
        val info = PixivParsers.parseTagInfo(body, "無名")
        assertEquals("无名", info?.translation)
        assertFalse(info?.hasPixpedia == true)
    }

    @Test
    fun shortTextTranslationReturnsOnlyTranslatedBody() = runBlocking {
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        val bodies = java.util.concurrent.CopyOnWriteArrayList<String>()
        server.createContext("/") { exchange ->
            bodies.add(exchange.requestBody.bufferedReader().use { it.readText() })
            val content = "一位虚拟歌手。"
            val message = """{"message":{"content":${AppJson.gson.toJson(content)}}}"""
            val response = """{"choices":[$message]}""".toByteArray()
            exchange.sendResponseHeaders(200, response.size.toLong())
            exchange.responseBody.use { it.write(response) }
        }
        server.start()
        try {
            val engine = TranslationEngine("http://127.0.0.1:${server.address.port}", "test", "demo", false, false)
            assertEquals("一位虚拟歌手。", AiTranslator.translateText("バーチャルシンガー。", engine, "简体中文"))
            assertTrue(bodies.single().contains("简体中文"))
        } finally {
            server.stop(0)
        }
    }
}
