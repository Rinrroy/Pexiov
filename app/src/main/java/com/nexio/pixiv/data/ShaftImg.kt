package com.nexio.pixiv.data

import android.net.Uri
import java.io.IOException
import java.util.concurrent.TimeUnit
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response

/**
 * ShaftImg 原图双 CDN（`cdn.shaftimg.com` / `edge.shaftimg.com`）。
 *
 * 只接 pixiv 原图路径；其余缩略图、头像、小说封面继续走 `i.pximg.net`。
 * 请求必须带 `Referer: https://pixshaft.com/`，不能带 pixiv 的 Referer。
 */
internal object ShaftImg {
    const val PRIMARY_HOST = "cdn.shaftimg.com"
    const val SECONDARY_HOST = "edge.shaftimg.com"
    const val REFERER = "https://pixshaft.com/"
    const val HEALTH_PATH = "/healthz"
    const val QUOTA_COOLDOWN_MS = 5 * 60_000L

    /** 引导页版权说明 / 关于页用的来源头提示（不做多余暴露）。 */
    private val ORIGINAL_PATH = Regex(
        """^/img-original/img/\d{4}/\d{2}/\d{2}/\d{2}/\d{2}/\d{2}/[a-z0-9_-]+\.(?:png|jpe?g|gif|webp)$""",
        RegexOption.IGNORE_CASE,
    )

    fun isEligiblePath(path: String): Boolean = !path.contains("..") && ORIGINAL_PATH.matches(path)

    fun isCdnHost(host: String): Boolean = host.equals(PRIMARY_HOST, true) || host.equals(SECONDARY_HOST, true)

    fun isOriginal(url: HttpUrl): Boolean = url.isHttps && url.host == "i.pximg.net" && isEligiblePath(url.encodedPath)

    fun eligibleUrl(url: String): Boolean = url.toHttpUrlOrNull()?.let(::isOriginal) == true

    fun toCdn(url: HttpUrl, secondary: Boolean = false): HttpUrl? {
        if (!isOriginal(url)) return null
        return HttpUrl.Builder()
            .scheme("https")
            .host(if (secondary) SECONDARY_HOST else PRIMARY_HOST)
            .encodedPath(url.encodedPath)
            .build()
    }

    fun rewrite(url: String, secondary: Boolean = false): String? =
        url.toHttpUrlOrNull()?.let { toCdn(it, secondary) }?.toString()

    fun headers(builder: Request.Builder): Request.Builder =
        builder.header("Referer", REFERER).removeHeader("Origin")

    /** 服务端 `X-Shaft-Edge-Cache` 是否属于冷未命中。 */
    fun isColdCache(header: String?): Boolean {
        val value = header?.trim()?.uppercase().orEmpty()
        return value != "HIT" && value != "REVALIDATED"
    }

    enum class Plan { SINGLE, DUAL, QUAD, COLD_DUAL }

    /** 按文件大小与边缘缓存状态决定分片路数（见接入指南 5.2）。 */
    fun plan(total: Long, acceptRanges: Boolean, edgeCache: String?): Plan = when {
        total < 256L * 1024L || !acceptRanges -> Plan.SINGLE
        total < 2L * 1024L * 1024L -> Plan.DUAL
        !isColdCache(edgeCache) -> Plan.QUAD
        else -> Plan.COLD_DUAL
    }

    /** 四等分的闭区间分片 `[start, end]`。 */
    fun slices(total: Long): List<LongRange> {
        require(total >= 4) { "total too small" }
        val q1 = total / 4
        val mid = total / 2
        val q3 = total - q1
        return listOf(
            0L until q1,
            q1 until mid,
            mid until q3,
            q3 until total,
        )
    }

    /** 归一化原图磁盘缓存路径键（接入指南 5.1）：无论来源域名是原站还是双 CDN，统一以路径本身作键。 */
    internal fun normalizedDiskCacheKey(data: Any?): String? {
        val raw = when (data) {
            is String -> data
            is HttpUrl -> data.toString()
            is Uri -> data.toString()
            else -> return null
        }
        val url = raw.toHttpUrlOrNull() ?: return null
        return url.encodedPath.takeIf { isOriginal(url) || (isCdnHost(url.host) && isEligiblePath(it)) }
    }

    /** 单域名连续失败计数：2 次进 30s 冷却，4 次再降级 60s，429 进 5min 退避；成功立即清零。 */
    internal class Gate {
        private val fails = IntArray(2)
        private val until = LongArray(2)

        @Synchronized
        fun available(secondary: Boolean, now: Long = System.currentTimeMillis()): Boolean = now >= until[if (secondary) 1 else 0]

        @Synchronized
        fun preferred(now: Long = System.currentTimeMillis()): Boolean? = when {
            available(false, now) -> false
            available(true, now) -> true
            else -> null
        }

        /** 优先选期望域名；若期望域名正在冷却，则退化为另一可用域名。 */
        @Synchronized
        fun pickHost(preferredSecondary: Boolean, now: Long = System.currentTimeMillis()): Boolean? = when {
            available(preferredSecondary, now) -> preferredSecondary
            available(!preferredSecondary, now) -> !preferredSecondary
            else -> null
        }

        /** 分片重试选路（接入指南 5.3）：优先切回主节点 cdn，若主节点不可用或正是主节点失败则尝试伴生节点。 */
        @Synchronized
        fun pickRetryHost(failedSecondary: Boolean, now: Long = System.currentTimeMillis()): Boolean? = when {
            failedSecondary && available(false, now) -> false
            !failedSecondary && available(true, now) -> true
            available(false, now) -> false
            available(true, now) -> true
            else -> null
        }

