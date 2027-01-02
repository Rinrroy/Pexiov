package com.nexio.pixiv.data

import java.net.URLEncoder
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/**
 * pixiv 请求地址的纯构建函数（无 Android 依赖，可直接 JVM 单测）。
 * 只负责拼 URL；鉴权头、Cookie、解析仍由 PixivRepository 处理。
 */
internal object PixivUrls {

    private const val WEB_BASE = "https://www.pixiv.net"
    private const val APP_API_BASE = "https://app-api.pixiv.net"

    private fun encode(query: String): String = URLEncoder.encode(query, "UTF-8")

    /**
     * app-api 的 `filter`：`for_ios` 会被服务端剃掉 R-18（iOS 商店口径），`for_android` 限制最少才带 R-18。
     * 当前口径要看 R-18（开了「R-18 作品」或「R-18 限制」选了仅 R-18）时用 for_android，
     * 否则用 for_ios，关掉 R-18 后服务端推荐里就不再夹带 R-18。
     */
    private fun apiFilter(): String = if (ContentFilter.r18Wanted()) "for_android" else "for_ios"

    /**
     * 网页排行：date 为 YYYYMMDD，可翻历史。
     * 原创榜（mode=original）只接受 content=all，带 content=illust 会 404。
     */
    fun ranking(mode: RankingMode, page: Int, date: String?, manga: Boolean = false): String {
        val datePart = if (date != null) "&date=$date" else ""
        val content = when {
            mode == RankingMode.ORIGINAL -> "all"
            manga -> "manga"
            else -> "illust"
        }
        return "$WEB_BASE/ranking.php?mode=${mode.apiValue}&content=$content&p=$page$datePart&format=json"
    }

    /** R18 排行对应的 app-api 合法档位：day_r18 / week_r18 / day_male_r18 / day_female_r18。 */
    fun r18ApiMode(mode: RankingMode): String = when (mode) {
        RankingMode.WEEKLY_R18 -> "week_r18"
        RankingMode.MALE_R18 -> "day_male_r18"
        RankingMode.FEMALE_R18 -> "day_female_r18"
        else -> "day_r18"
    }

    /** R18 排行（app-api）：date 为 YYYYMMDD 时转成 YYYY-MM-DD，其余忽略。 */
    fun r18Ranking(mode: RankingMode, page: Int, date: String?): String {
        val offset = (page - 1) * 30
        val datePart = if (date != null && date.length == 8) {
            "&date=${date.substring(0, 4)}-${date.substring(4, 6)}-${date.substring(6, 8)}"
        } else {
            ""
        }
        return "$APP_API_BASE/v1/illust/ranking?mode=${r18ApiMode(mode)}" +
            "&filter=for_android&offset=$offset$datePart"
    }

    /** 校验 app-api R-18 榜响应里的 `next_url`：只认 app-api 的插画排行端点，防止把令牌带到别处。 */
    fun r18RankingNextUrl(raw: String?): String? {
        val text = raw?.trim().orEmpty()
        if (text.isEmpty()) return null
        val url = text.toHttpUrlOrNull() ?: return null
        if (url.scheme != "https" || url.host != "app-api.pixiv.net") return null
        if (url.username.isNotEmpty() || url.password.isNotEmpty() || url.fragment != null) return null
        if (url.encodedPath != "/v1/illust/ranking") return null
        if (url.queryParameter("offset").isNullOrEmpty() || url.queryParameter("mode").isNullOrEmpty()) return null
        return url.toString()
    }

    /**
     * 推荐首屏固定入口；[nextUrl] 为响应里的 `next_url`（带翻页游标参数），
     * 只接受 app-api 推荐端点，其余一律忽略回落到首屏，避免误请求外部地址。
     */
    fun recommended(nextUrl: String? = null): String =
        nextUrl?.takeIf { it.startsWith("$APP_API_BASE/v1/illust/recommended") }
            ?: "$APP_API_BASE/v1/illust/recommended?filter=${apiFilter()}&include_ranking_illusts=false"

    fun following(owner: Long, visibility: FollowVisibility, offset: Int): String {
        require(owner > 0 && offset >= 0)
        return "$APP_API_BASE/v1/user/following?user_id=$owner&restrict=${visibility.value}&filter=${apiFilter()}&offset=$offset"
    }

