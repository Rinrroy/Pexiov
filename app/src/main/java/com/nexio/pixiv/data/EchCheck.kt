package com.nexio.pixiv.data

import android.graphics.BitmapFactory
import android.net.NetworkCapabilities
import android.os.SystemClock
import androidx.annotation.StringRes
import com.nexio.pixiv.R
import com.nexio.pixiv.data.I18n.t
import java.io.DataInputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLSocket
import kotlin.concurrent.thread
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request

/** Tests use public requests and never print URLs, headers, cookies or response bodies. */
internal object EchCheck {
    private const val PID = 147216937L
    private const val IMAGE = "https://i.pximg.net/c/768x1200_80/img-master/img/2026/09/09/09/53/30/149452453_p0_master1200.jpg"

    private fun networkLabel(): String {
        val cm = AppHttp.connectivity ?: return t(R.string.offline)
        val caps = cm.getNetworkCapabilities(cm.activeNetwork) ?: return t(R.string.offline)
        return when {
            caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN) -> t(R.string.vpn_direct_unknown)
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> t(R.string.cellular)
            else -> t(R.string.system_network)
        }
    }

    suspend fun run(wifiOnly: Boolean, report: (String) -> Unit) {
        // 开关开着但系统 VPN / 代理在跑时，请求实际走普通连接（和 AppHttp.client 一致）
        val channel = if (wifiOnly) {
            DirectChannel.ECH
        } else {
            AppHttp.activeChannel.takeIf { AppHttp.directEnabled && !AppHttp.directBypassed }
        }
        val useEch = channel == DirectChannel.ECH
        val bypassed = !wifiOnly && AppHttp.directEnabled && AppHttp.directBypassed
        val base = AppHttp.base.newBuilder().callTimeout(15, TimeUnit.SECONDS)
            .connectionPool(okhttp3.ConnectionPool()).build()
        val client = if (wifiOnly) {
            if (!AppHttp.echSupported) return report(t(R.string.requires_android_17_or_later))
            val network = EchTransport.wifi() ?: return report(t(R.string.no_available_wi_fi_network))
            report(t(R.string.wi_fi_only_anonymous))
            EchTransport.build(base, network)
        } else {
            report(
                networkLabel() + if (channel != null) " · ${channel.name}" else " · " + t(R.string.system_mode) +
                    if (bypassed) " · " + t(R.string.proxy_vpn_active_ech_stepped) else "",
            )
            if (channel != null) AppHttp.buildChannelClient(base, channel) else base
        }
        try {
            runChecks(client, !wifiOnly, useEch, report)
        } finally {
            withContext(NonCancellable + Dispatchers.IO) {
                client.connectionPool.evictAll()
            }
        }
    }

    private suspend fun runChecks(client: OkHttpClient, allowAccount: Boolean, useEch: Boolean, report: (String) -> Unit) {
        val repo = PixivRepository(client)
        suspend fun step(@StringRes name: Int, action: suspend () -> String) {
            currentCoroutineContext().ensureActive()
            val start = SystemClock.elapsedRealtime()
            val result = try {
                withContext(Dispatchers.IO) { action() }
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (error: Exception) {
                val root = generateSequence<Throwable>(error) { it.cause }.last()
                "${t(R.string.failed)} · ${root.javaClass.simpleName}"
            }
            currentCoroutineContext().ensureActive()
            report("${t(name)}   $result  ·  ${SystemClock.elapsedRealtime() - start} ms")
        }
        fun count(n: Int) = if (n == 0) t(R.string.no_results_unconfirmed) else I18n.quantity(R.plurals.work_unit, n)
        if (useEch) step(R.string.local_handshake) { checkHello(client) }
        step(R.string.login_site) { status(client, "https://accounts.pixiv.net/login") }
        step(R.string.artwork_details) {
            val item = repo.illustDetail(PID)
            if (item?.id == PID && item.title.isNotBlank()) "${t(R.string.loaded)} $PID" else t(R.string.no_valid_artwork)
        }
        step(R.string.ranking) { count(repo.ranking(RankingMode.DAILY).size) }
        step(R.string.search) { count(repo.searchWeb("風景").size) }
        step(R.string.image_download) {
            val request = Request.Builder().url(IMAGE).header("Referer", "https://www.pixiv.net/").build()
            client.newCall(request).execute().use { response ->
                val image = response.body?.byteStream()?.let { BitmapFactory.decodeStream(it) }
                if (image == null) {
                    "${t(R.string.decode_failed)} · HTTP ${response.code}"
                } else {
                    val size = "${image.width} × ${image.height}"
                    image.recycle()
                    size
                }
            }
        }
        if (allowAccount && AuthManager.isLoggedIn) {
            step(R.string.for_you) { count(repo.recommended().items.size) }
        } else {
            step(R.string.feed_api) { status(client, PixivUrls.recommended()) }
            step(R.string.oauth_api) { status(client, "https://oauth.secure.pixiv.net/auth/token") }
            report(t(R.string.anonymous_test_complete_http_400))
        }
    }

    private fun status(client: OkHttpClient, url: String): String {
        val request = Request.Builder().url(url).build()
        return client.newCall(request).execute().use { "${it.handshake?.tlsVersion?.javaName} · HTTP ${it.code}" }
    }

    /** Read this app's own initial record locally. This tests sending, not server acceptance. */
    private fun checkHello(client: OkHttpClient): String {
        val host = "app-api.pixiv.net"
        val addr = InetAddress.getLoopbackAddress()
        ServerSocket(0, 1, addr).use { server ->
            server.soTimeout = 3000
            Socket(addr, server.localPort).use { raw ->
                server.accept().use { sink ->
                    sink.soTimeout = 3000
                    val tls = client.sslSocketFactory.createSocket(raw, host, 443, true) as SSLSocket
                    tls.soTimeout = 3500
                    thread(name = "ech-local-test") {
                        try {
                            tls.use { it.startHandshake() }
                        } catch (_: Exception) {
                            // The loopback peer only reads the first handshake record.
                        }
                    }
                    val input = DataInputStream(sink.getInputStream())
                    check(input.readUnsignedByte() == 22)
                    input.readUnsignedShort()
                    val record = ByteArray(input.readUnsignedShort()).also { input.readFully(it) }
                    val hello = record.toString(Charsets.ISO_8859_1)
                    return when {
                        host in hello -> t(R.string.hostname_exposed_ech_inactive)
                        "cloudflare-ech.com" in hello -> t(R.string.hostname_hidden)
                        else -> t(R.string.unknown)
                    }
                }
            }
        }
    }
}
