package com.nexio.pixiv.data

import com.google.gson.JsonParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

/**
 * 走 pixiv 网页版排行榜接口（无需登录）。
 * 注意：图片域 i.pximg.net 必须带 Referer，见 [PIXIV_HEADERS]。
 */
class PixivRepository(
    private val client: OkHttpClient = defaultClient(),
) {

    suspend fun ranking(mode: RankingMode, page: Int = 1, date: String? = null): List<Illust> = withContext(Dispatchers.IO) {
        val datePart = if (date != null) "&date=$date" else ""
        val url = "https://www.pixiv.net/ranking.php?mode=${mode.apiValue}&content=illust&p=$page$datePart&format=json"
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", UA)
            .header("Referer", "https://www.pixiv.net/")
            .header("Accept-Language", "ja,en;q=0.8")
            .build()

        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) error("HTTP ${response.code}")
            val body = response.body?.string().orEmpty()
            parse(body)
        }
    }

    /** R18 排行需要登录态：走 App API。date 为 YYYYMMDD，可翻历史。 */
    suspend fun rankingR18(mode: RankingMode, page: Int = 1, date: String? = null): List<Illust> = withContext(Dispatchers.IO) {
        val token = AuthManager.accessToken() ?: error("R18 排行需要先登录")
        // App API 的合法档位：day_r18 / week_r18 / day_male_r18 / day_female_r18
        val apiMode = when (mode) {
            RankingMode.WEEKLY_R18 -> "week_r18"
            RankingMode.MALE_R18 -> "day_male_r18"
            RankingMode.FEMALE_R18 -> "day_female_r18"
            else -> "day_r18"
        }
        val offset = (page - 1) * 30
        val datePart = if (date != null && date.length == 8) {
            "&date=${date.substring(0, 4)}-${date.substring(4, 6)}-${date.substring(6, 8)}"
        } else ""
        val url = "https://app-api.pixiv.net/v1/illust/ranking?mode=$apiMode&filter=for_android&offset=$offset$datePart"
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", "PixivAndroidApp/5.0.234 (Android 14; Pixel 8)")
            .header("Authorization", "Bearer $token")
            .header("Accept-Language", "zh-CN")
            .build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) error("HTTP ${response.code}（可能需要账号开启 R-18 显示）")
            val body = response.body?.string().orEmpty()
            parseAppRanking(body)
        }
    }

    /** 把作品加入账号收藏（public）。 */
    suspend fun addBookmark(id: Long): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val token = AuthManager.accessToken() ?: error("未登录")
            val body = okhttp3.FormBody.Builder()
                .add("illust_id", id.toString())
                .add("restrict", "public")
                .build()
            val request = Request.Builder()
                .url("https://app-api.pixiv.net/v2/illust/bookmark/add")
                .header("User-Agent", "PixivAndroidApp/5.0.234 (Android 14; Pixel 8)")
                .header("Authorization", "Bearer $token")
                .post(body)
                .build()
            client.newCall(request).execute().use { response ->
                check(response.isSuccessful) { "HTTP ${response.code}" }
            }
        }
    }

    suspend fun deleteBookmark(id: Long): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val token = AuthManager.accessToken() ?: error("未登录")
            val body = okhttp3.FormBody.Builder()
                .add("illust_id", id.toString())
                .build()
            val request = Request.Builder()
                .url("https://app-api.pixiv.net/v1/illust/bookmark/delete")
                .header("User-Agent", "PixivAndroidApp/5.0.234 (Android 14; Pixel 8)")
                .header("Authorization", "Bearer $token")
                .post(body)
                .build()
            client.newCall(request).execute().use { response ->
                check(response.isSuccessful) { "HTTP ${response.code}" }
            }
        }
    }

    /** 拉取账号公开收藏（最多前 90 条，够本地合并）。 */
    suspend fun bookmarks(): List<Illust> = withContext(Dispatchers.IO) {
        val token = AuthManager.accessToken() ?: return@withContext emptyList()
        val uid = AuthManager.userId
        if (uid == 0L) return@withContext emptyList()
        val url = "https://app-api.pixiv.net/v1/user/bookmarks/illust?user_id=$uid&restrict=public&filter=for_android"
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", "PixivAndroidApp/5.0.234 (Android 14; Pixel 8)")
            .header("Authorization", "Bearer $token")
            .build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return@withContext emptyList()
            parseAppRanking(response.body?.string().orEmpty())
        }
    }

    /** 首页推荐：v1/illust/recommended（按账号口味，需要登录）。 */
    suspend fun recommended(page: Int = 1): List<Illust> = withContext(Dispatchers.IO) {
        val token = AuthManager.accessToken() ?: return@withContext emptyList()
        val url = "https://app-api.pixiv.net/v1/illust/recommended?filter=for_android&include_ranking_illusts=false"
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", "PixivAndroidApp/5.0.234 (Android 14; Pixel 8)")
            .header("Authorization", "Bearer $token")
            .header("Accept-Language", "zh-CN")
            .build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) error("推荐加载失败 HTTP ${response.code}")
            parseAppRanking(response.body?.string().orEmpty())
        }
    }

    /**
     * 推荐标签：trending-tags 拿当前热门标签，再为每个标签取热度最高作品当缩略图。
     * 标签接口需要登录；缩略图取不到时 thumbUrl 为空，UI 会退化成纯文字块。
     */
    suspend fun recommendedTags(limit: Int = 12): List<RecommendedTag> = withContext(Dispatchers.IO) {
        val token = AuthManager.accessToken() ?: return@withContext fallbackTags(limit)
        val url = "https://app-api.pixiv.net/v1/trending-tags/illust?filter=for_android"
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", "PixivAndroidApp/5.0.234 (Android 14; Pixel 8)")
            .header("Authorization", "Bearer $token")
            .header("Accept-Language", "zh-CN")
            .build()
        val tags = runCatching {
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@runCatching emptyList()
                val root = JsonParser.parseString(response.body?.string().orEmpty()).asJsonObject
                root.getAsJsonArray("trend_tags")?.mapNotNull { el ->
                    el.asJsonObject?.get("tag")?.takeIf { v -> !v.isJsonNull }?.asString
                } ?: emptyList()
            }
        }.getOrDefault(emptyList()).take(limit)

        tags.map { tag ->
            val preview = runCatching {
                val encoded = java.net.URLEncoder.encode(tag, "UTF-8")
                val r = Request.Builder()
                    .url(
                        "https://app-api.pixiv.net/v1/search/popular-preview/illust?word=$encoded" +
                            "&search_target=partial_match_for_tags&filter=for_android",
                    )
                    .header("User-Agent", "PixivAndroidApp/5.0.234 (Android 14; Pixel 8)")
                    .header("Authorization", "Bearer $token")
                    .build()
                client.newCall(r).execute().use { resp ->
                    if (!resp.isSuccessful) null
                    else parseAppRanking(resp.body?.string().orEmpty()).firstOrNull()
                }
            }.getOrNull()
            RecommendedTag(
                tag = tag,
                thumbUrl = preview?.thumbUrl.orEmpty(),
                bookmarkCount = preview?.bookmarkCount ?: 0,
            )
        }
    }

    /** 相关推荐：v2/illust/related，无需登录。 */
    suspend fun related(id: Long): List<Illust> = withContext(Dispatchers.IO) {
        val url = "https://app-api.pixiv.net/v2/illust/related?illust_id=$id&filter=for_android"
        val builder = Request.Builder()
            .url(url)
            .header("User-Agent", "PixivAndroidApp/5.0.234 (Android 14; Pixel 8)")
            .header("Accept-Language", "zh-CN")
        AuthManager.accessToken()?.let { builder.header("Authorization", "Bearer $it") }
        client.newCall(builder.build()).execute().use { response ->
            if (!response.isSuccessful) return@withContext emptyList()
            parseAppRanking(response.body?.string().orEmpty())
        }
    }

    /**
     * 搜索：默认热度。
     * 登录后第 1 页走 popular-preview（非会员可拿收藏最高前 30）；
     * 后续页只有确认会员时才走 popular_desc 全量热度——非会员请求 popular_desc
     * 会被服务端静默退回日期序，混进无关图片，所以非会员直接返回空表示到底。
     * 未登录退回日期序。
     */
    suspend fun search(
        query: String,
        page: Int = 1,
        popular: Boolean = true,
    ) : List<Illust> = withContext(Dispatchers.IO) {
        val token = AuthManager.accessToken() ?: return@withContext searchWeb(query, page)
        val encoded = java.net.URLEncoder.encode(query, "UTF-8")
        val url = if (popular && token != null && page == 1) {
            "https://app-api.pixiv.net/v1/search/popular-preview/illust?word=$encoded" +
                "&search_target=partial_match_for_tags&filter=for_android"
        } else {
            if (popular && token != null && !AuthManager.isPremium) {
                // 非会员：热度只有前 30，不再翻页（避免日期序混入）
                return@withContext emptyList()
            }
            val sort = if (popular && token != null) "popular_desc" else "date_desc"
            val offset = (page - 1) * 30
            "https://app-api.pixiv.net/v1/search/illust?word=$encoded&sort=$sort" +
                "&search_target=partial_match_for_tags&filter=for_android&offset=$offset"
        }
        val builder = Request.Builder()
            .url(url)
            .header("User-Agent", "PixivAndroidApp/5.0.234 (Android 14; Pixel 8)")
            .header("Accept-Language", "zh-CN")
        token?.let { builder.header("Authorization", "Bearer $it") }
        client.newCall(builder.build()).execute().use { response ->
            if (!response.isSuccessful) {
                if (token != null && page > 1) return@withContext emptyList()
                error("搜索失败 HTTP ${response.code}")
            }
            parseAppRanking(response.body?.string().orEmpty())
        }
    }

    /**
     * 搜索 + 本地收藏数过滤。一页里凑不够 target 条就继续往后翻，
     * 最多翻 pageBudget 页，避免选了高门槛直接空白。
     */
    suspend fun searchFiltered(
        query: String,
        startPage: Int = 1,
        popular: Boolean = true,
        minBookmarks: Int = 0,
        minViews: Int = 0,
        target: Int = 20,
        pageBudget: Int = 6,
    ): SearchBatch = withContext(Dispatchers.IO) {
        val out = mutableListOf<Illust>()
        val seen = HashSet<Long>()
        var page = startPage
        var end = false
        var used = 0
        val budget = if (minBookmarks > 0 || minViews > 0) pageBudget.coerceIn(1, 10) else 1
        while (used < budget) {
            val batch = search(query, page, popular)
            if (batch.isEmpty()) {
                end = true
                break
            }
            batch.forEach { item ->
                if (item.bookmarkCount >= minBookmarks &&
                    item.viewCount >= minViews &&
                    seen.add(item.id)
                ) {
                    out.add(item)
                }
            }
            page += 1
            used += 1
            // app-api 30 条一页、网页 36 条一页，不足 20 视为最后一页
            if (batch.size < 20) end = true
            if (end || out.size >= target) break
        }
        SearchBatch(items = out, nextPage = page, endReached = end)
    }

    // ── 网页接口（未登录可用）：需要先拿一次首页 Cookie，否则搜索返回空 ──
    private val webCookies = HashMap<String, String>()

    private val webClient: OkHttpClient by lazy {
        client.newBuilder().cookieJar(object : CookieJar {
            override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
                cookies.forEach { webCookies[it.name] = it.value }
            }

            override fun loadForRequest(url: HttpUrl): List<Cookie> =
                webCookies.map { (name, value) ->
                    Cookie.Builder().name(name).value(value).domain("pixiv.net").path("/").build()
                }
        }).build()
    }

    @Volatile
    private var webWarmed = false

    private fun warmUp() {
        if (webWarmed) return
        synchronized(this) {
            if (webWarmed) return
            runCatching {
                webClient.newCall(
                    Request.Builder().url("https://www.pixiv.net/").header("User-Agent", WEB_UA).build(),
                ).execute().close()
            }
            webWarmed = true
        }
    }

    private fun webGet(url: String): String {
        warmUp()
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", WEB_UA)
            .header("Referer", "https://www.pixiv.net/")
            .header("Accept", "application/json")
            .header("Accept-Language", "zh-CN")
            .build()
        webClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) error("HTTP ${response.code}")
            return response.body?.string().orEmpty()
        }
    }

    /** 网页搜索（未登录可用）：order 只支持 date_d，收藏数筛不了。 */
    suspend fun searchWeb(query: String, page: Int = 1): List<Illust> = withContext(Dispatchers.IO) {
        val q = java.net.URLEncoder.encode(query, "UTF-8")
        val url = "https://www.pixiv.net/ajax/search/artworks/$q?word=$q&order=date_d&mode=all" +
            "&p=$page&s_mode=s_tag_full&type=all&lang=zh"
        parseWebSearch(webGet(url))
    }

    /** 作品详情（网页，未登录可用）。 */
    suspend fun illustDetail(id: Long): Illust? = withContext(Dispatchers.IO) {
        runCatching { parseWebIllust(webGet("https://www.pixiv.net/ajax/illust/$id")) }.getOrNull()
    }

    /** 用户搜索：网页没有该接口，只能走 app-api（需登录）。 */
    suspend fun searchUsers(query: String): List<PixivUser> = withContext(Dispatchers.IO) {
        val token = AuthManager.accessToken() ?: return@withContext emptyList()
        val q = java.net.URLEncoder.encode(query, "UTF-8")
        val request = Request.Builder()
            .url("https://app-api.pixiv.net/v1/search/user?word=$q&filter=for_android")
            .header("User-Agent", "PixivAndroidApp/5.0.234 (Android 14; Pixel 8)")
            .header("Authorization", "Bearer $token")
            .header("Accept-Language", "zh-CN")
            .build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) error("用户搜索失败 HTTP ${response.code}")
            val root = JsonParser.parseString(response.body?.string().orEmpty()).asJsonObject
            root.getAsJsonArray("user_previews")?.mapNotNull { el ->
                val obj = el.asJsonObject ?: return@mapNotNull null
                val user = obj.getAsJsonObject("user") ?: return@mapNotNull null
                PixivUser(
                    userId = user.longOrZero("id"),
                    name = user.stringOrEmpty("name"),
                    avatarUrl = user.getAsJsonObject("profile_image_urls")?.stringOrEmpty("px_170x170").orEmpty(),
                )
            } ?: emptyList()
        }
    }

    /** 单独取画师头像（网页 ajax/user，未登录也能用）。 */
    suspend fun userAvatar(userId: Long): String = withContext(Dispatchers.IO) {
        if (userId <= 0L) return@withContext ""
        runCatching {
            val root = JsonParser.parseString(
                webGet("https://www.pixiv.net/ajax/user/$userId?full=1&lang=zh"),
            ).asJsonObject
            root.getAsJsonObject("body")?.stringOrEmpty("image").orEmpty()
        }.getOrDefault("")
    }

    /** 给用户搜索结果补头像，失败就留空让界面用首字母兜底。 */
    suspend fun fillUserAvatars(users: List<PixivUser>): List<PixivUser> = coroutineScope {
        users.map { user ->
            async {
                if (user.avatarUrl.isNotEmpty()) user
                else user.copy(avatarUrl = userAvatar(user.userId))
            }
        }.awaitAll()
    }

    /** 未登录也能用的标签墙：固定一批热门标签，各自取搜索结果首图当缩略图。 */
    suspend fun fallbackTags(limit: Int): List<RecommendedTag> = coroutineScope {
        val seeds = listOf(
            "初音ミク", "オリジナル", "ブルーアーカイブ", "原神", "Fate/GrandOrder",
            "女の子", "風景", "東方Project", "ウマ娘", "ポケモン",
            "五等分の花嫁", "アイドルマスター",
        ).take(limit)
        seeds.map { tag ->
            async {
                val cover = runCatching { searchWeb(tag, 1).firstOrNull() }.getOrNull()
                RecommendedTag(
                    tag = tag,
                    thumbUrl = cover?.thumbUrl.orEmpty(),
                    bookmarkCount = cover?.bookmarkCount ?: 0,
                )
            }
        }.awaitAll()
    }

    private fun parseWebSearch(body: String): List<Illust> {
        val root = JsonParser.parseString(body).asJsonObject
        val data = root.getAsJsonObject("body")
            ?.getAsJsonObject("illustManga")
            ?.getAsJsonArray("data") ?: return emptyList()
        return data.mapIndexed { index, element ->
            val obj = element.asJsonObject
            Illust(
                rank = index + 1,
                id = obj.stringOrEmpty("id").toLongOrNull() ?: 0L,
                title = obj.stringOrEmpty("title"),
                userName = obj.stringOrEmpty("userName"),
                userId = obj.stringOrEmpty("userId").toLongOrNull() ?: 0L,
                tags = obj.getAsJsonArray("tags")?.mapNotNull { it.takeIf { t -> !t.isJsonNull }?.asString }
                    ?: emptyList(),
                width = obj.intOrZero("width"),
                height = obj.intOrZero("height"),
                viewCount = 0,
                thumbUrl = obj.stringOrEmpty("url"),
                bookmarkCount = obj.intOrZero("bookmarkCount"),
            )
        }
    }

    private fun parseWebIllust(body: String): Illust? {
        val root = JsonParser.parseString(body).asJsonObject
        val b = root.getAsJsonObject("body") ?: return null
        val id = b.stringOrEmpty("id").toLongOrNull() ?: return null
        if (id == 0L) return null
        return Illust(
            rank = 1,
            id = id,
            title = b.stringOrEmpty("title"),
            userName = b.stringOrEmpty("userName"),
            userId = b.stringOrEmpty("userId").toLongOrNull() ?: 0L,
            // /ajax/illust/{id} 的 tags 是对象：{ tags: [{ tag: "..." }] }
            tags = b.getAsJsonObject("tags")?.getAsJsonArray("tags")?.mapNotNull {
                it.asJsonObject?.stringOrEmpty("tag")?.takeIf { tag -> tag.isNotEmpty() }
            } ?: emptyList(),
            width = b.intOrZero("width"),
            height = b.intOrZero("height"),
            viewCount = b.intOrZero("viewCount"),
            thumbUrl = b.getAsJsonObject("urls")?.stringOrEmpty("thumb").orEmpty(),
            bookmarkCount = b.intOrZero("bookmarkCount"),
        )
    }

    private fun parseAppRanking(body: String): List<Illust> {
        val root = JsonParser.parseString(body).asJsonObject
        val illusts = root.getAsJsonArray("illusts") ?: return emptyList()
        return illusts.mapIndexed { index, element ->
            val obj = element.asJsonObject
            val images = obj.getAsJsonObject("image_urls")
            Illust(
                rank = index + 1,
                id = obj.longOrZero("id"),
                title = obj.stringOrEmpty("title"),
                userName = obj.getAsJsonObject("user")?.stringOrEmpty("name").orEmpty(),
                userId = obj.getAsJsonObject("user")?.longOrZero("id") ?: 0L,
                tags = obj.getAsJsonArray("tags")?.mapNotNull {
                    it.asJsonObject?.get("name")?.takeIf { n -> !n.isJsonNull }?.asString
                } ?: emptyList(),
                width = obj.intOrZero("width"),
                height = obj.intOrZero("height"),
                viewCount = obj.intOrZero("total_view"),
                thumbUrl = images?.stringOrEmpty("medium").orEmpty(),
                bookmarkCount = obj.intOrZero("total_bookmarks"),
            )
        }
    }

    private fun parse(body: String): List<Illust> {
        val root = JsonParser.parseString(body).asJsonObject
        val contents = root.getAsJsonArray("contents") ?: return emptyList()
        return contents.map { element ->
            val obj = element.asJsonObject
            Illust(
                rank = obj.intOrZero("rank"),
                id = obj.longOrZero("illust_id"),
                title = obj.stringOrEmpty("title"),
                userName = obj.stringOrEmpty("user_name"),
                userId = obj.longOrZero("user_id"),
                tags = obj.getAsJsonArray("tags")?.map { it.asString } ?: emptyList(),
                width = obj.intOrZero("width"),
                height = obj.intOrZero("height"),
                viewCount = obj.intOrZero("view_count"),
                thumbUrl = obj.stringOrEmpty("url"),
                bookmarkCount = obj.intOrZero("bookmark_count"),
            )
        }
    }

    private fun com.google.gson.JsonObject.intOrZero(key: String): Int =
        get(key)?.takeIf { !it.isJsonNull }?.asInt ?: 0

    private fun com.google.gson.JsonObject.longOrZero(key: String): Long =
        get(key)?.takeIf { !it.isJsonNull }?.asLong ?: 0L

    private fun com.google.gson.JsonObject.stringOrEmpty(key: String): String =
        get(key)?.takeIf { !it.isJsonNull }?.asString.orEmpty()

    companion object {
        const val WEB_UA =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 " +
                "(KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36"

        const val UA =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 " +
                "(KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36"

        fun defaultClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .build()
    }
}