    fun bookmarks(userId: Long): String =
        "$APP_API_BASE/v1/user/bookmarks/illust?user_id=$userId&restrict=public&filter=${apiFilter()}"

    fun related(illustId: Long, nextUrl: String? = null): String {
        val prefix = "$APP_API_BASE/v2/illust/related?"
        val cursor = nextUrl?.takeIf { it.startsWith(prefix) }
        return cursor ?: "${prefix}illust_id=$illustId&filter=${apiFilter()}"
    }

    /** 热门标签：`illust` 插画·漫画 / `novel` 小说。 */
    fun trendingTags(kind: String = "illust"): String =
        "$APP_API_BASE/v1/trending-tags/$kind?filter=${apiFilter()}"

    /**
     * 小说排行（网页 HTML，未登录可用）：`date` 为 YYYYMMDD，可翻历史；`page` 1 起（每页 50 条）。
     */
    fun novelRanking(mode: NovelRankingMode, page: Int, date: String?): String {
        val datePart = if (date != null) "&date=$date" else ""
        val pagePart = if (page > 1) "&p=$page" else ""
        return "$WEB_BASE/novel/ranking.php?mode=${mode.apiValue}$pagePart$datePart"
    }

    /** R-18 小说排行（app-api，需登录）：`date` 为 YYYYMMDD 时转成 YYYY-MM-DD，其余忽略。 */
    fun novelRankingApp(mode: NovelRankingMode, page: Int, date: String?): String {
        val appMode = requireNotNull(mode.appMode) { "not an app-api novel ranking mode: $mode" }
        val offset = (page - 1) * 30
        val datePart = if (date != null && date.length == 8) {
            "&date=${date.substring(0, 4)}-${date.substring(4, 6)}-${date.substring(6, 8)}"
        } else {
            ""
        }
        return "$APP_API_BASE/v1/novel/ranking?mode=$appMode&filter=for_android&offset=$offset$datePart"
    }

    /** 推荐页 · 漫画：`next_url` 只接受 `/v1/manga/recommended` 前缀，其余回落首屏。 */
    fun recommendedManga(nextUrl: String? = null): String =
        nextUrl?.takeIf { it.startsWith("$APP_API_BASE/v1/manga/recommended") }
            ?: "$APP_API_BASE/v1/manga/recommended?filter=${apiFilter()}&include_ranking_label=false"

    /** 推荐页 · 小说：`next_url` 只接受 `/v1/novel/recommended` 前缀。 */
    fun recommendedNovels(nextUrl: String? = null): String {
        val cursor = nextUrl?.takeIf { it.startsWith("$APP_API_BASE/v1/novel/recommended") }
        if (cursor != null) return cursor
        return "$APP_API_BASE/v1/novel/recommended?filter=${apiFilter()}&include_ranking_label=false" +
            "&include_ranking_novels=false"
    }

    /** 推荐用户（按账号口味，需登录）：`next_url` 只接受 `/v1/user/recommended` 前缀。 */
    fun recommendedUsers(nextUrl: String? = null): String =
        nextUrl?.takeIf { it.startsWith("$APP_API_BASE/v1/user/recommended") }
            ?: "$APP_API_BASE/v1/user/recommended?filter=${apiFilter()}"

    /** 好P友（MyPixiv 互关好友）的新作 · 插画漫画：`next_url` 只接受 `/v2/illust/mypixiv` 前缀。 */
    fun mypixivIllusts(nextUrl: String? = null): String =
        nextUrl?.takeIf { it.startsWith("$APP_API_BASE/v2/illust/mypixiv") }
            ?: "$APP_API_BASE/v2/illust/mypixiv?filter=${apiFilter()}"

    /** 好P友的新小说：`next_url` 只接受 `/v1/novel/mypixiv` 前缀。 */
    fun mypixivNovels(nextUrl: String? = null): String =
        nextUrl?.takeIf { it.startsWith("$APP_API_BASE/v1/novel/mypixiv") }
            ?: "$APP_API_BASE/v1/novel/mypixiv?filter=${apiFilter()}"

