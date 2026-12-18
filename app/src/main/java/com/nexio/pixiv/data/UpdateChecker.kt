package com.nexio.pixiv.data

import com.google.gson.JsonObject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request

/** GitHub Release 上的一条版本信息。 */
data class UpdateInfo(
    val tag: String,
    val name: String,
    val notes: String,
    val pageUrl: String,
)

/**
 * 更新检查：读 GitHub Releases 的 latest。
 *
 * 用公开 API、不加 token（匿名额度 60 次/小时，手动点点足够）；
 * 网络偶发失败就返回 Result.failure，由界面提示「检查失败」，不打扰启动流程。
 */
object UpdateChecker {
    private const val API = "https://api.github.com/repos/Rinrroy/Pexiov/releases/latest"
    private const val RELEASES_PAGE = "https://github.com/Rinrroy/Pexiov/releases"

    suspend fun latest(): Result<UpdateInfo> = withContext(Dispatchers.IO) {
        runCatching {
            val request = Request.Builder()
                .url(API)
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", "Pexiov")
                .build()
            AppHttp.client.newCall(request).execute().use { response ->
                check(response.isSuccessful) { "HTTP ${response.code}" }
                val body = response.body?.string().orEmpty()
                val root = AppJson.gson.fromJson(body, JsonObject::class.java) ?: error("空响应")
                UpdateInfo(
                    tag = root.stringField("tag_name"),
                    name = root.stringField("name"),
                    notes = root.stringField("body"),
                    pageUrl = root.stringField("html_url").ifBlank { RELEASES_PAGE },
                )
            }
        }
    }

    /** [tag] 是否比当前版本新：按 x.y.z 逐段比，非数字段按 0 处理。 */
    fun isNewer(tag: String, current: String): Boolean {
        if (tag.isBlank()) return false
        val remote = parse(tag)
        val local = parse(current)
        for (i in 0 until maxOf(remote.size, local.size)) {
            val a = remote.getOrElse(i) { 0 }
            val b = local.getOrElse(i) { 0 }
            if (a != b) return a > b
        }
        return false
    }

    private fun parse(version: String): List<Int> =
        version.trim().removePrefix("v").removePrefix("V")
            .split('.', '-', '+')
            .map { part -> part.takeWhile { it.isDigit() }.toIntOrNull() ?: 0 }

    private fun JsonObject.stringField(key: String): String =
        get(key)?.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isString }?.asString.orEmpty()
}
