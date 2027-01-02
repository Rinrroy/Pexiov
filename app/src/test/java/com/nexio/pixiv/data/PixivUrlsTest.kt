package com.nexio.pixiv.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** [PixivUrls] 的纯 JVM 单测：排行 / R18 档位映射 / 搜索分页口径。 */
class PixivUrlsTest {

    /** app-api 的 filter 跟着 R-18 口径走；别的测试类可能留下全局状态，开测前先归零。 */
    @Before
    fun resetR18Scope() {
        AppSettings.r18Enabled = false
        AppSettings.r18gEnabled = false
        AppSettings.r18Scope = R18Scope.ALL.id
    }

    @Test
    fun apiFilter_switches_to_for_ios_only_when_r18_is_wanted() {
        assertEquals(
            "https://app-api.pixiv.net/v1/illust/recommended?filter=for_android&include_ranking_illusts=false",
            PixivUrls.recommended(),
        )
        AppSettings.r18Enabled = true
        assertEquals(
            "https://app-api.pixiv.net/v1/illust/recommended?filter=for_ios&include_ranking_illusts=false",
            PixivUrls.recommended(),
        )
        AppSettings.r18Enabled = false
        AppSettings.r18Scope = R18Scope.SAFE_ONLY.id
        assertTrue(PixivUrls.recommended().contains("filter=for_android"))
        AppSettings.r18Scope = R18Scope.R18_ONLY.id
        assertTrue(PixivUrls.recommended().contains("filter=for_ios"))
    }

    @Test
    fun ranking_builds_web_url_with_and_without_date() {
        assertEquals(
            "https://www.pixiv.net/ranking.php?mode=daily&content=illust&p=1&format=json",
            PixivUrls.ranking(RankingMode.DAILY, 1, null),
        )
        assertEquals(
            "https://www.pixiv.net/ranking.php?mode=weekly&content=illust&p=3&date=20261215&format=json",
            PixivUrls.ranking(RankingMode.WEEKLY, 3, "20261215"),
        )
        listOf(RankingMode.DAILY, RankingMode.WEEKLY, RankingMode.MONTHLY).forEach { mode ->
            assertEquals(
                "https://www.pixiv.net/ranking.php?mode=${mode.apiValue}&content=manga&p=2&date=20261215&format=json",
                PixivUrls.ranking(mode, 2, "20261215", manga = true),
            )
        }
        // 原创榜只认 content=all，带 illust 会 404
        assertEquals(
            "https://www.pixiv.net/ranking.php?mode=original&content=all&p=1&format=json",
            PixivUrls.ranking(RankingMode.ORIGINAL, 1, null),
        )
    }

    @Test
    fun r18ApiMode_maps_only_four_legal_app_modes() {
        assertEquals("week_r18", PixivUrls.r18ApiMode(RankingMode.WEEKLY_R18))
        assertEquals("day_male_r18", PixivUrls.r18ApiMode(RankingMode.MALE_R18))
        assertEquals("day_female_r18", PixivUrls.r18ApiMode(RankingMode.FEMALE_R18))
        assertEquals("day_r18", PixivUrls.r18ApiMode(RankingMode.DAILY_R18))
        // 非 R18 档位兜底到 day_r18（原实现 else 分支）
        assertEquals("day_r18", PixivUrls.r18ApiMode(RankingMode.DAILY))
    }

    @Test
    fun r18Ranking_converts_offset_and_date_format() {
        assertEquals(
            "https://app-api.pixiv.net/v1/illust/ranking?mode=day_r18&filter=for_android&offset=0",
            PixivUrls.r18Ranking(RankingMode.DAILY_R18, 1, null),
        )
        assertEquals(
            "https://app-api.pixiv.net/v1/illust/ranking?mode=week_r18&filter=for_android&offset=30" +
                "&date=2026-12-15",
            PixivUrls.r18Ranking(RankingMode.WEEKLY_R18, 2, "20261215"),
        )
        // date 不是 8 位时忽略
        assertEquals(
            "https://app-api.pixiv.net/v1/illust/ranking?mode=day_male_r18&filter=for_android&offset=0",
            PixivUrls.r18Ranking(RankingMode.MALE_R18, 1, "2026-12-15"),
        )
    }

