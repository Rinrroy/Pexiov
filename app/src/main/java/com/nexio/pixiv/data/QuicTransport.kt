package com.nexio.pixiv.data

import android.content.Context
import android.os.SystemClock
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.InetSocketAddress
import java.net.Socket
import java.nio.ByteBuffer
import java.util.concurrent.CountDownLatch
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import org.chromium.net.CronetEngine
import org.chromium.net.CronetException
import org.chromium.net.ExperimentalCronetEngine
import org.chromium.net.UploadDataProviders
import org.chromium.net.UrlRequest
import org.chromium.net.UrlResponseInfo

/**
 * QUIC/HTTP3 直连（移植 Pixiv-Shaft 的 Cronet 通道）：
 * - 用嵌入的 Chromium 网络引擎走 UDP 443，绕开 GFW 对 pixiv SNI 的 TCP RST；
 * - HostResolverRules 把 pixiv 域名钉到 Cloudflare Anycast 边缘 IP；
 * - 启动/换网时对候选边缘做 TCP 连接测速，选最快的一个；
 * - 只拦截接口域名，图片交给 [NoSniTransport] 的无 SNI 直连，避免大响应体走内存缓冲。
 */
internal object QuicTransport {
    private val API_HOSTS = setOf(
        "www.pixiv.net",
        "app-api.pixiv.net",
        "accounts.pixiv.net",
        "oauth.secure.pixiv.net",
        "embed.pixiv.net",
        "www.pixivision.net",
    )

    /** 多网段 Cloudflare Anycast 候选（来自 Pixiv-Shaft 直连实现）。 */
    private val EDGE_CANDIDATES = listOf(
        "104.18.42.239",
        "172.64.145.17",
        "104.18.41.140",
        "172.64.146.116",
        "104.16.100.1",
        "104.18.0.1",
        "188.114.96.1",
    )

    private const val MAX_RESPONSE_BYTES = 32 * 1024 * 1024
    private const val READ_BUFFER_BYTES = 32 * 1024

    private val callbackExecutor: ExecutorService = Executors.newFixedThreadPool(4) { runnable ->
        Thread(runnable, "quic-callback").apply { isDaemon = true }
    }
    private val edgeExecutor: ExecutorService = Executors.newFixedThreadPool(EDGE_CANDIDATES.size) { runnable ->
        Thread(runnable, "quic-edge-probe").apply { isDaemon = true }
    }

    @Volatile
    private var edge: String? = null

    @Volatile
    private var engine: CronetEngine? = null

    private val lock = Any()

    fun isApiHost(host: String): Boolean = host.lowercase() in API_HOSTS

    /** 换网后清掉引擎和已选边缘，下一次请求重新测速建引擎。 */
    fun onNetworkChanged() {
        synchronized(lock) {
            val old = engine
            engine = null
            edge = null
            if (old != null) {
                Thread({ runCatching { old.shutdown() } }, "quic-shutdown").apply { isDaemon = true }.start()
            }
        }
    }

    private fun pickEdge(): String {
        val best = AtomicReference<Pair<String, Long>?>(null)
        val latch = CountDownLatch(EDGE_CANDIDATES.size)
        for (ip in EDGE_CANDIDATES) {
            edgeExecutor.execute {
                try {
                    val start = SystemClock.elapsedRealtime()
                    Socket().use { socket -> socket.connect(InetSocketAddress(ip, 443), 1200) }
                    val elapsed = SystemClock.elapsedRealtime() - start
                    while (true) {
                        val current = best.get()
                        if (current != null && current.second <= elapsed) break
                        if (best.compareAndSet(current, ip to elapsed)) break
                    }
                } catch (_: Exception) {
                    // 不可达的候选直接跳过。
                } finally {
                    latch.countDown()
                }
            }
        }
        latch.await(1600, TimeUnit.MILLISECONDS)
        return best.get()?.first ?: EDGE_CANDIDATES.first()
    }

    private fun obtainEngine(context: Context): CronetEngine {
        engine?.let { return it }
        synchronized(lock) {
            engine?.let { return it }
            val selected = edge ?: pickEdge().also { edge = it }
            val built = buildEngine(context.applicationContext, selected)
            engine = built
            return built
        }
    }

    @Suppress("DEPRECATION")
    private fun buildEngine(context: Context, edgeIp: String): CronetEngine {
        val builder = ExperimentalCronetEngine.Builder(context)
            .enableQuic(true)
            .enableHttp2(true)
        for (host in API_HOSTS) builder.addQuicHint(host, 443, 443)
        builder.setExperimentalOptions(experimentalOptions(edgeIp))
        return builder.build()
    }

    private fun experimentalOptions(edgeIp: String): String {
        val rules = API_HOSTS.joinToString(", ") { host -> "MAP $host $edgeIp" }
        return "{\"HostResolverRules\":{\"host_resolver_rules\":\"$rules\"}," +
            "\"QUIC\":{\"retry_without_alt_svc_on_quic_errors\":false," +
            "\"initial_delay_for_broken_alternative_service_seconds\":1," +
            "\"store_server_configs_in_properties\":true," +
            "\"max_server_configs_stored_in_properties\":16}}"
    }

    fun interceptor(context: Context): Interceptor = QuicInterceptor(context.applicationContext)