        @Synchronized
        fun success(secondary: Boolean) {
            val index = if (secondary) 1 else 0
            fails[index] = 0
            until[index] = 0L
        }

        @Synchronized
        fun failure(secondary: Boolean, now: Long = System.currentTimeMillis()): Boolean {
            val index = if (secondary) 1 else 0
            fails[index] += 1
            val cooldown = when {
                fails[index] >= 4 -> 60_000L
                fails[index] >= 2 -> 30_000L
                else -> 0L
            }
            if (cooldown > 0) until[index] = maxOf(until[index], now + cooldown)
            return cooldown == 0L
        }

        /** CF Workers 限流 / 日配额耗尽（HTTP 429）：整组退避 5 分钟，避免持续重试。 */
        @Synchronized
        fun quotaLimited(now: Long = System.currentTimeMillis()) {
            val deadline = now + QUOTA_COOLDOWN_MS
            for (index in 0..1) {
                fails[index] = maxOf(fails[index] + 1, 4)
                until[index] = maxOf(until[index], deadline)
            }
        }

        @Synchronized
        fun reset() {
            fails.fill(0)
            until.fill(0L)
        }
    }

    internal val gate = Gate()

    internal fun isValidImageResponse(response: Response): Boolean {
        if (response.code == 304 || response.code == 404) return true
        if (response.code !in 200..299) return false
        val contentType = response.header("Content-Type")?.substringBefore(';')?.trim()
        return contentType.isNullOrEmpty() || contentType.startsWith("image/", ignoreCase = true)
    }

    /**
     * 图片请求拦截器：`i.pximg.net/img-original/...` 自动改写到双 CDN。
     *
     * - 404：原图不存在（或扩展名猜错），不换伴生域名也不回退原站；
     * - 429：共享 Worker 配额受限，整组冷却 5 分钟并直接回退 `i.pximg.net`；
     * - 403：双域名共用同一套 WAF 规则，直接回退 `i.pximg.net` 不再重复请求伴生域名；
     * - 其它异常状态 / 非图片 200 / 网络错误：换另一个 CDN 域名再退回 `i.pximg.net`；
     * - 调用方主动取消不计入节点失败，也不触发回退请求。
     */
    internal fun newInterceptor(gate: Gate = this.gate): Interceptor = Interceptor { chain ->
        val request = chain.request()
        val url = request.url
        if (isCdnHost(url.host)) {
            if (url.encodedPath == HEALTH_PATH) {
                chain.proceed(request)
            } else {
                chain.proceed(headers(request.newBuilder()).build())
            }
        } else if (request.method == "GET" && isOriginal(url)) {
            proceedOriginal(chain, request, gate)
        } else {
            chain.proceed(request)
        }
    }

    internal val interceptor: Interceptor = newInterceptor()

    private fun proceedOriginal(chain: Interceptor.Chain, original: Request, gate: Gate): Response {
        val storedReferer = original.header("Referer") ?: "https://www.pixiv.net/"
        val firstSecondary = gate.preferred()
            ?: return chain.proceed(original.newBuilder().header("Referer", storedReferer).build())
        val hosts = if (firstSecondary) listOf(true, false) else listOf(false, true)
        var lastFailure: IOException? = null
        for (secondary in hosts) {
            if (!gate.available(secondary)) continue
            val target = toCdn(original.url, secondary) ?: continue
            val cdnRequest = headers(original.newBuilder().url(target)).build()
            try {
                val response = chain.proceed(cdnRequest)
                if (isValidImageResponse(response)) {
                    gate.success(secondary)
                    return response
                }
                val code = response.code
                response.close()
                if (code == 429) {
                    gate.quotaLimited()
                    break
                }
                gate.failure(secondary)
                if (code == 403) break
            } catch (error: IOException) {
                if (chain.call().isCanceled()) throw error
                gate.failure(secondary)
                lastFailure = error
            }
        }
        val fallback = original.newBuilder().header("Referer", storedReferer).build()
        return try {
            chain.proceed(fallback)
        } catch (error: IOException) {
            if (lastFailure != null) error.addSuppressed(lastFailure)
            throw error
        }
    }

    /**
     * Coil 磁盘缓存按路径归一化：Coil 2.x 的 `Keyer` 只作用于内存缓存且在 `StringMapper` 之后才执行，
     * 必须在拦截器里设置 `diskCacheKey`，才能让同一张原图跨 cdn / edge / 原站共用同一份磁盘缓存且不破坏内存缓存键查找。
     */
    internal val coilInterceptor: coil.intercept.Interceptor = coil.intercept.Interceptor { chain ->
        val request = chain.request
        val path = if (request.diskCacheKey == null) normalizedDiskCacheKey(request.data) else null
        val next = if (path != null) request.newBuilder().diskCacheKey(path).build() else request
        chain.proceed(next)
    }

    @Volatile
    private var cachedSource: OkHttpClient? = null

    @Volatile
    private var cachedDownloadClient: OkHttpClient? = null

    /**
     * 给下载器用的 OkHttp 客户端：跟随当前 `AppHttp.imageClient`（自动感知 VPN / 代理 / ECH 切换），
     * 复用同一连接池与调度器，连接与首包读超时均为 10s。
     */
    internal fun downloadClient(): OkHttpClient {
        val source = AppHttp.imageClient
        val cached = cachedDownloadClient
        if (cached != null && cachedSource === source) return cached
        return synchronized(this) {
            val again = cachedDownloadClient
            if (again != null && cachedSource === source) {
                again
            } else {
                source.newBuilder()
                    .connectTimeout(10, TimeUnit.SECONDS)
                    .readTimeout(10, TimeUnit.SECONDS)
                    .build()
                    .also {
                        cachedSource = source
                        cachedDownloadClient = it
                    }
            }
        }
    }
}