    @Test
    fun appSearch_first_page_popular_uses_popular_preview_for_everyone() {
        val url = PixivUrls.appSearch("blue sky", 1, sort = 0, isPremium = false)
        assertEquals(
            "https://app-api.pixiv.net/v1/search/popular-preview/illust?word=blue+sky" +
                "&filter=for_android&include_translated_tag_results=true" +
                "&merge_plain_keyword_results=true&search_ai_type=0",
            url,
        )
        val datedPreview = PixivUrls.appSearch(
            "blue sky",
            1,
            sort = 0,
            isPremium = false,
            startDate = "2026-02-01",
            endDate = "2026-02-10",
        )
        assertTrue(datedPreview!!.startsWith("https://app-api.pixiv.net/v1/search/popular-preview/illust?"))
        assertTrue(datedPreview.contains("&start_date=2026-02-01&end_date=2026-02-10"))

        val premium = PixivUrls.appSearch("blue sky", 1, sort = 0, isPremium = true)
        assertTrue(premium!!.contains("sort=popular_desc"))
        // 普通关键词不传 search_target，配合 merge_plain_keyword_results 与共享搜索缓存 Key 对齐
        assertFalse(premium.contains("search_target="))
        assertTrue(premium.contains("merge_plain_keyword_results=true"))
        assertTrue(premium.contains("search_ai_type=0"))
        // 首屏不拼冗余的 offset=0，便于 cache miss 后 next_url 与共享分页缓存对齐
        assertFalse(premium.contains("offset=0"))

        val premiumWithBookmarks = PixivUrls.appSearch("blue sky", 1, sort = 0, isPremium = true, minBookmarks = 1000)
        assertTrue(premiumWithBookmarks!!.contains("&bookmark_num_min=1000"))
    }

    @Test
    fun appSearch_defaults_to_keyword_and_hashtags_use_exact_tags() {
        val keyword = PixivUrls.appSearch("blue sky", 1, sort = 1, isPremium = false)!!
        assertTrue(keyword.contains("word=blue+sky"))
        assertFalse(keyword.contains("search_target="))

        val tags = PixivUrls.appSearch("#猫 #女の子", 1, sort = 1, isPremium = false)!!
        assertTrue(tags.contains("word=%E7%8C%AB+%E5%A5%B3%E3%81%AE%E5%AD%90"))
        assertTrue(tags.contains("search_target=exact_match_for_tags"))
        assertTrue(tags.contains("sort=date_desc"))

        val mixed = PixivUrls.appSearch("猫 #女の子", 1, sort = 1, isPremium = false)!!
        assertTrue(mixed.contains("word=%E7%8C%AB&"))
        assertFalse(mixed.contains("search_target="))
    }

    @Test
    fun illustSearchParams_matches_shared_cache_normalization() {
        assertEquals("猫 女の子" to "exact_match_for_tags", PixivUrls.illustSearchParams("#猫 #女の子"))
        assertEquals("blue sky" to null, PixivUrls.illustSearchParams("blue sky"))
        assertEquals("猫" to null, PixivUrls.illustSearchParams("猫 #女の子"))
    }

    @Test
    fun popularPreview_follows_keyword_or_tag_query() {
        val keyword = PixivUrls.appSearch("blue sky", 1, sort = 0, isPremium = false)!!
        assertFalse(keyword.contains("search_target="))
        assertTrue(keyword.contains("merge_plain_keyword_results=true"))
        assertTrue(keyword.contains("include_translated_tag_results=true"))
        assertTrue(keyword.contains("search_ai_type=0"))
        val tags = PixivUrls.appSearch("#猫 #女の子", 1, sort = 0, isPremium = false)!!
        assertTrue(tags.startsWith("https://app-api.pixiv.net/v1/search/popular-preview/illust?"))
        assertTrue(tags.contains("word=%E7%8C%AB+%E5%A5%B3%E3%81%AE%E5%AD%90"))
        assertTrue(tags.contains("search_target=exact_match_for_tags"))
    }

    @Test
    fun appSearch_popular_page2_non_premium_returns_null_to_stop_paging() {
        // 非会员请求 popular_desc 会被服务端静默退回日期序 → 直接到底
        assertNull(PixivUrls.appSearch("blue sky", 2, sort = 0, isPremium = false))
        assertNull(PixivUrls.appSearch("blue sky", 6, sort = 0, isPremium = false))
    }

