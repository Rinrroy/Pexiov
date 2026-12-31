package com.nexio.pixiv.data

import android.net.ssl.EchConfigList
import android.net.ssl.SSLSockets
import android.os.Build
import android.os.SystemClock
import androidx.annotation.RequiresApi
import com.google.gson.JsonParser
import java.io.IOException
import java.net.InetAddress
import java.net.Proxy
import java.net.Socket
import java.net.UnknownHostException
import java.util.Base64
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory
import okhttp3.Dns
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Request

/** DoH 服务商（移植自 Hikari 的免代理直连设置）。 */
enum class DohProvider(val id: String) {
    DNSPOD("dnspod"),
    ALIDNS("alidns"),
    CLOUDFLARE("cloudflare_ip"),
    DNSSB("dns_sb"),
    CUSTOM("custom"),
    ;

    companion object {
        fun fromId(id: String?): DohProvider = entries.firstOrNull { it.id == id } ?: DNSPOD
    }
}

/** DoH 解析与图片无 SNI、镜像改写的纯规则（可单测）。 */
internal object DohRules {
    private val IPV4 = Regex("""^(\d{1,3})\.(\d{1,3})\.(\d{1,3})\.(\d{1,3})$""")
    private val HOST = Regex("""^[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?(?:\.[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?)+$""")
    private val ECH = Regex("""\bech=(?:"([^"]+)"|([A-Za-z0-9+/=_-]+))""")

    /** 已知被污染的 DNS 结果（与 Hikari 一致）。 */
    val POLLUTED_IPS = setOf(
        "59.24.3.173",
        "203.98.7.65",
        "93.46.8.89",
        "93.46.8.90",
        "37.61.54.158",
        "46.82.174.68",
        "78.16.49.15",
        "8.7.198.45",
        "159.106.121.75",
        "103.200.31.172",
        "103.56.16.112",
        "103.252.114.101",
        "128.121.243.75",
        "199.96.63.163",
        "31.13.73.169",
        "157.240.2.36",
        "157.240.11.40",
        "199.59.150.39",
    )

    private val CF_EDGES = listOf("172.64.145.17", "104.18.42.239")
    private val PXIMG_EDGES = listOf(
        "210.140.139.135",
        "210.140.139.137",
        "210.140.139.138",
        "210.140.139.136",
        "210.140.139.130",
        "210.140.139.129",
    )
    private val PIXIV_EDGES = listOf("210.140.139.155", "210.140.139.152", "210.140.139.158", "210.140.139.161")
    private val PIXIVISION_EDGES = listOf("172.64.145.76", "104.18.42.180")

    private val API_HOSTS = setOf(
        "app-api.pixiv.net",
        "oauth.secure.pixiv.net",
        "www.pixiv.net",
        "touch.pixiv.net",
        "accounts.pixiv.net",
        "api.fanbox.cc",
        "www.fanbox.cc",
        "fanbox.cc",
        "downloads.fanbox.cc",
    )
    private val IMAGE_HOSTS = setOf("i.pximg.net", "s.pximg.net")
    private val OTHER_MANAGED = setOf("pixiv.net", "www.pixivision.net", "pixivision.net")

    fun isApiHost(host: String): Boolean = host.lowercase(Locale.ROOT) in API_HOSTS

    fun isImageHost(host: String): Boolean = host.lowercase(Locale.ROOT) in IMAGE_HOSTS

    fun isManagedHost(host: String): Boolean {
        val lower = host.lowercase(Locale.ROOT).trimEnd('.')
        return lower in API_HOSTS || lower in IMAGE_HOSTS || lower in OTHER_MANAGED
    }

    fun isMirrorEligible(host: String): Boolean = isImageHost(host)

    fun isIpv4(value: String): Boolean {
        val match = IPV4.matchEntire(value) ?: return false
        return match.groupValues.drop(1).all { it.toIntOrNull()?.let { part -> part in 0..255 } == true }
    }

    fun isHostname(value: String): Boolean {
        val lower = value.lowercase(Locale.ROOT)
        return lower.length in 3..253 && HOST.matches(lower)
    }

    fun isValidCustomDohUrl(value: String): Boolean {
        val url = value.trim().toHttpUrlOrNull() ?: return false
        return url.isHttps && (isHostname(url.host) || isIpv4(url.host))
    }

