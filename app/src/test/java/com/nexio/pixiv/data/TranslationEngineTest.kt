package com.nexio.pixiv.data

import com.google.gson.JsonParser
import com.sun.net.httpserver.HttpServer
import java.net.InetSocketAddress
import java.util.concurrent.CopyOnWriteArrayList
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TranslationEngineTest : LocalizedTest() {
    private fun engine(base: String, local: Boolean = false) =
        TranslationEngine(base, if (local) "" else "dummy", "demo", true, local)

    @Test
    fun handlesBaseAndCompleteUrls() {
        val host = "https://example.test"
        listOf("", "/v1", "/v1/", "/v1/chat/completions").forEach {
            assertEquals("$host/v1/chat/completions", engine(host + it).chatUrl)
            assertEquals("$host/v1/models", engine(host + it).modelsUrl)
        }
        listOf("", "/api", "/api/chat", "/v1/").forEach {
            assertEquals("$host/api/chat", engine(host + it, true).chatUrl)
            assertEquals("$host/api/tags", engine(host + it, true).modelsUrl)
        }
        assertFalse(engine("http://").ready)
        assertFalse(engine("https://user@example.test").ready)
        assertNull(engine(host, true).request().build().header("Authorization"))
        val free = TranslationEngine(host, "", "demo", true, false, keyOptional = true)
        assertTrue(free.ready)
        assertNull(free.request().build().header("Authorization"))
        assertFalse(TranslationEngine(host, "", "demo", true, false).ready)
    }

    @Test
    fun distinguishesRefusalsFromOtherFailuresAndDialogue() {
        fun issue(body: String) = (runCatching { AiTranslator.extractContent(body) }.exceptionOrNull() as TranslationFailure).issue
        assertEquals(
            TranslationIssue.FILTERED,
            issue("""{"choices":[{"finish_reason":"content_filter","message":{"content":"partial"}}]}"""),
        )
        assertEquals(TranslationIssue.REFUSED, issue("""{"choices":[{"message":{"refusal":"no","content":null}}]}"""))
        assertEquals(TranslationIssue.TRUNCATED, issue("""{"choices":[{"finish_reason":"length"}]}"""))
        assertEquals(TranslationIssue.REFUSED, issue("""{"choices":[{"message":{"content":"抱歉，我无法翻译这段内容。"}}]}"""))
        assertEquals("「我不能。」", AiTranslator.extractContent("""{"choices":[{"message":{"content":"「我不能。」"}}]}"""))
        assertEquals(TranslationIssue.FILTERED, TranslationResponse.httpError(400, """{"error":{"code":"content_filter"}}""").issue)
        assertEquals(TranslationIssue.FILTERED, TranslationResponse.httpError(400, "Content Exists Risk").issue)
        assertEquals(TranslationIssue.AUTH, TranslationResponse.httpError(401, "").issue)
        assertEquals(TranslationIssue.RATE_LIMIT, TranslationResponse.httpError(429, "").issue)
        assertEquals(TranslationIssue.SERVICE, TranslationResponse.httpError(500, "").issue)
        assertEquals(TranslationIssue.FORMAT, issue("invalid"))
    }

    @Test
    fun nativeAndCompatibleProtocolsWorkOnLoopback() = runBlocking {
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        val requests = CopyOnWriteArrayList<Triple<String, String?, String>>()
        server.createContext("/") { exchange ->
            val path = exchange.requestURI.path
            val body = exchange.requestBody.bufferedReader().use { it.readText() }
            requests.add(Triple(path, exchange.requestHeaders.getFirst("Authorization"), body))
            val (code, response) = when (path) {
                "/api/tags" -> 200 to """{"models":[{"name":"local-a"}]}"""
                "/api/chat" -> 200 to """{"done":true,"message":{"content":"本地译文"}}"""
                "/v1/models" -> 200 to """{"data":[{"id":"remote-a"}]}"""
                "/v1/chat/completions" -> when {
                    "enable_thinking" in body -> 400 to "unsupported enable_thinking"
                    else -> 200 to """{"choices":[{"message":{"content":"第一段[[P]]第二段"}}]}"""
                }
                else -> 404 to ""
            }
            val bytes = response.toByteArray()
            exchange.sendResponseHeaders(code, bytes.size.toLong())
            exchange.responseBody.use { it.write(bytes) }
        }
        server.start()
        try {
            val base = "http://127.0.0.1:${server.address.port}"
            val local = engine(base, true)
            val remote = engine(base)
            assertEquals(listOf("local-a"), AiTranslator.fetchModels(local).getOrThrow())
            assertEquals(listOf("本地译文"), AiTranslator.testConnection(local).getOrThrow())
            assertEquals(listOf("remote-a"), AiTranslator.fetchModels(remote).getOrThrow())
            val result = AiTranslator.translateBatch(listOf("一", "二"), remote, "中文", "统一人名")
            assertEquals(listOf("第一段", "第二段"), result)
            assertEquals(5, requests.size)
            assertTrue(requests.take(2).all { it.second == null })
            assertTrue(requests.drop(2).all { it.second == "Bearer dummy" })
            val native = JsonParser.parseString(requests[1].third).asJsonObject
            assertFalse(native["stream"].asBoolean)
            assertFalse(native["think"].asBoolean)
            assertTrue(requests.takeLast(2).all { it.third.contains("统一人名") })
            assertFalse(requests.last().third.contains("enable_thinking"))
            val messages = JsonParser.parseString(requests.last().third).asJsonObject.getAsJsonArray("messages")
            assertTrue(messages[0].asJsonObject["content"].asString.contains("文学译者"))
            assertEquals("一\n[[P]]\n二", messages[1].asJsonObject["content"].asString)
        } finally {
            server.stop(0)
        }
    }

    @Test
    fun deepSeekUsesItsOwnThinkingFlag() {
        val json = AiTranslator.buildJson("文", "demo", noThinking = true, deepSeek = true)
        val request = JsonParser.parseString(json).asJsonObject
        assertEquals("disabled", request.getAsJsonObject("thinking")["type"].asString)
        assertFalse(request.has("enable_thinking"))
    }

    @Test
    fun concurrentFailurePreservesOrderAndRetriesOnlyMissingParagraph() = runBlocking {
        val source = listOf("a".repeat(900), "b".repeat(900), "c".repeat(900))
        val saved = mutableListOf<TranslationProgress>()
        val partial = TranslationRunner.run(source, TranslationProgress(List(3) { null }), checkpoint = { saved.add(it) }) { batch ->
            when (batch.single().first()) {
                'b' -> throw TranslationFailure(TranslationIssue.FILTERED)
                'a' -> delay(30)
            }
            listOf(batch.single().take(1))
        }
        assertEquals(listOf("a", null, "c"), partial.lines)
        assertEquals(mapOf(1 to TranslationIssue.FILTERED), partial.issues)
        assertEquals(3, saved.size)
        val complete = TranslationRunner.run(source, partial, checkpoint = {}) { batch ->
            assertEquals(listOf(source[1]), batch)
            listOf("B")
        }
        assertEquals(listOf("a", "B", "c"), complete.lines)
        assertTrue(complete.complete && complete.issues.isEmpty())
    }

    @Test
    fun cancellationAndSingleParagraphRetry() = runBlocking {
        val source = listOf("a".repeat(900), "b", "c")
        var saved = TranslationProgress(List(3) { null })
        val attempt = runCatching {
            TranslationRunner.run(source, saved, workers = 1, checkpoint = { saved = it }) { batch ->
                if (batch.first() == "b") throw CancellationException("cancelled")
                listOf("A")
            }
        }
        assertTrue(attempt.exceptionOrNull() is CancellationException)
        assertEquals(listOf("A", null, null), saved.lines)
        val updated = TranslationRunner.run(source, saved, only = 2, checkpoint = {}) { batch ->
            assertEquals(listOf("c"), batch)
            listOf("C")
        }
        assertEquals(listOf("A", null, "C"), updated.lines)
    }

    @Test
    fun stopsDispatchingOnAuthFailureAndRejectsBadAlignment() = runBlocking {
        val source = listOf("a".repeat(900), "b", "c")
        val initial = TranslationProgress(List(3) { null })
        val stopped = TranslationRunner.run(source, initial, workers = 1, checkpoint = {}) {
            throw TranslationFailure(TranslationIssue.AUTH)
        }
        assertEquals(mapOf(0 to TranslationIssue.AUTH), stopped.issues)
        val partial = TranslationRunner.run(source.drop(1), TranslationProgress(listOf(null, null)), checkpoint = {}) {
            listOf("B", "")
        }
        assertEquals(listOf("B", null), partial.lines)
        assertEquals(TranslationIssue.FORMAT, partial.issues[1])
    }

    @Test
    fun restartRestoresProgressAndDoesNotResendCompletedText() = runBlocking {
        val dir = java.nio.file.Files.createTempDirectory("translation-resume").toFile()
        try {
            val source = listOf("甲".repeat(899), "乙乙", "丙")
            fun reopen() = AiTranslationCache.open(dir, 19L, "简体中文", "敬语", source)
            val first = reopen()
            val initial = TranslationProgress(List(source.size) { null })
            TranslationRunner.run(source, initial, workers = 1, checkpoint = { assertTrue(first.save(it)) }) {
                if (it.first().startsWith("甲")) listOf("A") else throw java.io.IOException()
            }
            val resumed = requireNotNull(reopen().load())
            assertEquals(1, resumed.done)
            assertEquals(TranslationIssue.NETWORK, resumed.issues[1])
            TranslationRunner.run(source, resumed, checkpoint = { assertTrue(reopen().save(it)) }) {
                assertEquals(listOf("乙乙", "丙"), it)
                listOf("B", "C")
            }
            assertEquals(TranslationProgress(listOf("A", "B", "C")), reopen().load())
        } finally {
            dir.deleteRecursively()
        }
    }
}
