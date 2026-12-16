package com.nexio.pixiv.data

import java.io.IOException
import java.net.InetAddress
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import okhttp3.Dns
import okhttp3.Interceptor
import okhttp3.Response

/**
 * 免代理直连的一套网络改造（思路来自 pixez-flutter）：
 *
 * 1. [PixivDns]：把 pixiv 域名在解析层换成 Cloudflare / pixiv 源站的固定 IP。
 *    URL 里的 host 不变，因此 `Host` 头与 TLS 的 SNI 仍然正确，只是绕开了被污染的本地 DNS。
 * 2. [ClientHeaderInterceptor]：补 `X-Client-Time` / `X-Client-Hash`（app-api 的风控头），
 *    哈希是 MD5(时间串 + 固定 salt)，与 pixez 同一套口径。
 * 3. [RetryInterceptor]：连接类失败多试一次（中间盒掐连接很常见）。
 *
 * 开关是 [AppSettings.directConnection]：关掉就完全走系统 DNS，与改动前一致。
 */
object PixivNet {

    /** pixez 用的公开 salt，与官方客户端的 X-Client-Hash 口径一致。 */
    private const val HASH_SALT = "28c1fdd170a5204386cb1313c7077b34f83e4aaf4aa829ce78c231e05b0bae2c"

    /** 固定 IP：Cloudflare 边缘（靠 SNI 分流到 pixiv）+ pixiv 图片源站。 */
    private val FIXED_HOSTS: Map<String, List<String>> = mapOf(
        "app-api.pixiv.net" to listOf("104.18.42.239", "104.18.10.118", "104.18.11.118"),
        "www.pixiv.net" to listOf("104.18.42.239", "104.18.10.118", "104.18.11.118"),
        "accounts.pixiv.net" to listOf("104.18.42.239", "104.18.10.118"),
        "oauth.secure.pixiv.net" to listOf("104.18.42.239", "104.18.10.118"),
        "i.pximg.net" to listOf("210.140.139.133", "210.140.139.132"),
        "s.pximg.net" to listOf("210.140.139.133", "210.140.139.132"),
    )

    fun isPixivHost(host: String): Boolean =
        host.endsWith("pixiv.net") || host.endsWith("pximg.net")

    /** 直连模式下把 pixiv 域名解析到固定 IP，其余域名照常走系统解析。 */
    val dns: Dns = object : Dns {
        override fun lookup(hostname: String): List<InetAddress> {
            if (!AppSettings.directConnection) return Dns.SYSTEM.lookup(hostname)
            val fixed = FIXED_HOSTS[hostname] ?: return Dns.SYSTEM.lookup(hostname)
            val resolved = fixed.mapNotNull { ip ->
                runCatching { InetAddress.getByName(ip) }.getOrNull()
            }
            return resolved.ifEmpty { Dns.SYSTEM.lookup(hostname) }
        }
    }

    /** 给 pixiv 请求补风控头（已有就不覆盖）。 */
    class ClientHeaderInterceptor : Interceptor {
        override fun intercept(chain: Interceptor.Chain): Response {
            val request = chain.request()
            if (!isPixivHost(request.url.host)) return chain.proceed(request)
            if (request.header("X-Client-Time") != null) return chain.proceed(request)
            val time = isoTime()
            val hash = md5(time + HASH_SALT)
            return chain.proceed(
                request.newBuilder()
                    .header("X-Client-Time", time)
                    .header("X-Client-Hash", hash)
                    .build(),
            )
        }
    }

    /** 连接类失败重试一次（读超时不重试，避免翻页请求翻倍）。 */
    class RetryInterceptor : Interceptor {
        override fun intercept(chain: Interceptor.Chain): Response {
            var lastError: IOException? = null
            repeat(2) { attempt ->
                try {
                    return chain.proceed(chain.request())
                } catch (error: IOException) {
                    lastError = error
                    if (attempt == 1) throw error
                }
            }
            throw lastError ?: IOException("请求失败")
        }
    }

    private fun isoTime(): String {
        val format = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'+00:00'", Locale.US)
        format.timeZone = TimeZone.getTimeZone("UTC")
        return format.format(Date())
    }

    private fun md5(value: String): String {
        val digest = MessageDigest.getInstance("MD5").digest(value.toByteArray())
        return digest.joinToString("") { byte -> "%02x".format(byte) }
    }
}