    fun isValidMirrorHost(value: String): Boolean {
        val trimmed = value.trim().lowercase(Locale.ROOT)
        return trimmed.isNotEmpty() && HOST.matches(trimmed) && !trimmed.startsWith("http")
    }

    fun endpoints(provider: DohProvider, customUrl: String): List<String> = when (provider) {
        DohProvider.DNSPOD -> listOf(
            "https://1.12.12.12/dns-query",
            "https://120.53.53.53/dns-query",
            "https://223.5.5.5/resolve",
        )
        DohProvider.ALIDNS -> listOf("https://223.5.5.5/resolve")
        DohProvider.CLOUDFLARE -> listOf("https://1.0.0.1/dns-query")
        DohProvider.DNSSB -> listOf("https://doh.dns.sb/dns-query")
        DohProvider.CUSTOM -> if (isValidCustomDohUrl(customUrl)) listOf(customUrl.trim()) else emptyList()
    }

    fun hasEndpoint(provider: DohProvider, customUrl: String): Boolean = endpoints(provider, customUrl).isNotEmpty()

    /** 按域名给硬编码兜底 IP；没有可用的返回空。 */
    fun fallbackIps(host: String): List<String> {
        val lower = host.lowercase(Locale.ROOT)
        return when {
            lower in IMAGE_HOSTS -> PXIMG_EDGES
            lower == "pixiv.net" -> PIXIV_EDGES
            lower == "www.pixivision.net" || lower == "pixivision.net" -> PIXIVISION_EDGES
            lower in API_HOSTS -> CF_EDGES
            else -> emptyList()
        }
    }

    private val CLOUDFLARE_CIDRS = listOf(
        "173.245.48.0/20", "103.21.244.0/22", "103.22.200.0/22", "103.31.4.0/22",
        "141.101.64.0/18", "108.162.192.0/18", "190.93.240.0/20", "188.114.96.0/20",
        "197.234.240.0/22", "198.41.128.0/17", "162.158.0.0/15", "104.16.0.0/13",
        "104.24.0.0/14", "172.64.0.0/13", "131.0.72.0/22",
    ).map { cidr ->
        val (base, bitsText) = cidr.split('/')
        val bits = bitsText.toInt()
        val mask = ((1 shl bits) - 1) shl (32 - bits)
        toIpv4Int(base)!! to mask
    }

    private fun toIpv4Int(value: String): Int? {
        val match = IPV4.matchEntire(value) ?: return null
        var result = 0
        for (index in 1..4) {
            val part = match.groupValues[index].toIntOrNull() ?: return null
            if (part !in 0..255) return null
            result = (result shl 8) or part
        }
        return result
    }

    fun isCloudflareIp(value: String): Boolean {
        val number = toIpv4Int(value) ?: return false
        return CLOUDFLARE_CIDRS.any { (base, mask) -> number and mask == base and mask }
    }

    /** 按域名判断 DoH 解析结果是否像真实地址：接口域应是 Cloudflare，图片域应是 Pixiv 网段。 */
    fun isExpectedIp(host: String, ip: String): Boolean {
        if (ip in POLLUTED_IPS) return false
        val lower = host.lowercase(Locale.ROOT)
        return when {
            isApiHost(lower) || lower == "www.pixivision.net" || lower == "pixivision.net" -> isCloudflareIp(ip)
            isImageHost(lower) || lower == "pixiv.net" -> ip.startsWith("210.140.")
            else -> true
        }
    }

    /** 解析 A 查询的 JSON 响应；只认 type=1、污染名单外且符合域名网段的 IPv4。 */
    fun parseJsonIps(body: String, host: String): Pair<List<String>, Long> {
        val root = JsonParser.parseString(body).asJsonObject
        val status = root.get("Status")?.asInt
        if (status != null && status != 0) throw IOException("DoH status $status")
        val answers = root.getAsJsonArray("Answer") ?: return emptyList<String>() to 60L
        val ips = mutableListOf<String>()
        var ttl = Long.MAX_VALUE
        for (element in answers) {
            val answer = element.asJsonObject
            if (answer.get("type")?.asInt != 1) continue
            val data = answer.get("data")?.asString?.trim().orEmpty()
            if (!isIpv4(data) || !isExpectedIp(host, data)) continue
            if (data !in ips) ips += data
            val answerTtl = answer.get("TTL")?.asLong ?: 60L
            if (answerTtl < ttl) ttl = answerTtl
        }
        return ips to (if (ttl == Long.MAX_VALUE) 60L else ttl)
    }

