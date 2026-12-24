package com.nexio.pixiv.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** [PixivUrls] 的纯 JVM 单测：排行 / R18 档位映射 / 搜索分页口径。 */
class PixivUrlsTest {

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
                "&search_target=keyword&filter=for_android",
            url,
        )
        val premium = PixivUrls.appSearch("blue sky", 1, sort = 0, isPremium = true)
        assertTrue(premium!!.contains("sort=popular_desc"))
        // 普通关键词不传 search_target，配合 merge_plain_keyword_results 与共享搜索缓存 Key 对齐
        assertFalse(premium.contains("search_target="))
        assertTrue(premium.contains("merge_plain_keyword_results=true"))
        assertTrue(premium.contains("offset=0"))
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
        assertTrue(keyword.contains("search_target=keyword"))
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
        assertTrue(url.contains("offset=0"))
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
}
