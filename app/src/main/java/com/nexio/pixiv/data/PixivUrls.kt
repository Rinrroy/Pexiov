package com.nexio.pixiv.data

import java.net.URLEncoder

/**
 * pixiv 请求地址的纯构建函数（无 Android 依赖，可直接 JVM 单测）。
 * 只负责拼 URL；鉴权头、Cookie、解析仍由 PixivRepository 处理。
 */
internal object PixivUrls {

    private const val WEB_BASE = "https://www.pixiv.net"
    private const val APP_API_BASE = "https://app-api.pixiv.net"

    private fun encode(query: String): String = URLEncoder.encode(query, "UTF-8")

    /** 网页排行：date 为 YYYYMMDD，可翻历史。 */
    fun ranking(mode: RankingMode, page: Int, date: String?): String {
        val datePart = if (date != null) "&date=$date" else ""
        return "$WEB_BASE/ranking.php?mode=${mode.apiValue}&content=illust&p=$page$datePart&format=json"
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

    /**
     * 推荐首屏固定入口；[nextUrl] 为响应里的 `next_url`（带翻页游标参数），
     * 只接受 app-api 推荐端点，其余一律忽略回落到首屏，避免误请求外部地址。
     */
    fun recommended(nextUrl: String? = null): String =
        nextUrl?.takeIf { it.startsWith("$APP_API_BASE/v1/illust/recommended") }
            ?: "$APP_API_BASE/v1/illust/recommended?filter=for_android&include_ranking_illusts=false"

    fun following(owner: Long, visibility: FollowVisibility, offset: Int): String {
        require(owner > 0 && offset >= 0)
        return "$APP_API_BASE/v1/user/following?user_id=$owner&restrict=${visibility.value}&filter=for_android&offset=$offset"
    }

    fun bookmarks(userId: Long): String =
        "$APP_API_BASE/v1/user/bookmarks/illust?user_id=$userId&restrict=public&filter=for_android"

    fun related(illustId: Long, nextUrl: String? = null): String {
        val prefix = "$APP_API_BASE/v2/illust/related?"
        val cursor = nextUrl?.takeIf { it.startsWith(prefix) }
        return cursor ?: "${prefix}illust_id=$illustId&filter=for_android"
    }

    /** 热门标签：`illust` 插画·漫画 / `novel` 小说。 */
    fun trendingTags(kind: String = "illust"): String =
        "$APP_API_BASE/v1/trending-tags/$kind?filter=for_android"

    /** 推荐页 · 漫画：`next_url` 只接受 `/v1/manga/recommended` 前缀，其余回落首屏。 */
    fun recommendedManga(nextUrl: String? = null): String =
        nextUrl?.takeIf { it.startsWith("$APP_API_BASE/v1/manga/recommended") }
            ?: "$APP_API_BASE/v1/manga/recommended?filter=for_android&include_ranking_label=false"

    /** 推荐页 · 小说：`next_url` 只接受 `/v1/novel/recommended` 前缀。 */
    fun recommendedNovels(nextUrl: String? = null): String {
        val cursor = nextUrl?.takeIf { it.startsWith("$APP_API_BASE/v1/novel/recommended") }
        if (cursor != null) return cursor
        return "$APP_API_BASE/v1/novel/recommended?filter=for_android&include_ranking_label=false" +
            "&include_ranking_novels=false"
    }

    /** 推荐用户（按账号口味，需登录）：`next_url` 只接受 `/v1/user/recommended` 前缀。 */
    fun recommendedUsers(nextUrl: String? = null): String =
        nextUrl?.takeIf { it.startsWith("$APP_API_BASE/v1/user/recommended") }
            ?: "$APP_API_BASE/v1/user/recommended?filter=for_android"

    /** 好P友（MyPixiv 互关好友）的新作 · 插画漫画：`next_url` 只接受 `/v2/illust/mypixiv` 前缀。 */
    fun mypixivIllusts(nextUrl: String? = null): String =
        nextUrl?.takeIf { it.startsWith("$APP_API_BASE/v2/illust/mypixiv") }
            ?: "$APP_API_BASE/v2/illust/mypixiv?filter=for_android"

    /** 好P友的新小说：`next_url` 只接受 `/v1/novel/mypixiv` 前缀。 */
    fun mypixivNovels(nextUrl: String? = null): String =
        nextUrl?.takeIf { it.startsWith("$APP_API_BASE/v1/novel/mypixiv") }
            ?: "$APP_API_BASE/v1/novel/mypixiv?filter=for_android"

    /** 最新插画 / 漫画：`contentType` 取 illust 或 manga；`maxId` 是上一批最后一条的 id。 */
    fun newIllusts(contentType: String, maxId: Long? = null): String {
        val tail = if (maxId != null && maxId > 0) "&max_illust_id=$maxId" else ""
        return "$APP_API_BASE/v1/illust/new?content_type=$contentType&filter=for_android$tail"
    }

    /** 最新小说：`maxId` 是上一批最后一条的 id。 */
    fun newNovels(maxId: Long? = null): String {
        val tail = if (maxId != null && maxId > 0) "&max_novel_id=$maxId" else ""
        return "$APP_API_BASE/v1/novel/new?filter=for_android$tail"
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
     * - `#标签` 走 `exact_match_for_tags`；
     * - 普通关键词返回 `null`（不传 `search_target`，配合 merge_plain_keyword_results=true，
     *   与跨客户端共享搜索缓存的默认 Key 对齐）。
     */
    internal fun illustSearchParams(query: String): Pair<String, String?> {
        val parsed = SearchQuery.parse(query)
        return if (parsed.isTagOnly) {
            parsed.tagWord to "exact_match_for_tags"
        } else {
            (parsed.keywordWord.ifBlank { parsed.word }.ifBlank { query.trim() }) to null
        }
    }

    /** 网页接口没有独立的关键词模式：关键词走标题/简介（s_tc），`#标签` 走标签完全一致。 */
    private fun webSearchWord(query: String): Pair<String, String> {
        val parsed = SearchQuery.parse(query)
        return if (parsed.isTagOnly) {
            parsed.tagWord to "s_tag_full"
        } else {
            (parsed.keywordWord.ifBlank { parsed.word }.ifBlank { query.trim() }) to "s_tc"
        }
    }

    /** 小说热度预览（app-api）：标签封面取热度第一张用；非会员也能拿到前几页。 */
    fun popularPreviewNovel(query: String): String {
        val (word, target) = appSearchWord(query)
        return "$APP_API_BASE/v1/search/popular-preview/novel?word=${encode(word)}" +
            "&search_target=$target&filter=for_android"
    }

    fun popularPreview(query: String): String {
        val (word, target) = appSearchWord(query)
        return "$APP_API_BASE/v1/search/popular-preview/illust?word=${encode(word)}" +
            "&search_target=$target&filter=for_android"
    }

    fun searchUsers(query: String): String =
        "$APP_API_BASE/v1/search/user?word=${encode(query)}&filter=for_android"

    fun illustDetail(illustId: Long): String = "$WEB_BASE/ajax/illust/$illustId"

    /** 标签信息（pixpedia 简介 + 官方封面），未登录可用。 */
    fun tagInfo(tag: String): String = "$WEB_BASE/ajax/search/tags/${encode(tag)}"

    /** 标签联想：输入译文时返回指向它的原标签（lang 取 zh / zh_tw / en / ja）。 */
    fun tagCandidates(keyword: String, lang: String): String =
        "$WEB_BASE/rpc/cps.php?keyword=${encode(keyword)}&lang=$lang"

    /** 作者的作品列表（网页，未登录可用）：先取全部 id，再按 id 批量水合。 */
    fun userWorkIds(userId: Long): String = "$WEB_BASE/ajax/user/$userId/profile/all"

    /** 按 id 批量拉作品详情（`ajax/illust/{id}` 的批量版）。 */
    fun userWorks(userId: Long, ids: String): String =
        "$WEB_BASE/ajax/user/$userId/profile/illusts?$ids&work_category=illustManga&is_first_page=1"

    /** 按 id 批量拉小说详情（`ajax/user/{id}/profile/novels?ids[]=…`）。 */
    fun userNovels(userId: Long, ids: String): String =
        "$WEB_BASE/ajax/user/$userId/profile/novels?$ids"

    fun userInfo(userId: Long): String = "$WEB_BASE/ajax/user/$userId?full=1&lang=zh"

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
    ): String? {
        if (sort == 0 && !isPremium && page == 1) return popularPreview(query)
        if (sort == 0 && !isPremium) return null
        val order = when (sort) {
            0 -> "popular_desc"
            1 -> "date_desc"
            else -> "date_asc"
        }
        val offset = (page - 1) * 30
        val (word, target) = illustSearchParams(query)
        val targetPart = if (target != null) "&search_target=$target" else ""
        return "$APP_API_BASE/v1/search/illust?word=${encode(word)}&sort=$order" +
            "$targetPart&filter=for_android&include_translated_tag_results=true" +
            "&merge_plain_keyword_results=true&offset=$offset" +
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
    ): String {
        val (word, mode) = webSearchWord(query)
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

    /** 小说搜索（网页，未登录可用）：每页约 30 条，order 只支持日期序。 */
    fun novelSearch(query: String, page: Int = 1): String {
        val (word, mode) = webSearchWord(query)
        val q = encode(word)
        return "$WEB_BASE/ajax/search/novels/$q?word=$q&order=date_d&mode=all&p=$page&s_mode=$mode"
    }

    /** 小说详情（网页）：正文在 body.content。 */
    fun novelDetail(id: Long): String = "$WEB_BASE/ajax/novel/$id"

    /** 小说正文（app-api webview，需登录）：R-18 这类网页匿名拿不到正文时用，正文在页面里嵌的 novel.text。 */
    fun novelWebview(id: Long): String =
        "$APP_API_BASE/webview/v2/novel?id=$id&viewer_version=20221031_ai"
}