    /** 关注者的新小说：`next_url` 只接受 `/v1/novel/follow` 前缀（游标是整页 offset）。 */
    fun followNovels(nextUrl: String? = null): String =
        nextUrl?.takeIf { it.startsWith("$APP_API_BASE/v1/novel/follow") }
            ?: "$APP_API_BASE/v1/novel/follow?restrict=all"

    /** 最新插画 / 漫画：`contentType` 取 illust 或 manga；`maxId` 是上一批最后一条的 id。 */
    fun newIllusts(contentType: String, maxId: Long? = null): String {
        val tail = if (maxId != null && maxId > 0) "&max_illust_id=$maxId" else ""
        return "$APP_API_BASE/v1/illust/new?content_type=$contentType&filter=${apiFilter()}$tail"
    }

    /** 最新小说：`maxId` 是上一批最后一条的 id。 */
    fun newNovels(maxId: Long? = null): String {
        val tail = if (maxId != null && maxId > 0) "&max_novel_id=$maxId" else ""
        return "$APP_API_BASE/v1/novel/new?filter=${apiFilter()}$tail"
    }

    /** 默认关键词搜索；`#标签` 走标签完全一致，多个标签空格分隔即同时满足。 */
    private fun appSearchWord(query: String): Pair<String, String> {
        val parsed = SearchQuery.parse(query)
        return if (parsed.isTagOnly) {
            parsed.tagWord to "exact_match_for_tags"
        } else {
            (parsed.keywordWord.ifBlank { parsed.word }.ifBlank { query.trim() }) to "keyword"
        }
    }

    /**
     * 插画搜索的 `word` 与 `search_target`：
     * - `#标签` 走 `exact_match_for_tags`（显式 `#` 语法不受 [searchTarget] 影响）；
     * - [SearchTarget.KEYWORD] 档（标签、标题、说明文字）返回 `null`（不传 `search_target`，
     *   配合 merge_plain_keyword_results=true，与跨客户端共享搜索缓存的默认 Key 对齐）；
     * - 显式选择标签部分一致 / 完全一致 / 标题简介时按 [SearchTarget.illustTarget] 原样传 `search_target`。
     */
    internal fun illustSearchParams(
        query: String,
        searchTarget: SearchTarget = SearchTarget.KEYWORD,
    ): Pair<String, String?> {
        val parsed = SearchQuery.parse(query)
        return if (parsed.isTagOnly) {
            parsed.tagWord to "exact_match_for_tags"
        } else {
            (parsed.keywordWord.ifBlank { parsed.word }.ifBlank { query.trim() }) to searchTarget.illustTarget()
        }
    }

    /**
     * 插画首屏共享缓存（跨客户端 L1）的 Key 参数表：顺序与 PixShaft 的 `SearchIllustRepo` 一致，
     * 覆盖发往 `/v1/search/illust` 的所有实际参数（含 `bookmark_num_min` 与 `search_ai_type=0`）。
     */
    internal fun illustCacheParams(
        query: String,
        sort: String,
        startDate: String?,
        endDate: String?,
        minBookmarks: Int = 0,
        searchTarget: SearchTarget = SearchTarget.KEYWORD,
    ): List<Pair<String, Any?>> {
        val (word, target) = illustSearchParams(query, searchTarget)
        return listOf(
            "word" to word,
            "sort" to sort,
            "start_date" to startDate,
            "end_date" to endDate,
            "search_target" to target,
            "bookmark_num_min" to minBookmarks.takeIf { it > 0 },
            "bookmark_num_max" to null,
            "tool" to null,
            "lang" to null,
            "search_ai_type" to 0,
            "include_potential_violation_works" to null,
            "ratio" to null,
            "content_type" to null,
            "width_min" to null,
            "width_max" to null,
            "height_min" to null,
            "height_max" to null,
        )
    }

    /**
     * 小说搜索在 app-api 的 `word` 与 `search_target`：
     * - `#标签` 走 `exact_match_for_tags`（标签完全一致）；
     * - 普通关键词默认走 `partial_match_for_tags`（标签部分一致 + 同义词展开），或按 [searchTarget] 指定的档位。
     */
    internal fun novelSearchParams(
        query: String,
        searchTarget: SearchTarget = SearchTarget.KEYWORD,
    ): Pair<String, String> {
        val parsed = SearchQuery.parse(query)
        return if (parsed.isTagOnly) {
            parsed.tagWord to "exact_match_for_tags"
        } else {
            (parsed.keywordWord.ifBlank { parsed.word }.ifBlank { query.trim() }) to searchTarget.novelTarget()
        }
    }