    @Test
    fun appSearch_popular_page2_premium_uses_popular_desc_with_offset() {
        val url = PixivUrls.appSearch("blue sky", 2, sort = 0, isPremium = true)
        assertTrue(url!!.startsWith("https://app-api.pixiv.net/v1/search/illust?"))
        assertTrue(url.contains("word=blue+sky"))
        assertTrue(url.contains("sort=popular_desc"))
        assertTrue(url.contains("offset=30"))
    }

    @Test
    fun appSearch_date_order_uses_date_desc() {
        val url = PixivUrls.appSearch("blue sky", 1, sort = 1, isPremium = false)
        assertTrue(url!!.contains("sort=date_desc"))
        assertTrue(url.contains("search_ai_type=0"))
        assertFalse(url.contains("offset=0"))
        assertFalse(url.contains("bookmark_num_min="))
    }

    @Test
    fun appSearch_oldest_order_uses_date_asc_and_date_range() {
        val url = PixivUrls.appSearch(
            "blue sky",
            2,
            sort = 2,
            isPremium = false,
            startDate = "2026-01-01",
            endDate = "2026-01-31",
        )
        assertTrue(url!!.contains("sort=date_asc"))
        assertTrue(url.contains("offset=30"))
        assertTrue(url.contains("start_date=2026-01-01"))
        assertTrue(url.contains("end_date=2026-01-31"))
    }

    @Test
    fun webSearch_encodes_query_in_path_and_word_and_keeps_page() {
        val url = PixivUrls.webSearch("a b", 4)
        assertEquals(
            "https://www.pixiv.net/ajax/search/artworks/a+b?word=a+b&order=date_d&mode=all" +
                "&p=4&s_mode=s_tc&type=all&lang=zh",
            url,
        )
    }

    @Test
    fun webSearch_hashtags_use_exact_tag_mode_and_mixed_drops_tags_for_keyword_mode() {
        val tags = PixivUrls.webSearch("#猫 #女の子", 1)
        assertTrue(tags.contains("word=%E7%8C%AB+%E5%A5%B3%E3%81%AE%E5%AD%90"))
        assertTrue(tags.contains("s_mode=s_tag_full"))

        val mixed = PixivUrls.webSearch("猫 #女の子", 1)
        assertTrue(mixed.contains("word=%E7%8C%AB&"))
        assertTrue(mixed.contains("s_mode=s_tc"))

        val novelTags = PixivUrls.novelSearch("#猫 #女の子")
        assertTrue(novelTags.contains("s_mode=s_tag_full"))
        val novelKeyword = PixivUrls.novelSearch("猫")
        assertTrue(novelKeyword.contains("s_mode=s_tc"))
    }

    @Test
    fun webSearch_oldest_order_and_range_use_date_and_scd_ecd() {
        val url = PixivUrls.webSearch(
            "a b",
            2,
            sort = 2,
            startDate = "2026-02-01",
            endDate = "2026-02-10",
        )
        assertTrue(url.contains("order=date&"))
        assertTrue(url.contains("&p=2&"))
        assertTrue(url.contains("&scd=2026-02-01"))
        assertTrue(url.contains("&ecd=2026-02-10"))
    }

    @Test
    fun searchPeriod_range_covers_week_month_year_and_leaves_all_empty() {
        val today = java.time.LocalDate.of(2026, 3, 10)
        assertNull(SearchPeriod.range(SearchPeriod.ALL, today))
        assertEquals("2026-03-03" to "2026-03-10", SearchPeriod.range(SearchPeriod.WEEK, today))
        assertEquals("2026-02-10" to "2026-03-10", SearchPeriod.range(SearchPeriod.MONTH, today))
        assertEquals("2025-03-10" to "2026-03-10", SearchPeriod.range(SearchPeriod.YEAR, today))
    }

