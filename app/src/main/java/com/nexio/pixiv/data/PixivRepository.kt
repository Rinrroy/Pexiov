package com.nexio.pixiv.data

import ceui.pixiv.nana7mi.session.BorrowTelemetryFlow
import ceui.pixiv.nana7mi.session.BorrowedSession
import ceui.pixiv.nana7mi.session.BorrowedSessionState
import ceui.pixiv.nana7mi.session.FallbackReason
import ceui.pixiv.nana7mi.session.PaginationEndReason
import ceui.pixiv.nana7mi.session.PixShaftAccountPayload
import ceui.pixiv.nana7mi.session.PixivSearchSorts
import ceui.pixiv.nana7mi.session.SearchCacheKind
import ceui.pixiv.nana7mi.session.SearchCacheProtocol
import ceui.pixiv.nana7mi.session.executeFirstPage
import ceui.pixiv.nana7mi.session.executeNextPage
import ceui.pixiv.nana7mi.session.firstPageHooks
import ceui.pixiv.nana7mi.session.nextPageHooks
import com.google.gson.JsonObject
import com.nexio.pixiv.R
import com.nexio.pixiv.data.I18n.t
import java.io.IOException
import java.time.LocalDate
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.Callback
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response

private val userPathRegex = Regex("""/users/(\d+)""")

