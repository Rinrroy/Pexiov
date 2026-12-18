package com.nexio.pixiv.data

import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.nexio.pixiv.BuildConfig
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.Request
import okhttp3.Response

internal class UpdateRateLimit : IOException()

internal data class UpdateAsset(val url: String, val size: Long, val sha256: String?)

internal data class UpdateInfo(val tag: String, val notes: String, val asset: UpdateAsset?) {
    val version get() = tag.removePrefix("v").removePrefix("V")
    val pageUrl get() = "https://github.com/Rinrroy/Pexiov/releases/tag/$tag"
}

/** 自动和手动检查只访问项目公开的正式发布接口，不携带 pixiv 登录信息。 */
internal object UpdateChecker {
    private const val API = "https://api.github.com/repos/Rinrroy/Pexiov/releases/latest"
    private const val RELEASES = "https://github.com/Rinrroy/Pexiov/releases/download"
    private val stable = Regex("[vV]?[0-9]{1,9}(?:\\.[0-9]{1,9}){1,3}")
    private val hash = Regex("sha256:([a-fA-F0-9]{64})")
    private val apkName = Regex("Pexiov(?:-[vV]?[0-9.]+)?\\.apk", RegexOption.IGNORE_CASE)
    private val apiClient by lazy {
        AppHttp.base.newBuilder().followRedirects(false).callTimeout(15, TimeUnit.SECONDS).build()
    }

    fun isStable(tag: String) = stable.matches(tag)

    private fun request(url: String, accept: String = "text/html"): Request = Request.Builder().url(url)
        .header("Accept", accept)
        .header("User-Agent", "Pexiov")
        .header("Cache-Control", "no-cache")
        .build()

    private fun Response.limitedText(): String {
        if (code == 429 || (code == 403 && header("X-RateLimit-Remaining") == "0")) throw UpdateRateLimit()
        if (code != 200) throw IOException("GitHub HTTP $code")
        val data = checkNotNull(body)
        require(data.contentLength() <= 1024 * 1024)
        require(!data.source().request(1024 * 1024L + 1))
        return data.string()
    }

    private fun webTag(): String = apiClient.newCall(request(ReleasePage.LATEST)).execute().use { response ->
        if (response.code == 429) throw UpdateRateLimit()
        if (!response.isRedirect) throw IOException("GitHub HTTP ${response.code}")
        requireNotNull(ReleasePage.tag(response.header("Location")))
    }

    private fun readApi() = apiClient.newCall(request(API, "application/vnd.github+json")).execute().use {
        parseRelease(it.limitedText())
    }

    private fun readPage(tag: String) = apiClient.newCall(request("${ReleasePage.BASE}/tag/$tag")).execute().use {
        ReleasePage.parse(tag, it.limitedText())
    }

    // 没有新版本时只需要一次网页跳转。网页和 API 任一可用即可判断版本。
    suspend fun latest(): Result<UpdateInfo> = withContext(Dispatchers.IO) {
        try {
            Result.success(resolve(BuildConfig.VERSION_NAME, ::webTag, ::readPage, ::readApi))
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (failure: Exception) {
            Result.failure(failure)
        }
    }

    internal suspend fun resolve(
        current: String,
        lookup: () -> String,
        page: (String) -> UpdateInfo,
        api: () -> UpdateInfo,
    ): UpdateInfo {
        val tag = try {
            lookup().also { require(isStable(it)) }
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (_: Exception) {
            currentCoroutineContext().ensureActive()
            return api()
        }
        if (!isNewer(tag, current)) return UpdateInfo(tag, "", null)
        currentCoroutineContext().ensureActive()
        val web = try {
            page(tag).also { require(it.tag == tag) }
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (_: Exception) {
            UpdateInfo(tag, "", null)
        }
        if (web.asset != null) return web
        currentCoroutineContext().ensureActive()
        // 发布说明格式改变时回退到 API。API 限流或缓存旧版本时仍能打开已确认的发布页。
        return try {
            val remote = api()
            if (remote.tag == tag || isNewer(remote.tag, tag)) remote else web
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (_: Exception) {
            web
        }
    }

    fun parseRelease(json: String): UpdateInfo {
        val root = JsonParser.parseString(json).asJsonObject
        require(root.get("draft")?.toString() == "false" && root.get("prerelease")?.toString() == "false")
        val tag = root.text("tag_name")
        require(stable.matches(tag))
        val version = tag.dropWhile { it == 'v' || it == 'V' }
        val assets = root.get("assets")?.takeIf { it.isJsonArray }?.asJsonArray
        val candidates = assets?.mapNotNull { item ->
            val entry = item.takeIf { it.isJsonObject }?.asJsonObject ?: return@mapNotNull null
            val name = entry.text("name")
            if (entry.text("state") != "uploaded" || !apkName.matches(name)) return@mapNotNull null
            if (name.lowercase() !in setOf("pexiov-$version.apk", "pexiov-v$version.apk", "pexiov.apk")) return@mapNotNull null
            val url = "$RELEASES/$tag/$name"
            if (entry.text("browser_download_url") != url) return@mapNotNull null
            val size = entry.get("size")?.takeIf { it.isJsonPrimitive }?.asString?.toLongOrNull() ?: return@mapNotNull null
            if (size !in 1L..256L * 1024 * 1024) return@mapNotNull null
            val digest = entry.get("digest")?.takeUnless { it.isJsonNull }?.let {
                hash.matchEntire(it.asString)?.groupValues?.get(1)?.lowercase() ?: return@mapNotNull null
            }
            UpdateAsset(url, size, digest)
        }.orEmpty()
        val asset = candidates.firstOrNull { it.url.endsWith("/Pexiov-$version.apk") } ?: candidates.singleOrNull()
        return UpdateInfo(tag, root.text("body").trim(), asset)
    }

    fun isNewer(tag: String, current: String): Boolean {
        if (!stable.matches(tag) || !stable.matches(current)) return false
        fun parts(value: String) = value.trimStart('v', 'V').split('.').map { it.toInt() }
        val remote = parts(tag)
        val local = parts(current)
        for (i in 0 until maxOf(remote.size, local.size)) {
            val a = remote.getOrElse(i) { 0 }
            val b = local.getOrElse(i) { 0 }
            if (a != b) return a > b
        }
        return false
    }

    private fun JsonObject.text(key: String) = get(key)?.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isString }?.asString.orEmpty()
}
