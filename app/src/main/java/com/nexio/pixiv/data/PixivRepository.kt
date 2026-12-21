package com.nexio.pixiv.data

import com.google.gson.JsonObject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request

/**
 * 走 pixiv 网页版 / app-api 接口。
 * 注意：图片域 i.pximg.net 必须带 Referer（由 NexioPixivApp 的 ImageLoader 注入）。
 * JSON 解析、URL 构建、搜索筛选规则分别在 [PixivParsers] / [PixivUrls] / [SearchRules]（纯函数，有单测）。
 */
class PixivRepository(
    client: OkHttpClient? = null,
) {
    // 自检等显式传入的客户端固定不变，长期持有的默认仓库随开关切换。
    private val fixedClient = client
    private val client: OkHttpClient get() = fixedClient ?: AppHttp.client

    suspend fun ranking(mode: RankingMode, page: Int = 1, date: String? = null): List<Illust> = withContext(Dispatchers.IO) {
        val request = Request.Builder()
            .url(PixivUrls.ranking(mode, page, date))
            .header("User-Agent", UA)
            .header("Referer", "https://www.pixiv.net/")
            .header("Accept-Language", "ja,en;q=0.8")
            .build()

        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) error("HTTP ${response.code}")
            val body = response.body?.string().orEmpty()
            PixivParsers.parseRankingWeb(body)
        }
    }

    /** R18 排行需要登录态：走 App API。date 为 YYYYMMDD，可翻历史。 */
    suspend fun rankingR18(mode: RankingMode, page: Int = 1, date: String? = null): List<Illust> = withContext(Dispatchers.IO) {
        val token = AuthManager.accessToken() ?: error("R18 排行需要先登录")
        val request = Request.Builder()
            .url(PixivUrls.r18Ranking(mode, page, date))
            .header("User-Agent", "PixivAndroidApp/5.0.234 (Android 14; Pixel 8)")
            .header("Authorization", "Bearer $token")
            .header("Accept-Language", "zh-CN")
            .build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) error("HTTP ${response.code}（可能需要账号开启 R-18 显示）")
            val body = response.body?.string().orEmpty()
            PixivParsers.parseAppRanking(body)
        }
    }

    /** 是否已关注该画师；未登录或失败返回 null。 */
    suspend fun isFollowing(userId: Long): Boolean? = withContext(Dispatchers.IO) {
        if (userId <= 0) return@withContext null
        val token = AuthManager.accessToken() ?: return@withContext null
        runCatching {
            val request = Request.Builder()
                .url("https://app-api.pixiv.net/v1/user/follow/detail?user_id=$userId")
                .header("User-Agent", UA)
                .header("Authorization", "Bearer $token")
                .build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@runCatching null
                val text = response.body?.string().orEmpty()
                Regex("\"is_followed\"\\s*:\\s*(true|false)")
                    .find(text)?.groupValues?.get(1)?.toBoolean()
            }
        }.getOrNull()
    }

    /** 关注 / 取关画师（需要登录）。 */
    suspend fun setFollowing(userId: Long, follow: Boolean): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val token = AuthManager.accessToken() ?: error("未登录")
            val form = okhttp3.FormBody.Builder()
                .add("user_id", userId.toString())
                .add("restrict", "public")
                .build()
            // 实测：v2/user/follow 返回「端点不存在」，关注用 v1/user/follow/add
            val url = if (follow) {
                "https://app-api.pixiv.net/v1/user/follow/add"
            } else {
                "https://app-api.pixiv.net/v1/user/follow/delete"
            }
            val request = Request.Builder()
                .url(url)
                .header("User-Agent", UA)
                .header("Authorization", "Bearer $token")
                .post(form)
                .build()
            client.newCall(request).execute().use { response ->
                check(response.isSuccessful) { "HTTP ${response.code}" }
            }
        }
    }

    /**
     * 首页推荐：v1/illust/recommended（按账号口味，需要登录）。
     * 首屏传 null；后续续接传上一批响应里的 `next_url`（含翻页游标）。
     */
    suspend fun recommended(nextUrl: String? = null): RecommendBatch = withContext(Dispatchers.IO) {
        val token = AuthManager.accessToken() ?: return@withContext RecommendBatch(emptyList(), null)
        val request = Request.Builder()
            .url(PixivUrls.recommended(nextUrl))
            .header("User-Agent", "PixivAndroidApp/5.0.234 (Android 14; Pixel 8)")
            .header("Authorization", "Bearer $token")
            .header("Accept-Language", "zh-CN")
            .build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) error("推荐加载失败 HTTP ${response.code}")
            PixivParsers.parseRecommendBatch(response.body?.string().orEmpty())
        }
    }

    /**
     * 热门标签 + 封面。
     *
     * `trending-tags/illust` 只给标签名（不给封面），所以封面要自己补——但必须并发：
     * 旧实现是 24 个标签**串行**各拉一次 popular-preview（每次返回 30 条作品 JSON），
     * 标签墙要转十几秒。现在改成：
     * 1. 先试 pixpedia 官方封面（`ajax/search/tags/{tag}`，单个小 JSON）；
     * 2. pixpedia 是重定向占位图（`/common/images/redirect/`）或没有词条，再退到该标签首图；
     * 3. 全程并发 8 路 + 结果缓存 10 分钟，反复进搜索页不再重拉。
     */
    suspend fun recommendedTags(limit: Int = 60): List<RecommendedTag> = withContext(Dispatchers.IO) {
        val token = AuthManager.accessToken() ?: return@withContext fallbackTags(limit)
        val request = Request.Builder()
            .url(PixivUrls.trendingTags())
            .header("User-Agent", "PixivAndroidApp/5.0.234 (Android 14; Pixel 8)")
            .header("Authorization", "Bearer $token")
            .header("Accept-Language", "zh-CN")
            .build()
        val tags = runCatching {
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) emptyList()
                else PixivParsers.parseTrendingTags(response.body?.string().orEmpty())
            }
        }.getOrDefault(emptyList())

        // trending 接口只给 8 个左右；不足 18 个就用固定热门标签补齐，保证一次铺满一屏，
        // 用户不用再点「显示更多」。
        val merged = LinkedHashSet<String>()
        merged.addAll(tags)
        merged.addAll(TagSeeds)
        val finalTags = merged.take(maxOf(limit, 18))

        if (finalTags.isEmpty()) return@withContext emptyList()
        val semaphore = Semaphore(4)
        val covers = coroutineScope {
            finalTags.map { tag ->
                async {
                    semaphore.withPermit {
                        val now = System.currentTimeMillis()
                        val cached = TagCoverCache.peek(tag, now)
                        val cover = cached ?: resolveTagCover(tag).also {
                            // 空封面不缓存，下次进页面还会重试（限流时偶发）
                            if (it.isNotEmpty()) TagCoverCache.put(tag, it, System.currentTimeMillis())
                        }
                        tag to cover
                    }
                }
            }.awaitAll()
        }.toMap()
        finalTags.map { RecommendedTag(it, covers[it].orEmpty(), 0) }
    }

    /**
     * 标签封面：直接用该标签搜索结果的**第一张作品缩略图**。
     *
     * 不走 pixpedia 的 `image` —— 缺图时它会返回一张「転送 / Redirect」蓝色占位图，
     * URL 看起来完全正常，没法靠地址过滤；首图则一定是真作品。
     */
    private suspend fun resolveTagCover(tag: String): String {
        repeat(2) {
            val cover = runCatching { searchWeb(SearchQuery.tagToken(tag), 1).firstOrNull()?.coverUrl.orEmpty() }
                .getOrDefault("")
            if (cover.isNotEmpty()) return cover
            kotlinx.coroutines.delay(400)
        }
        return ""
    }

    /**
     * 给已有标签列表里缺封面的那几项补图。
     *
     * 首屏 18 个标签并发拉封面，偶发限流会让其中几个是空的；进页面几秒后拿这份名单
     * 低并发补一轮，补到的写进 [TagCoverCache]，下次进页面直接命中。
     */
    suspend fun fillTagCovers(tags: List<RecommendedTag>): List<RecommendedTag> = withContext(Dispatchers.IO) {
        val missing = tags.filter { it.thumbUrl.isEmpty() }
        if (missing.isEmpty()) return@withContext tags
        val semaphore = Semaphore(2)
        val covers = coroutineScope {
            missing.map { tag ->
                async {
                    semaphore.withPermit {
                        val cover = resolveTagCover(tag.tag)
                        if (cover.isNotEmpty()) {
                            TagCoverCache.put(tag.tag, cover, System.currentTimeMillis())
                        }
                        tag.tag to cover
                    }
                }
            }.awaitAll()
        }.toMap()
        tags.map { tag ->
            if (tag.thumbUrl.isEmpty()) tag.copy(thumbUrl = covers[tag.tag].orEmpty()) else tag
        }
    }

    /** 相关推荐：v2/illust/related，无需登录。 */
    suspend fun related(id: Long): List<Illust> = withContext(Dispatchers.IO) {
        val builder = Request.Builder()
            .url(PixivUrls.related(id))
            .header("User-Agent", "PixivAndroidApp/5.0.234 (Android 14; Pixel 8)")
            .header("Accept-Language", "zh-CN")
        AuthManager.accessToken()?.let { builder.header("Authorization", "Bearer $it") }
        client.newCall(builder.build()).execute().use { response ->
            if (!response.isSuccessful) return@withContext emptyList()
            PixivParsers.parseAppRanking(response.body?.string().orEmpty())
        }
    }

    /**
     * 搜索：[sort] 0 = 热门（默认）、1 = 日期递减、2 = 日期递增，可带时间区间。
     * 登录后第 1 页走 popular-preview（非会员可拿收藏最高前 30）；
     * 后续页只有确认会员时才走 popular_desc 全量热度——非会员请求 popular_desc
     * 会被服务端静默退回日期序，混进无关图片，所以非会员直接返回空表示到底。
     * 未登录退回网页接口（order 随之切换）。
     */
    suspend fun search(
        query: String,
        page: Int = 1,
        sort: Int = 0,
        startDate: String? = null,
        endDate: String? = null,
    ): List<Illust> = searchBatch(query, page, sort, startDate, endDate).items

    /**
     * 搜索并带回响应里的 `next_url`。[nextUrl] 非空时直接跟随上一批的游标，
     * 不再按固定 offset 重算（会员热度分页以此为准）。
     */
    internal suspend fun searchBatch(
        query: String,
        page: Int = 1,
        sort: Int = 0,
        startDate: String? = null,
        endDate: String? = null,
        nextUrl: String? = null,
    ): RecommendBatch = withContext(Dispatchers.IO) {
        val token = AuthManager.accessToken()
            ?: return@withContext RecommendBatch(searchWeb(query, page, sort, startDate, endDate), null)
        val url = if (!nextUrl.isNullOrBlank()) {
            nextUrl
        } else {
            // 热度翻页前必须拿到新鲜的会员状态。未知时保守停在 popular-preview，避免把日期序伪装成热度。
            val premium = if (sort == 0 && page == 1) {
                AuthManager.refreshPremiumStatus().getOrNull()
                    ?: AuthManager.isPremium.takeIf { AuthManager.premiumKnown } ?: false
            } else {
                AuthManager.isPremium
            }
            PixivUrls.appSearch(query, page, sort, premium, startDate, endDate)
                ?: return@withContext RecommendBatch(emptyList(), null)
        }
        val builder = Request.Builder()
            .url(url)
            .header("User-Agent", "PixivAndroidApp/5.0.234 (Android 14; Pixel 8)")
            .header("Accept-Language", "zh-CN")
            .header("Authorization", "Bearer $token")
        client.newCall(builder.build()).execute().use { response ->
            if (!response.isSuccessful) {
                if (page > 1) return@withContext RecommendBatch(emptyList(), null)
                error("搜索失败 HTTP ${response.code}")
            }
            PixivParsers.parseAppSearchBatch(response.body?.string().orEmpty())
        }
    }

    /**
     * 搜索 + 本地收藏数过滤。一页里凑不够 target 条就继续往后翻，
     * 最多翻 pageBudget 页，避免选了高门槛直接空白。翻页与筛选规则见 [SearchRules]。
     */
    suspend fun searchFiltered(
        query: String,
        startPage: Int = 1,
        sort: Int = 0,
        minBookmarks: Int = 0,
        minViews: Int = 0,
        startDate: String? = null,
        endDate: String? = null,
        target: Int = 20,
        pageBudget: Int = 6,
        startNextUrl: String? = null,
    ): SearchBatch = withContext(Dispatchers.IO) {
        // 首页 search() 会强制刷新会员状态。后续页复用这一份已确认结果，避免每页重复请求账号详情。
        val out = mutableListOf<Illust>()
        val seen = HashSet<Long>()
        var page = startPage
        var end = false
        var used = 0
        var cursor = startNextUrl
        // 混合输入（关键词 + #标签）：服务端按关键词搜，标签在本机逐条过滤。
        val parsed = SearchQuery.parse(query)
        val requiredTags = if (parsed.isMixed) parsed.tags else emptyList()
        // 会员热度走响应 next_url 链；非会员/日期序仍按页码翻页。每轮现读，首轮刷新后才准。
        var followCursor = false
        val budget = SearchRules.pageBudget(minBookmarks, minViews, pageBudget, requiredTags.isNotEmpty())
        while (used < budget) {
            // 筛选时一次要翻好几页，页间稍作停顿，避免连续请求触发限流。
            if (used > 0) kotlinx.coroutines.delay(120)
            val result = searchBatch(query, page, sort, startDate, endDate, cursor)
            val batch = result.items
            if (batch.isEmpty()) {
                end = true
                break
            }
            SearchRules.appendFiltered(out, seen, batch, minBookmarks, minViews, requiredTags)
            page += 1
            used += 1
            followCursor = AuthManager.isLoggedIn && sort == 0 && AuthManager.isPremium
            if (followCursor) {
                cursor = result.nextUrl
                if (cursor.isNullOrBlank()) end = true
            } else {
                // app-api 30 条一页、网页 36 条一页，不足 20 视为最后一页
                if (SearchRules.isLastPage(batch.size)) end = true
                if (sort == 0 && AuthManager.isLoggedIn) end = true
            }
            if (end || out.size >= target) break
        }
        SearchBatch(items = out, nextPage = page, endReached = end, nextUrl = if (followCursor) cursor else null)
    }

    // ── 网页接口（未登录可用）：需要先拿一次首页 Cookie，否则搜索返回空 ──
    private val webSessions = java.util.concurrent.ConcurrentHashMap<OkHttpClient, WebSession>()

    private class WebSession(base: OkHttpClient) : CookieJar {
        private val jar = mutableListOf<Cookie>()
        val webClient = base.newBuilder().cookieJar(this).build()

        @Synchronized
        override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
            for (cookie in cookies) {
                jar.removeAll { it.name == cookie.name && it.domain == cookie.domain && it.path == cookie.path }
                if (cookie.expiresAt > System.currentTimeMillis()) jar.add(cookie)
            }
        }

        @Synchronized
        override fun loadForRequest(url: HttpUrl): List<Cookie> {
            val now = System.currentTimeMillis()
            jar.removeAll { it.expiresAt <= now }
            return jar.filter { it.matches(url) }
        }

        // 预热和实际请求共用同一模式的 Cookie。失败后允许下次重试。
        private val warmUpLock = Any()
        private var warmed = false

        fun warmUp() = synchronized(warmUpLock) {
            if (warmed) return@synchronized
            try {
                webClient.newCall(
                    Request.Builder().url("https://www.pixiv.net/").header("User-Agent", WEB_UA).build(),
                ).execute().use { warmed = it.isSuccessful }
            } catch (_: java.io.IOException) {
                // 正式请求仍会尝试连接。
            }
        }
    }

    /** 网页接口的 Accept-Language 跟随界面语言，标签译文才会是用户看得懂的那一种。 */
    private fun webLanguage(): String = when {
        I18n.locale.language == "ja" -> "ja-JP"
        I18n.locale.language == "zh" && I18n.locale.country in setOf("TW", "HK", "MO") -> "zh-TW"
        I18n.locale.language == "zh" -> "zh-CN"
        else -> "en-US"
    }

    private fun webGet(url: String, language: String = "zh-CN"): String {
        val session = webSessions.computeIfAbsent(client) { WebSession(it) }
        session.warmUp()
        val webClient = session.webClient
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", WEB_UA)
            .header("Referer", "https://www.pixiv.net/")
            .header("Accept", "application/json")
            .header("Accept-Language", language)
            .build()
        webClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) error("HTTP ${response.code}")
            return response.body?.string().orEmpty()
        }
    }

    /** 网页搜索（未登录可用）：order 只支持 date_d，收藏数筛不了。 */
    suspend fun searchWeb(
        query: String,
        page: Int = 1,
        sort: Int = 1,
        startDate: String? = null,
        endDate: String? = null,
    ): List<Illust> = withContext(Dispatchers.IO) {
        PixivParsers.parseWebSearch(webGet(PixivUrls.webSearch(query, page, sort, startDate, endDate)))
    }

    /** 小说搜索（网页，未登录可用）。 */
    suspend fun searchNovels(query: String, page: Int = 1): List<Novel> = withContext(Dispatchers.IO) {
        NovelParsers.parseSearch(webGet(PixivUrls.novelSearch(query, page)))
    }

    /** 小说详情 + 正文（网页，未登录可用）。 */
    suspend fun novelDetail(id: Long): Novel? = withContext(Dispatchers.IO) {
        runCatching { NovelParsers.parseDetail(webGet(PixivUrls.novelDetail(id))) }.getOrNull()
    }

    /** 作品详情（网页，未登录可用）。 */
    suspend fun illustDetail(id: Long): Illust? = withContext(Dispatchers.IO) {
        runCatching { PixivParsers.parseWebIllust(webGet(PixivUrls.illustDetail(id), webLanguage())) }.getOrNull()
    }

    /** 自己的资料：头像、昵称、简介、作品数。未登录或失败返回 null。 */
    suspend fun myProfile(): MyProfile? = withContext(Dispatchers.IO) {
        val uid = AuthManager.userId
        val token = AuthManager.accessToken() ?: return@withContext null
        if (uid == 0L) return@withContext null
        val request = Request.Builder()
            .url("https://app-api.pixiv.net/v2/user/detail?user_id=$uid&filter=for_android")
            .header("User-Agent", "PixivAndroidApp/5.0.234 (Android 14; Pixel 8)")
            .header("Accept-Language", "zh-CN")
            .header("Authorization", "Bearer $token")
            .build()
        val info = runCatching {
            AppHttp.client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@use null
                val root = AppJson.gson.fromJson(response.body?.string().orEmpty(), JsonObject::class.java)
                val body = root.get("body")?.takeIf { it.isJsonObject }?.asJsonObject ?: root
                val user = body.getAsJsonObject("user") ?: return@use null
                val profile = body.getAsJsonObject("profile")
                MyProfile(
                    userId = uid,
                    name = user.get("name")?.takeIf { !it.isJsonNull }?.asString ?: AuthManager.userName,
                    avatarUrl = user.getAsJsonObject("profile_image_urls")
                        ?.let { it.get("medium")?.takeIf { v -> v.isJsonPrimitive } ?: it.get("px_170x170") }
                        ?.takeIf { it.isJsonPrimitive }?.asString.orEmpty(),
                    comment = user.get("comment")?.takeIf { !it.isJsonNull }?.asString.orEmpty(),
                    totalIllusts = profile?.get("total_illusts")?.takeIf { !it.isJsonNull }?.asInt ?: 0,
                    followingCount = profile?.get("total_follow_users")?.takeIf { it.isJsonPrimitive }
                        ?.asString?.toIntOrNull()?.takeIf { it >= 0 },
                )
            }
        }.getOrNull() ?: MyProfile(uid, AuthManager.userName, "", "", 0)

        // 头像兜底：v2 → v1 → 网页 ajax（匿名也能用）→ 登录时存的那张
        val resolved = info.avatarUrl
            .ifBlank { fetchAvatarV1(uid) }
            .ifBlank { userAvatar(uid) }
            .ifBlank { AuthManager.userAvatar }
        AuthManager.rememberAvatar(uid, resolved)
        info.copy(avatarUrl = resolved)
    }

    /** v1 用户详情里的头像（部分账号只有这个接口给 profile_image_urls）。 */
    private suspend fun fetchAvatarV1(uid: Long): String = withContext(Dispatchers.IO) {
        val token = AuthManager.accessToken() ?: return@withContext ""
        runCatching {
            val request = Request.Builder()
                .url("https://app-api.pixiv.net/v1/user/detail?user_id=$uid&filter=for_android")
                .header("User-Agent", "PixivAndroidApp/5.0.234 (Android 14; Pixel 8)")
                .header("Authorization", "Bearer $token")
                .build()
            AppHttp.client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@use ""
                val root = AppJson.gson.fromJson(response.body?.string().orEmpty(), JsonObject::class.java)
                (root.get("body")?.takeIf { it.isJsonObject }?.asJsonObject ?: root).getAsJsonObject("user")
                    ?.getAsJsonObject("profile_image_urls")
                    ?.let { it.get("medium")?.takeIf { v -> v.isJsonPrimitive } ?: it.get("px_170x170") }
                    ?.takeIf { it.isJsonPrimitive }?.asString.orEmpty()
            }
        }.getOrDefault("")
    }

    /** 标签信息（pixpedia 简介 + 官方封面）；取不到返回 null。 */
    suspend fun tagInfo(tag: String): TagInfo? = withContext(Dispatchers.IO) {
        val info = runCatching { PixivParsers.parseTagInfo(webGet(PixivUrls.tagInfo(tag), webLanguage()), tag) }.getOrNull()
            ?: return@withContext null
        // 标签词条接口不带作品总数：顺手取一次网页搜索首屏的 total，缺图时也拿首图兜底。
        val web = runCatching { webGet(PixivUrls.webSearch(SearchQuery.tagToken(tag), 1), webLanguage()) }.getOrNull()
        val total = web?.let { PixivParsers.parseWebSearchTotal(it) } ?: 0
        var result = info.copy(workCount = total)
        if (!isRealCover(result.coverUrl)) {
            // pixpedia 缺图时给「転送/Redirect」占位图（URL 看不出异常）：
            // 退到该标签搜索结果首图，一定是真作品
            val fallback = web?.let { PixivParsers.parseWebSearch(it).firstOrNull()?.coverUrl.orEmpty() }.orEmpty()
            result = result.copy(coverUrl = fallback)
        }
        result
    }

    /**
     * 封面是不是真作品图：pixpedia 的 Redirect 占位图固定 256×256、十几 KB；
     * 真实作品缩略图长边 ≥540。拉前 64KB 解 JPEG 头即可判断，不用整图下载。
     */
    private fun isRealCover(url: String): Boolean {
        if (url.isEmpty()) return false
        return runCatching {
            val request = Request.Builder()
                .url(url)
                .header("User-Agent", WEB_UA)
                .header("Referer", "https://www.pixiv.net/")
                .header("Range", "bytes=0-65535")
                .build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@runCatching false
                val bytes = response.body?.bytes() ?: return@runCatching false
                val (w, h) = jpegSize(bytes) ?: return@runCatching true // 解不出就不误杀
                maxOf(w, h) > 300
            }
        }.getOrDefault(true) // 探测失败按真图处理，交给 Coil 正常加载
    }

    /** 从 JPEG 字节里解宽高（SOF0/SOF2 段）；解不出返回 null。 */
    private fun jpegSize(bytes: ByteArray): Pair<Int, Int>? {
        if (bytes.size < 4 || bytes[0] != 0xFF.toByte() || bytes[1] != 0xD8.toByte()) return null
        var i = 2
        while (i + 9 < bytes.size) {
            if (bytes[i] != 0xFF.toByte()) return null
            val marker = bytes[i + 1].toInt() and 0xFF
            if (marker == 0xC0 || marker == 0xC2) {
                val h = ((bytes[i + 5].toInt() and 0xFF) shl 8) or (bytes[i + 6].toInt() and 0xFF)
                val w = ((bytes[i + 7].toInt() and 0xFF) shl 8) or (bytes[i + 8].toInt() and 0xFF)
                return w to h
            }
            val len = ((bytes[i + 2].toInt() and 0xFF) shl 8) or (bytes[i + 3].toInt() and 0xFF)
            i += 2 + len
        }
        return null
    }

    /**
     * 作者的其他作品（网页，未登录可用）。
     * 两步：先拿该作者全部作品 id，再按 id 批量水合；[excludeId] 用于排除当前这篇。
     *
     * 登录后优先走 app-api：网页作品列表不带宽高 / 浏览 / 收藏数，点进详情页会先按占位比例
     * 画一遍，等详情回来再跳一次；app-api 的条目字段齐全，进页就是最终样子。
     */
    suspend fun userWorks(userId: Long, excludeId: Long = 0L, limit: Int = 12): List<Illust> =
        withContext(Dispatchers.IO) {
            val app = runCatching { appUserIllusts(userId) }.getOrDefault(emptyList())
                .filter { it.id != excludeId }
                .sortedByDescending { it.id }
                .take(limit)
            if (app.isNotEmpty()) return@withContext app
            val ids = runCatching {
                val root = AppJson.gson.fromJson(webGet(PixivUrls.userWorkIds(userId)), JsonObject::class.java)
                root.getAsJsonObject("body")
                    ?.getAsJsonObject("illusts")
                    ?.keySet()
                    ?.mapNotNull { it.toLongOrNull() }
                    ?.filter { it != excludeId }
                    ?.sortedDescending()
                    ?.take(limit)
                    .orEmpty()
            }.getOrDefault(emptyList())
            if (ids.isEmpty()) return@withContext emptyList()
            val query = ids.joinToString("&") { "ids%5B%5D=$it" }
            runCatching { PixivParsers.parseUserWorks(webGet(PixivUrls.userWorks(userId, query)), limit) }
                .getOrDefault(emptyList())
                .map { if (it.userId == 0L) it.copy(userId = userId) else it }
        }

    /** 只向固定的 pixiv 接口发送当前账号的令牌，翻页时仅取返回地址里的数字偏移量。 */
    internal suspend fun following(owner: Long, visibility: FollowVisibility, offset: Int): FollowingPage =
        withContext(Dispatchers.IO) {
            check(owner > 0 && owner == AuthManager.userId && AuthManager.isLoggedIn)
            val token = AuthManager.accessToken() ?: error("HTTP 401")
            check(owner == AuthManager.userId)
            val request = Request.Builder()
                .url(PixivUrls.following(owner, visibility, offset))
                .header("User-Agent", "PixivAndroidApp/5.0.234 (Android 14; Pixel 8)")
                .header("Accept-Language", "zh-CN")
                .header("Authorization", "Bearer $token")
                .build()
            val http = client.newBuilder().followRedirects(false).build()
            http.newCall(request).execute().use { response ->
                if (!response.isSuccessful) error("HTTP ${response.code}")
                val result = FollowingPage.parse(response.body?.string().orEmpty(), owner, visibility, offset)
                check(owner == AuthManager.userId && AuthManager.isLoggedIn)
                result
            }
        }

    /** 用户搜索：网页没有该接口，只能走 app-api（需登录）。 */
    suspend fun searchUsers(query: String): List<PixivUser> = withContext(Dispatchers.IO) {
        val token = AuthManager.accessToken() ?: return@withContext emptyList()
        val request = Request.Builder()
            .url(PixivUrls.searchUsers(query))
            .header("User-Agent", "PixivAndroidApp/5.0.234 (Android 14; Pixel 8)")
            .header("Authorization", "Bearer $token")
            .header("Accept-Language", "zh-CN")
            .build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) error("用户搜索失败 HTTP ${response.code}")
            PixivParsers.parseUserPreviews(response.body?.string().orEmpty())
        }
    }

    /** 画师主页资料（网页，未登录可用）。 */
    suspend fun userProfile(userId: Long): UserProfile? = withContext(Dispatchers.IO) {
        runCatching { PixivParsers.parseUserProfile(webGet(PixivUrls.userInfo(userId))) }.getOrNull()
    }

    /** 画师的作品列表（app-api，需登录；未登录返回空）。 */
    suspend fun userIllusts(userId: Long): List<Illust> = withContext(Dispatchers.IO) {
        val token = AuthManager.accessToken() ?: return@withContext emptyList()
        runCatching {
            val request = Request.Builder()
                .url("https://app-api.pixiv.net/v1/user/illusts?user_id=$userId&filter=for_android&type=illust")
                .header("User-Agent", UA)
                .header("Authorization", "Bearer $token")
                .build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@runCatching emptyList()
                PixivParsers.parseAppRanking(response.body?.string().orEmpty())
            }
        }.getOrDefault(emptyList())
    }

    /** 画师的全部作品（插画 / 漫画 / 动图，app-api，需登录）：给「其他作品」用，条目带宽高和计数。 */
    private suspend fun appUserIllusts(userId: Long): List<Illust> {
        val token = AuthManager.accessToken() ?: return emptyList()
        val request = Request.Builder()
            .url("https://app-api.pixiv.net/v1/user/illusts?user_id=$userId&filter=for_android")
            .header("User-Agent", UA)
            .header("Authorization", "Bearer $token")
            .build()
        return client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return emptyList()
            PixivParsers.parseAppRanking(response.body?.string().orEmpty())
        }
    }

    /** pixiv.me/{用户名} 会 302 到 /users/{id}，跟着跳转把 UID 读出来。 */
    suspend fun resolvePixivMe(name: String): Long? = withContext(Dispatchers.IO) {
        if (name.isBlank()) return@withContext null
        runCatching {
            val request = Request.Builder()
                .url("https://pixiv.me/$name")
                .header("User-Agent", UA)
                .build()
            AppHttp.client.newCall(request).execute().use { response ->
                val finalUrl = response.request.url.toString()
                Regex("""/users/(\d+)""").find(finalUrl)
                    ?.groupValues?.getOrNull(1)?.toLongOrNull()
            }
        }.getOrNull()
    }

    /** 单独取画师头像（网页 ajax/user，未登录也能用）。 */
    suspend fun userAvatar(userId: Long): String = withContext(Dispatchers.IO) {
        if (userId <= 0L) return@withContext ""
        runCatching {
            PixivParsers.parseUserAvatar(webGet(PixivUrls.userInfo(userId)))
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
                val cover = runCatching { searchWeb(SearchQuery.tagToken(tag), 1).firstOrNull() }.getOrNull()
                RecommendedTag(
                    tag = tag,
                    thumbUrl = cover?.thumbUrl.orEmpty(),
                    bookmarkCount = cover?.bookmarkCount ?: 0,
                )
            }
        }.awaitAll()
    }

    /** 补齐标签墙用的固定热门标签（按 pixiv 长期热度挑的，不含 R-18）。 */
    private val TagSeeds = listOf(
        "初音ミク", "オリジナル", "ブルーアーカイブ", "原神", "Fate/GrandOrder",
        "女の子", "風景", "東方Project", "ウマ娘", "ポケモン",
        "五等分の花嫁", "アイドルマスター", "アークナイツ", "イラスト", "漫画",
        "創作", "百合", "少女",
    )

    companion object {
        /** 网页接口 UA：口径收在 [UserAgents]，这里留别名给既有调用点。 */
        const val WEB_UA = UserAgents.DESKTOP

        /** App 接口与图片下载沿用同一份桌面 UA。 */
        const val UA = UserAgents.DESKTOP
    }
}