    /**
     * 小说 [SearchTarget.KEYWORD] 档首页 0 结果时，是否去掉 `search_target` 按关键词语义重发一次。
     * 对齐 PixShaft 的 `title_fallback` 语义：小说端点不传 `search_target` 时按纯字面关键词匹配，
     * 能捞回只在标题里出现该词的作品；`#标签` 与标签完全一致等其他档位不降级，避免结果偏离所选范围。
     */
    internal fun novelTitleFallback(
        query: String,
        searchTarget: SearchTarget = SearchTarget.KEYWORD,
    ): Boolean = searchTarget == SearchTarget.KEYWORD && !SearchQuery.parse(query).isTagOnly

    /**
     * 小说首屏共享缓存（跨客户端 L1）的 Key 参数表：顺序与 PixShaft 的 `SearchNovelRepo` 完全一致，
     * 才能和其他客户端命中同一份缓存。Pexiov 不发收藏区间 / 题材等筛选，其余参数全为 null（会被跳过）。
     */
    internal fun novelCacheParams(
        query: String,
        sort: String,
        startDate: String?,
        endDate: String?,
        searchTarget: SearchTarget = SearchTarget.KEYWORD,
    ): List<Pair<String, Any?>> {
        val (word, target) = novelSearchParams(query, searchTarget)
        return listOf(
            "word" to word,
            "sort" to sort,
            "start_date" to startDate,
            "end_date" to endDate,
            "search_target" to target,
            "title_fallback" to novelTitleFallback(query, searchTarget),
            "bookmark_num_min" to null,
            "bookmark_num_max" to null,
            "genre" to null,
            "lang" to null,
            "search_ai_type" to 0,
            "include_potential_violation_works" to null,
            "is_original_only" to null,
            "is_replaceable_only" to null,
            "text_length_min" to null,
            "text_length_max" to null,
            "word_count_min" to null,
            "word_count_max" to null,
            "reading_time_min" to null,
            "reading_time_max" to null,
        )
    }

    /**
     * 网页接口按 [searchTarget] 映射 `s_mode`：`#标签` 始终走 `s_tag_full`；
     * 默认参数 [SearchTarget.KEYWORD] 档走标题/简介（s_tc）；App 默认「检索范围」设置见 [SearchTarget.DEFAULT]。
     */
    private fun webSearchWord(
        query: String,
        searchTarget: SearchTarget = SearchTarget.KEYWORD,
    ): Pair<String, String> {
        val parsed = SearchQuery.parse(query)
        return if (parsed.isTagOnly) {
            parsed.tagWord to "s_tag_full"
        } else {
            (parsed.keywordWord.ifBlank { parsed.word }.ifBlank { query.trim() }) to searchTarget.webMode()
        }
    }

    /** 小说热度预览（app-api）：标签封面取热度第一张用；非会员也能拿到前几页。 */
    fun popularPreviewNovel(query: String): String {
        val (word, target) = appSearchWord(query)
        return "$APP_API_BASE/v1/search/popular-preview/novel?word=${encode(word)}" +
            "&search_target=$target&filter=${apiFilter()}"
    }

    /**
     * 插画热门预览（搜索借号降级 / 非会员热门首屏）：前 30 条。
     * 与 [appSearch] 用同一套 `search_target`（[SearchTarget.KEYWORD] 档普通关键词不传，其余档传对应 `search_target`），
     * 并保留时间区间与译名标签展开。
     */
    fun popularPreview(
        query: String,
        startDate: String? = null,
        endDate: String? = null,
        searchTarget: SearchTarget = SearchTarget.KEYWORD,
    ): String {
        val (word, target) = illustSearchParams(query, searchTarget)
        val targetPart = if (target != null) "&search_target=$target" else ""
        return "$APP_API_BASE/v1/search/popular-preview/illust?word=${encode(word)}" +
            "$targetPart&filter=${apiFilter()}&include_translated_tag_results=true" +
            "&merge_plain_keyword_results=true&search_ai_type=0" +
            dateRange("start_date", "end_date", startDate, endDate)
    }

