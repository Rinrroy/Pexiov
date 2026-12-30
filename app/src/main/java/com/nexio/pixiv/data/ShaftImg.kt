package com.nexio.pixiv.data

import coil.key.Keyer
import coil.request.Options
import java.io.IOException
import java.util.concurrent.TimeUnit
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Interceptor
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

    /** 单域名连续失败计数：2 次进 30s 冷却，4 次再降级 60s；成功立即清零。 */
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
            if (cooldown > 0) until[index] = now + cooldown
            return cooldown == 0L
        }

        @Synchronized
        fun reset() {
            fails.fill(0)
            until.fill(0L)
        }
    }

    internal val gate = Gate()

    private val fallbackCodes = setOf(403, 405, 416, 502, 503)

    /**
     * 图片请求拦截器：`i.pximg.net/img-original/...` 自动改写到双 CDN。
     *
     * 403 / 405 / 416 / 502 / 503 或网络异常时临时回退到另一个 CDN 域名，再退回 `i.pximg.net`；
     * 404 说明路径合法但原图不存在（或扩展名猜错），不换伴生域名重试。
     */
    internal val interceptor: Interceptor = Interceptor { chain ->
        val request = chain.request()
        val url = request.url
        if (isCdnHost(url.host)) {
            if (url.encodedPath == HEALTH_PATH) chain.proceed(request) else chain.proceed(
                headers(request.newBuilder()).build(),
            )
        } else if (request.method == "GET" && isOriginal(url)) {
            proceedOriginal(chain, request)
        } else {
            chain.proceed(request)
        }
    }

    private fun proceedOriginal(chain: Interceptor.Chain, original: Request): Response {
        val storedReferer = original.header("Referer") ?: "https://www.pixiv.net/"
        val firstSecondary = gate.preferred()
        if (firstSecondary == null) return chain.proceed(original.newBuilder().header("Referer", storedReferer).build())
        val hosts = if (firstSecondary) listOf(true, false) else listOf(false, true)
        var lastFailure: IOException? = null
        for (secondary in hosts) {
            if (!gate.available(secondary)) continue
            val target = toCdn(original.url, secondary) ?: continue
            val cdnRequest = headers(original.newBuilder().url(target)).build()
            try {
                val response = chain.proceed(cdnRequest)
                if (response.code in fallbackCodes || response.code >= 500) {
                    response.close()
                    gate.failure(secondary)
                    continue
                }
                gate.success(secondary)
                return response
            } catch (error: IOException) {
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

    /** Coil 磁盘缓存按路径归一化：同一张原图不论走 cdn / edge / 原域名都只存一份。 */
    internal val keyer: Keyer<String> = Keyer { data, _: Options ->
        data.toHttpUrlOrNull()?.takeIf { isOriginal(it) || (isCdnHost(it.host) && isEligiblePath(it.encodedPath)) }
            ?.let { "shaftimg:${it.encodedPath}" }
    }

    /** 给下载器用的 OkHttp 客户端：沿用 AppHttp 的图片客户端与连接池，首包超时 10s。 */
    internal fun downloadClient(): okhttp3.OkHttpClient = AppHttp.imageClient.newBuilder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()
}
