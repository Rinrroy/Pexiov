package com.nexio.pixiv.data

import com.google.gson.JsonObject
import com.nexio.pixiv.R
import com.nexio.pixiv.data.I18n.t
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
        val token = AuthManager.accessToken() ?: error(t(R.string.not_signed_in))
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", UA)
            .header("Accept-Language", "zh-CN")
            .header("Authorization", "Bearer $token")
            .build()
        AppHttp.client.newCall(request).execute().use { response ->
            check(response.isSuccessful) { "HTTP ${response.code}" }
            val body = response.body?.string().orEmpty()
            return AppJson.gson.fromJson(body, JsonObject::class.java) ?: error(t(R.string.empty_response))
        }
    }

    private suspend fun post(url: String, key: String, value: String) {
        val token = AuthManager.accessToken() ?: error(t(R.string.not_signed_in))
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

    // ── 网页「浏览设置」里的年龄限制（R-18 / R-18G 显示开关，真源头在网页账号上） ──
    //
    // 官方 App API 的 `/v1/user/restricted-mode-settings` 只有一个布尔，管不到「R-18G 也显示」这第三档；
    // 网页「设置 → 浏览设置」里的 R-18 / R-18G 两个开关对应 `/ajax/settings/user_x_restrict`
    // 的 `userXRestrict`：0 = 全年龄（隐藏 R-18 与 R-18G）、1 = 显示 R-18、2 = 连 R-18G 也显示。
    // 走网页接口要有应用内网页登录态（WebView Cookie + csrf），见 [PixivWeb]。

    private const val VIEWING_REFERER = PixivWeb.BASE + "/settings/viewing"
    private const val SETTINGS_SELF_URL = PixivWeb.BASE + "/ajax/settings/self"

    /** 账号当前的年龄限制档位：0 / 1 / 2（见类注释）。 */
    suspend fun viewingRestrict(): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            val cookie = PixivWeb.cookie() ?: error(t(R.string.not_signed_in_web))
            val raw = PixivWeb.getText(SETTINGS_SELF_URL, VIEWING_REFERER, cookie, accept = "application/json")
            parseViewingRestrict(raw)
        }
    }

    /** 改账号的年龄限制档位：0 隐藏 R-18/R-18G、1 显示 R-18、2 连 R-18G 也显示。 */
    suspend fun setViewingRestrict(level: Int): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val value = level.coerceIn(0, 2)
            PixivWeb.postJson(
                path = "/ajax/settings/user_x_restrict",
                referer = VIEWING_REFERER,
                mapFailure = PixivWeb::webFailureMessage,
            ) { "{\"userXRestrict\":$value}" }
        }
    }

    /** `/ajax/settings/self` → `body.user_status.user_x_restrict`（字符串数字 0/1/2）。 */
    internal fun parseViewingRestrict(body: String): Int {
        val root = PixivWeb.parseObject(body) ?: error(t(R.string.empty_response))
        val status = root.get("body")?.takeIf { it.isJsonObject }?.asJsonObject
            ?.get("user_status")?.takeIf { it.isJsonObject }?.asJsonObject
        val raw = status?.get("user_x_restrict")?.takeIf { it.isJsonPrimitive }?.asString?.trim()
            ?: error(t(R.string.account_field_missing, "user_x_restrict"))
        return raw.toIntOrNull()?.coerceIn(0, 2) ?: error(t(R.string.account_restrict_unknown, raw))
    }

    /** 字段可能包在 `body` 里，也可能在顶层，两个位置都找一遍。 */
    private fun readBool(root: JsonObject, key: String): Boolean {
        val inner = root.get("body")?.takeIf { it.isJsonObject }?.asJsonObject ?: root
        val value = inner.get(key) ?: root.get(key) ?: error(t(R.string.account_field_missing, key))
        return value.asBoolean
    }
}
