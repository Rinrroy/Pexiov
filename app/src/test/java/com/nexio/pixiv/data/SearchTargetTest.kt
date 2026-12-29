package com.nexio.pixiv.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 「检索范围」（issue #71 普通关键词按标签 / 标题检索）参数映射与默认值兼容的纯 JVM 单测。 */
class SearchTargetTest {

    @Test
    fun fromId_accepts_legal_ids_and_falls_back_to_default() {
        assertEquals(SearchTarget.PARTIAL_TAG, SearchTarget.fromId(0))
        assertEquals(SearchTarget.EXACT_TAG, SearchTarget.fromId(1))
        assertEquals(SearchTarget.TITLE_CAPTION, SearchTarget.fromId(2))
        assertEquals(SearchTarget.KEYWORD, SearchTarget.fromId(3))
        assertEquals(SearchTarget.EXACT_TAG, SearchTarget.fromId(-1))
        assertEquals(SearchTarget.EXACT_TAG, SearchTarget.fromId(4))
    }

    @Test
    fun default_scope_is_exact_tag_across_illust_novel_and_web() {
        assertEquals(SearchTarget.EXACT_TAG, SearchTarget.DEFAULT)
        val scope = SearchTarget.DEFAULT
        assertEquals("exact_match_for_tags", PixivUrls.illustSearchParams("猫", scope).second)
        assertEquals("exact_match_for_tags", PixivUrls.novelSearchParams("猫", scope).second)
        assertFalse(PixivUrls.novelTitleFallback("猫", scope))

        val illustUrl = PixivUrls.appSearch("猫", page = 1, sort = 1, isPremium = true, searchTarget = scope)
        assertTrue(illustUrl!!.contains("search_target=exact_match_for_tags"))

        val novelUrl = PixivUrls.appNovelSearch("猫", page = 1, sort = 1, isPremium = true, searchTarget = scope)
        assertTrue(novelUrl!!.contains("search_target=exact_match_for_tags"))

        assertTrue(PixivUrls.webSearch("猫", 1, searchTarget = scope).contains("s_mode=s_tag_full"))
        val illustKey = PixivUrls.illustCacheParams("猫", "popular_desc", null, null, searchTarget = scope)
        assertTrue(illustKey.contains("search_target" to "exact_match_for_tags"))
        assertFalse(PixivUrls.novelCacheParams("猫", "popular_desc", null, null, searchTarget = scope).contains("title_fallback" to true))
    }

    @Test
    fun keyword_scope_keeps_keyword_merge_behavior() {
        val (illustWord, illustTarget) = PixivUrls.illustSearchParams("猫", SearchTarget.KEYWORD)
        assertEquals("猫", illustWord)
        assertNull(illustTarget)

        val (novelWord, novelTarget) = PixivUrls.novelSearchParams("猫", SearchTarget.KEYWORD)
        assertEquals("猫", novelWord)
        assertEquals("partial_match_for_tags", novelTarget)

        val illustUrl = PixivUrls.appSearch("猫", page = 1, sort = 1, isPremium = true, searchTarget = SearchTarget.KEYWORD)
        assertTrue(illustUrl!!.contains("merge_plain_keyword_results=true"))
        assertFalse(illustUrl.contains("search_target="))

        assertTrue(PixivUrls.novelTitleFallback("猫", SearchTarget.KEYWORD))
        assertFalse(PixivUrls.novelTitleFallback("#猫", SearchTarget.KEYWORD))
    }

