package com.nexio.pixiv.data

import com.sun.net.httpserver.HttpServer
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.net.InetSocketAddress
import java.util.concurrent.atomic.AtomicInteger
import javax.imageio.ImageIO
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MangaBatchTest : LocalizedTest() {
    private fun png(): ByteArray {
        val img = BufferedImage(24, 24, BufferedImage.TYPE_INT_RGB)
        for (y in 0 until 24) for (x in 0 until 24) img.setRGB(x, y, 0xffffff)
        val out = ByteArrayOutputStream()
        ImageIO.write(img, "png", out)
        return out.toByteArray()
    }

    @Test
    fun pagesTranslateConcurrentlyAndKeepEveryResult() = runBlocking {
        val active = AtomicInteger(0)
        val peak = AtomicInteger(0)
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.executor = java.util.concurrent.Executors.newFixedThreadPool(6)
        server.createContext("/") { exchange ->
            exchange.requestBody.readBytes()
            val now = active.incrementAndGet()
            peak.accumulateAndGet(now) { a, b -> maxOf(a, b) }
            Thread.sleep(160)
            active.decrementAndGet()
            val content = """[{"box":[100,100,300,300],"text":"译文","dir":"v"}]"""
            val message = """{"message":{"content":${AppJson.gson.toJson(content)}}}"""
            val response = """{"choices":[$message]}""".toByteArray()
            exchange.sendResponseHeaders(200, response.size.toLong())
            exchange.responseBody.use { it.write(response) }
        }
        server.start()
        try {
            val engine = TranslationEngine("http://127.0.0.1:${server.address.port}", "test", "demo", false, false)
            val pages = List(6) { "https://example.invalid/p$it.jpg" }
            val image = png()
            val snapshots = mutableListOf<TranslationProgress>()
            val result = AiTranslator.translateMangaPages(
                pages = pages,
                initial = TranslationProgress(List(pages.size) { null }),
                engine = engine,
                rules = "",
                language = "简体中文",
                only = null,
                fetch = { image to "image/png" },
                hints = { emptyList() },
                encode = { java.util.Base64.getEncoder().encodeToString(it) },
                checkpoint = { snapshots += it },
            )
            assertTrue("并发数应在 2..3，实际 ${peak.get()}", peak.get() in 2..3)
            assertTrue(result.complete)
            assertEquals(6, result.lines.count { it != null })
            assertEquals(6, snapshots.size)
            assertEquals(6, snapshots.last().done)
        } finally {
            server.stop(0)
        }
    }

    @Test
    fun fatalHttpErrorStopsDispatchAndLeavesRemainingPagesBlank() = runBlocking {
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/") { exchange ->
            exchange.requestBody.readBytes()
            val response = """{"error":{"message":"invalid api key"}}""".toByteArray()
            exchange.sendResponseHeaders(401, response.size.toLong())
            exchange.responseBody.use { it.write(response) }
        }
        server.start()
        try {
            val engine = TranslationEngine("http://127.0.0.1:${server.address.port}", "test", "demo", false, false)
            val pages = List(4) { "https://example.invalid/p$it.jpg" }
            val image = png()
            val result = AiTranslator.translateMangaPages(
                pages = pages,
                initial = TranslationProgress(List(pages.size) { null }),
                engine = engine,
                rules = "",
                language = "简体中文",
                only = null,
                fetch = { image to "image/png" },
                hints = { emptyList() },
                encode = { java.util.Base64.getEncoder().encodeToString(it) },
                checkpoint = {},
            )
            assertTrue(result.issues.values.any { it == TranslationIssue.AUTH })
            assertTrue(result.done < pages.size)
        } finally {
            server.stop(0)
        }
    }
}
