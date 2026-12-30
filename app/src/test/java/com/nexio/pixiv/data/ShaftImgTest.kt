package com.nexio.pixiv.data

import java.io.ByteArrayInputStream
import java.io.IOException
import java.io.InputStream
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.runBlocking
import okhttp3.Call
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.asResponseBody
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.buffer
import okio.source
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** ShaftImg 双 CDN 路径校验、改写、熔断回退与分片下载单测。 */
class ShaftImgTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val original = "https://i.pximg.net/img-original/img/2021/02/18/00/30/00/87856718_p0.jpg"
    private val originalPath = "/img-original/img/2021/02/18/00/30/00/87856718_p0.jpg"

    @Test
    fun eligible_original_path_only() {
        assertTrue(ShaftImg.isEligiblePath(originalPath))
        assertTrue(ShaftImg.isEligiblePath("/img-original/img/2021/02/18/00/30/00/abc_DEF-1_p12.PNG"))
        assertFalse(ShaftImg.isEligiblePath("/img-master/img/2021/02/18/00/30/00/87856718_p0_master1200.jpg"))
        assertFalse(ShaftImg.isEligiblePath("/c/540x540_70/img-master/img/2021/02/18/00/30/00/87856718_p0.jpg"))
        assertTrue(ShaftImg.isEligiblePath("/img-original/img/2021/02/18/00/30/00/87856718_p0.webp"))
        assertFalse(ShaftImg.isEligiblePath("/img-original/img/../2021/87856718_p0.jpg"))
        assertFalse(ShaftImg.isEligiblePath("/user-profile/img/123.jpg"))
    }

    @Test
    fun rewrite_uses_primary_and_secondary_hosts() {
        assertEquals(
            "https://cdn.shaftimg.com$originalPath",
            ShaftImg.rewrite(original),
        )
        assertEquals(
            "https://edge.shaftimg.com$originalPath",
            ShaftImg.rewrite(original, secondary = true),
        )
        assertNull(ShaftImg.rewrite("https://i.pximg.net/img-master/img/2021/02/18/00/30/00/87856718_p0_master1200.jpg"))
        assertFalse(ShaftImg.eligibleUrl("https://i.pximg.net/c/540x540_70/img-master/img/2021/02/18/00/30/00/87856718_p0.jpg"))
    }

    @Test
    fun normalized_disk_cache_key_unifies_origin_and_cdn_hosts() {
        assertEquals(originalPath, ShaftImg.normalizedDiskCacheKey(original))
        assertEquals(originalPath, ShaftImg.normalizedDiskCacheKey("https://cdn.shaftimg.com$originalPath?foo=1"))
        assertEquals(originalPath, ShaftImg.normalizedDiskCacheKey("https://edge.shaftimg.com$originalPath".toHttpUrl()))
        assertNull(ShaftImg.normalizedDiskCacheKey("https://i.pximg.net/img-master/img/2021/02/18/00/30/00/87856718_p0_master1200.jpg"))
        assertNull(ShaftImg.normalizedDiskCacheKey("https://cdn.shaftimg.com/healthz"))
    }

    @Test
    fun plan_follows_documented_thresholds() {
        assertEquals(ShaftImg.Plan.SINGLE, ShaftImg.plan(255 * 1024L, true, "HIT"))
        assertEquals(ShaftImg.Plan.SINGLE, ShaftImg.plan(8L * 1024 * 1024, false, "HIT"))
        assertEquals(ShaftImg.Plan.DUAL, ShaftImg.plan(256 * 1024L, true, "HIT"))
        assertEquals(ShaftImg.Plan.DUAL, ShaftImg.plan(1024 * 1024L, true, "MISS"))
        assertEquals(ShaftImg.Plan.QUAD, ShaftImg.plan(2 * 1024 * 1024L, true, "HIT"))
        assertEquals(ShaftImg.Plan.QUAD, ShaftImg.plan(3 * 1024 * 1024L, true, "REVALIDATED"))
        assertEquals(ShaftImg.Plan.COLD_DUAL, ShaftImg.plan(3 * 1024 * 1024L, true, "MISS"))
        assertEquals(ShaftImg.Plan.COLD_DUAL, ShaftImg.plan(3 * 1024 * 1024L, true, "BYPASS"))
        assertEquals(ShaftImg.Plan.COLD_DUAL, ShaftImg.plan(3 * 1024 * 1024L, true, null))
    }

    @Test
    fun slices_cover_whole_file_without_gaps() {
        val total = 1_481_610L
        val slices = ShaftImg.slices(total)
        assertEquals(0L, slices.first().first)
        assertEquals(total - 1, slices.last().last)
        for (i in 1 until slices.size) assertEquals(slices[i - 1].last + 1, slices[i].first)
    }

    @Test
    fun content_range_parsing() {
        assertEquals(
            Triple(740805L, 1481609L, 1481610L),
            ShaftImgDownloader.parseContentRange("bytes 740805-1481609/1481610"),
        )
        assertNull(ShaftImgDownloader.parseContentRange("bytes 0-10,20-30/100"))
        assertNull(ShaftImgDownloader.parseContentRange("bytes */100"))
        assertNull(ShaftImgDownloader.parseContentRange("bytes 20-10/100"))
        assertNull(ShaftImgDownloader.parseContentRange("bytes 0-100/100"))
    }

    @Test
    fun gate_cools_after_consecutive_failures_and_resets_on_success() {
        val gate = ShaftImg.Gate()
        assertTrue(gate.available(false, 0L))
        assertTrue(gate.failure(false, 0L))
        assertTrue(gate.available(false, 1000L))
        assertFalse(gate.failure(false, 10L))
        assertFalse(gate.available(false, 20L))
        assertTrue(gate.available(true, 20L))
        assertTrue(gate.available(false, 10L + 30_000L))
        gate.success(false)
        assertTrue(gate.failure(false, 0L))
        val longGate = ShaftImg.Gate()
        assertTrue(longGate.failure(false, 0L))
        assertFalse(longGate.failure(false, 10L))
        assertTrue(longGate.available(false, 10L + 30_000L))
        assertFalse(longGate.failure(false, 40_000L))
        assertTrue(longGate.available(false, 70_000L))
        assertFalse(longGate.failure(false, 70_000L))
        assertFalse(longGate.available(false, 129_999L))
        assertTrue(longGate.available(false, 130_000L))
    }

    @Test
    fun gate_quota_limited_cools_both_hosts_for_five_minutes() {
        val gate = ShaftImg.Gate()
        gate.quotaLimited(1_000L)
        assertFalse(gate.available(false, 1_000L + 299_999L))
        assertFalse(gate.available(true, 1_000L + 299_999L))
        assertNull(gate.preferred(1_000L + 299_999L))
        // 后续更短冷却不能覆盖已经生效的 5 分钟退避。
        gate.failure(false, 2_000L)
        assertFalse(gate.available(false, 1_000L + 299_999L))
        assertTrue(gate.available(false, 1_000L + ShaftImg.QUOTA_COOLDOWN_MS))
        assertTrue(gate.available(true, 1_000L + ShaftImg.QUOTA_COOLDOWN_MS))
    }

    @Test
    fun interceptor_429_cools_both_hosts_and_falls_back_to_origin() {
        val gate = ShaftImg.Gate()
        val seen = CopyOnWriteArrayList<Pair<String, String?>>()
        val client = OkHttpClient.Builder()
            .addInterceptor(ShaftImg.newInterceptor(gate))
            .addInterceptor { chain ->
                val req = chain.request()
                seen += req.url.host to req.header("Referer")
                when (req.url.host) {
                    ShaftImg.PRIMARY_HOST -> response(req, 429, "text/plain", ByteArray(0))
                    "i.pximg.net" -> response(req, 200, "image/jpeg", jpegBytes(64))
                    else -> throw AssertionError("429 应直接回退原站，不应再打 ${req.url.host}")
                }
            }
            .build()

        val req = Request.Builder().url(original).header("Referer", "https://www.pixiv.net/").build()
        client.newCall(req).execute().use { resp ->
            assertEquals(200, resp.code)
        }
        assertEquals(
            listOf(
                ShaftImg.PRIMARY_HOST to ShaftImg.REFERER,
                "i.pximg.net" to "https://www.pixiv.net/",
            ),
            seen,
        )
        assertFalse(gate.available(false))
        assertFalse(gate.available(true))
    }

    @Test
    fun interceptor_403_falls_back_directly_to_origin_without_hitting_edge() {
        val gate = ShaftImg.Gate()
        val hosts = CopyOnWriteArrayList<String>()
        val client = OkHttpClient.Builder()
            .addInterceptor(ShaftImg.newInterceptor(gate))
            .addInterceptor { chain ->
                val req = chain.request()
                hosts += req.url.host
                when (req.url.host) {
                    ShaftImg.PRIMARY_HOST -> response(req, 403, "text/html", "blocked".toByteArray())
                    "i.pximg.net" -> response(req, 200, "image/jpeg", jpegBytes(64))
                    else -> throw AssertionError("403 不应再重试伴生节点 ${req.url.host}")
                }
            }
            .build()

        client.newCall(Request.Builder().url(original).build()).execute().use { resp ->
            assertEquals(200, resp.code)
        }
        assertEquals(listOf(ShaftImg.PRIMARY_HOST, "i.pximg.net"), hosts)
    }

    @Test
    fun interceptor_404_does_not_fallback_and_keeps_host_healthy() {
        val gate = ShaftImg.Gate()
        val hosts = CopyOnWriteArrayList<String>()
        val client = OkHttpClient.Builder()
            .addInterceptor(ShaftImg.newInterceptor(gate))
            .addInterceptor { chain ->
                hosts += chain.request().url.host
                response(chain.request(), 404, "text/plain", ByteArray(0))
            }
            .build()

        client.newCall(Request.Builder().url(original).build()).execute().use { resp ->
            assertEquals(404, resp.code)
        }
        assertEquals(listOf(ShaftImg.PRIMARY_HOST), hosts)
        assertTrue(gate.available(false))
    }

    @Test
    fun interceptor_non_image_200_falls_back_to_edge() {
        val gate = ShaftImg.Gate()
        val hosts = CopyOnWriteArrayList<String>()
        val client = OkHttpClient.Builder()
            .addInterceptor(ShaftImg.newInterceptor(gate))
            .addInterceptor { chain ->
                val req = chain.request()
                hosts += req.url.host
                when (req.url.host) {
                    ShaftImg.PRIMARY_HOST -> response(req, 200, "text/html; charset=utf-8", "<html>hijack</html>".toByteArray())
                    ShaftImg.SECONDARY_HOST -> response(req, 200, "image/jpeg", jpegBytes(64))
                    else -> throw AssertionError("unexpected host ${req.url.host}")
                }
            }
            .build()

        client.newCall(Request.Builder().url(original).build()).execute().use { resp ->
            assertEquals(200, resp.code)
            assertEquals("image/jpeg", resp.header("Content-Type"))
        }
        assertEquals(listOf(ShaftImg.PRIMARY_HOST, ShaftImg.SECONDARY_HOST), hosts)
    }

    @Test
    fun interceptor_canceled_call_does_not_penalize_gate_or_fallback() {
        val gate = ShaftImg.Gate()
        val hosts = CopyOnWriteArrayList<String>()
        val client = OkHttpClient.Builder()
            .addInterceptor(ShaftImg.newInterceptor(gate))
            .addInterceptor { chain ->
                hosts += chain.request().url.host
                chain.call().cancel()
                throw IOException("Canceled")
            }
            .build()

        repeat(2) {
            try {
                client.newCall(Request.Builder().url(original).build()).execute()
                fail("expected IOException")
            } catch (_: IOException) {
            }
        }
        assertEquals(listOf(ShaftImg.PRIMARY_HOST, ShaftImg.PRIMARY_HOST), hosts)
        assertTrue(gate.available(false))
    }

    @Test
    fun downloader_dual_degrades_to_cdn_when_edge_is_cooling() = runBlocking {
        val payload = jpegBytes(512 * 1024)
        val gate = ShaftImg.Gate()
        gate.failure(true)
        gate.failure(true)
        assertFalse(gate.available(true))

        val hosts = CopyOnWriteArrayList<String>()
        val client = mockClient { req ->
            hosts += req.url.host
            assertEquals(ShaftImg.PRIMARY_HOST, req.url.host)
            val range = req.header("Range")
            if (range == null) {
                streamResponse(req, payload, edgeCache = "HIT", chunkDelayMs = 15L)
            } else {
                rangeResponse(req, payload, range)
            }
        }

        val progressEvents = CopyOnWriteArrayList<Pair<Long, Long>>()
        var published: ByteArray? = null
        val result = ShaftImgDownloader.download(
            url = original,
            tempDir = tempFolder.root,
            onCall = {},
            onProgress = { cur, total -> progressEvents += cur to total },
            checkActive = {},
            publish = { file -> published = file.readBytes() },
            client = client,
            gate = gate,
            dualDelayMs = 20L,
            retryDelayMs = 1L,
        )

        assertEquals(ShaftDownloadResult.DONE, result)
        assertArrayEquals(payload, published)
        assertTrue("应触发 2 路并发", hosts.size >= 2)
        assertTrue("edge 冷却中时不能发往 edge", hosts.none { it == ShaftImg.SECONDARY_HOST })
        assertProgressMonotonic(progressEvents, payload.size.toLong())
    }

    @Test
    fun downloader_range_resumes_from_partial_offset_and_switches_to_cdn_on_first_retry() = runBlocking {
        val payload = jpegBytes(2 * 1024 * 1024 + 16 * 1024)
        val slices = ShaftImg.slices(payload.size.toLong())
        val slice1 = slices[1]
        val partialBytes = 100 * 1024
        val slice1Requests = CopyOnWriteArrayList<Pair<String, String>>()
        val slice1BrokenOnce = AtomicInteger(0)
        val gate = ShaftImg.Gate()

        val client = mockClient { req ->
            val range = req.header("Range")
            if (range == null) {
                streamResponse(req, payload, edgeCache = "HIT")
            } else {
                val parsed = Regex("""bytes=(\d+)-(\d+)""").matchEntire(range)!!
                val start = parsed.groupValues[1].toLong()
                val end = parsed.groupValues[2].toLong()
                if (end == slice1.last) {
                    slice1Requests += req.url.host to range
                    if (slice1BrokenOnce.getAndIncrement() == 0) {
                        return@mockClient failingRangeResponse(req, payload, start, end, failAfterBytes = partialBytes)
                    }
                }
                rangeResponse(req, payload, range)
            }
        }

        val progressEvents = CopyOnWriteArrayList<Pair<Long, Long>>()
        var published: ByteArray? = null
        val result = ShaftImgDownloader.download(
            url = original,
            tempDir = tempFolder.root,
            onCall = {},
            onProgress = { cur, total -> progressEvents += cur to total },
            checkActive = {},
            publish = { file -> published = file.readBytes() },
            client = client,
            gate = gate,
            dualDelayMs = 20L,
            retryDelayMs = 1L,
        )

        assertEquals(ShaftDownloadResult.DONE, result)
        assertArrayEquals(payload, published)
        assertEquals(
            listOf(
                ShaftImg.SECONDARY_HOST to "bytes=${slice1.first}-${slice1.last}",
                ShaftImg.PRIMARY_HOST to "bytes=${slice1.first + partialBytes}-${slice1.last}",
            ),
            slice1Requests,
        )
        assertProgressMonotonic(progressEvents, payload.size.toLong())
    }

    @Test
    fun downloader_content_range_mismatch_retries_and_recovers() = runBlocking {
        val payload = jpegBytes(2 * 1024 * 1024 + 8 * 1024)
        val slice1 = ShaftImg.slices(payload.size.toLong())[1]
        val badOnce = AtomicInteger(0)
        val gate = ShaftImg.Gate()

        val client = mockClient { req ->
            val range = req.header("Range")
            if (range == null) {
                streamResponse(req, payload, edgeCache = "HIT")
            } else {
                val parsed = Regex("""bytes=(\d+)-(\d+)""").matchEntire(range)!!
                val start = parsed.groupValues[1].toLong()
                val end = parsed.groupValues[2].toLong()
                if (end == slice1.last && badOnce.getAndIncrement() == 0) {
                    val body = payload.copyOfRange(start.toInt(), end.toInt() + 1)
                        .toResponseBody("image/jpeg".toMediaType())
                    Response.Builder()
                        .request(req)
                        .protocol(Protocol.HTTP_2)
                        .code(206)
                        .message("Partial Content")
                        .header("Content-Type", "image/jpeg")
                        .header("Content-Range", "bytes 0-$end/${payload.size}")
                        .header("ETag", "\"etag-1\"")
                        .body(body)
                        .build()
                } else {
                    rangeResponse(req, payload, range)
                }
            }
        }

        var published: ByteArray? = null
        val result = ShaftImgDownloader.download(
            url = original,
            tempDir = tempFolder.root,
            onCall = {},
            onProgress = { _, _ -> },
            checkActive = {},
            publish = { file -> published = file.readBytes() },
            client = client,
            gate = gate,
            dualDelayMs = 20L,
            retryDelayMs = 1L,
        )

        assertEquals(ShaftDownloadResult.DONE, result)
        assertArrayEquals(payload, published)
    }

    @Test
    fun downloader_truncated_single_stream_records_gate_failure_and_skips_publish() = runBlocking {
        val full = jpegBytes(64 * 1024)
        val truncated = full.copyOf(32 * 1024)
        val gate = ShaftImg.Gate()
        val client = mockClient { req ->
            val body = ByteArrayInputStream(truncated).source().buffer()
                .asResponseBody("image/jpeg".toMediaType(), full.size.toLong())
            Response.Builder()
                .request(req)
                .protocol(Protocol.HTTP_2)
                .code(200)
                .message("OK")
                .header("Content-Type", "image/jpeg")
                .header("Content-Length", full.size.toString())
                .body(body)
                .build()
        }

        var publishCount = 0
        repeat(2) {
            val result = ShaftImgDownloader.download(
                url = original,
                tempDir = tempFolder.root,
                onCall = {},
                onProgress = { _, _ -> },
                checkActive = {},
                publish = { publishCount++ },
                client = client,
                gate = gate,
            )
            assertEquals(ShaftDownloadResult.UNAVAILABLE, result)
        }
        assertEquals(0, publishCount)
        assertFalse("连续 2 次截断应触发主节点冷却", gate.available(false))
    }

    @Test
    fun downloader_404_skips_publish_and_keeps_host_healthy() = runBlocking {
        val gate = ShaftImg.Gate()
        val hosts = CopyOnWriteArrayList<String>()
        val client = mockClient { req ->
            hosts += req.url.host
            response(req, 404, "text/plain", ByteArray(0))
        }

        var publishCount = 0
        val result = ShaftImgDownloader.download(
            url = original,
            tempDir = tempFolder.root,
            onCall = {},
            onProgress = { _, _ -> },
            checkActive = {},
            publish = { publishCount++ },
            client = client,
            gate = gate,
        )

        assertEquals(ShaftDownloadResult.NOT_FOUND, result)
        assertEquals(0, publishCount)
        assertEquals(listOf(ShaftImg.PRIMARY_HOST), hosts)
        assertTrue(gate.available(false))
    }

    @Test
    fun downloader_initial_502_on_cdn_fails_over_to_edge() = runBlocking {
        val payload = jpegBytes(64 * 1024)
        val gate = ShaftImg.Gate()
        val hosts = CopyOnWriteArrayList<String>()
        val client = mockClient { req ->
            hosts += req.url.host
            if (req.url.host == ShaftImg.PRIMARY_HOST) {
                response(req, 502, "text/plain", ByteArray(0))
            } else {
                streamResponse(req, payload, edgeCache = "HIT")
            }
        }

        var published: ByteArray? = null
        val result = ShaftImgDownloader.download(
            url = original,
            tempDir = tempFolder.root,
            onCall = {},
            onProgress = { _, _ -> },
            checkActive = {},
            publish = { file -> published = file.readBytes() },
            client = client,
            gate = gate,
        )

        assertEquals(ShaftDownloadResult.DONE, result)
        assertArrayEquals(payload, published)
        assertEquals(listOf(ShaftImg.PRIMARY_HOST, ShaftImg.SECONDARY_HOST), hosts)
    }

    @Test
    fun downloader_edge_slice_403_does_not_penalize_cdn() = runBlocking {
        val payload = jpegBytes(2 * 1024 * 1024 + 8 * 1024)
        val gate = ShaftImg.Gate()
        val client = mockClient { req ->
            val range = req.header("Range")
            if (range == null) {
                streamResponse(req, payload, edgeCache = "HIT")
            } else if (req.url.host == ShaftImg.SECONDARY_HOST) {
                response(req, 403, "text/html", "blocked".toByteArray())
            } else {
                rangeResponse(req, payload, range)
            }
        }

        val result = ShaftImgDownloader.download(
            url = original,
            tempDir = tempFolder.root,
            onCall = {},
            onProgress = { _, _ -> },
            checkActive = {},
            publish = { fail("失败不应发布") },
            client = client,
            gate = gate,
            retryDelayMs = 1L,
        )

        assertEquals(ShaftDownloadResult.UNAVAILABLE, result)
        // 主节点 cdn 本身没失败过，因此再记一次失败也不应立刻进冷却（第 1 次失败返回 true）。
        assertTrue(gate.failure(false))
    }

    @Test
    fun downloader_external_cancel_cancels_all_active_calls() = runBlocking {
        val payload = jpegBytes(2 * 1024 * 1024 + 8 * 1024)
        val gate = ShaftImg.Gate()
        val started = CountDownLatch(3)
        val registered = CopyOnWriteArrayList<Call>()
        val client = mockClient { req ->
            val range = req.header("Range")
            if (range == null) {
                streamResponse(req, payload, edgeCache = "HIT", chunkDelayMs = 50L)
            } else {
                started.countDown()
                val parsed = Regex("""bytes=(\d+)-(\d+)""").matchEntire(range)!!
                val start = parsed.groupValues[1].toLong()
                val end = parsed.groupValues[2].toLong()
                slowRangeResponse(req, payload, start, end, chunkDelayMs = 50L)
            }
        }

        var published = false
        val job = async(Dispatchers.IO) {
            ShaftImgDownloader.download(
                url = original,
                tempDir = tempFolder.root,
                onCall = { registered += it },
                onProgress = { _, _ -> },
                checkActive = { coroutineContext.ensureActive() },
                publish = { published = true },
                client = client,
                gate = gate,
                retryDelayMs = 1L,
            )
        }
        assertTrue("应尽快启动多路分片", started.await(3, TimeUnit.SECONDS))
        delay(20L)
        job.cancel()
        try {
            job.await()
            fail("expected CancellationException")
        } catch (_: CancellationException) {
        }
        assertFalse(published)
        assertTrue("至少登记了多路 Call", registered.size >= 3)
        assertTrue("外部取消后全部并发 Call 都应被取消", registered.all(Call::isCanceled))
    }

    private fun mockClient(handler: (Request) -> Response): OkHttpClient =
        OkHttpClient.Builder().addInterceptor(Interceptor { chain -> handler(chain.request()) }).build()

    private fun jpegBytes(size: Int): ByteArray = ByteArray(size) { index ->
        when (index) {
            0 -> 0xFF.toByte()
            1 -> 0xD8.toByte()
            2 -> 0xFF.toByte()
            3 -> 0xE0.toByte()
            else -> ((index * 31 + 7) and 0xFF).toByte()
        }
    }

    private fun response(req: Request, code: Int, contentType: String, bytes: ByteArray): Response =
        Response.Builder()
            .request(req)
            .protocol(Protocol.HTTP_2)
            .code(code)
            .message("HTTP $code")
            .header("Content-Type", contentType)
            .body(bytes.toResponseBody(contentType.toMediaType()))
            .build()

    private fun streamResponse(
        req: Request,
        payload: ByteArray,
        edgeCache: String,
        chunkDelayMs: Long = 0L,
    ): Response {
        val input: InputStream = if (chunkDelayMs <= 0L) {
            ByteArrayInputStream(payload)
        } else {
            throttledStream(payload, chunkSize = 16 * 1024, delayMs = chunkDelayMs)
        }
        return Response.Builder()
            .request(req)
            .protocol(Protocol.HTTP_2)
            .code(200)
            .message("OK")
            .header("Content-Type", "image/jpeg")
            .header("Content-Length", payload.size.toString())
            .header("Accept-Ranges", "bytes")
            .header("X-Shaft-Edge-Cache", edgeCache)
            .header("ETag", "\"etag-1\"")
            .body(input.source().buffer().asResponseBody("image/jpeg".toMediaType(), payload.size.toLong()))
            .build()
    }

    private fun rangeResponse(req: Request, payload: ByteArray, rangeHeader: String): Response {
        val parsed = Regex("""bytes=(\d+)-(\d+)""").matchEntire(rangeHeader)!!
        val start = parsed.groupValues[1].toInt()
        val end = parsed.groupValues[2].toInt()
        val slice = payload.copyOfRange(start, end + 1)
        return Response.Builder()
            .request(req)
            .protocol(Protocol.HTTP_2)
            .code(206)
            .message("Partial Content")
            .header("Content-Type", "image/jpeg")
            .header("Content-Length", slice.size.toString())
            .header("Content-Range", "bytes $start-$end/${payload.size}")
            .header("ETag", "\"etag-1\"")
            .body(slice.toResponseBody("image/jpeg".toMediaType()))
            .build()
    }

    private fun slowRangeResponse(
        req: Request,
        payload: ByteArray,
        start: Long,
        end: Long,
        chunkDelayMs: Long,
    ): Response {
        val slice = payload.copyOfRange(start.toInt(), end.toInt() + 1)
        val input = throttledStream(slice, chunkSize = 8 * 1024, delayMs = chunkDelayMs)
        return Response.Builder()
            .request(req)
            .protocol(Protocol.HTTP_2)
            .code(206)
            .message("Partial Content")
            .header("Content-Type", "image/jpeg")
            .header("Content-Length", slice.size.toString())
            .header("Content-Range", "bytes $start-$end/${payload.size}")
            .header("ETag", "\"etag-1\"")
            .body(input.source().buffer().asResponseBody("image/jpeg".toMediaType(), slice.size.toLong()))
            .build()
    }

    private fun failingRangeResponse(
        req: Request,
        payload: ByteArray,
        start: Long,
        end: Long,
        failAfterBytes: Int,
    ): Response {
        val slice = payload.copyOfRange(start.toInt(), end.toInt() + 1)
        val input = object : InputStream() {
            private var cursor = 0

            override fun read(): Int {
                val single = ByteArray(1)
                val count = read(single, 0, 1)
                return if (count < 0) -1 else single[0].toInt() and 0xFF
            }

            override fun read(b: ByteArray, off: Int, len: Int): Int {
                if (cursor >= failAfterBytes) throw IOException("simulated disconnect")
                val take = minOf(len, failAfterBytes - cursor, slice.size - cursor)
                if (take <= 0) return -1
                System.arraycopy(slice, cursor, b, off, take)
                cursor += take
                return take
            }
        }
        return Response.Builder()
            .request(req)
            .protocol(Protocol.HTTP_2)
            .code(206)
            .message("Partial Content")
            .header("Content-Type", "image/jpeg")
            .header("Content-Length", slice.size.toString())
            .header("Content-Range", "bytes $start-$end/${payload.size}")
            .header("ETag", "\"etag-1\"")
            .body(input.source().buffer().asResponseBody("image/jpeg".toMediaType(), slice.size.toLong()))
            .build()
    }

    private fun throttledStream(data: ByteArray, chunkSize: Int, delayMs: Long): InputStream =
        object : InputStream() {
            private var cursor = 0

            override fun read(): Int {
                val single = ByteArray(1)
                val count = read(single, 0, 1)
                return if (count < 0) -1 else single[0].toInt() and 0xFF
            }

            override fun read(b: ByteArray, off: Int, len: Int): Int {
                if (cursor >= data.size) return -1
                Thread.sleep(delayMs)
                val take = minOf(len, chunkSize, data.size - cursor)
                System.arraycopy(data, cursor, b, off, take)
                cursor += take
                return take
            }
        }

    private fun assertProgressMonotonic(events: List<Pair<Long, Long>>, total: Long) {
        assertTrue("应上报下载进度", events.isNotEmpty())
        var previous = 0L
        for ((current, reportedTotal) in events) {
            assertEquals(total, reportedTotal)
            assertTrue("进度不应倒退：$current < $previous", current >= previous)
            assertTrue("进度不应超过总长：$current > $total", current <= total)
            previous = current
        }
        assertEquals(total, events.last().first)
    }
}