    @Test
    fun explicit_scopes_map_to_official_illust_and_novel_targets() {
        assertEquals("partial_match_for_tags", PixivUrls.illustSearchParams("猫", SearchTarget.PARTIAL_TAG).second)
        assertEquals("exact_match_for_tags", PixivUrls.illustSearchParams("猫", SearchTarget.EXACT_TAG).second)
        assertEquals("title_and_caption", PixivUrls.illustSearchParams("猫", SearchTarget.TITLE_CAPTION).second)

        assertEquals("partial_match_for_tags", PixivUrls.novelSearchParams("猫", SearchTarget.PARTIAL_TAG).second)
        assertEquals("exact_match_for_tags", PixivUrls.novelSearchParams("猫", SearchTarget.EXACT_TAG).second)
        assertEquals("keyword", PixivUrls.novelSearchParams("猫", SearchTarget.TITLE_CAPTION).second)

        val partialIllust = PixivUrls.appSearch("猫", 1, sort = 1, isPremium = true, searchTarget = SearchTarget.PARTIAL_TAG)
        assertTrue(partialIllust!!.contains("search_target=partial_match_for_tags"))

        val captionNovel = PixivUrls.appNovelSearch("猫", 1, sort = 1, isPremium = true, searchTarget = SearchTarget.TITLE_CAPTION)
        assertTrue(captionNovel!!.contains("search_target=keyword"))

        val exactPreview = PixivUrls.appSearch("猫", 1, sort = 0, isPremium = false, searchTarget = SearchTarget.EXACT_TAG)
        assertTrue(exactPreview!!.contains("popular-preview/illust"))
        assertTrue(exactPreview.contains("search_target=exact_match_for_tags"))

        val partialNovelPreview = PixivUrls.appNovelSearch(
            "猫",
            1,
            sort = 0,
            isPremium = false,
            searchTarget = SearchTarget.PARTIAL_TAG,
        )
        assertTrue(partialNovelPreview!!.contains("popular-preview/novel"))
        assertTrue(partialNovelPreview.contains("search_target=partial_match_for_tags"))
    }

    @Test
    fun hash_tag_syntax_always_uses_exact_match_for_tags_across_all_scopes() {
        for (scope in SearchTarget.values()) {
            assertEquals("exact_match_for_tags", PixivUrls.illustSearchParams("#猫", scope).second)
            assertEquals("exact_match_for_tags", PixivUrls.novelSearchParams("#猫", scope).second)
            assertFalse(PixivUrls.novelTitleFallback("#猫", scope))
            assertTrue(PixivUrls.webSearch("#猫", page = 1, searchTarget = scope).contains("s_mode=s_tag_full"))
            assertTrue(PixivUrls.novelSearch("#猫", page = 1, searchTarget = scope).contains("s_mode=s_tag_full"))
        }
    }

    @Test
    fun explicit_novel_scopes_never_widen_via_title_fallback() {
        assertFalse(PixivUrls.novelTitleFallback("猫", SearchTarget.PARTIAL_TAG))
        assertFalse(PixivUrls.novelTitleFallback("猫", SearchTarget.EXACT_TAG))
        assertFalse(PixivUrls.novelTitleFallback("猫", SearchTarget.TITLE_CAPTION))

        val noFallbackUrl = PixivUrls.appNovelSearch(
            "猫",
            1,
            sort = 1,
            isPremium = true,
            includeSearchTarget = false,
            searchTarget = SearchTarget.PARTIAL_TAG,
        )
        assertFalse(noFallbackUrl!!.contains("search_target="))
    }

    @Test
    fun anonymous_web_urls_follow_selected_scope() {
        assertTrue(PixivUrls.webSearch("猫", 1, searchTarget = SearchTarget.PARTIAL_TAG).contains("s_mode=s_tag&"))
        assertTrue(PixivUrls.webSearch("猫", 1, searchTarget = SearchTarget.EXACT_TAG).contains("s_mode=s_tag_full"))
        assertTrue(PixivUrls.webSearch("猫", 1, searchTarget = SearchTarget.TITLE_CAPTION).contains("s_mode=s_tc"))
        assertTrue(PixivUrls.webSearch("猫", 1, searchTarget = SearchTarget.KEYWORD).contains("s_mode=s_tc"))
        assertTrue(PixivUrls.novelSearch("猫", 1, searchTarget = SearchTarget.PARTIAL_TAG).contains("s_mode=s_tag"))
    }

    @Test
    fun shared_cache_keys_distinguish_explicit_scopes_from_default() {
        val legacyIllust = PixivUrls.illustCacheParams("猫", "popular_desc", null, null)
        val keywordIllust = PixivUrls.illustCacheParams("猫", "popular_desc", null, null, searchTarget = SearchTarget.KEYWORD)
        assertTrue(legacyIllust.contains("search_target" to null))
        assertTrue(keywordIllust.contains("search_target" to null))

        val legacyNovel = PixivUrls.novelCacheParams("猫", "popular_desc", null, null)
        val partialNovel = PixivUrls.novelCacheParams("猫", "popular_desc", null, null, searchTarget = SearchTarget.PARTIAL_TAG)
        assertTrue(legacyNovel.contains("title_fallback" to true))
        assertTrue(partialNovel.contains("search_target" to "partial_match_for_tags"))
        assertTrue(partialNovel.contains("title_fallback" to false))
    }
}
