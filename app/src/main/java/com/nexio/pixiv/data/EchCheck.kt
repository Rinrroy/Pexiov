package com.nexio.pixiv.data

import android.graphics.BitmapFactory
import android.net.NetworkCapabilities
import android.os.SystemClock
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
        val cm = AppHttp.connectivity ?: return t("离线")
        val caps = cm.getNetworkCapabilities(cm.activeNetwork) ?: return t("离线")
        return when {
            caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN) -> t("系统 VPN · 无法判定直连")
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> t("移动网络")
            else -> t("系统网络")
        }
    }

    suspend fun run(wifiOnly: Boolean, report: (String) -> Unit) {
        // 开关开着但系统 VPN / 代理在跑时，请求实际走普通连接（和 AppHttp.client 一致）
        val useEch = wifiOnly || AppHttp.echActive
        val bypassed = !wifiOnly && AppHttp.directEnabled && AppHttp.directBypassed
        val base = AppHttp.base.newBuilder().callTimeout(15, TimeUnit.SECONDS)
            .connectionPool(okhttp3.ConnectionPool()).build()
        val client = if (wifiOnly) {
            if (!AppHttp.supported) return report(t("需要 Android 17 或更高版本"))
            val network = EchTransport.wifi() ?: return report(t("没有可用的独立 Wi-Fi 网络"))
            report(t("Wi-Fi 直连对照 · 仅匿名请求"))
            EchTransport.build(base, network)
        } else {
            report(
                networkLabel() + if (useEch) " · ECH" else " · " + t("系统模式") +
                    if (bypassed) " · " + t("代理/VPN 在跑，免代理直连自动让路") else "",
            )
            if (useEch && AppHttp.supported) EchTransport.build(base) else base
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
        suspend fun step(name: String, action: suspend () -> String) {
            currentCoroutineContext().ensureActive()
            val start = SystemClock.elapsedRealtime()
            val result = try {
                withContext(Dispatchers.IO) { action() }
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (error: Exception) {
                val root = generateSequence<Throwable>(error) { it.cause }.last()
                "${t("失败")} · ${root.javaClass.simpleName}"
            }
            currentCoroutineContext().ensureActive()
            report("${t(name)}   $result  ·  ${SystemClock.elapsedRealtime() - start} ms")
        }
        fun count(n: Int) = if (n == 0) t("无结果，未确认") else "$n ${t("件")}"
        if (useEch) step("本地握手") { checkHello(client) }
        step("登录站点") { status(client, "https://accounts.pixiv.net/login") }
        step("作品详情") {
            val item = repo.illustDetail(PID)
            if (item?.id == PID && item.title.isNotBlank()) "${t("已解析")} $PID" else t("没有有效作品")
        }
        step("排行") { count(repo.ranking(RankingMode.DAILY).size) }
        step("搜索") { count(repo.searchWeb("風景").size) }
        step("图片下载") {
            val request = Request.Builder().url(IMAGE).header("Referer", "https://www.pixiv.net/").build()
            client.newCall(request).execute().use { response ->
                val image = response.body?.byteStream()?.let { BitmapFactory.decodeStream(it) }
                if (image == null) {
                    "${t("解码失败")} · HTTP ${response.code}"
                } else {
                    val size = "${image.width} × ${image.height}"
                    image.recycle()
                    size
                }
            }
        }
        if (allowAccount && AuthManager.isLoggedIn) {
            step("个人推荐") { count(repo.recommended().items.size) }
        } else {
            step("推荐接口") { status(client, PixivUrls.recommended()) }
            step("授权接口") { status(client, "https://oauth.secure.pixiv.net/auth/token") }
            report(t("匿名检查完成。400 / 404 仅表示接口有响应，未验证登录。"))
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
                        host in hello -> t("域名明文 · ECH 未生效")
                        "cloudflare-ech.com" in hello -> t("已隐藏目标域名")
                        else -> t("无法判断")
                    }
                }
            }
        }
    }
}