    private class QuicInterceptor(private val context: Context) : Interceptor {
        override fun intercept(chain: Interceptor.Chain): Response {
            val request = chain.request()
            if (!isApiHost(request.url.host)) return chain.proceed(request)
            return execute(chain, request)
        }

        private fun execute(chain: Interceptor.Chain, request: Request): Response {
            val cronet = try {
                obtainEngine(context)
            } catch (failure: Throwable) {
                throw IOException("QUIC unavailable: ${failure.javaClass.simpleName}", failure)
            }
            val connectMs = chain.connectTimeoutMillis().takeIf { it > 0 } ?: 10_000
            val readMs = chain.readTimeoutMillis().takeIf { it > 0 } ?: 20_000
            val timeoutMs = (connectMs.toLong() + readMs.toLong()).coerceIn(3_000, 60_000)

            val body = request.body?.let { requestBody ->
                Buffer().also { buffer -> requestBody.writeTo(buffer) }.readByteArray()
            }
            val result = Result()
            val latch = CountDownLatch(1)
            val callback = Callback(result, latch, chain.followRedirects)
            val requestBuilder = cronet.newUrlRequestBuilder(request.url.toString(), callback, callbackExecutor)
                .setHttpMethod(request.method)
            for ((name, value) in request.headers) {
                if (name.equals("Host", true) || name.equals("Content-Length", true)) continue
                requestBuilder.addHeader(name, value)
            }
            request.body?.contentType()?.let { contentType ->
                if (request.headers["Content-Type"] == null) requestBuilder.addHeader("Content-Type", contentType.toString())
            }
            if (body != null && request.method != "GET" && request.method != "HEAD") {
                requestBuilder.setUploadDataProvider(UploadDataProviders.create(body), callbackExecutor)
            }
            val urlRequest = requestBuilder.build()
            try {
                urlRequest.start()
                if (!latch.await(timeoutMs, TimeUnit.MILLISECONDS)) {
                    urlRequest.cancel()
                    throw IOException("QUIC request timed out")
                }
            } catch (interrupted: InterruptedException) {
                urlRequest.cancel()
                Thread.currentThread().interrupt()
                throw IOException("QUIC request interrupted", interrupted)
            }

            result.error?.let { error -> throw IOException("QUIC request failed: ${error.message ?: error.javaClass.simpleName}", error) }
            val info = result.info ?: throw IOException("QUIC request returned no response")
            val bytes = result.body ?: throw IOException("QUIC request returned no body")
            val status = info.httpStatusCode
            val protocol = when {
                info.negotiatedProtocol?.startsWith("h3") == true -> Protocol.HTTP_2
                info.negotiatedProtocol == "h2" -> Protocol.HTTP_2
                else -> Protocol.HTTP_1_1
            }
            val headersBuilder = okhttp3.Headers.Builder()
            for (entry in info.allHeadersAsList) headersBuilder.add(entry.key, entry.value)
            val headers = headersBuilder.build()
            return Response.Builder()
                .request(request)
                .protocol(protocol)
                .code(status)
                .message(info.httpStatusText.ifEmpty { "OK" })
                .headers(headers)
                .body(bytes.toResponseBody(headers["Content-Type"]?.toMediaTypeOrNull()))
                .build()
        }
    }

    private class Result {
        @Volatile
        var info: UrlResponseInfo? = null

        @Volatile
        var body: ByteArray? = null

        @Volatile
        var error: Throwable? = null
    }

    private class Callback(
        private val result: Result,
        private val latch: CountDownLatch,
        private val followRedirects: Boolean,
    ) : UrlRequest.Callback() {
        private val output = ByteArrayOutputStream()

        override fun onRedirectReceived(request: UrlRequest, info: UrlResponseInfo, newLocationUrl: String) {
            if (followRedirects) {
                request.followRedirect()
            } else {
                result.info = info
                result.body = ByteArray(0)
                request.cancel()
                latch.countDown()
            }
        }

        override fun onResponseStarted(request: UrlRequest, info: UrlResponseInfo) {
            request.read(ByteBuffer.allocateDirect(READ_BUFFER_BYTES))
        }

        override fun onReadCompleted(request: UrlRequest, info: UrlResponseInfo, byteBuffer: ByteBuffer) {
            try {
                byteBuffer.flip()
                val chunk = ByteArray(byteBuffer.remaining())
                byteBuffer.get(chunk)
                byteBuffer.clear()
                if (output.size() + chunk.size > MAX_RESPONSE_BYTES) {
                    result.error = IOException("QUIC response too large")
                    request.cancel()
                    return
                }
                output.write(chunk)
                request.read(byteBuffer)
            } catch (failure: Throwable) {
                result.error = failure
                request.cancel()
            }
        }

        override fun onSucceeded(request: UrlRequest, info: UrlResponseInfo) {
            result.info = info
            result.body = output.toByteArray()
            latch.countDown()
        }

        override fun onFailed(request: UrlRequest, info: UrlResponseInfo?, error: CronetException) {
            result.info = info
            result.error = error
            latch.countDown()
        }

        override fun onCanceled(request: UrlRequest, info: UrlResponseInfo?) {
            if (result.info == null) result.info = info
            if (result.body == null && result.error == null) result.error = IOException("QUIC request cancelled")
            latch.countDown()
        }
    }
}
