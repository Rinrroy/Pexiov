package com.nexio.pixiv.data

import java.net.InetAddress
import java.net.Socket
import java.security.KeyStore
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLSocketFactory
import javax.net.ssl.TrustManagerFactory
import javax.net.ssl.X509TrustManager
import okhttp3.Dns
import okhttp3.OkHttpClient

/**
 * 图片无 SNI 直连（移植 Pixiv-Shaft 的 RubySSLSocketFactory + HttpDns 思路）：
 * - `i.pximg.net` 用固定图片服务器 IP 解析，绕开被污染的系统 DNS；
 * - TLS 握手不发送 SNI（传 null 主机名），躲开按 SNI 的 TCP RST；
 * - 证书仍走系统信任库校验，i.pximg.net 的证书带 `*.pximg.net`；
 * - 其他域名保持原客户端 DNS / TLS 行为。
 */
internal object NoSniTransport {
    private const val IMAGE_HOST = "i.pximg.net"

    /** Pixiv 图片服务器地址（来自 Pixiv-Shaft 的硬编码 fallback）。 */
    private val IMAGE_IPS = listOf(
        "210.140.139.134",
        "210.140.139.133",
        "210.140.139.131",
        "210.140.139.135",
        "210.140.139.129",
        "210.140.139.130",
        "210.140.139.137",
        "210.140.139.138",
        "210.140.139.136",
        "210.140.139.132",
    )

    fun isImageHost(host: String): Boolean = host.lowercase() == IMAGE_HOST

    internal val trust: X509TrustManager = runCatching {
        TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm()).apply {
            init(null as KeyStore?)
        }.trustManagers.filterIsInstance<X509TrustManager>().single()
    }.getOrElse { error -> throw IllegalStateException("No platform trust manager", error) }

    internal val platform: SSLSocketFactory = SSLContext.getInstance("TLS").apply {
        init(null, arrayOf(trust), null)
    }.socketFactory

    fun dns(fallback: Dns): Dns = object : Dns {
        override fun lookup(hostname: String): List<InetAddress> {
            if (!isImageHost(hostname)) return fallback.lookup(hostname)
            return IMAGE_IPS.map { ip -> InetAddress.getByName(ip) }
        }
    }

    private val factory: SSLSocketFactory = object : SSLSocketFactory() {
        override fun getDefaultCipherSuites(): Array<String> = platform.defaultCipherSuites

        override fun getSupportedCipherSuites(): Array<String> = platform.supportedCipherSuites

        override fun createSocket(socket: Socket, host: String?, port: Int, autoClose: Boolean): Socket {
            // host 传 null → TLS ClientHello 里不带 SNI 扩展。
            val peerHost = if (host != null && isImageHost(host)) null else host
            return platform.createSocket(socket, peerHost, port, autoClose)
        }

        override fun createSocket(host: String?, port: Int): Socket = platform.createSocket(host, port)

        override fun createSocket(
            host: String?,
            port: Int,
            localHost: InetAddress?,
            localPort: Int,
        ): Socket = platform.createSocket(host, port, localHost, localPort)

        override fun createSocket(host: InetAddress?, port: Int): Socket = platform.createSocket(host, port)

        override fun createSocket(
            address: InetAddress?,
            port: Int,
            localAddress: InetAddress?,
            localPort: Int,
        ): Socket = platform.createSocket(address, port, localAddress, localPort)
    }

    /** 在 `builder`（通常来自某个已配置好的客户端副本）上叠无 SNI 图片路由。 */
    fun apply(builder: OkHttpClient.Builder, base: OkHttpClient): OkHttpClient.Builder = builder
        .dns(dns(base.dns))
        .sslSocketFactory(factory, trust)
}