/** IO 线程同步读取响应，取消时连同正在读取的响应体一起关闭。 */
internal suspend fun <T> Call.executeCancellable(read: (Response) -> T): T = suspendCancellableCoroutine { cont ->
    cont.invokeOnCancellation { cancel() }
    cont.resumeWith(runCatching { execute().use(read) })
}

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

    /** app-api 请求的公共头（UA / 语言 / 可选令牌），避免每个接口重复拼装。 */
    private fun appRequest(
        url: String,
        token: String? = null,
        language: String? = "zh-CN",
    ): Request.Builder = Request.Builder()
        .url(url)
        .header("User-Agent", APP_UA)
        .apply {
            if (token != null) header("Authorization", "Bearer $token")
            if (language != null) header("Accept-Language", language)
        }

    suspend fun ranking(mode: RankingMode, page: Int = 1, date: String? = null): List<Illust> =
        rankingPage(mode, page, date).items

    /** 网页排行整页：同时返回作品与 pixiv 的期号元数据，最新一期日期以接口为准。 */
    suspend fun rankingPage(
        mode: RankingMode,
        page: Int = 1,
        date: String? = null,
        manga: Boolean = false,
    ): RankingPage = withContext(Dispatchers.IO) {
        val request = Request.Builder()
            .url(PixivUrls.ranking(mode, page, date, manga))
            .header("User-Agent", UA)
            .header("Referer", "https://www.pixiv.net/")
            .header("Accept-Language", "ja,en;q=0.8")
            .apply { PixivWeb.cookie()?.let { header("Cookie", it) } }
            .build()

        client.newCall(request).executeCancellable { response ->
            if (!response.isSuccessful) error("HTTP ${response.code}")
            val body = response.body?.string().orEmpty()
            PixivParsers.parseRankingWebPage(body)
        }
    }

    /** R18 排行需要登录态：走 App API。date 为 YYYYMMDD，可翻历史。 */
    suspend fun rankingR18(mode: RankingMode, page: Int = 1, date: String? = null): List<Illust> =
        rankingR18Page(mode, page, date).items

    /** R-18 插画榜一页（含 `next_url` 游标；实际条数不固定，不能按条数判断有没有下一页）。 */
    suspend fun rankingR18Page(mode: RankingMode, page: Int = 1, date: String? = null): RankingPage =
        withContext(Dispatchers.IO) {
            val token = AuthManager.accessToken() ?: error(t(R.string.sign_r_18_rankings))
            fetchR18Ranking(token, PixivUrls.r18Ranking(mode, page, date))
        }

    /** 按上一页的 `next_url` 续页；只接受 app-api 排行端点，非法游标按没有更多处理。 */
    suspend fun rankingR18NextPage(nextUrl: String): RankingPage = withContext(Dispatchers.IO) {
        val token = AuthManager.accessToken() ?: error(t(R.string.sign_r_18_rankings))
        val url = checkNotNull(PixivUrls.r18RankingNextUrl(nextUrl)) { "Invalid ranking next_url" }
        fetchR18Ranking(token, url)
    }

    private fun fetchR18Ranking(token: String, url: String): RankingPage {
        val request = appRequest(url, token).build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) error(t(R.string.http_check_r_18_display, response.code))
            val batch = PixivParsers.requireIllustPage(response.body?.string().orEmpty())
            return RankingPage(items = batch.items, nextUrl = PixivUrls.r18RankingNextUrl(batch.nextUrl))
        }
    }

    /**
     * 小说排行榜一页：普通榜走网页 `novel/ranking.php`（匿名可用，50 条/页，带期号元数据）；
     * R-18 榜走 app-api `v1/novel/ranking`（需登录，30 条/页，按 offset 翻页，名次从这里补）。
     */
    suspend fun novelRankingPage(
        mode: NovelRankingMode,
        page: Int = 1,
        date: String? = null,
    ): NovelRankingPage = withContext(Dispatchers.IO) {
        if (mode.r18) {
            val token = AuthManager.accessToken() ?: error(t(R.string.sign_r_18_rankings))
            val request = appRequest(PixivUrls.novelRankingApp(mode, page, date), token).build()
            client.newCall(request).executeCancellable { response ->
                if (!response.isSuccessful) error(t(R.string.http_check_r_18_display, response.code))
                val batch = NovelParsers.requireNovelPage(response.body?.string().orEmpty())
                val base = (page - 1) * 30
                val items = batch.items.mapIndexed { index, novel -> novel.copy(rank = base + index + 1) }
                NovelRankingPage(
                    items = items,
                    date = date,
                    hasNextPage = batch.nextUrl != null,
                )
            }
        } else {
            val request = Request.Builder()
                .url(PixivUrls.novelRanking(mode, page, date))
                .header("User-Agent", UA)
                .header("Referer", "https://www.pixiv.net/")
                .header("Accept", "text/html,application/xhtml+xml")
                .header("Accept-Language", "ja,en;q=0.8")
                .apply { PixivWeb.cookie()?.let { header("Cookie", it) } }
                .build()
            client.newCall(request).executeCancellable { response ->
                if (!response.isSuccessful) error("HTTP ${response.code}")
                NovelParsers.parseRankingWeb(response.body?.string().orEmpty())
            }
        }
    }

    /** 是否已关注该画师；未登录或失败返回 null。 */
    suspend fun isFollowing(userId: Long): Boolean? = withContext(Dispatchers.IO) {
        if (userId <= 0) return@withContext null
        val token = AuthManager.accessToken() ?: return@withContext null
        runCatching {
            val request = appRequest(
                "https://app-api.pixiv.net/v1/user/follow/detail?user_id=$userId",
                token,
                language = null,
            ).build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@runCatching null
                PixivParsers.parseFollowDetail(response.body?.string().orEmpty())
            }
        }.getOrNull()
    }

    /** 关注 / 取关画师（需要登录）。 */
    suspend fun setFollowing(userId: Long, follow: Boolean): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val token = AuthManager.accessToken() ?: error(t(R.string.not_signed_in))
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
            val request = appRequest(url, token, language = null)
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
    suspend fun recommended(nextUrl: String? = null): RecommendBatch =
        illustPage(PixivUrls.recommended(nextUrl))

    private suspend fun appPage(url: String): String {
        val token = AuthManager.accessToken() ?: error("HTTP 401")
        return executeAppGet(url, "Bearer $token")
    }

    private suspend fun illustPage(url: String): RecommendBatch = withContext(Dispatchers.IO) {
        PixivParsers.requireIllustPage(appPage(url))
    }

    private suspend fun novelPage(url: String): NovelBatch = withContext(Dispatchers.IO) {
        NovelParsers.requireNovelPage(appPage(url))
    }

    /** 可选的补充数据：请求失败时由调用方回退。 */
    private suspend fun appGet(url: String): String? = try {
        appPage(url)
    } catch (cancel: CancellationException) {
        throw cancel
    } catch (_: Exception) {
        null
    }

    /** 推荐页 · 漫画（按账号口味，需登录）。 */
    suspend fun recommendedManga(nextUrl: String? = null): RecommendBatch =
        illustPage(PixivUrls.recommendedManga(nextUrl))

    /** 推荐页 · 小说（按账号口味，需登录）。 */
    suspend fun recommendedNovels(nextUrl: String? = null): NovelBatch =
        novelPage(PixivUrls.recommendedNovels(nextUrl))

    /** 推荐用户（按账号口味，需登录）：搜索页「用户」与动态页「好P友」共用。 */
    suspend fun recommendedUsers(nextUrl: String? = null): UserBatch {
        val body = appGet(PixivUrls.recommendedUsers(nextUrl)) ?: return UserBatch(emptyList(), null)
        return withContext(Dispatchers.Default) {
            runCatching { PixivParsers.parseRecommendedUsers(body) }.getOrDefault(UserBatch(emptyList(), null))
        }
    }

    /** 好P友（MyPixiv 互关好友）的新作 · 插画漫画（需登录，游标 next_url）。 */
    suspend fun mypixivIllusts(nextUrl: String? = null): RecommendBatch =
        illustPage(PixivUrls.mypixivIllusts(nextUrl))

    /** 好P友的新小说（需登录，游标 next_url）。 */
    suspend fun mypixivNovels(nextUrl: String? = null): NovelBatch =
        novelPage(PixivUrls.mypixivNovels(nextUrl))

    /** 关注者的新小说（需登录，游标 next_url；与插画关注者同源账号）。 */
    suspend fun followNovels(nextUrl: String? = null): NovelBatch =
        novelPage(PixivUrls.followNovels(nextUrl))

    /** 最新插画 / 漫画：`contentType` 取 illust 或 manga；`maxId` 为上一批最后一条的 id。 */
    suspend fun newIllusts(contentType: String, maxId: Long? = null): RecommendBatch =
        illustPage(PixivUrls.newIllusts(contentType, maxId))

    /** 最新小说：`maxId` 为上一批最后一条的 id。 */
    suspend fun newNovels(maxId: Long? = null): NovelBatch =
        novelPage(PixivUrls.newNovels(maxId))

    /**
     * 热门标签 + 封面。
     *
     * 标签名取 `trending-tags/{illust|novel}`，封面一律取该标签**热门排序第一**且通过
     * R-18 / R-18G 过滤的作品缩略图（见 [resolveTagCover]）：
     * - trending 接口自带的官方预览图没有分级字段，关着 R-18 时过滤不了，所以不用；
     * - 全程并发 4 路 + 结果缓存 10 分钟（缓存键带 R-18 开关状态），反复进搜索页不再重拉。
     */
    suspend fun recommendedTags(
        limit: Int = 60,
        novel: Boolean = false,
    ): List<RecommendedTag> = withContext(Dispatchers.IO) {
        val token = AuthManager.accessToken() ?: return@withContext fallbackTags(limit, novel)
        val request = appRequest(PixivUrls.trendingTags(if (novel) "novel" else "illust"), token).build()
        // 官方预览图不带分级（x_restrict 缺失），关着 R-18 时没法过滤，所以只取它的标签顺序，
        // 封面一律走下面的「热门第一 + R-18 过滤」。
        val trendingTags = runCatching {
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) emptyList()
                else PixivParsers.parseTrendingTagPreviews(response.body?.string().orEmpty())
            }
        }.getOrDefault(emptyList())

        // trending 接口只给 8 个左右；不足 18 个就用固定热门标签补齐，保证一次铺满一屏，
        // 用户不用再点「显示更多」。
        val merged = LinkedHashSet<String>()
        merged.addAll(trendingTags.map { it.tag })
        merged.addAll(if (novel) TagSeedsNovel else TagSeeds)
        val finalTags = merged.take(maxOf(limit, 18))

        if (finalTags.isEmpty()) return@withContext emptyList()
        val semaphore = Semaphore(4)
        val covers = coroutineScope {
            finalTags.map { tag ->
                async {
                    semaphore.withPermit {
                        val now = System.currentTimeMillis()
                        val key = coverKey(tag, novel)
                        val cached = TagCoverCache.peek(key, now)
                        val cover = cached ?: resolveTagCover(tag, novel).also {
                            // 空封面不缓存，下次进页面还会重试（限流时偶发）
                            if (it.isNotEmpty()) TagCoverCache.put(key, it, System.currentTimeMillis())
                        }
                        tag to cover
                    }
                }
            }.awaitAll()
        }.toMap()
        finalTags.map { RecommendedTag(it, covers[it].orEmpty(), 0) }
    }

    /**
     * 标签封面：取该标签**热门排序第一**（且通过 R-18 / R-18G 过滤）的作品缩略图（不是按最新第一张）。
     *
     * 不走 pixpedia 的 `image` —— 缺图时它会返回一张「転送 / Redirect」蓝色占位图，
     * URL 看起来完全正常，没法靠地址过滤；热门第一则一定是真作品、也更有代表性。
     * 登录态才有热度接口：未登录时插画只能退回按最新，小说退回网页搜索首条。
     */
    private suspend fun resolveTagCover(tag: String, novel: Boolean = false): String {
        repeat(2) {
            val cover = runCatching {
                if (novel) novelPopularCover(tag) else illustPopularCover(tag)
            }.getOrDefault("")
            if (cover.isNotEmpty()) return cover
            kotlinx.coroutines.delay(400)
        }
        return ""
    }

    /** 插画标签：登录直接走 popular-preview 拿前 30 条选封面（不触发 /v1/user/detail 会员刷新，避免并发限流）；没登录退回按最新。 */
    private suspend fun illustPopularCover(tag: String): String {
        val token = AuthManager.accessToken()
        if (!token.isNullOrBlank()) {
            val popular = runCatching {
                fetchAppSearchBatch(PixivUrls.popularPreview(SearchQuery.tagToken(tag)), "Bearer $token")
                    .items
                    .firstOrNull { ContentFilter.ratingAllowed(ContentFilter.ratingOf(it)) }
                    ?.coverUrl.orEmpty()
            }.getOrDefault("")
            if (popular.isNotEmpty()) return popular
        }
        return searchWeb(SearchQuery.tagToken(tag), 1)
            .firstOrNull { ContentFilter.ratingAllowed(ContentFilter.ratingOf(it)) }?.coverUrl.orEmpty()
    }

    /** 小说标签：登录走 app-api 热度预览；拿不到再退回网页搜索首条。 */
    private suspend fun novelPopularCover(tag: String): String {
        val popular = appGet(PixivUrls.popularPreviewNovel(SearchQuery.tagToken(tag)))
            ?.let { body ->
                runCatching {
                    NovelParsers.parseAppNovels(body).items
                        .firstOrNull { ContentFilter.ratingAllowed(ContentFilter.ratingOf(it)) }?.coverUrl.orEmpty()
                }.getOrNull()
            }
            .orEmpty()
        if (popular.isNotEmpty()) return popular
        return searchNovels(SearchQuery.tagToken(tag), 1)
            .firstOrNull { ContentFilter.ratingAllowed(ContentFilter.ratingOf(it)) }?.coverUrl.orEmpty()
    }

    /** 插画与小说的同名标签封面各存各的；R-18 开关与「R-18 限制」口径不同选出来的封面也不同，缓存键跟着分。 */
    private fun coverKey(tag: String, novel: Boolean): String {
        val base = if (novel) "novel:$tag" else tag
        val mode = "${if (AppSettings.r18Enabled) 1 else 0}${if (AppSettings.r18gEnabled) 1 else 0}s${AppSettings.r18Scope}"
        return "$base|r$mode"
    }

    /**
     * 给已有标签列表里缺封面的那几项补图。
     *
     * 首屏 18 个标签并发拉封面，偶发限流会让其中几个是空的；进页面几秒后拿这份名单
     * 低并发补一轮，补到的写进 [TagCoverCache]，下次进页面直接命中。
     */
    suspend fun fillTagCovers(
        tags: List<RecommendedTag>,
        novel: Boolean = false,
    ): List<RecommendedTag> = withContext(Dispatchers.IO) {
        val missing = tags.filter { it.thumbUrl.isEmpty() }
        if (missing.isEmpty()) return@withContext tags
        val semaphore = Semaphore(2)
        val covers = coroutineScope {
            missing.map { tag ->
                async {
                    semaphore.withPermit {
                        val cover = resolveTagCover(tag.tag, novel)
                        if (cover.isNotEmpty()) {
                            TagCoverCache.put(coverKey(tag.tag, novel), cover, System.currentTimeMillis())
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

    /** 相关推荐：v2/illust/related，无需登录；保留 next_url 供详情页继续加载。 */
    suspend fun relatedBatch(id: Long, nextUrl: String? = null): RecommendBatch = withContext(Dispatchers.IO) {
        val request = appRequest(PixivUrls.related(id, nextUrl), AuthManager.accessToken()).build()
        client.newCall(request).execute().use { response ->
            // 非 2xx（限流 429 / 服务端抽风）抛出去：详情页据此露出「重试」，别当成这作品没有相关推荐
            if (!response.isSuccessful) error("HTTP ${response.code}")
            val body = response.body?.string().orEmpty()
            if (body.isBlank()) error("empty body")
            PixivParsers.parseAppSearchBatch(body)
        }
    }

    /** 相关推荐首屏旧口径，保留给不需要翻页的调用方。 */
    suspend fun related(id: Long): List<Illust> = relatedBatch(id).items

    /**
     * 小说相关推荐：用当前作品的最多 3 个标签各取一批同标签候选
     * （登录走 app-api 热门预览；未登录或热门预览拿不到时退回网页标签搜索），
     * 再交给 [NovelRelated.pick] 按共同标签数 + 收藏数挑出相关作品。
     */
    suspend fun relatedNovels(novel: Novel, limit: Int = 8): List<Novel> = withContext(Dispatchers.IO) {
        val tags = NovelRelated.seedTags(novel.tags)
        if (tags.isEmpty()) return@withContext emptyList()
        val queries = tags.map { SearchQuery.tagToken(it) }
        val token = AuthManager.accessToken()
        val appItems = if (token != null) {
            relatedFromQueries(queries) { query ->
                fetchNovelPreviewBatch(query, null, null, "Bearer $token").items
            }
        } else {
            emptyList()
        }
        val candidates = appItems.ifEmpty {
            relatedFromQueries(queries) { query ->
                webNovelItems(query, page = 1, sort = 1, startDate = null, endDate = null)
            }
        }
        NovelRelated.pick(novel, candidates, limit)
    }

    /** 相关推荐的多个标签查询并发取回；单个标签失败（不含取消）只当空结果。 */
    private suspend fun relatedFromQueries(
        queries: List<String>,
        fetch: suspend (String) -> List<Novel>,
    ): List<Novel> = coroutineScope {
        queries.map { query ->
            async {
                try {
                    fetch(query)
                } catch (cancel: CancellationException) {
                    throw cancel
                } catch (_: Exception) {
                    emptyList()
                }
            }
        }.awaitAll().flatten()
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
     * 可响应协程取消的 app-api GET：取消时立即中止底层 OkHttp Call（避免占死借号库进程级串行租约）；
     * 非 2xx 一律抛 [PixivAppHttpException]（含错误体），供借号库识别 Pixiv HTTP 400 OAuth 过期并自动刷新重放一次。
     */
    private suspend fun executeAppGet(url: String, authorizationHeader: String): String =
        suspendCancellableCoroutine { cont ->
            val request = appRequest(url, token = null)
                .header("Authorization", authorizationHeader)
                .build()
            val call = client.newCall(request)
            cont.invokeOnCancellation { call.cancel() }
            call.enqueue(
                object : Callback {
                    override fun onFailure(call: Call, e: IOException) {
                        if (cont.isActive) cont.resumeWithException(e)
                    }

                    override fun onResponse(call: Call, response: Response) {
                        response.use { resp ->
                            val body = try {
                                resp.body?.string().orEmpty()
                            } catch (io: IOException) {
                                if (cont.isActive) cont.resumeWithException(io)
                                return
                            }
                            if (!resp.isSuccessful) {
                                if (cont.isActive) {
                                    cont.resumeWithException(PixivAppHttpException(resp.code, body))
                                }
                                return
                            }
                            if (cont.isActive) cont.resume(body)
                        }
                    }
                },
            )
        }

    /** 带鉴权的 app-api 插画搜索请求：支持取消与 OAuth 过期识别。 */
    private suspend fun fetchAppSearchBatch(url: String, authorizationHeader: String): RecommendBatch =
        PixivParsers.parseAppSearchBatch(executeAppGet(url, authorizationHeader))

    /**
     * 借号失败（额度用完 / 没抢到号 / 账号续期失败）时的降级：
     * 用自己的 token 请求 popular-preview（保留时间区间）；未登录才退回网页搜索。
     */
    private suspend fun borrowFallbackBatch(
        query: String,
        startDate: String?,
        endDate: String?,
        searchTarget: SearchTarget = SearchTarget.KEYWORD,
    ): RecommendBatch {
        val token = AuthManager.accessToken()
        if (token.isNullOrBlank()) {
            return RecommendBatch(
                searchWeb(query, 1, sort = 1, startDate = startDate, endDate = endDate, searchTarget = searchTarget),
                null,
            )
        }
        return fetchAppSearchBatch(PixivUrls.popularPreview(query, startDate, endDate, searchTarget), "Bearer $token")
    }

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
        minBookmarks: Int = 0,
        confirmedPremium: Boolean? = null,
        searchTarget: SearchTarget = SearchTarget.KEYWORD,
    ): RecommendBatch = withContext(Dispatchers.IO) {
        val token = AuthManager.accessToken()
            ?: return@withContext RecommendBatch(searchWeb(query, page, sort, startDate, endDate, searchTarget), null)
        val url = if (!nextUrl.isNullOrBlank()) {
            nextUrl
        } else {
            // 热度翻页前必须拿到新鲜的会员状态。未知时保守停在 popular-preview，避免把日期序伪装成热度。
            val premium = confirmedPremium ?: if (sort == 0 && page == 1) {
                AuthManager.refreshPremiumStatus().getOrNull()
                    ?: AuthManager.isPremium.takeIf { AuthManager.premiumKnown } ?: false
            } else {
                AuthManager.isPremium
            }
            PixivUrls.appSearch(query, page, sort, premium, startDate, endDate, minBookmarks, searchTarget)
                ?: return@withContext RecommendBatch(emptyList(), null)
        }
        fetchAppSearchBatch(url, "Bearer $token")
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
        /** 本次搜索的借号会话：只有 SearchScreen 主动发起的插画热度搜索才传，标签封面等后台抓取保持 null。 */
        borrowSession: BorrowedSession<PixShaftAccountPayload>? = null,
        /** 本次搜索的借号遥测流：随 borrowSession 在首屏与翻页间复用，null 时不上报。 */
        borrowTelemetry: BorrowTelemetryFlow? = null,
        /** 借号失败降级时回调（额度用完等），UI 用于给一句轻提示；不影响搜索结果。 */
        onBorrowFallback: ((FallbackReason) -> Unit)? = null,
        /** 借号翻页途中会话失效（续期失败 / 缓存游标延迟借号被拒）收尾时回调，供 UI 更新尾部提示。 */
        onBorrowPaginationEnded: ((PaginationEndReason) -> Unit)? = null,
        /** 主动刷新当前结果时跳过共享搜索缓存，直接发起实时请求。 */
        bypassCache: Boolean = false,
        /** 普通关键词的检索范围（`#标签` 始终按标签完全一致）；默认读全局 [AppSettings.searchTarget]。 */
        searchTarget: SearchTarget = SearchTarget.fromId(AppSettings.searchTarget),
    ): SearchBatch = withContext(Dispatchers.IO) {
        // 同一轮搜索（含筛选自动翻页）复用同一份缓存有效期分档：
        // 全部时间 / 较早日期区间最长 7 天；近一周 / 近期区间自动收紧到 2 小时 / 30 分钟
        val cacheMaxAgeMs = SearchCacheProtocol.maxAgeMsFor(
            sortType = PixivSearchSorts.POPULAR_DESC,
            startDate = startDate,
            endDate = endDate,
            today = LocalDate.now(),
        )
        // 快照本轮 requesterUid 与会员状态，避免在途切号/登出或每页重复请求 /v1/user/detail。
        val requesterUid = AuthManager.userId
        val loggedIn = AuthManager.isLoggedIn && requesterUid > 0L
        val isFirstPage = startPage == 1 && startNextUrl == null
        val ownPremium = if (loggedIn && sort == 0 && isFirstPage) {
            AuthManager.refreshPremiumStatus().getOrNull()
                ?: AuthManager.isPremium.takeIf { AuthManager.premiumKnown } ?: false
        } else {
            AuthManager.isPremium
        }
        val out = mutableListOf<Illust>()
        val seen = HashSet<Long>()
        var page = startPage
        var end = false
        var used = 0
        var cursor = startNextUrl
        // 混合输入（关键词 + #标签）：服务端按关键词搜，标签在本机逐条过滤。
        val parsed = SearchQuery.parse(query)
        val requiredTags = if (parsed.isMixed) parsed.tags else emptyList()
        // 借号前置条件：本人登录、有 UID、按热门排序、非本人会员，且这次搜索带了借号会话（后台封面抓取不带）。
        val canBorrow = borrowSession != null && loggedIn && sort == 0 && !ownPremium
        // 会员 / 借号热度搜索已把 bookmark_num_min 交给服务端过滤，不再为了 minBookmarks 客户端连扫 6 页；
        // 借号模式下若仍需本机浏览量/混合标签补页，也把单次自动翻页上限压在 3 页以内，避免放大翻页扣费与号池负载。
        val serverBookmarkFilter = loggedIn && sort == 0 && (ownPremium || canBorrow)
        val effectiveMinBookmarksForBudget = if (serverBookmarkFilter) 0 else minBookmarks
        val requestedBudget = if (canBorrow) minOf(pageBudget, 3) else pageBudget
        val budget = SearchRules.pageBudget(
            effectiveMinBookmarksForBudget,
            minViews,
            requestedBudget,
            requiredTags.isNotEmpty(),
        )
        var followCursor = false
        var borrowedActive = false
        while (used < budget) {
            // 筛选时一次要翻好几页，页间稍作停顿，避免连续请求触发限流。
            if (used > 0) kotlinx.coroutines.delay(120)
            val firstPage = page == startPage && cursor == null && startPage == 1
            val result = try {
                when {
                    canBorrow && firstPage -> borrowFirstPage(
                        session = borrowSession!!,
                        telemetry = borrowTelemetry,
                        requesterUid = requesterUid,
                        query = query,
                        startDate = startDate,
                        endDate = endDate,
                        minBookmarks = minBookmarks,
                        cacheMaxAgeMs = cacheMaxAgeMs,
                        bypassCache = bypassCache,
                        onBorrowFallback = onBorrowFallback,
                        searchTarget = searchTarget,
                    )
                    canBorrow && cursor != null -> {
                        // 翻页：复用同一份借号会话（不重复扣额度）；非官方游标直接收尾，别把 token 发出去。
                        if (!SearchCacheProtocol.isSafePixivNextUrl(cursor)) {
                            end = true
                            break
                        }
                        borrowNextPage(
                            session = borrowSession!!,
                            telemetry = borrowTelemetry,
                            requesterUid = requesterUid,
                            cursor = cursor,
                            cacheMaxAgeMs = cacheMaxAgeMs,
                            onBorrowPaginationEnded = onBorrowPaginationEnded,
                        )
                    }
                    else -> searchBatch(
                        query = query,
                        page = page,
                        sort = sort,
                        startDate = startDate,
                        endDate = endDate,
                        nextUrl = cursor,
                        minBookmarks = minBookmarks,
                        confirmedPremium = if (sort == 0) ownPremium else null,
                        searchTarget = searchTarget,
                    )
                }
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (error: Exception) {
                // 自动多页筛选途中如果已经攒到结果，保留已有结果并留住 cursor 供后续继续翻页；
                // 首请求失败或至今颗粒无收则把异常正常抛出，让 UI 展示错误或「加载失败，点此重试」。
                if (used > 0 && out.isNotEmpty()) break
                throw error
            }
            val batch = result.items
            if (batch.isEmpty()) {
                end = true
                break
            }
            val added = SearchRules.appendFiltered(out, seen, batch, minBookmarks, minViews, requiredTags)
            // 序号跨页连续：解析器给的是页内序号（每页从 1 起），这里按累计结果重排
            if (added > 0) SearchRules.renumberFrom(out, out.size - added)
            page += 1
            used += 1
            // 借号会话处于 Active / CachedCursor 时，翻页继续跟随 next_url；降级回预览后停在 30 条。
            borrowedActive = borrowSession != null && (
                borrowSession.state is BorrowedSessionState.Active ||
                    borrowSession.state is BorrowedSessionState.CachedCursor
                )
            followCursor = loggedIn && sort == 0 && (ownPremium || borrowedActive)
            if (followCursor) {
                val next = result.nextUrl
                cursor = next?.takeIf { SearchCacheProtocol.isSafePixivNextUrl(it) }
                if (cursor.isNullOrBlank()) end = true
            } else {
                // app-api 30 条一页、网页 36 条一页，不足 20 视为最后一页
                if (SearchRules.isLastPage(batch.size)) end = true
                if (sort == 0 && loggedIn) end = true
            }
            if (end || out.size >= target) break
        }
        SearchBatch(
            items = out,
            nextPage = page,
            endReached = end,
            nextUrl = if (followCursor) cursor else null,
            borrowed = borrowedActive,
        )
    }

    /** 借号首页：用借来的会员号请求真正的 popular_desc 搜索；借不到 / 额度用完 / 续期失败由 SDK 走 fallback 降级热门预览。 */
    private suspend fun borrowFirstPage(
        session: BorrowedSession<PixShaftAccountPayload>,
        telemetry: BorrowTelemetryFlow?,
        requesterUid: Long,
        query: String,
        startDate: String?,
        endDate: String?,
        minBookmarks: Int,
        cacheMaxAgeMs: Long,
        bypassCache: Boolean,
        onBorrowFallback: ((FallbackReason) -> Unit)?,
        searchTarget: SearchTarget = SearchTarget.KEYWORD,
    ): RecommendBatch {
        val url = PixivUrls.appSearch(
            query,
            1,
            sort = 0,
            isPremium = true,
            startDate,
            endDate,
            minBookmarks,
            searchTarget = searchTarget,
        ) ?: return borrowFallbackBatch(query, startDate, endDate, searchTarget)
        val cacheKey = SearchCacheProtocol.firstPageKey(
            kind = SearchCacheKind.ILLUST,
            params = PixivUrls.illustCacheParams(
                query = query,
                sort = PixivSearchSorts.POPULAR_DESC,
                startDate = startDate,
                endDate = endDate,
                minBookmarks = minBookmarks,
                searchTarget = searchTarget,
            ),
        )
        return session.executeFirstPage<PixShaftAccountPayload, RecommendBatch> {
            requesterUid(requesterUid)
            bypassCache(bypassCache)
            cache(
                PremiumBorrowManager.searchCache(
                    kind = SearchCacheKind.ILLUST,
                    key = cacheKey,
                    maxAgeMs = cacheMaxAgeMs,
                    parsePage = PixivParsers::parseCachedAppSearchBatch,
                ),
            )
            hooks(telemetry.firstPageHooks())
            request { access ->
                fetchAppSearchBatch(url, access.authorizationHeader())
            }
            fallback { reason ->
                onBorrowFallback?.invoke(reason)
                borrowFallbackBatch(query, startDate, endDate, searchTarget)
            }
        }
    }

    /** 借号翻页：复用同一份 BorrowedSession 的游标；会话失效走 endPagination，网络 / 上游临时错误正常上抛以便重试。 */
    private suspend fun borrowNextPage(
        session: BorrowedSession<PixShaftAccountPayload>,
        telemetry: BorrowTelemetryFlow?,
        requesterUid: Long,
        cursor: String,
        cacheMaxAgeMs: Long,
        onBorrowPaginationEnded: ((PaginationEndReason) -> Unit)?,
    ): RecommendBatch {
        val empty = RecommendBatch(emptyList(), null)
        val cacheKey = SearchCacheProtocol.nextPageKey(SearchCacheKind.ILLUST, cursor)
        return session.executeNextPage<PixShaftAccountPayload, RecommendBatch> {
            requesterUid(requesterUid)
            cache(
                PremiumBorrowManager.searchCache(
                    kind = SearchCacheKind.ILLUST,
                    key = cacheKey,
                    maxAgeMs = cacheMaxAgeMs,
                    parsePage = PixivParsers::parseCachedAppSearchBatch,
                ),
            )
            hooks(telemetry.nextPageHooks())
            directRequest { empty }
            endPagination { reason ->
                onBorrowPaginationEnded?.invoke(reason)
                empty
            }
            request { access -> fetchAppSearchBatch(cursor, access.authorizationHeader()) }
        }
    }

    // ── 小说搜索：排序 / 时间范围 / 借号热度（与插画搜索同一套借号与共享缓存规则） ──

    /** 带鉴权的 app-api 小说搜索请求：支持取消，非 2xx 抛 [PixivAppHttpException]（借号库识别 OAuth 过期重放）。 */
    private suspend fun fetchAppNovelBatch(url: String, authorizationHeader: String): NovelBatch =
        NovelParsers.parseAppNovels(executeAppGet(url, authorizationHeader))

    /**
     * 默认档（关键词）首页空结果时，去掉 `search_target` 按关键词语义重发一次（对齐 PixShaft 的 title_fallback）；
     * 其余情况原样返回第一段结果。异常直接上抛，交给 SDK 的重试 / OAuth 刷新机制处理。
     */
    private suspend fun fetchNovelWithTitleFallback(
        query: String,
        authorizationHeader: String,
        searchTarget: SearchTarget = SearchTarget.KEYWORD,
        buildUrl: (includeSearchTarget: Boolean) -> String?,
    ): NovelBatch {
        val url = buildUrl(true) ?: return NovelBatch(emptyList(), null)
        val first = fetchAppNovelBatch(url, authorizationHeader)
        if (first.items.isNotEmpty() || !PixivUrls.novelTitleFallback(query, searchTarget)) return first
        val retryUrl = buildUrl(false)
        if (retryUrl.isNullOrBlank() || retryUrl == url) return first
        return fetchAppNovelBatch(retryUrl, authorizationHeader)
    }

    /** 小说热门预览（非会员首屏 / 借号降级）：自己的 token 拉前 30 条；首页空结果同样走关键词兜底。 */
    private suspend fun fetchNovelPreviewBatch(
        query: String,
        startDate: String?,
        endDate: String?,
        authorizationHeader: String,
        searchTarget: SearchTarget = SearchTarget.KEYWORD,
    ): NovelBatch = fetchNovelWithTitleFallback(query, authorizationHeader, searchTarget) { includeTarget ->
        PixivUrls.novelPopularPreview(query, startDate, endDate, includeTarget, searchTarget)
    }

    /** 借号失败（额度用完 / 没抢到号 / 续期失败）的降级：登录后走热门预览；未登录才退回网页小说搜索（日期序）。 */
    private suspend fun novelPreviewFallback(
        query: String,
        startDate: String?,
        endDate: String?,
        searchTarget: SearchTarget = SearchTarget.KEYWORD,
    ): NovelBatch {
        val token = AuthManager.accessToken()
        if (token.isNullOrBlank()) {
            return NovelBatch(webNovelItems(query, page = 1, sort = 1, startDate, endDate, searchTarget), null)
        }
        return fetchNovelPreviewBatch(query, startDate, endDate, "Bearer $token", searchTarget)
    }

    /** 网页小说搜索一页：未登录（或没有 token）时的路径，order 随 [sort] 切。 */
    private suspend fun webNovelItems(
        query: String,
        page: Int,
        sort: Int,
        startDate: String?,
        endDate: String?,
        searchTarget: SearchTarget = SearchTarget.KEYWORD,
    ): List<Novel> = withContext(Dispatchers.IO) {
        NovelParsers.parseSearch(webGet(PixivUrls.novelSearch(query, page, sort, startDate, endDate, searchTarget)))
    }

    /** 未登录（没有 token）时的网页小说搜索：按页码翻页，不足 20 条视为最后一页；混合输入时在本机过滤 `#标签`。 */
    private suspend fun webNovelPage(
        query: String,
        page: Int,
        sort: Int,
        startDate: String?,
        endDate: String?,
        requiredTags: List<String>,
        searchTarget: SearchTarget = SearchTarget.KEYWORD,
    ): NovelSearchPage {
        val out = mutableListOf<Novel>()
        val seen = HashSet<Long>()
        var currentPage = page
        var used = 0
        var end = false
        val budget = if (requiredTags.isNotEmpty()) 4 else 1
        while (used < budget) {
            if (used > 0) kotlinx.coroutines.delay(120)
            val raw = try {
                webNovelItems(query, currentPage, sort, startDate, endDate, searchTarget)
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (error: Exception) {
                if (used > 0 && out.isNotEmpty()) break
                throw error
            }
            if (raw.isEmpty()) {
                end = true
                break
            }
            SearchRules.appendFilteredNovels(out, seen, raw, requiredTags)
            currentPage += 1
            used += 1
            if (SearchRules.isLastPage(raw.size)) {
                end = true
                break
            }
            if (out.size >= 10) break
        }
        return NovelSearchPage(
            items = out,
            nextPage = currentPage,
            endReached = end,
            nextUrl = null,
            borrowed = false,
        )
    }

    /** 借号首页（小说）：借来的会员号请求 popular_desc；借不到 / 额度用完 / 续期失败由 SDK 走 fallback 降级热门预览。 */
    private suspend fun borrowFirstPageNovel(
        session: BorrowedSession<PixShaftAccountPayload>,
        telemetry: BorrowTelemetryFlow?,
        requesterUid: Long,
        query: String,
        startDate: String?,
        endDate: String?,
        cacheMaxAgeMs: Long,
        bypassCache: Boolean,
        onBorrowFallback: ((FallbackReason) -> Unit)?,
        searchTarget: SearchTarget = SearchTarget.KEYWORD,
    ): NovelBatch {
        val cacheKey = SearchCacheProtocol.firstPageKey(
            kind = SearchCacheKind.NOVEL,
            params = PixivUrls.novelCacheParams(query, PixivSearchSorts.POPULAR_DESC, startDate, endDate, searchTarget),
        )
        return session.executeFirstPage<PixShaftAccountPayload, NovelBatch> {
            requesterUid(requesterUid)
            bypassCache(bypassCache)
            cache(
                PremiumBorrowManager.searchCache(
                    kind = SearchCacheKind.NOVEL,
                    key = cacheKey,
                    maxAgeMs = cacheMaxAgeMs,
                    parsePage = NovelParsers::parseCachedAppNovelBatch,
                ),
            )
            hooks(telemetry.firstPageHooks())
            request { access ->
                fetchNovelWithTitleFallback(query, access.authorizationHeader(), searchTarget) { includeTarget ->
                    PixivUrls.appNovelSearch(
                        query = query,
                        page = 1,
                        sort = 0,
                        isPremium = true,
                        startDate = startDate,
                        endDate = endDate,
                        includeSearchTarget = includeTarget,
                        searchTarget = searchTarget,
                    )
                }
            }
            fallback { reason ->
                onBorrowFallback?.invoke(reason)
                novelPreviewFallback(query, startDate, endDate, searchTarget)
            }
        }
    }

    /** 借号翻页（小说）：复用同一份 BorrowedSession 的游标；会话失效走 endPagination，网络 / 上游临时错误正常上抛以便重试。 */
    private suspend fun borrowNextPageNovel(
        session: BorrowedSession<PixShaftAccountPayload>,
        telemetry: BorrowTelemetryFlow?,
        requesterUid: Long,
        cursor: String,
        cacheMaxAgeMs: Long,
        onBorrowPaginationEnded: ((PaginationEndReason) -> Unit)?,
    ): NovelBatch {
        val empty = NovelBatch(emptyList(), null)
        val cacheKey = SearchCacheProtocol.nextPageKey(SearchCacheKind.NOVEL, cursor)
        return session.executeNextPage<PixShaftAccountPayload, NovelBatch> {
            requesterUid(requesterUid)
            cache(
                PremiumBorrowManager.searchCache(
                    kind = SearchCacheKind.NOVEL,
                    key = cacheKey,
                    maxAgeMs = cacheMaxAgeMs,
                    parsePage = NovelParsers::parseCachedAppNovelBatch,
                ),
            )
            hooks(telemetry.nextPageHooks())
            directRequest { empty }
            endPagination { reason ->
                onBorrowPaginationEnded?.invoke(reason)
                empty
            }
            request { access -> fetchAppNovelBatch(cursor, access.authorizationHeader()) }
        }
    }

    /**
     * 小说搜索（带排序 / 时间范围 / 借号热度 / 混合 `#标签` 本机过滤）。
     *
     * - 未登录：走网页小说搜索（匿名只有日期序），按 [page] 翻页；
     * - 已登录：走 app-api `/v1/search/novel`，翻页一律跟随响应里的 `next_url`；
     * - [sort] == 0（热门）：本人会员用自己的 token 直连 `popular_desc`，非会员借号
     *   （首屏 + 翻页复用同一会话、命中共享缓存），借不到降级热门预览（前 30 条）；
     * - [sort] == 1 / 2：日期递减 / 日期递增，自己的 token 直连即可。
     */
    suspend fun searchNovelPage(
        query: String,
        page: Int = 1,
        sort: Int = 1,
        startDate: String? = null,
        endDate: String? = null,
        startNextUrl: String? = null,
        /** 本次搜索的借号会话：只有 SearchScreen 主动发起的小说热度搜索才传，翻页复用。 */
        borrowSession: BorrowedSession<PixShaftAccountPayload>? = null,
        /** 本次搜索的借号遥测流：随 borrowSession 在首屏与翻页间复用，null 时不上报。 */
        borrowTelemetry: BorrowTelemetryFlow? = null,
        /** 借号失败降级时回调（额度用完等），UI 用于给一句轻提示；不影响搜索结果。 */
        onBorrowFallback: ((FallbackReason) -> Unit)? = null,
        /** 借号翻页途中会话失效收尾时回调，供 UI 更新尾部提示。 */
        onBorrowPaginationEnded: ((PaginationEndReason) -> Unit)? = null,
        /** 主动刷新当前结果时跳过共享搜索缓存，直接发起实时请求。 */
        bypassCache: Boolean = false,
        /** 普通关键词的检索范围（`#标签` 始终按标签完全一致）；默认读全局 [AppSettings.searchTarget]。 */
        searchTarget: SearchTarget = SearchTarget.fromId(AppSettings.searchTarget),
    ): NovelSearchPage = withContext(Dispatchers.IO) {
        val parsed = SearchQuery.parse(query)
        val requiredTags = if (parsed.isMixed) parsed.tags else emptyList()
        val token = AuthManager.accessToken()
            ?: return@withContext webNovelPage(query, page, sort, startDate, endDate, requiredTags, searchTarget)
        // 同一轮搜索（含翻页）复用同一份缓存有效期分档
        val cacheMaxAgeMs = SearchCacheProtocol.maxAgeMsFor(
            sortType = PixivSearchSorts.POPULAR_DESC,
            startDate = startDate,
            endDate = endDate,
            today = LocalDate.now(),
        )
        val requesterUid = AuthManager.userId
        val loggedIn = AuthManager.isLoggedIn && requesterUid > 0L
        // 只接受 app-api 自家游标，避免把 token 发到外部域名
        var cursor = startNextUrl?.takeIf { SearchCacheProtocol.isSafePixivNextUrl(it) }
        val isFirstPage = cursor == null && page == 1
        val ownPremium = if (loggedIn && sort == 0 && isFirstPage) {
            AuthManager.refreshPremiumStatus().getOrNull()
                ?: AuthManager.isPremium.takeIf { AuthManager.premiumKnown } ?: false
        } else {
            AuthManager.isPremium
        }
        val canBorrow = sort == 0 && borrowSession != null && loggedIn && !ownPremium
        val out = mutableListOf<Novel>()
        val seen = HashSet<Long>()
        var currentPage = page
        var used = 0
        var end = false
        var followCursor = false
        var borrowedActive = false
        val budget = if (requiredTags.isNotEmpty()) {
            if (canBorrow) 3 else 4
        } else {
            1
        }
        while (used < budget) {
            if (used > 0) kotlinx.coroutines.delay(120)
            val batch = try {
                if (sort == 0) {
                    val activeCursor = cursor
                    when {
                        activeCursor != null -> {
                            if (ownPremium) {
                                // 会员热度翻页：直接跟随上一页的 next_url
                                followCursor = true
                                fetchAppNovelBatch(activeCursor, "Bearer $token")
                            } else if (canBorrow) {
                                // 翻页复用同一份借号会话（不重复扣额度）；会话已失效时返回空批收尾
                                followCursor = true
                                borrowNextPageNovel(
                                    session = borrowSession!!,
                                    telemetry = borrowTelemetry,
                                    requesterUid = requesterUid,
                                    cursor = activeCursor,
                                    cacheMaxAgeMs = cacheMaxAgeMs,
                                    onBorrowPaginationEnded = onBorrowPaginationEnded,
                                )
                            } else {
                                NovelBatch(emptyList(), null)
                            }
                        }
                        else -> {
                            if (ownPremium) {
                                followCursor = true
                                fetchNovelWithTitleFallback(query, "Bearer $token", searchTarget) { includeTarget ->
                                    PixivUrls.appNovelSearch(
                                        query = query,
                                        page = 1,
                                        sort = 0,
                                        isPremium = true,
                                        startDate = startDate,
                                        endDate = endDate,
                                        includeSearchTarget = includeTarget,
                                        searchTarget = searchTarget,
                                    )
                                }
                            } else if (canBorrow) {
                                val borrowed = borrowFirstPageNovel(
                                    session = borrowSession!!,
                                    telemetry = borrowTelemetry,
                                    requesterUid = requesterUid,
                                    query = query,
                                    startDate = startDate,
                                    endDate = endDate,
                                    cacheMaxAgeMs = cacheMaxAgeMs,
                                    bypassCache = bypassCache,
                                    onBorrowFallback = onBorrowFallback,
                                    searchTarget = searchTarget,
                                )
                                // 借号会话处于 Active / CachedCursor 时继续跟随 next_url；降级回预览后停在 30 条
                                borrowedActive = borrowSession.state is BorrowedSessionState.Active ||
                                    borrowSession.state is BorrowedSessionState.CachedCursor
                                followCursor = borrowedActive
                                borrowed
                            } else {
                                novelPreviewFallback(query, startDate, endDate, searchTarget)
                            }
                        }
                    }
                } else {
                    followCursor = true
                    val activeCursor = cursor
                    if (activeCursor != null) {
                        fetchAppNovelBatch(activeCursor, "Bearer $token")
                    } else {
                        fetchNovelWithTitleFallback(query, "Bearer $token", searchTarget) { includeTarget ->
                            PixivUrls.appNovelSearch(
                                query = query,
                                page = currentPage,
                                sort = sort,
                                isPremium = ownPremium,
                                startDate = startDate,
                                endDate = endDate,
                                includeSearchTarget = includeTarget,
                                searchTarget = searchTarget,
                            )
                        }
                    }
                }
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (error: Exception) {
                if (used > 0 && out.isNotEmpty()) break
                throw error
            }
            if (canBorrow) {
                borrowedActive = borrowSession!!.state is BorrowedSessionState.Active ||
                    borrowSession.state is BorrowedSessionState.CachedCursor
            }
            if (batch.items.isEmpty()) {
                end = true
                break
            }
            SearchRules.appendFilteredNovels(out, seen, batch.items, requiredTags)
            currentPage += 1
            used += 1
            val next = batch.nextUrl?.takeIf { followCursor && SearchCacheProtocol.isSafePixivNextUrl(it) }
            cursor = next
            if (!followCursor || next.isNullOrBlank()) {
                end = true
                break
            }
            if (out.size >= 10) break
        }
        NovelSearchPage(
            items = out,
            nextPage = currentPage,
            endReached = end || !followCursor || cursor.isNullOrBlank(),
            nextUrl = if (followCursor) cursor else null,
            borrowed = borrowedActive,
        )
    }

    // ── 网页接口（未登录可用）：需要先拿一次首页 Cookie，否则搜索返回空 ──
    private val webSessions = java.util.concurrent.ConcurrentHashMap<OkHttpClient, PixivWebSession>()

    /** 网页接口的 Accept-Language 跟随界面语言，标签译文才会是用户看得懂的那一种。 */
    private fun webLanguage(): String = when {
        I18n.locale.language == "ja" -> "ja-JP"
        I18n.locale.language == "zh" && I18n.locale.country in setOf("TW", "HK", "MO") -> "zh-TW"
        I18n.locale.language == "zh" -> "zh-CN"
        else -> "en-US"
    }

    private fun webGet(url: String, language: String = "zh-CN"): String {
        val session = webSessions.computeIfAbsent(client) { PixivWebSession(it) { PixivWeb.cookie() } }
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
        searchTarget: SearchTarget = SearchTarget.KEYWORD,
    ): List<Illust> = withContext(Dispatchers.IO) {
        PixivParsers.parseWebSearch(webGet(PixivUrls.webSearch(query, page, sort, startDate, endDate, searchTarget)))
    }

    /** 小说搜索（网页，未登录可用）。 */
    suspend fun searchNovels(query: String, page: Int = 1): List<Novel> = withContext(Dispatchers.IO) {
        NovelParsers.parseSearch(webGet(PixivUrls.novelSearch(query, page)))
    }

    /**
     * 小说详情 + 正文（网页，未登录可用）。
     * R-18 这类作品匿名网页只给元数据、`content` 是空的：此时若已登录，再用 app-api 的 webview 把正文补上。
     */
    suspend fun novelDetail(id: Long): Novel? = withContext(Dispatchers.IO) {
        val web = runCatching { NovelParsers.parseDetail(webGet(PixivUrls.novelDetail(id))) }.getOrNull()
        val detail = if (web?.content?.isNotBlank() == true) {
            web
        } else {
            val app = appGet(PixivUrls.novelWebview(id))
                ?.let { html -> runCatching { NovelParsers.parseWebviewNovel(html) }.getOrNull() }
            NovelParsers.mergeDetail(web, app)
        }
        detail?.also { TagGlossary.record(it.tagTranslations) }
    }

    /** 作品详情（网页，未登录可用）。 */
    suspend fun illustDetail(id: Long): Illust? = withContext(Dispatchers.IO) {
        val web = runCatching { PixivParsers.parseWebIllust(webGet(PixivUrls.illustDetail(id), webLanguage())) }.getOrNull()
            ?.also { TagGlossary.record(it.tagTranslations) }
        if (web != null && !PixivParsers.isWebPlaceholder(web)) return@withContext web
        // 网页接口对部分作品只返回「不可见」占位（标题与缩略图都空）：登录后用 app-api 详情补全。
        val app = appGet(PixivUrls.appIllustDetail(id))
            ?.let { body -> runCatching { PixivParsers.parseAppIllustDetail(body) }.getOrNull() }
        when {
            app == null -> web
            web == null -> app
            else -> app.copy(
                comment = app.comment.ifBlank { web.comment },
                viewCount = app.viewCount.takeIf { it > 0 } ?: web.viewCount,
                bookmarkCount = app.bookmarkCount.takeIf { it > 0 } ?: web.bookmarkCount,
                likeCount = app.likeCount.takeIf { it > 0 } ?: web.likeCount,
            )
        }
    }

    /** 自己的资料：头像、昵称、简介、作品数。未登录或失败返回 null。 */
    suspend fun myProfile(): MyProfile? = withContext(Dispatchers.IO) {
        val uid = AuthManager.userId
        val token = AuthManager.accessToken() ?: return@withContext null
        if (uid == 0L) return@withContext null
        val request = appRequest("https://app-api.pixiv.net/v2/user/detail?user_id=$uid&filter=for_android", token).build()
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
            val request = appRequest(
                "https://app-api.pixiv.net/v1/user/detail?user_id=$uid&filter=for_android",
                token,
                language = null,
            ).build()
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

    /** 标签信息（pixpedia 简介 + 封面）；取不到返回 null。 */
    suspend fun tagInfo(tag: String): TagInfo? = withContext(Dispatchers.IO) {
        val info = runCatching { PixivParsers.parseTagInfo(webGet(PixivUrls.tagInfo(tag), webLanguage()), tag) }.getOrNull()
            ?: return@withContext null
        // 标签词条接口不带作品总数：顺手取一次网页搜索首屏的 total。
        val web = runCatching { webGet(PixivUrls.webSearch(SearchQuery.tagToken(tag), 1), webLanguage()) }.getOrNull()
        val total = web?.let { PixivParsers.parseWebSearchTotal(it) } ?: 0
        // 封面不用 pixpedia 的图（不带分级、也没法保证是热门第一），一律走
        // 「该标签热门排序第一且通过 R-18 / R-18G 过滤」，与标签墙封面同一套逻辑、同一份缓存。
        val now = System.currentTimeMillis()
        val key = coverKey(tag, novel = false)
        val cover = TagCoverCache.peek(key, now) ?: resolveTagCover(tag).also {
            if (it.isNotEmpty()) TagCoverCache.put(key, it, System.currentTimeMillis())
        }
        if (info.translation.isNotEmpty()) TagGlossary.record(mapOf(info.tag to info.translation))
        info.copy(workCount = total, coverUrl = cover)
    }

    /**
     * 标签联想：输入译文时返回指向它的原标签（cps.php 的 tag_translation 候选），
     * 输入原文时返回同前缀标签。取不到返回空表。
     */
    internal suspend fun tagCandidates(keyword: String): List<TagCandidate> = withContext(Dispatchers.IO) {
        val lang = when {
            I18n.locale.language == "ja" -> "ja"
            I18n.locale.language == "zh" && I18n.locale.country in setOf("TW", "HK", "MO") -> "zh_tw"
            I18n.locale.language == "zh" -> "zh"
            else -> "en"
        }
        val list = runCatching {
            PixivParsers.parseTagCandidates(webGet(PixivUrls.tagCandidates(keyword, lang), webLanguage()))
        }.getOrDefault(emptyList())
        TagGlossary.recordCandidates(list)
        list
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

    /** 作者的小说 id 列表（网页 profile/all 的 novels 键，新→旧；未登录可用）。 */
    suspend fun userNovelIds(userId: Long): List<Long> = withContext(Dispatchers.IO) {
        checkNotNull(NovelParsers.userNovelIdsOrNull(webGet(PixivUrls.userWorkIds(userId), webLanguage())))
    }

    /** 按 id 批量水合作者的小说（网页，未登录可用）；保持 [ids] 的顺序。 */
    suspend fun userNovels(userId: Long, ids: List<Long>): List<Novel> = withContext(Dispatchers.IO) {
        if (ids.isEmpty()) return@withContext emptyList()
        val query = ids.joinToString("&") { "ids%5B%5D=$it" }
        NovelParsers.requireUserNovels(webGet(PixivUrls.userNovels(userId, query), webLanguage()), ids)
            .map { if (it.userId == 0L) it.copy(userId = userId) else it }
    }

    /** 只向固定的 pixiv 接口发送当前账号的令牌，翻页时仅取返回地址里的数字偏移量。 */
    internal suspend fun following(owner: Long, visibility: FollowVisibility, offset: Int): FollowingPage =
        withContext(Dispatchers.IO) {
            check(owner > 0 && owner == AuthManager.userId && AuthManager.isLoggedIn)
            val token = AuthManager.accessToken() ?: error("HTTP 401")
            check(owner == AuthManager.userId)
            val request = appRequest(PixivUrls.following(owner, visibility, offset), token).build()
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
        val request = appRequest(PixivUrls.searchUsers(query), token).build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) error(t(R.string.user_search_failed_http, response.code))
            PixivParsers.parseUserPreviews(response.body?.string().orEmpty())
        }
    }

    private fun webLangCode(): String = when {
        I18n.locale.language == "ja" -> "ja"
        I18n.locale.language == "zh" && I18n.locale.country in setOf("TW", "HK", "MO") -> "zh_tw"
        I18n.locale.language == "zh" -> "zh"
        else -> "en"
    }

    /** 画师主页资料（网页，未登录可用）。 */
    suspend fun userProfile(userId: Long): UserProfile? = withContext(Dispatchers.IO) {
        runCatching {
            UserProfileParsers.parseWebUserDetail(webGet(PixivUrls.userInfo(userId, webLangCode()), webLanguage()))
        }.getOrNull()
    }

    /**
     * 画师主页完整资料：登录后并行拉 app-api `/v2/user/detail` 与网页 `ajax/user/{id}?full=1` 并合并；
     * 未登录时走网页详情（含简介 / 社交外链 / 个人资料 / 工作环境 / 封面图）。
     */
    suspend fun userProfileDetail(userId: Long): UserProfile? = coroutineScope {
        val appDeferred = if (AuthManager.isLoggedIn) {
            async(Dispatchers.IO) {
                runCatching { UserProfileParsers.parseAppUserDetail(appPage(PixivUrls.appUserDetail(userId))) }.getOrNull()
            }
        } else {
            null
        }
        val webDeferred = async(Dispatchers.IO) { userProfile(userId) }
        UserProfile.merge(appDeferred?.await(), webDeferred.await())
    }

    /** 画师主页网页目录索引（插画 / 漫画 / 小说 ID 及漫画 / 小说系列，未登录可用）。 */
    suspend fun userProfileCatalog(userId: Long): UserProfileCatalog? = withContext(Dispatchers.IO) {
        runCatching {
            UserProfileParsers.parseProfileCatalog(webGet(PixivUrls.userWorkIds(userId), webLanguage()))
        }.getOrNull()
    }

    /** 按 id 批量水合作者的插画或漫画（网页，未登录可用，按传入 id 顺序返回）。 */
    suspend fun userWebWorks(userId: Long, ids: List<Long>, workCategory: String = "illustManga"): List<Illust> =
        withContext(Dispatchers.IO) {
            if (ids.isEmpty()) return@withContext emptyList()
            val query = ids.joinToString("&") { "ids%5B%5D=$it" }
            val byId = PixivParsers.parseUserWorks(
                webGet(PixivUrls.userWorks(userId, query, workCategory), webLanguage()),
                limit = ids.size,
            ).associateBy { it.id }
            ids.mapNotNull { id ->
                byId[id]?.let { if (it.userId == 0L) it.copy(userId = userId) else it }
            }
        }

    /** 画师的作品总数（插画+漫画+小说，网页 profile/all，未登录可用）；拿不到返回 0。 */
    suspend fun userWorkTotal(userId: Long): Int = withContext(Dispatchers.IO) {
        runCatching { PixivParsers.parseUserWorkTotal(webGet(PixivUrls.userWorkIds(userId), webLanguage())) }
            .getOrDefault(0)
    }

    /**
     * 画师的作品列表（app-api，需登录；未登录首屏返回空）。
     * 返回本批 + 响应里的 `next_url`，画师主页上滑按游标续接；传 [type]（`"illust"` / `"manga"`）时仅拉对应分类。
     */
    suspend fun userIllustsBatch(
        userId: Long,
        nextUrl: String? = null,
        type: String? = null,
    ): RecommendBatch {
        if (nextUrl == null && !AuthManager.isLoggedIn) return RecommendBatch(emptyList(), null)
        return illustPage(PixivUrls.userIllusts(userId, type, nextUrl))
    }

    /** 画师漫画系列列表（app-api，需登录，按游标续页）。 */
    suspend fun userMangaSeriesBatch(userId: Long, nextUrl: String? = null): MangaSeriesBatch = withContext(Dispatchers.IO) {
        if (nextUrl == null && !AuthManager.isLoggedIn) return@withContext MangaSeriesBatch(emptyList(), null)
        UserProfileParsers.parseMangaSeriesBatch(appPage(PixivUrls.userMangaSeries(userId, nextUrl)))
    }

    /** 画师小说系列列表（app-api，需登录，按游标续页）。 */
    suspend fun userNovelSeriesBatch(userId: Long, nextUrl: String? = null): NovelSeriesBatch = withContext(Dispatchers.IO) {
        if (nextUrl == null && !AuthManager.isLoggedIn) return@withContext NovelSeriesBatch(emptyList(), null)
        UserProfileParsers.parseNovelSeriesBatch(appPage(PixivUrls.userNovelSeries(userId, nextUrl)))
    }

    /** 画师公开收藏的插画 / 漫画（app-api，需登录，按游标续页）。 */
    suspend fun userBookmarksIllustBatch(userId: Long, nextUrl: String? = null): RecommendBatch {
        if (nextUrl == null && !AuthManager.isLoggedIn) return RecommendBatch(emptyList(), null)
        return illustPage(PixivUrls.userBookmarksIllust(userId, nextUrl))
    }

    /** 画师公开收藏的小说（app-api，需登录，按游标续页）。 */
    suspend fun userBookmarksNovelBatch(userId: Long, nextUrl: String? = null): NovelBatch {
        if (nextUrl == null && !AuthManager.isLoggedIn) return NovelBatch(emptyList(), null)
        return novelPage(PixivUrls.userBookmarksNovel(userId, nextUrl))
    }

    /** 画师约稿方案列表（app-api，需登录，单页返回）。 */
    suspend fun userRequestPlans(userId: Long): List<UserRequestPlan> = withContext(Dispatchers.IO) {
        if (!AuthManager.isLoggedIn) return@withContext emptyList()
        UserProfileParsers.parseRequestPlans(appPage(PixivUrls.userRequestPlans(userId)))
    }

    /** 画师的公开关注 / 好P友 / 相关画师列表（app-api，需登录，按游标续页）。 */
    suspend fun userRelationsBatch(
        userId: Long,
        kind: UserRelationKind,
        nextUrl: String? = null,
    ): UserBatch = withContext(Dispatchers.IO) {
        if (nextUrl == null && !AuthManager.isLoggedIn) return@withContext UserBatch(emptyList(), null)
        val url = when (kind) {
            UserRelationKind.FOLLOWING -> PixivUrls.userFollowing(userId, nextUrl)
            UserRelationKind.MYPIXIV -> PixivUrls.userMypixiv(userId, nextUrl)
            UserRelationKind.RELATED -> PixivUrls.userRelated(userId, nextUrl)
        }
        PixivParsers.parseRecommendedUsers(appPage(url))
    }

    /** 画师作品首屏（只要列表的老口径，保留给不需要翻页的调用方）。 */
    suspend fun userIllusts(userId: Long): List<Illust> = try {
        userIllustsBatch(userId).items
    } catch (cancel: CancellationException) {
        throw cancel
    } catch (_: Exception) {
        emptyList()
    }

    /** 画师的全部作品（插画 / 漫画 / 动图，app-api，需登录）：给「其他作品」用，条目带宽高和计数。 */
    private suspend fun appUserIllusts(userId: Long): List<Illust> {
        val token = AuthManager.accessToken() ?: return emptyList()
        val request = appRequest(
            "https://app-api.pixiv.net/v1/user/illusts?user_id=$userId&filter=for_android",
            token,
            language = null,
        ).build()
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
                userPathRegex.find(finalUrl)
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
        val slots = Semaphore(4)
        users.map { user ->
            async {
                slots.withPermit {
                    if (user.avatarUrl.isNotEmpty()) user
                    else user.copy(avatarUrl = userAvatar(user.userId))
                }
            }
        }.awaitAll()
    }

    /** 未登录也能用的标签墙：固定一批热门标签，各自取搜索结果首图当缩略图。 */
    suspend fun fallbackTags(limit: Int, novel: Boolean = false): List<RecommendedTag> = coroutineScope {
        val seeds = (if (novel) TagSeedsNovel else TagSeeds).take(limit)
        val slots = Semaphore(4)
        seeds.map { tag ->
            async {
                slots.withPermit {
                    if (novel) {
                        val cover = runCatching {
                            searchNovels(SearchQuery.tagToken(tag), 1)
                                .firstOrNull { ContentFilter.ratingAllowed(ContentFilter.ratingOf(it)) }
                        }.getOrNull()
                        RecommendedTag(
                            tag = tag,
                            thumbUrl = cover?.coverUrl.orEmpty(),
                            bookmarkCount = cover?.bookmarkCount ?: 0,
                        )
                    } else {
                        val cover = runCatching {
                            searchWeb(SearchQuery.tagToken(tag), 1)
                                .firstOrNull { ContentFilter.ratingAllowed(ContentFilter.ratingOf(it)) }
                        }.getOrNull()
                        RecommendedTag(
                            tag = tag,
                            thumbUrl = cover?.thumbUrl.orEmpty(),
                            bookmarkCount = cover?.bookmarkCount ?: 0,
                        )
                    }
                }
            }
        }.awaitAll()
    }

    /** 小说标签墙的固定种子（按 pixiv 长期热度挑的，不含 R-18）。 */
    private val TagSeedsNovel = listOf(
        "オリジナル小説", "短編", "恋愛", "異世界", "ファンタジー", "日常",
        "猫", "百合", "学園", "創作", "ほのぼの", "詩",
        "童話", "エッセイ", "ホラー", "ミステリー", "青春", "転生",
    )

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

        /** 网页接口（排行、pixiv.me）与图片下载用的桌面 UA；app-api 请求走 [APP_UA]。 */
        const val UA = UserAgents.DESKTOP

        /** app-api 的 Android 客户端 UA（部分接口按它返回完整字段）。 */
        private const val APP_UA = "PixivAndroidApp/5.0.234 (Android 14; Pixel 8)"
    }
}
