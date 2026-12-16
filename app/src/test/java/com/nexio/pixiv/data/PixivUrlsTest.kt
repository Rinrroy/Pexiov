package com.nexio.pixiv.data

import org.junit.Assert.assertEquals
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
        val url = PixivUrls.appSearch("blue sky", 1, popular = true, isPremium = false)
        assertEquals(
            "https://app-api.pixiv.net/v1/search/popular-preview/illust?word=blue+sky" +
                "&search_target=partial_match_for_tags&filter=for_android",
            url,
        )
        assertEquals(url, PixivUrls.appSearch("blue sky", 1, popular = true, isPremium = true))
    }

    @Test
    fun appSearch_popular_page2_non_premium_returns_null_to_stop_paging() {
        // 非会员请求 popular_desc 会被服务端静默退回日期序 → 直接到底
        assertNull(PixivUrls.appSearch("blue sky", 2, popular = true, isPremium = false))
        assertNull(PixivUrls.appSearch("blue sky", 6, popular = true, isPremium = false))
    }

    @Test
    fun appSearch_popular_page2_premium_uses_popular_desc_with_offset() {
        val url = PixivUrls.appSearch("blue sky", 2, popular = true, isPremium = true)
        assertTrue(url!!.startsWith("https://app-api.pixiv.net/v1/search/illust?"))
        assertTrue(url.contains("word=blue+sky"))
        assertTrue(url.contains("sort=popular_desc"))
        assertTrue(url.contains("offset=30"))
    }

    @Test
    fun appSearch_date_order_uses_date_desc() {
        val url = PixivUrls.appSearch("blue sky", 1, popular = false, isPremium = false)
        assertTrue(url!!.contains("sort=date_desc"))
        assertTrue(url.contains("offset=0"))
    }

    @Test
    fun webSearch_encodes_query_in_path_and_word_and_keeps_page() {
        val url = PixivUrls.webSearch("a b", 4)
        assertEquals(
            "https://www.pixiv.net/ajax/search/artworks/a+b?word=a+b&order=date_d&mode=all" +
                "&p=4&s_mode=s_tag_full&type=all&lang=zh",
            url,
        )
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
}
