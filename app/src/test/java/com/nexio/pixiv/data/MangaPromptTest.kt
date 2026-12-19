package com.nexio.pixiv.data

import com.google.gson.JsonParser
import com.sun.net.httpserver.HttpServer
import java.net.InetSocketAddress
import java.util.concurrent.CopyOnWriteArrayList
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MangaPromptTest {
    private val left = MangaBox(110, 75, 190, 230)
    private val right = MangaBox(750, 83, 840, 220)

    @Test
    fun fullPagePreservesIdsEvenWhenReadingOrderDiffers() {
        val prompt = AiTranslator.mangaPrompt("繁體中文", listOf(left, right))
        assertTrue("繁體中文" in prompt)
        assertTrue("1=[110,75,190,230]" in prompt)
        assertTrue("2=[750,83,840,220]" in prompt)
        assertTrue("编号之外" in prompt && "\"box\"" in prompt)
        assertTrue("反白字" in prompt && "否定" in prompt)
    }

    @Test
    fun noHintsRequestsCoordinatesWithoutInventingAnId() {
        val prompt = AiTranslator.mangaPrompt("English")
        assertFalse("\"id\"" in prompt)
        assertTrue("\"box\"" in prompt && "English" in prompt)
    }

    @Test
    fun supplementNamesOnlyPendingRegions() {
        val prompt = AiTranslator.mangaPrompt("日本語", listOf(right), supplement = true)
        assertTrue("仅补译" in prompt && "1=[750,83,840,220]" in prompt)
        assertFalse("\"box\"" in prompt || "翻译整页" in prompt || "编号之外" in prompt)
    }

    @Test
    fun bothVisionProtocolsSendOneSetOfInstructionsAndPreserveBubbleMapping() = runBlocking {
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        val requests = CopyOnWriteArrayList<String>()
        server.createContext("/") { exchange ->
            requests.add(exchange.requestBody.bufferedReader().use { it.readText() })
            val result = """[{"id":2,"text":"别走！","dir":"v"},{"id":1,"text":"嗯？","dir":"v"}]"""
            val message = """{"message":{"content":${AppJson.gson.toJson(result)}}}"""
            val response = if (exchange.requestURI.path == "/api/chat") message else """{"choices":[$message]}"""
            val bytes = response.toByteArray()
            exchange.sendResponseHeaders(200, bytes.size.toLong())
            exchange.responseBody.use { it.write(bytes) }
        }
        server.start()
        try {
            for (local in listOf(false, true)) {
                val engine = TranslationEngine("http://127.0.0.1:${server.address.port}", "test", "demo", false, local)
                val json = AiTranslator.translateMangaPage("YWJj", "image/jpeg", listOf(left, right), engine, "简体中文", "称呼统一")
                val rows = MangaLettering.decode(json)
                assertEquals(listOf(right to "别走！", left to "嗯？"), rows.map { it.box to it.text })
                val messages = JsonParser.parseString(requests.last()).asJsonObject.getAsJsonArray("messages")
                val system = messages[0].asJsonObject["content"].asString
                assertTrue("称呼统一" in system && "简体中文" in system)
                val user = messages[1].asJsonObject
                assertFalse("1=[110,75,190,230]" in user.toString())
                if (local) {
                    assertEquals("YWJj", user.getAsJsonArray("images")[0].asString)
                } else {
                    val entry = user.getAsJsonArray("content")[1].asJsonObject
                    assertEquals("data:image/jpeg;base64,YWJj", entry.getAsJsonObject("image_url")["url"].asString)
                }
            }
            assertEquals(2, requests.size)
        } finally {
            server.stop(0)
        }
    }
}