    /** 从 HTTPS(65) 记录里取出 ECHConfigList 原始字节。 */
    fun parseEchJson(body: String): Pair<ByteArray, Long>? {
        val root = runCatching { JsonParser.parseString(body).asJsonObject }.getOrNull() ?: return null
        if (root.get("Status")?.asInt?.let { it != 0 } == true) return null
        val answers = root.getAsJsonArray("Answer") ?: return null
        for (element in answers) {
            val answer = element.asJsonObject
            if (answer.get("type")?.asInt != 65) continue
            val data = answer.get("data")?.asString.orEmpty()
            val match = ECH.find(data) ?: continue
            val encoded = match.groupValues[1].ifEmpty { match.groupValues[2] }
            val bytes = decodeBase64(encoded) ?: continue
            if (bytes.isNotEmpty()) {
                val ttl = (answer.get("TTL")?.asLong ?: 300L).coerceIn(60L, 300L)
                return bytes to ttl
            }
        }
        return null
    }

    private fun decodeBase64(value: String): ByteArray? {
        val normalized = value.replace('-', '+').replace('_', '/')
        val padded = normalized + "=".repeat((4 - normalized.length % 4) % 4)
        return runCatching { Base64.getDecoder().decode(padded) }.getOrNull()
    }

    /** 每行「域名 IP」或「IP 域名」，支持 # 注释；无效行忽略。 */
    fun parseCustomHosts(raw: String): Map<String, List<String>> {
        val result = LinkedHashMap<String, MutableList<String>>()
        for (rawLine in raw.lineSequence()) {
            val line = rawLine.substringBefore('#').trim()
            if (line.isEmpty()) continue
            val parts = line.split(Regex("""\s+"""))
            if (parts.size != 2) continue
            val (host, ip) = when {
                isIpv4(parts[1]) && isHostname(parts[0]) -> parts[0].lowercase(Locale.ROOT) to parts[1]
                isIpv4(parts[0]) && isHostname(parts[1]) -> parts[1].lowercase(Locale.ROOT) to parts[0]
                else -> continue
            }
            val list = result.getOrPut(host) { mutableListOf() }
            if (ip !in list) list += ip
        }
        return result
    }

    fun normalizeMirrorHost(value: String): String {
        val trimmed = value.trim().lowercase(Locale.ROOT)
        return if (isValidMirrorHost(trimmed)) trimmed else ""
    }

    fun rewriteImageUrl(url: HttpUrl, mirrorHost: String): HttpUrl? {
        if (!isMirrorEligible(url.host) || !isValidMirrorHost(mirrorHost)) return null
        return url.newBuilder().scheme("https").host(mirrorHost.trim().lowercase(Locale.ROOT)).port(443).build()
    }

    /** 自定义 Hosts 变更时的解析入口（供测试与运行时共用）。 */
    fun customIps(host: String, raw: String): List<String>? = parseCustomHosts(raw)[host.lowercase(Locale.ROOT)]
}

/** 运行时 DoH/镜像配置，AppHttp 写入、DohTransport 读取；generation 变化清空缓存。 */
internal object DohSettings {
    @Volatile
    var provider: DohProvider = DohProvider.DNSPOD

    @Volatile
    var customUrl: String = ""

    @Volatile
    var mirrorHost: String = ""

    @Volatile
    var customHostsRaw: String = ""

    @Volatile
    var generation: Long = 0L

    fun update(provider: DohProvider, customUrl: String, mirrorHost: String, customHostsRaw: String) {
        this.provider = provider
        this.customUrl = customUrl
        this.mirrorHost = mirrorHost
        this.customHostsRaw = customHostsRaw
        generation += 1
    }
}

/**
 * DoH 直连通道（移植 Hikari 的免代理直连）：
 * - 用 DoH JSON 接口解析 pixiv 域名（多服务商、过滤污染 IP、自定义 Hosts、失败回落硬编码 IP）；
 * - 接口域走 ECH（Android 17+，ECH 配置同样经 DoH 查询），其余域名普通 TLS；
 * - 图片域 i.pximg.net / s.pximg.net 走无 SNI TLS（证书仍按原域名校验）；
 * - 可选图片镜像：把图片请求改写到 i.pixiv.re / i.pixiv.cat / 自定义域名并剥离凭据头。
 */
