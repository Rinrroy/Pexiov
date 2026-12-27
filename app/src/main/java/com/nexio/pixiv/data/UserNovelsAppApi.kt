package com.nexio.pixiv.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request

/**
 * 作者小说列表（app-api，需登录，游标续页）：与关注动态同源，不受网页账号 `user_x_restrict=0`
 * 隐藏 R-18 的影响；网页 `profile/all` 的 novels 键在隐藏 R-18 时连 id 都不会给。
 * 未登录、请求失败或解析为空时返回 null，由调用方退回网页 id 水合。
 */
internal object UserNovelsAppApi {
    private const val UA = "PixivAndroidApp/5.0.234 (Android 14; Pixel 8)"

    suspend fun batch(userId: Long, nextUrl: String? = null): NovelBatch? = withContext(Dispatchers.IO) {
        val token = AuthManager.accessToken() ?: return@withContext null
        runCatching {
            // 只跟自家游标，防止把别处地址当 next_url 请求出去
            val url = nextUrl?.takeIf { it.startsWith("https://app-api.pixiv.net/v1/user/novels") }
                ?: "https://app-api.pixiv.net/v1/user/novels?user_id=$userId&filter=for_android"
            val request = Request.Builder()
                .url(url)
                .header("User-Agent", UA)
                .header("Authorization", "Bearer $token")
                .header("Accept-Language", "zh-CN")
                .build()
            AppHttp.client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@runCatching null
                val batch = NovelParsers.parseAppNovels(response.body?.string().orEmpty())
                // 页内没有任何条目又没有下一页：可能是接口返回了错误壳，退回网页路径更稳。
                batch.takeIf { it.items.isNotEmpty() || it.nextUrl != null }
            }
        }.getOrNull()
    }
}
