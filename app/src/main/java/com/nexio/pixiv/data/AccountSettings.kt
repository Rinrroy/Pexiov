package com.nexio.pixiv.data

import com.google.gson.JsonObject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.Request

/**
 * pixiv 账号侧的内容过滤设置（App API 有官方接口）。
 *
 * - 受限模式（R-18 过滤）：`/v1/user/restricted-mode-settings`，GET 查 / POST 改，
 *   只有一个布尔，开启后服务端直接不返回 R-18 与 R-18G。
 * - AI 作品展示：`/v1/user/ai-show-settings`，GET 查 / POST .../edit 改。
 *
 * 这些都是**改账号设置**：会影响该账号在网页与官方 App 上的表现，只在用户明确同意后调用。
 */
object AccountSettings {
    private const val BASE = "https://app-api.pixiv.net"
    private const val UA = "PixivAndroidApp/5.0.234 (Android 14; Pixel 8)"

    /** 账号当前是否开着受限模式（true = 已过滤 R-18）。 */
    suspend fun restrictedMode(): Result<Boolean> = withContext(Dispatchers.IO) {
        runCatching {
            val root = getJson("$BASE/v1/user/restricted-mode-settings")
            readBool(root, "is_restricted_mode_enabled")
        }
    }

    suspend fun setRestrictedMode(enabled: Boolean): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            post("$BASE/v1/user/restricted-mode-settings", "is_restricted_mode_enabled", enabled.toString())
        }
    }

    /** 账号当前是否展示 AI 作品。 */
    suspend fun showAi(): Result<Boolean> = withContext(Dispatchers.IO) {
        runCatching {
            val root = getJson("$BASE/v1/user/ai-show-settings")
            readBool(root, "show_ai")
        }
    }

    suspend fun setShowAi(enabled: Boolean): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            post("$BASE/v1/user/ai-show-settings/edit", "show_ai", enabled.toString())
        }
    }

    private suspend fun getJson(url: String): JsonObject {
        val token = AuthManager.accessToken() ?: error("未登录")
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", UA)
            .header("Accept-Language", "zh-CN")
            .header("Authorization", "Bearer $token")
            .build()
        AppHttp.client.newCall(request).execute().use { response ->
            check(response.isSuccessful) { "HTTP ${response.code}" }
            val body = response.body?.string().orEmpty()
            return AppJson.gson.fromJson(body, JsonObject::class.java) ?: error("空响应")
        }
    }

    private suspend fun post(url: String, key: String, value: String) {
        val token = AuthManager.accessToken() ?: error("未登录")
        val body = FormBody.Builder().add(key, value).build()
        val request = Request.Builder()
            .url(url)
            .post(body)
            .header("User-Agent", UA)
            .header("Accept-Language", "zh-CN")
            .header("Authorization", "Bearer $token")
            .build()
        AppHttp.client.newCall(request).execute().use { response ->
            check(response.isSuccessful) { "HTTP ${response.code}" }
        }
    }

    /** 字段可能包在 `body` 里，也可能在顶层，两个位置都找一遍。 */
    private fun readBool(root: JsonObject, key: String): Boolean {
        val inner = root.get("body")?.takeIf { it.isJsonObject }?.asJsonObject ?: root
        val value = inner.get(key) ?: root.get(key) ?: error("缺少 $key")
        return value.asBoolean
    }
}