    @Test
    fun fixed_endpoints_have_expected_shapes() {
        assertEquals(
            "https://app-api.pixiv.net/v1/illust/recommended?filter=for_android&include_ranking_illusts=false",
            PixivUrls.recommended(),
        )
        // 翻页游标：只认 app-api 推荐端点，外部地址回落首屏
        val cursor = "https://app-api.pixiv.net/v1/illust/recommended?filter=for_android&offset=30" +
            "&max_bookmark_id_for_recommend=123"
        assertEquals(cursor, PixivUrls.recommended(cursor))
        assertEquals(
            "https://app-api.pixiv.net/v1/illust/recommended?filter=for_android&include_ranking_illusts=false",
            PixivUrls.recommended("https://evil.example.com/v1/illust/recommended?x=1"),
        )
        assertEquals(
            "https://app-api.pixiv.net/v1/user/bookmarks/illust?user_id=42&restrict=public&filter=for_android",
            PixivUrls.bookmarks(42L),
        )
        assertEquals(
            "https://app-api.pixiv.net/v2/illust/related?illust_id=99&filter=for_android",
            PixivUrls.related(99L),
        )
        assertEquals(
            "https://app-api.pixiv.net/v1/trending-tags/illust?filter=for_android",
            PixivUrls.trendingTags(),
        )
        assertEquals(
            "https://app-api.pixiv.net/v1/search/user?word=abc&filter=for_android",
            PixivUrls.searchUsers("abc"),
        )
        assertEquals("https://www.pixiv.net/ajax/illust/123", PixivUrls.illustDetail(123L))
        assertEquals("https://www.pixiv.net/ajax/user/7?full=1&lang=zh", PixivUrls.userInfo(7L))
    }

    @Test
    fun recommendAndNewUrls_keep_only_own_cursors() {
        assertEquals(
            "https://app-api.pixiv.net/v1/manga/recommended?filter=for_android&include_ranking_label=false",
            PixivUrls.recommendedManga(),
        )
        assertEquals(
            "https://app-api.pixiv.net/v1/manga/recommended?filter=for_android&include_ranking_label=false&offset=30",
            PixivUrls.recommendedManga(
                "https://app-api.pixiv.net/v1/manga/recommended?filter=for_android&include_ranking_label=false&offset=30",
            ),
        )
        assertEquals(
            "https://app-api.pixiv.net/v1/novel/recommended?filter=for_android&include_ranking_label=false" +
                "&include_ranking_novels=false",
            PixivUrls.recommendedNovels("https://evil.example.com/v1/novel/recommended"),
        )
        assertEquals(
            "https://app-api.pixiv.net/v1/user/recommended?filter=for_android",
            PixivUrls.recommendedUsers(),
        )
        assertEquals(
            "https://app-api.pixiv.net/v1/illust/new?content_type=manga&filter=for_android&max_illust_id=123",
            PixivUrls.newIllusts("manga", 123L),
        )
        assertEquals(
            "https://app-api.pixiv.net/v1/novel/new?filter=for_android&max_novel_id=456",
            PixivUrls.newNovels(456L),
        )
        assertEquals(
            "https://app-api.pixiv.net/v1/novel/new?filter=for_android",
            PixivUrls.newNovels(null),
        )
        // 好P友（MyPixiv 互关好友）新作：只认自家端点前缀
        assertEquals(
            "https://app-api.pixiv.net/v2/illust/mypixiv?filter=for_android",
            PixivUrls.mypixivIllusts(),
        )
        assertEquals(
            "https://app-api.pixiv.net/v2/illust/mypixiv?filter=for_android&offset=30",
            PixivUrls.mypixivIllusts("https://app-api.pixiv.net/v2/illust/mypixiv?filter=for_android&offset=30"),
        )
        assertEquals(
            "https://app-api.pixiv.net/v2/illust/mypixiv?filter=for_android",
            PixivUrls.mypixivIllusts("https://evil.example.com/v2/illust/mypixiv?offset=1"),
        )
        assertEquals(
            "https://app-api.pixiv.net/v1/novel/mypixiv?filter=for_android",
            PixivUrls.mypixivNovels(),
        )
        assertEquals(
            "https://app-api.pixiv.net/v1/novel/mypixiv?filter=for_android&offset=30",
            PixivUrls.mypixivNovels("https://app-api.pixiv.net/v1/novel/mypixiv?filter=for_android&offset=30"),
        )
        // 小说热度预览：标签走 exact_match_for_tags，关键词走 keyword
        assertEquals(
            "https://app-api.pixiv.net/v1/search/popular-preview/novel?word=%E7%8C%AB&search_target=exact_match_for_tags&filter=for_android",
            PixivUrls.popularPreviewNovel("#猫"),
        )
    }

    @Test
    fun related_accepts_only_same_endpoint_cursor() {
        val first = "https://app-api.pixiv.net/v2/illust/related?illust_id=123&filter=for_android"
        assertEquals(first, PixivUrls.related(123, null))
        assertEquals(first, PixivUrls.related(123, ""))
        val cursor = "https://app-api.pixiv.net/v2/illust/related?illust_id=123&filter=for_android&offset=30"
        assertEquals(cursor, PixivUrls.related(123, cursor))
        // 域名或路径不对的 next_url 一律回落首屏，不拿它盲跳
        assertEquals(first, PixivUrls.related(123, "https://evil.example/v2/illust/related?illust_id=123"))
        assertEquals(first, PixivUrls.related(123, "https://app-api.pixiv.net/v1/illust/recommended?illust_id=123"))
        assertEquals(first, PixivUrls.related(123, "http://app-api.pixiv.net/v2/illust/related?illust_id=123&offset=30"))
    }

