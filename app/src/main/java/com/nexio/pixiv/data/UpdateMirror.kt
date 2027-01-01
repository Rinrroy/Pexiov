package com.nexio.pixiv.data

import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.Call
import okhttp3.Callback
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Request
import okhttp3.Response

/**
 * GitHub 发布包的下载镜像。
 *
 * 第三方加速站只负责转发 Release 资源；下载完仍会校验 Release 里的 SHA-256 与 APK 签名 / 版本，
 * 被镜像篡改或截断的包不会被安装。更新时并行用 HEAD 测各来源延迟，按从快到慢依次尝试。
 */
internal object UpdateMirror {
    /** 只收录实测可用、能直连 github.com Release 资源的加速前缀；新镜像要在这里显式登记。 */
    val prefixes = listOf(
        "https://gh-proxy.org/",
        "https://wget.la/",
        "https://ghproxy.net/",
        "https://gh-proxy.com/",
    )

    val hosts: Set<String> = prefixes.mapNotNull { it.toHttpUrlOrNull()?.host }.toSet()

    /** 直连 + 各镜像拼出的候选下载地址；关闭镜像加速时只留直连。 */
    fun candidates(direct: String, mirrored: Boolean): List<String> =
        if (mirrored) listOf(direct) + prefixes.map { it + direct } else listOf(direct)

    /** 镜像地址里包着的 GitHub 原始地址；不是本应用登记的镜像格式返回 null。 */
    fun original(url: HttpUrl): HttpUrl? {
        if (url.host !in hosts) return null
        if (url.query != null || url.encodedFragment != null || url.username.isNotEmpty() || url.password.isNotEmpty()) return null
        val path = url.encodedPath
        if (!path.startsWith("/https://")) return null
        val embedded = path.substring(1).toHttpUrlOrNull() ?: return null
        if (!embedded.isHttps || embedded.port != 443 || embedded.host != "github.com") return null
        if (embedded.username.isNotEmpty() || embedded.password.isNotEmpty() || embedded.query != null) return null
        return embedded
    }

    private val probeClient by lazy {
        AppHttp.base.newBuilder()
            .followRedirects(false)
            .callTimeout(3500, TimeUnit.MILLISECONDS)
            .connectTimeout(2000, TimeUnit.MILLISECONDS)
            .readTimeout(2000, TimeUnit.MILLISECONDS)
            .build()
    }

    /**
     * 并行探测各候选来源的响应耗时，可达的按从快到慢排在前面，不可达的保留原顺序垫底
     * （探测失败不代表一定下不动，下载阶段仍会逐个尝试）。
     */
    suspend fun ordered(candidates: List<String>): List<String> = coroutineScope {
        val results = candidates.map { source ->
            async(Dispatchers.IO) { source to latencyMillis(source) }
        }.awaitAll()
        val (reachable, unreachable) = results.partition { it.second != null }
        reachable.sortedBy { it.second }.map { it.first } + unreachable.map { it.first }
    }

    private suspend fun latencyMillis(source: String): Long? {
        val url = source.toHttpUrlOrNull() ?: return null
        if (!UpdateInstaller.allowed(url)) return null
        val request = Request.Builder()
            .url(url)
            .head()
            .header("User-Agent", "Pexiov")
            .header("Accept-Encoding", "identity")
            .header("Cache-Control", "no-cache")
            .build()
        return suspendCancellableCoroutine { continuation ->
            val started = System.nanoTime()
            val call = probeClient.newCall(request)
            continuation.invokeOnCancellation { call.cancel() }
            call.enqueue(
                object : Callback {
                    override fun onFailure(call: Call, e: IOException) {
                        if (continuation.isActive) continuation.resume(null)
                    }

                    override fun onResponse(call: Call, response: Response) {
                        response.use { result ->
                            val elapsed = (System.nanoTime() - started) / 1_000_000L
                            if (continuation.isActive) {
                                continuation.resume(elapsed.takeIf { result.code in 200..399 })
                            }
                        }
                    }
                },
            )
        }
    }
}