internal object DohTransport {
    fun buildClient(base: OkHttpClient): OkHttpClient {
        val resolver = Resolver(base)
        val builder = base.newBuilder()
            .dns(resolver)
            .sslSocketFactory(Factory(resolver, NoSniTransport.platform), NoSniTransport.trust)
            .addInterceptor(mirrorInterceptor())
        return builder.build()
    }

    private fun mirrorInterceptor(): Interceptor = Interceptor { chain ->
        val request = chain.request()
        val runtime = DohSettings
        val mirror = runtime.mirrorHost
        val target = if (DohRules.isMirrorEligible(request.url.host) && mirror.isNotBlank()) {
            DohRules.rewriteImageUrl(request.url, mirror)
        } else {
            null
        }
        if (target == null) {
            chain.proceed(request)
        } else {
            val builder = request.newBuilder().url(target)
            for (header in STRIPPED_HEADERS) builder.removeHeader(header)
            chain.proceed(builder.build())
        }
    }

    private val STRIPPED_HEADERS = listOf(
        "Cookie",
        "Authorization",
        "X-Csrf-Token",
        "Origin",
        "X-Requested-With",
        "App-OS",
        "App-OS-Version",
        "App-Version",
        "Referer",
    )

    private class Resolver(private val base: OkHttpClient) : Dns {
        private val fallback = base.dns
        private val bootstrapDns = object : Dns {
            override fun lookup(hostname: String): List<InetAddress> {
                if (hostname.equals("doh.dns.sb", ignoreCase = true)) {
                    return listOf("185.222.222.222", "45.11.45.11").map { InetAddress.getByName(it) }
                }
                return fallback.lookup(hostname)
            }
        }
        private val client: OkHttpClient = base.newBuilder()
            .dns(bootstrapDns)
            .cache(null)
            .proxy(Proxy.NO_PROXY)
            .callTimeout(6, java.util.concurrent.TimeUnit.SECONDS)
            .connectTimeout(4, java.util.concurrent.TimeUnit.SECONDS)
            .readTimeout(6, java.util.concurrent.TimeUnit.SECONDS)
            .build()

        private data class Lookup(val ips: List<InetAddress>, val expiresAt: Long)

        private data class Ech(val config: ByteArray, val expiresAt: Long)

        private val lookups = ConcurrentHashMap<String, Lookup>()
        private val failureUntil = ConcurrentHashMap<String, Long>()
        private val customHosts = ConcurrentHashMap<String, Map<String, List<String>>>()
        private val customHostsGeneration = java.util.concurrent.atomic.AtomicLong(-1L)
        private var ech: Ech? = null
        private var echFailureUntil = 0L
        private var seenGeneration = -1L

        private fun refreshGeneration() {
            val generation = DohSettings.generation
            if (generation == seenGeneration) return
            synchronized(this) {
                if (generation == seenGeneration) return
                seenGeneration = generation
                lookups.clear()
                failureUntil.clear()
                ech = null
                echFailureUntil = 0L
            }
        }

        private fun customMap(): Map<String, List<String>> {
            val generation = DohSettings.generation
            val cached = customHostsGeneration.get()
            if (cached == generation) return customHosts[generation.toString()].orEmpty()
            val parsed = DohRules.parseCustomHosts(DohSettings.customHostsRaw)
            customHosts.clear()
            customHosts[generation.toString()] = parsed
            customHostsGeneration.set(generation)
            return parsed
        }

        private fun <T : Any> queryEach(
            provider: DohProvider,
            customUrl: String,
            name: String,
            type: String,
            parse: (String) -> T?,
        ): T {
            val endpoints = DohRules.endpoints(provider, customUrl)
            if (endpoints.isEmpty()) throw IOException("No DoH endpoint")
            var lastError: Exception? = null
            for (endpoint in endpoints) {
                try {
                    val url = "$endpoint?name=${java.net.URLEncoder.encode(name, "UTF-8")}&type=$type"
                    val request = Request.Builder()
                        .url(url)
                        .header("Accept", "application/dns-json")
                        .build()
                    client.newCall(request).execute().use { response ->
                        if (!response.isSuccessful) throw IOException("DoH HTTP ${response.code}")
                        val body = response.body.string()
                        parse(body)?.let { return it }
                        throw IOException("DoH response not usable")
                    }
                } catch (error: Exception) {
                    lastError = error
                }
            }
            throw IOException("DoH query failed", lastError)
        }

        override fun lookup(hostname: String): List<InetAddress> = lookupCached(hostname)