    @Test
    fun tagCandidates_builds_rpc_url_with_language() {
        assertEquals(
            "https://www.pixiv.net/rpc/cps.php?keyword=%E8%99%9A%E6%8B%9F%E4%B8%BB%E6%92%AD&lang=zh",
            PixivUrls.tagCandidates("虚拟主播", "zh"),
        )
    }

    @Test
    fun novelSearchParams_maps_tag_to_exact_and_keyword_to_partial() {
        assertEquals("猫 女の子" to "exact_match_for_tags", PixivUrls.novelSearchParams("#猫 #女の子"))
        assertEquals("猫" to "partial_match_for_tags", PixivUrls.novelSearchParams("猫"))
        // 混合输入按关键词搜，标签由本机过滤
        assertEquals("猫" to "partial_match_for_tags", PixivUrls.novelSearchParams("猫 #女の子"))
        assertTrue(PixivUrls.novelTitleFallback("猫"))
        assertFalse(PixivUrls.novelTitleFallback("#猫"))
    }

    @Test
    fun appNovelSearch_builds_premium_popular_and_date_urls() {
        val popular = PixivUrls.appNovelSearch("猫", 1, 0, isPremium = true)!!
        assertTrue(popular.startsWith("https://app-api.pixiv.net/v1/search/novel?"))
        assertTrue(popular.contains("word=%E7%8C%AB"))
        assertTrue(popular.contains("sort=popular_desc"))
        assertTrue(popular.contains("search_target=partial_match_for_tags"))
        assertTrue(popular.contains("filter=for_android"))
        assertTrue(popular.contains("include_translated_tag_results=true"))
        assertTrue(popular.contains("merge_plain_keyword_results=true"))
        assertTrue(popular.contains("search_ai_type=0"))
        assertFalse(popular.contains("offset=0"))

        val tagPage2 = PixivUrls.appNovelSearch(
            "#猫",
            page = 2,
            sort = 0,
            isPremium = true,
            startDate = "2026-02-01",
            endDate = "2026-02-10",
        )!!
        assertTrue(tagPage2.contains("word=%E7%8C%AB&sort=popular_desc"))
        assertTrue(tagPage2.contains("search_target=exact_match_for_tags"))
        assertTrue(tagPage2.contains("offset=30"))
        assertTrue(tagPage2.contains("&start_date=2026-02-01"))
        assertTrue(tagPage2.contains("&end_date=2026-02-10"))

        val newest = PixivUrls.appNovelSearch("猫", 1, 1, isPremium = false)!!
        assertTrue(newest.contains("sort=date_desc"))
        val oldest = PixivUrls.appNovelSearch("猫", 1, 2, isPremium = false)!!
        assertTrue(oldest.contains("sort=date_asc"))

        // 非会员热度：首页退到热门预览，后续页没有 URL
        val preview = PixivUrls.appNovelSearch("猫", 1, 0, isPremium = false)!!
        assertEquals(PixivUrls.novelPopularPreview("猫"), preview)
        assertNull(PixivUrls.appNovelSearch("猫", 2, 0, isPremium = false))

        // 关键词兜底重发：去掉 search_target
        val retry = PixivUrls.appNovelSearch("猫", 1, 0, isPremium = true, includeSearchTarget = false)!!
        assertFalse(retry.contains("search_target="))
        assertTrue(retry.contains("sort=popular_desc"))
    }

    @Test
    fun novelPopularPreview_uses_novel_search_target_and_dates() {
        val url = PixivUrls.novelPopularPreview("猫", "2026-02-01", "2026-02-10")
        assertTrue(url.startsWith("https://app-api.pixiv.net/v1/search/popular-preview/novel?"))
        assertTrue(url.contains("search_target=partial_match_for_tags"))
        assertTrue(url.contains("&start_date=2026-02-01&end_date=2026-02-10"))
        assertFalse(url.contains("sort="))

        val tag = PixivUrls.novelPopularPreview("#猫")
        assertTrue(tag.contains("search_target=exact_match_for_tags"))
        assertFalse(tag.contains("start_date="))
    }