    /**
     * 小说热门预览（搜索借号降级 / 非会员热门首屏）：前 30 条。
     * 与 [appNovelSearch] 用同一套 `search_target`，并同样支持时间区间和关键词兜底重发。
     */
    fun novelPopularPreview(
        query: String,
        startDate: String? = null,
        endDate: String? = null,
        includeSearchTarget: Boolean = true,
        searchTarget: SearchTarget = SearchTarget.KEYWORD,
    ): String {
        val (word, target) = novelSearchParams(query, searchTarget)
        val targetPart = if (includeSearchTarget) "&search_target=$target" else ""
        return "$APP_API_BASE/v1/search/popular-preview/novel?word=${encode(word)}" +
            "$targetPart&filter=${apiFilter()}&include_translated_tag_results=true" +
            "&merge_plain_keyword_results=true&search_ai_type=0" +
            dateRange("start_date", "end_date", startDate, endDate)
    }

    fun searchUsers(query: String): String =
        "$APP_API_BASE/v1/search/user?word=${encode(query)}&filter=${apiFilter()}"

    fun illustDetail(illustId: Long): String = "$WEB_BASE/ajax/illust/$illustId"

    /** App API 作品详情（需登录）：网页接口对部分作品只返回「不可见」占位时用来补全。 */
    fun appIllustDetail(illustId: Long): String =
        "$APP_API_BASE/v1/illust/detail?illust_id=$illustId&filter=${apiFilter()}"

    /** 标签信息（pixpedia 简介 + 官方封面），未登录可用。 */
    fun tagInfo(tag: String): String = "$WEB_BASE/ajax/search/tags/${encode(tag)}"

    /** 标签联想：输入译文时返回指向它的原标签（lang 取 zh / zh_tw / en / ja）。 */
    fun tagCandidates(keyword: String, lang: String): String =
        "$WEB_BASE/rpc/cps.php?keyword=${encode(keyword)}&lang=$lang"

    /** 作者的作品列表（网页，未登录可用）：先取全部 id，再按 id 批量水合。 */
    fun userWorkIds(userId: Long): String = "$WEB_BASE/ajax/user/$userId/profile/all"

    /** 按 id 批量拉作品详情（`ajax/illust/{id}` 的批量版）。 */
    fun userWorks(userId: Long, ids: String, workCategory: String = "illustManga"): String =
        "$WEB_BASE/ajax/user/$userId/profile/illusts?$ids&work_category=$workCategory&is_first_page=1"

    /** 按 id 批量拉小说详情（`ajax/user/{id}/profile/novels?ids[]=…`）。 */
    fun userNovels(userId: Long, ids: String): String =
        "$WEB_BASE/ajax/user/$userId/profile/novels?$ids"

    fun userInfo(userId: Long, lang: String = "zh"): String = "$WEB_BASE/ajax/user/$userId?full=1&lang=$lang"

    /** 画师详情（app-api v2，含作品数 / 系列数 / 约稿开关 / 工作环境，需登录）。 */
    fun appUserDetail(userId: Long): String =
        "$APP_API_BASE/v2/user/detail?user_id=$userId&filter=for_ios"

    /** 画师插画或漫画列表（app-api，支持 `type=illust` / `manga` 拆分与 `next_url` 游标）。 */
    fun userIllusts(userId: Long, type: String? = null, nextUrl: String? = null): String {
        nextUrl?.takeIf { it.startsWith("$APP_API_BASE/v1/user/illusts?") }?.let { return it }
        val typePart = if (!type.isNullOrBlank()) "&type=$type" else ""
        return "$APP_API_BASE/v1/user/illusts?user_id=$userId$typePart&filter=${apiFilter()}"
    }

    /** 画师漫画系列列表（app-api，支持 `next_url` 游标）。 */
    fun userMangaSeries(userId: Long, nextUrl: String? = null): String =
        nextUrl?.takeIf { it.startsWith("$APP_API_BASE/v1/user/illust-series?") }
            ?: "$APP_API_BASE/v1/user/illust-series?user_id=$userId&filter=${apiFilter()}"

