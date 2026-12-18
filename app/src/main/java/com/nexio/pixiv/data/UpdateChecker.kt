package com.nexio.pixiv.data

import com.google.gson.JsonObject
import com.google.gson.JsonParser
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request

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

    suspend fun latest(): Result<UpdateInfo> = withContext(Dispatchers.IO) {
        try {
            val request = Request.Builder().url(API)
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", "Pexiov")
                .build()
            val info = apiClient.newCall(request).execute().use { response ->
                check(response.isSuccessful)
                val body = checkNotNull(response.body)
                require(body.contentLength() <= 1024 * 1024)
                val source = body.source()
                require(!source.request(1024 * 1024L + 1))
                parseRelease(body.string())
            }
            Result.success(info)
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (failure: Exception) {
            Result.failure(failure)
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
            val size = entry.get("size")?.asString?.toLongOrNull() ?: return@mapNotNull null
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