    @Test
    fun novelSearch_web_orders_and_range() {
        assertEquals(
            "https://www.pixiv.net/ajax/search/novels/%E7%8C%AB?word=%E7%8C%AB&order=date_d&mode=all&p=1&s_mode=s_tc",
            PixivUrls.novelSearch("猫"),
        )
        assertTrue(
            PixivUrls.novelSearch("猫", 2, sort = 2, startDate = "2026-02-01", endDate = "2026-02-10")
                .endsWith("order=date&mode=all&p=2&s_mode=s_tc&scd=2026-02-01&ecd=2026-02-10"),
        )
        assertTrue(PixivUrls.novelSearch("猫", 1, sort = 0).contains("order=popular_d"))
    }

    @Test
    fun novelCacheParams_match_pixshaft_canonical_order() {
        val keyword = PixivUrls.novelCacheParams("猫", "popular_desc", "2026-02-01", null)
            .filter { it.second != null }
            .map { it.first to it.second }
        assertEquals(
            listOf(
                "word" to "猫",
                "sort" to "popular_desc",
                "start_date" to "2026-02-01",
                "search_target" to "partial_match_for_tags",
                "title_fallback" to true,
                "search_ai_type" to 0,
            ),
            keyword,
        )
        val tag = PixivUrls.novelCacheParams("#猫", "popular_desc", null, null)
            .filter { it.second != null }
            .map { it.first to it.second }
        assertEquals(
            listOf(
                "word" to "猫",
                "sort" to "popular_desc",
                "search_target" to "exact_match_for_tags",
                "title_fallback" to false,
                "search_ai_type" to 0,
            ),
            tag,
        )
        // 顺序必须与 PixShaft 一致：firstPageKey 按列表顺序拼串，错位就命中不了共享缓存
        assertEquals(
            listOf(
                "word", "sort", "start_date", "end_date", "search_target", "title_fallback",
                "bookmark_num_min", "bookmark_num_max", "genre", "lang", "search_ai_type",
                "include_potential_violation_works", "is_original_only", "is_replaceable_only",
                "text_length_min", "text_length_max", "word_count_min", "word_count_max",
                "reading_time_min", "reading_time_max",
            ),
            PixivUrls.novelCacheParams("猫", "popular_desc", null, null).map { it.first },
        )
    }

    @Test
    fun illustCacheParams_match_pixshaft_canonical_order_with_bookmarks() {
        val withMin = PixivUrls.illustCacheParams("猫", "popular_desc", "2026-02-01", null, minBookmarks = 1000)
            .filter { it.second != null }
            .map { it.first to it.second }
        assertEquals(
            listOf(
                "word" to "猫",
                "sort" to "popular_desc",
                "start_date" to "2026-02-01",
                "bookmark_num_min" to 1000,
                "search_ai_type" to 0,
            ),
            withMin,
        )
        assertEquals(
            listOf(
                "word", "sort", "start_date", "end_date", "search_target",
                "bookmark_num_min", "bookmark_num_max", "tool", "lang", "search_ai_type",
                "include_potential_violation_works", "ratio", "content_type",
                "width_min", "width_max", "height_min", "height_max",
            ),
            PixivUrls.illustCacheParams("猫", "popular_desc", null, null).map { it.first },
        )
    }

