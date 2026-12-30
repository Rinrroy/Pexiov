package com.nexio.pixiv.data

import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.ssl.EchConfigList
import android.net.ssl.SSLSockets
import android.os.SystemClock
import androidx.annotation.RequiresApi
import java.io.IOException
import java.net.InetAddress
import java.net.Proxy
import java.net.Socket
import java.net.UnknownHostException
import java.security.KeyStore
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory
import javax.net.ssl.TrustManagerFactory
import javax.net.ssl.X509TrustManager
import okhttp3.Dns
import okhttp3.OkHttpClient
import okhttp3.Request

/** API 37 的 TLS 类型仅在此实现中引用。不修改系统 DNS、代理或信任根。 */
@RequiresApi(37)
internal object EchTransport {
    private val hosts = setOf(
        "www.pixiv.net", "pixiv.net", "app-api.pixiv.net", "accounts.pixiv.net",
        "oauth.secure.pixiv.net", "i.pximg.net", "s.pximg.net", "embed.pixiv.net",
        "www.pixivision.net", "pixivision.net",
    )

    private fun ConnectivityManager.isWifi(network: Network): Boolean {
        val caps = getNetworkCapabilities(network) ?: return false
        return caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) &&
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN) &&
            !caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)
    }

    @Suppress("DEPRECATION")
    fun wifi(): Network? = AppHttp.connectivity?.let { manager ->
        manager.allNetworks.firstOrNull { manager.isWifi(it) }
    }

    private val trust = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm()).apply {
        init(null as KeyStore?)
    }.trustManagers.filterIsInstance<X509TrustManager>().single()

    private val platform = SSLContext.getInstance("TLS").apply {
        init(null, arrayOf(trust), null)
    }.socketFactory

    fun build(base: OkHttpClient, network: Network? = null): OkHttpClient {
        // 连接池与 AppHttp.base 同规格（20 条空闲、5 分钟）：ECH 客户端也要让图片并发连接能复用。
        val builder = base.newBuilder().proxy(Proxy.NO_PROXY).connectionPool(okhttp3.ConnectionPool(20, 5, TimeUnit.MINUTES))
        if (network != null) {
            val connectivity = checkNotNull(AppHttp.connectivity)
            builder.socketFactory(network.socketFactory)
                .dns(object : Dns {
                    override fun lookup(hostname: String): List<InetAddress> = network.getAllByName(hostname).toList()
                })
                .addNetworkInterceptor { chain ->
                    val source = chain.connection()?.socket()?.localAddress
                    val bound = connectivity.getLinkProperties(network)?.linkAddresses?.any { it.address == source }
                    if (bound != true || !connectivity.isWifi(network)) throw IOException("Wrong test network")
                    chain.proceed(chain.request())
                }
        }
        val resolver = Resolver(builder.build())
        return builder.dns(resolver)
            .sslSocketFactory(Factory(platform, resolver), trust)
            .addNetworkInterceptor { chain ->
                val request = chain.request()
                if (request.url.host in hosts && chain.connection()?.handshake()?.tlsVersion != okhttp3.TlsVersion.TLS_1_3) {
                    throw IOException("ECH requires TLS 1.3")
                }
                chain.proceed(request)
            }.build()
    }

    private class Resolver(base: OkHttpClient) : Dns {
        private val fallback = base.dns
        private val doh = base.newBuilder().callTimeout(7, TimeUnit.SECONDS)
            .followRedirects(false).build()
        private var validUntil = 0L
        private var cached: EchRecord? = null
        private var retryAt = 0L

        @Synchronized
        fun record(): EchRecord {
            val now = SystemClock.elapsedRealtime()
            cached?.let { if (now < validUntil) return it }
            if (now < retryAt) throw IOException("ECH config unavailable")
            retryAt = now + 5000
            val request = Request.Builder()
                .url("https://223.5.5.5/dns-query?dns=${EchRecord.query}")
                .header("Accept", "application/dns-message").build()
            val record = doh.newCall(request).execute().use { response ->
                if (!response.isSuccessful || response.header("Content-Type")?.substringBefore(';') != "application/dns-message") {
                    throw IOException("ECH resolver HTTP ${response.code}")
                }
                val raw = response.peekBody(65536).bytes()
                if (raw.size > 65535) throw IOException("Oversize DNS response")
                EchRecord.parse(raw, response.header("Age")?.toLongOrNull() ?: 0L)
            }
            cached = record
            retryAt = 0L
            validUntil = now + record.ttl * 1000
            return record
        }

        override fun lookup(hostname: String): List<InetAddress> {
            if (hostname !in hosts) return fallback.lookup(hostname)
            val policy = android.security.NetworkSecurityPolicy.getInstance().getDomainEncryptionMode(hostname)
            if (policy == android.security.NetworkSecurityPolicy.DOMAIN_ENCRYPTION_MODE_DISABLED ||
                policy == android.security.NetworkSecurityPolicy.DOMAIN_ENCRYPTION_MODE_UNKNOWN
            ) throw UnknownHostException("ECH disabled by platform")
            return try {
                record().edges.map { InetAddress.getByName(it) }
            } catch (error: Exception) {
                throw UnknownHostException("ECH configuration unavailable").apply { initCause(error) }
            }
        }
    }

    private class Factory(private val delegate: SSLSocketFactory, private val resolver: Resolver) : SSLSocketFactory() {
        override fun createSocket(socket: Socket, host: String, port: Int, autoClose: Boolean): Socket {
            val tls = delegate.createSocket(socket, host, port, autoClose) as SSLSocket
            if (host !in hosts) return tls
            try {
                val config = EchConfigList.fromBytes(resolver.record().config)
                SSLSockets.setEchConfigList(tls, config)
                return tls
            } catch (failure: Exception) {
                runCatching { tls.close() }
                throw IOException("ECH setup failed", failure)
            }
        }

        override fun getDefaultCipherSuites(): Array<String> = delegate.defaultCipherSuites
        override fun getSupportedCipherSuites(): Array<String> = delegate.supportedCipherSuites
        override fun createSocket(host: String, port: Int): Socket = throw IOException("Layered TLS only")
        override fun createSocket(host: String, port: Int, local: InetAddress, localPort: Int): Socket =
            throw IOException("Layered TLS only")
        override fun createSocket(host: InetAddress, port: Int): Socket = throw IOException("Layered TLS only")
        override fun createSocket(host: InetAddress, port: Int, local: InetAddress, localPort: Int): Socket =
            throw IOException("Layered TLS only")
    }
}