    /** 画师小说系列列表（app-api，支持 `next_url` 游标）。 */
    fun userNovelSeries(userId: Long, nextUrl: String? = null): String =
        nextUrl?.takeIf { it.startsWith("$APP_API_BASE/v1/user/novel-series?") }
            ?: "$APP_API_BASE/v1/user/novel-series?user_id=$userId&filter=${apiFilter()}"

    /** 画师公开插画/漫画收藏（app-api，支持 `next_url` 游标）。 */
    fun userBookmarksIllust(userId: Long, nextUrl: String? = null): String =
        nextUrl?.takeIf { it.startsWith("$APP_API_BASE/v1/user/bookmarks/illust?") }
            ?: "$APP_API_BASE/v1/user/bookmarks/illust?user_id=$userId&restrict=public&filter=${apiFilter()}"

    /** 画师公开小说收藏（app-api，支持 `next_url` 游标）。 */
    fun userBookmarksNovel(userId: Long, nextUrl: String? = null): String =
        nextUrl?.takeIf { it.startsWith("$APP_API_BASE/v1/user/bookmarks/novel?") }
            ?: "$APP_API_BASE/v1/user/bookmarks/novel?user_id=$userId&restrict=public"

    /** 画师约稿方案（app-api，单页无翻页）。 */
    fun userRequestPlans(userId: Long): String =
        "$APP_API_BASE/v1/user/request-plans?user_id=$userId"

    /** 画师公开关注列表（app-api，支持 `next_url` 游标）。 */
    fun userFollowing(userId: Long, nextUrl: String? = null): String =
        nextUrl?.takeIf { it.startsWith("$APP_API_BASE/v1/user/following?") }
            ?: "$APP_API_BASE/v1/user/following?user_id=$userId&restrict=public&filter=${apiFilter()}"

    /** 画师的好P友列表（app-api，支持 `next_url` 游标）。 */
    fun userMypixiv(userId: Long, nextUrl: String? = null): String =
        nextUrl?.takeIf { it.startsWith("$APP_API_BASE/v1/user/mypixiv?") }
            ?: "$APP_API_BASE/v1/user/mypixiv?user_id=$userId&filter=${apiFilter()}"

    /** 相关画师推荐（app-api，支持 `next_url` 游标）。 */
    fun userRelated(userId: Long, nextUrl: String? = null): String =
        nextUrl?.takeIf { it.startsWith("$APP_API_BASE/v1/user/related?") }
            ?: "$APP_API_BASE/v1/user/related?seed_user_id=$userId&filter=${apiFilter()}"

    /**
     * 登录态搜索接口。
     * [sort]：0 = 热门、1 = 日期递减、2 = 日期递增。
     * 已确认的会员所有页都走 popular_desc 全量热度。
     * 非会员只走 popular-preview 首页，后续请求 popular_desc 会被服务端静默退回日期序，
     * 混进无关图片，所以返回 null 表示「非会员热度已到底」。
     */
    fun appSearch(
        query: String,
        page: Int,
        sort: Int,
        isPremium: Boolean,
        startDate: String? = null,
        endDate: String? = null,
        minBookmarks: Int = 0,
        searchTarget: SearchTarget = SearchTarget.KEYWORD,
    ): String? {
        if (sort == 0 && !isPremium && page == 1) return popularPreview(query, startDate, endDate, searchTarget)
        if (sort == 0 && !isPremium) return null
        val order = when (sort) {
            0 -> "popular_desc"
            1 -> "date_desc"
            else -> "date_asc"
        }
        val offset = (page - 1) * 30
        val offsetPart = if (offset > 0) "&offset=$offset" else ""
        val (word, target) = illustSearchParams(query, searchTarget)
        val targetPart = if (target != null) "&search_target=$target" else ""
        val bookmarkPart = if (isPremium && minBookmarks > 0) "&bookmark_num_min=$minBookmarks" else ""
        return "$APP_API_BASE/v1/search/illust?word=${encode(word)}&sort=$order" +
            "$targetPart$bookmarkPart&filter=${apiFilter()}&include_translated_tag_results=true" +
            "&merge_plain_keyword_results=true&search_ai_type=0$offsetPart" +
            dateRange("start_date", "end_date", startDate, endDate)
    }