    @Test
    fun userProfile_urls_support_type_cursor_and_reject_foreign_next_urls() {
        assertEquals(
            "https://app-api.pixiv.net/v2/user/detail?user_id=42&filter=for_ios",
            PixivUrls.appUserDetail(42L),
        )
        assertEquals(
            "https://app-api.pixiv.net/v1/user/illusts?user_id=42&type=manga&filter=for_android",
            PixivUrls.userIllusts(42L, type = "manga"),
        )
        assertEquals(
            "https://app-api.pixiv.net/v1/user/illusts?user_id=42&type=illust&filter=for_android&offset=30",
            PixivUrls.userIllusts(
                42L,
                type = "illust",
                nextUrl = "https://app-api.pixiv.net/v1/user/illusts?user_id=42&type=illust&filter=for_android&offset=30",
            ),
        )
        assertEquals(
            "https://app-api.pixiv.net/v1/user/illusts?user_id=42&type=illust&filter=for_android",
            PixivUrls.userIllusts(42L, type = "illust", nextUrl = "https://evil.example/steal"),
        )
        assertEquals(
            "https://app-api.pixiv.net/v1/user/illusts?user_id=42&type=illust&filter=for_android",
            PixivUrls.userIllusts(42L, type = "illust", nextUrl = "https://app-api.pixiv.net/v1/user/illusts-other?x=1"),
        )
        assertEquals(
            "https://app-api.pixiv.net/v1/user/illust-series?user_id=42&filter=for_android",
            PixivUrls.userMangaSeries(42L, nextUrl = "https://evil.example/x"),
        )
        assertEquals(
            "https://app-api.pixiv.net/v1/user/novel-series?user_id=42&filter=for_android",
            PixivUrls.userNovelSeries(42L, nextUrl = "https://evil.example/x"),
        )
        assertEquals(
            "https://app-api.pixiv.net/v1/user/bookmarks/illust?user_id=42&restrict=public&filter=for_android",
            PixivUrls.userBookmarksIllust(42L),
        )
        assertEquals(
            "https://app-api.pixiv.net/v1/user/bookmarks/novel?user_id=42&restrict=public",
            PixivUrls.userBookmarksNovel(42L),
        )
        assertEquals(
            "https://app-api.pixiv.net/v1/user/request-plans?user_id=42",
            PixivUrls.userRequestPlans(42L),
        )
        assertEquals(
            "https://app-api.pixiv.net/v1/user/following?user_id=42&restrict=public&filter=for_android",
            PixivUrls.userFollowing(42L),
        )
        assertEquals(
            "https://app-api.pixiv.net/v1/user/mypixiv?user_id=42&filter=for_android",
            PixivUrls.userMypixiv(42L),
        )
        assertEquals(
            "https://app-api.pixiv.net/v1/user/related?seed_user_id=42&filter=for_android",
            PixivUrls.userRelated(42L),
        )
        assertEquals("https://www.pixiv.net/ajax/user/7?full=1&lang=ja", PixivUrls.userInfo(7L, "ja"))
    }

    @Test
    fun novelRanking_builds_web_and_r18_app_urls() {
        assertEquals(
            "https://www.pixiv.net/novel/ranking.php?mode=daily",
            PixivUrls.novelRanking(NovelRankingMode.DAILY, 1, null),
        )
        assertEquals(
            "https://www.pixiv.net/novel/ranking.php?mode=weekly_original&p=2&date=20261226",
            PixivUrls.novelRanking(NovelRankingMode.ORIGINAL, 2, "20261226"),
        )
        assertEquals(
            "https://app-api.pixiv.net/v1/novel/ranking?mode=day_r18&filter=for_android&offset=30&date=2026-12-26",
            PixivUrls.novelRankingApp(NovelRankingMode.DAILY_R18, 2, "20261226"),
        )
        assertEquals(
            "https://app-api.pixiv.net/v1/novel/ranking?mode=week_ai_r18&filter=for_android&offset=0",
            PixivUrls.novelRankingApp(NovelRankingMode.AI_R18, 1, null),
        )
    }

    @Test
    fun r18RankingNextUrlOnlyAcceptsAppApiRankingUrl() {
        val ok = "https://app-api.pixiv.net/v1/illust/ranking?mode=day_r18&filter=for_ios&offset=30"
        assertEquals(ok, PixivUrls.r18RankingNextUrl(ok))
        assertNull(PixivUrls.r18RankingNextUrl("https://user:pass@app-api.pixiv.net/v1/illust/ranking?mode=day_r18&offset=60"))
        assertNull(PixivUrls.r18RankingNextUrl(null))
        assertNull(PixivUrls.r18RankingNextUrl(""))
        assertNull(PixivUrls.r18RankingNextUrl("http://app-api.pixiv.net/v1/illust/ranking?mode=day_r18&offset=30"))
        assertNull(PixivUrls.r18RankingNextUrl("https://evil.example/v1/illust/ranking?mode=day_r18&offset=30"))
        assertNull(PixivUrls.r18RankingNextUrl("https://app-api.pixiv.net/v2/illust/related?illust_id=1&offset=30"))
        assertNull(PixivUrls.r18RankingNextUrl("https://app-api.pixiv.net/v1/illust/ranking?mode=day_r18"))
        assertNull(PixivUrls.r18RankingNextUrl("https://app-api.pixiv.net/v1/illust/ranking?mode=day_r18&offset=30#frag"))
    }
}