        private fun lookupCached(hostname: String): List<InetAddress> {
            refreshGeneration()
            val host = hostname.lowercase(Locale.ROOT).trimEnd('.')
            if (!DohRules.isManagedHost(host)) return fallback.lookup(hostname)
            customMap()[host]?.let { ips -> return toAddresses(host, ips) }
            val now = SystemClock.elapsedRealtime()
            lookups[host]?.let { if (now < it.expiresAt) return it.ips }
            if ((failureUntil[host] ?: 0L) > now) return fallbackFor(host)
            val settings = DohSettings
            try {
                val (ips, ttl) = queryEach(settings.provider, settings.customUrl, host, "A") { body ->
                    DohRules.parseJsonIps(body, host).takeIf { it.first.isNotEmpty() }
                }
                val addresses = toAddresses(host, ips)
                lookups[host] = Lookup(addresses, now + ttl.coerceIn(60L, 1800L) * 1000L)
                failureUntil.remove(host)
                return addresses
            } catch (error: Exception) {
                failureUntil[host] = now + 30_000L
                val fallbackIps = DohRules.fallbackIps(host)
                if (fallbackIps.isNotEmpty()) return toAddresses(host, fallbackIps)
                throw UnknownHostException("DoH failed for $host").apply { initCause(error) }
            }
        }

        private fun fallbackFor(host: String): List<InetAddress> {
            val fallbackIps = DohRules.fallbackIps(host)
            if (fallbackIps.isNotEmpty()) return toAddresses(host, fallbackIps)
            return fallback.lookup(host)
        }

        private fun toAddresses(host: String, ips: List<String>): List<InetAddress> = ips.mapNotNull { ip ->
            runCatching { InetAddress.getByAddress(host, InetAddress.getByName(ip).address) }.getOrNull()
        }.ifEmpty { throw UnknownHostException("No usable address for $host") }

        @Synchronized
        fun echConfig(): ByteArray? {
            refreshGeneration()
            val now = SystemClock.elapsedRealtime()
            ech?.let { if (now < it.expiresAt) return it.config }
            if (now < echFailureUntil) return null
            val settings = DohSettings
            val parsed = runCatching {
                queryEach(settings.provider, settings.customUrl, "cloudflare-ech.com", "65") { body ->
                    DohRules.parseEchJson(body)
                }
            }.getOrNull()
            if (parsed != null) {
                val (config, ttl) = parsed
                ech = Ech(config, now + ttl * 1000L)
                echFailureUntil = 0L
                return config
            }
            echFailureUntil = now + 30_000L
            return null
        }
    }

    private class Factory(private val resolver: Resolver, private val delegate: SSLSocketFactory) : SSLSocketFactory() {
        override fun getDefaultCipherSuites(): Array<String> = delegate.defaultCipherSuites

        override fun getSupportedCipherSuites(): Array<String> = delegate.supportedCipherSuites

        override fun createSocket(socket: Socket, host: String?, port: Int, autoClose: Boolean): Socket {
            if (host != null && DohRules.isImageHost(host)) {
                // 图片域去掉 SNI；证书仍由 OkHttp 按原始 hostname 校验。
                return delegate.createSocket(socket, null, port, autoClose)
            }
            val created = delegate.createSocket(socket, host, port, autoClose)
            val tls = created as? SSLSocket ?: return created
            if (host != null && DohRules.isApiHost(host) && Build.VERSION.SDK_INT >= 37) {
                applyEch(tls, resolver.echConfig())
            }
            return tls
        }

        @RequiresApi(37)
        private fun applyEch(socket: SSLSocket, config: ByteArray?) {
            if (config == null) return
            runCatching {
                if (!SSLSockets.isSupportedSocket(socket)) return
                SSLSockets.setEchConfigList(socket, EchConfigList.fromBytes(config))
            }
        }

        override fun createSocket(host: String?, port: Int): Socket = delegate.createSocket(host, port)

        override fun createSocket(
            host: String?,
            port: Int,
            localHost: InetAddress?,
            localPort: Int,
        ): Socket = delegate.createSocket(host, port, localHost, localPort)

        override fun createSocket(host: InetAddress?, port: Int): Socket = delegate.createSocket(host, port)

        override fun createSocket(
            address: InetAddress?,
            port: Int,
            localAddress: InetAddress?,
            localPort: Int,
        ): Socket = delegate.createSocket(address, port, localAddress, localPort)
    }
}
