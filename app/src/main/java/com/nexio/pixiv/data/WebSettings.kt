package com.nexio.pixiv.data

import com.google.gson.JsonObject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

/**
 * pixiv 网页版「浏览与显示」设置（只认网页会话 cookie）。
 *
 * - `GET  /ajax/settings/self`              读全部设置
 * - `POST /ajax/settings/user_x_restrict`   0 隐藏 / 1 显示 R-18 / 2 显示 R-18 与 R-18G
 * - `POST /ajax/settings/hide_ai_works`     隐藏 AI 作品
 *
 * 写接口需要 CSRF 令牌，先带 `X-Csrf-Token`（取不到时服务端会 400，由调用方提示）。
 */
object WebSettings {
    private const val BASE = "https://www.pixiv.net"
    private const val UA =
        "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) " +
            "Chrome/124.0.0.0 Mobile Safari/537.36"
    private val Json = "application/json; charset=utf-8".toMediaType()

    /** 读到的设置快照；[raw] 保留原始响应，字段名有变时方便核对。 */
    data class Snapshot(
        val userXRestrict: Int?,
        val hideAi: Boolean?,
        val raw: String,
    )

    suspend fun read(): Result<Snapshot> = withContext(Dispatchers.IO) {
        runCatching {
            val cookie = WebSession.cookie()
            check(cookie.isNotEmpty()) { "没有网页会话，先登录网页版" }
            val request = Request.Builder()
                .url("$BASE/ajax/settings/self")
                .header("User-Agent", UA)
                .header("Cookie", cookie)
                .header("Referer", "$BASE/settings/viewing")
                .header("Accept", "application/json")
                .build()
            AppHttp.client.newCall(request).execute().use { response ->
                check(response.isSuccessful) { "HTTP ${response.code}" }
                val body = response.body?.string().orEmpty()
                val root = AppJson.gson.fromJson(body, JsonObject::class.java)
                val b = root?.getAsJsonObject("body")
                Snapshot(
                    userXRestrict = b?.get("user_x_restrict")?.takeIf { !it.isJsonNull }?.asInt
                        ?: b?.get("x_restrict")?.takeIf { !it.isJsonNull }?.asInt,
                    hideAi = b?.get("hide_ai_works")?.takeIf { !it.isJsonNull }?.asBoolean,
                    raw = body.take(600),
                )
            }
        }
    }

    /** userXRestrict：0 隐藏、1 显示 R-18、2 显示 R-18 与 R-18G。 */
    suspend fun setXRestrict(value: Int): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            postJson("$BASE/ajax/settings/user_x_restrict", """{"userXRestrict":"$value"}""")
        }
    }

    suspend fun setHideAi(hide: Boolean): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            postJson("$BASE/ajax/settings/hide_ai_works", """{"hideAIWorks":$hide}""")
        }
    }

    private fun postJson(url: String, json: String) {
        val cookie = WebSession.cookie()
        check(cookie.isNotEmpty()) { "没有网页会话，先登录网页版" }
        val request = Request.Builder()
            .url(url)
            .post(json.toRequestBody(Json))
            .header("User-Agent", UA)
            .header("Cookie", cookie)
            .header("Referer", "$BASE/settings/viewing")
            .header("Accept", "application/json")
            .header("Content-Type", "application/json")
            .build()
        AppHttp.client.newCall(request).execute().use { response ->
            check(response.isSuccessful) {
                val text = response.body?.string().orEmpty().take(160)
                "HTTP ${response.code} $text"
            }
        }
    }
}