    /**
     * 小说搜索（app-api）：每页 30 条，`sort` 与 [appSearch] 同义（0 热度 / 1 日期递减 / 2 日期递增）。
     * 网页接口匿名只有日期序，所以热度与日期递增都走这个端点。
     * - `sort == 0` 且非会员：第 1 页退到热门预览、后续页返回 null（与插画一致，避免把日期序伪装成热度）；
     * - [includeSearchTarget] 为 false 用于默认档空结果时去掉 `search_target` 的关键词兜底重发。
     */
    fun appNovelSearch(
        query: String,
        page: Int,
        sort: Int,
        isPremium: Boolean,
        startDate: String? = null,
        endDate: String? = null,
        includeSearchTarget: Boolean = true,
        searchTarget: SearchTarget = SearchTarget.KEYWORD,
    ): String? {
        if (sort == 0 && !isPremium && page == 1) {
            return novelPopularPreview(query, startDate, endDate, searchTarget = searchTarget)
        }
        if (sort == 0 && !isPremium) return null
        val order = when (sort) {
            0 -> "popular_desc"
            1 -> "date_desc"
            else -> "date_asc"
        }
        val offset = (page - 1) * 30
        val offsetPart = if (offset > 0) "&offset=$offset" else ""
        val (word, target) = novelSearchParams(query, searchTarget)
        val targetPart = if (includeSearchTarget) "&search_target=$target" else ""
        return "$APP_API_BASE/v1/search/novel?word=${encode(word)}&sort=$order" +
            "$targetPart&filter=${apiFilter()}&include_translated_tag_results=true" +
            "&merge_plain_keyword_results=true&search_ai_type=0$offsetPart" +
            dateRange("start_date", "end_date", startDate, endDate)
    }

    /** `&k1=a&k2=b` 形式的日期区间；两端都缺省时返回空串。 */
    private fun dateRange(startKey: String, endKey: String, start: String?, end: String?): String {
        val builder = StringBuilder()
        if (!start.isNullOrEmpty()) builder.append("&").append(startKey).append("=").append(start)
        if (!end.isNullOrEmpty()) builder.append("&").append(endKey).append("=").append(end)
        return builder.toString()
    }

    /**
     * 网页搜索：每页约 36 条。[sort] 与 [appSearch] 同义，
     * 网页侧 order 取 `popular_d` / `date_d` / `date`；日期区间用 `scd` / `ecd`。
     */
    fun webSearch(
        query: String,
        page: Int,
        sort: Int = 1,
        startDate: String? = null,
        endDate: String? = null,
        searchTarget: SearchTarget = SearchTarget.KEYWORD,
    ): String {
        val (word, mode) = webSearchWord(query, searchTarget)
        val q = encode(word)
        val order = when (sort) {
            0 -> "popular_d"
            1 -> "date_d"
            else -> "date"
        }
        return "$WEB_BASE/ajax/search/artworks/$q?word=$q&order=$order&mode=all" +
            "&p=$page&s_mode=$mode&type=all&lang=zh" +
            dateRange("scd", "ecd", startDate, endDate)
    }

    /**
     * 小说搜索（网页，未登录可用）：每页约 30 条。[sort] 与 [appSearch] 同义，
     * order 取 `popular_d` / `date_d` / `date`；日期区间用 `scd` / `ecd`。
     */
    fun novelSearch(
        query: String,
        page: Int = 1,
        sort: Int = 1,
        startDate: String? = null,
        endDate: String? = null,
        searchTarget: SearchTarget = SearchTarget.KEYWORD,
    ): String {
        val (word, mode) = webSearchWord(query, searchTarget)
        val q = encode(word)
        val order = when (sort) {
            0 -> "popular_d"
            1 -> "date_d"
            else -> "date"
        }
        return "$WEB_BASE/ajax/search/novels/$q?word=$q&order=$order&mode=all&p=$page&s_mode=$mode" +
            dateRange("scd", "ecd", startDate, endDate)
    }

    /** 小说详情（网页）：正文在 body.content。 */
    fun novelDetail(id: Long): String = "$WEB_BASE/ajax/novel/$id"

    /** 小说正文（app-api webview，需登录）：R-18 这类网页匿名拿不到正文时用，正文在页面里嵌的 novel.text。 */
    fun novelWebview(id: Long): String =
        "$APP_API_BASE/webview/v2/novel?id=$id&viewer_version=20221031_ai"
}
