package com.nexio.pixiv.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** [PixivParsers] 的纯 JVM 单测：各接口字段口径 + 缺字段兜底。 */
class PixivParsersTest {

    // ── parseRankingWeb ───────────────────────────────────────────────────

    @Test
    fun parseRankingWeb_parses_contents_fields() {
        val body = """
            {"contents":[{"rank":1,"illust_id":123456,"title":"作品A","user_name":"画师A","user_id":42,
            "tags":["tag1","tag2"],"width":1200,"height":1600,"view_count":5000,
            "url":"https://i.pximg.net/c/240x480/img-master/img/2026/12/15/00/00/00/123456_p0_master1200.jpg",
            "bookmark_count":321}]}
        """.trimIndent()
        val list = PixivParsers.parseRankingWeb(body)
        assertEquals(1, list.size)
        val illust = list[0]
        assertEquals(1, illust.rank)
        assertEquals(123456L, illust.id)
        assertEquals("作品A", illust.title)
        assertEquals("画师A", illust.userName)
        assertEquals(42L, illust.userId)
        assertEquals(listOf("tag1", "tag2"), illust.tags)
        assertEquals(1200, illust.width)
        assertEquals(1600, illust.height)
        assertEquals(5000, illust.viewCount)
        assertEquals(321, illust.bookmarkCount)
        assertTrue(illust.thumbUrl.startsWith("https://i.pximg.net/c/240x480/"))
    }

    @Test
    fun parseRankingWeb_missing_or_blank_returns_empty() {
        assertTrue(PixivParsers.parseRankingWeb("{}").isEmpty())
        assertTrue(PixivParsers.parseRankingWeb("""{"contents":[]}""").isEmpty())
        assertTrue(PixivParsers.parseRankingWeb("").isEmpty())
    }

    // ── parseAppRanking ───────────────────────────────────────────────────

    @Test
    fun parseAppRanking_parses_illusts_and_ranks_by_index() {
        val body = """
            {"illusts":[
              {"id":1,"title":"A","user":{"name":"U","id":9},"tags":[{"name":"t1"},{"name":"t2"}],
               "width":800,"height":600,"total_view":12,"image_urls":{"medium":"https://i.pximg.net/m.jpg"},
               "total_bookmarks":34},
              {"id":2,"title":"B","user":{"name":"V","id":10},"tags":[],"width":1,"height":1,
               "total_view":0,"image_urls":{"medium":"https://i.pximg.net/n.jpg"},"total_bookmarks":0}
            ]}
        """.trimIndent()
        val list = PixivParsers.parseAppRanking(body)
        assertEquals(2, list.size)
        assertEquals(1, list[0].rank)
        assertEquals(1L, list[0].id)
        assertEquals("A", list[0].title)
        assertEquals("U", list[0].userName)
        assertEquals(9L, list[0].userId)
        assertEquals(listOf("t1", "t2"), list[0].tags)
        assertEquals(12, list[0].viewCount)
        assertEquals("https://i.pximg.net/m.jpg", list[0].thumbUrl)
        assertEquals(34, list[0].bookmarkCount)
        assertEquals(2, list[1].rank)
        assertEquals(2L, list[1].id)
    }

    @Test
    fun parseAppRanking_missing_fields_default_safely() {
        val list = PixivParsers.parseAppRanking("""{"illusts":[{"id":7,"title":"C"}]}""")
        assertEquals(1, list.size)
        val illust = list[0]
        assertEquals(7L, illust.id)
        assertEquals("", illust.userName)
        assertEquals(0L, illust.userId)
        assertTrue(illust.tags.isEmpty())
        assertEquals("", illust.thumbUrl)
        assertEquals(0, illust.viewCount)
        assertEquals(0, illust.bookmarkCount)
        assertTrue(PixivParsers.parseAppRanking("{}").isEmpty())
    }

    @Test
    fun parseRecommendBatch_extracts_next_url_and_illusts() {
        val body = """
            {"illusts":[{"id":11,"title":"R1","image_urls":{"medium":"https://i.pximg.net/r.jpg"}}],
             "next_url":"https://app-api.pixiv.net/v1/illust/recommended?filter=for_android&offset=30"}
        """.trimIndent()
        val batch = PixivParsers.parseRecommendBatch(body)
        assertEquals(1, batch.items.size)
        assertEquals(11L, batch.items[0].id)
        assertEquals(
            "https://app-api.pixiv.net/v1/illust/recommended?filter=for_android&offset=30",
            batch.nextUrl,
        )
    }

    @Test
    fun parseAppSearchBatch_follows_next_url_and_stops_when_missing() {
        val body = """
            {"illusts":[{"id":21,"title":"S1","image_urls":{"medium":"https://i.pximg.net/s.jpg"}}],
             "next_url":"https://app-api.pixiv.net/v1/search/illust?word=cat&sort=popular_desc&offset=30"}
        """.trimIndent()
        val batch = PixivParsers.parseAppSearchBatch(body)
        assertEquals(1, batch.items.size)
        assertEquals(21L, batch.items[0].id)
        assertEquals(
            "https://app-api.pixiv.net/v1/search/illust?word=cat&sort=popular_desc&offset=30",
            batch.nextUrl,
        )
        assertNull(PixivParsers.parseAppSearchBatch("""{"illusts":[],"next_url":null}""").nextUrl)
        assertNull(PixivParsers.parseAppSearchBatch("").nextUrl)
    }

    @Test
    fun parseRecommendBatch_missing_or_blank_next_url_means_end() {
        assertNull(PixivParsers.parseRecommendBatch("""{"illusts":[]}""").nextUrl)
        assertNull(PixivParsers.parseRecommendBatch("""{"illusts":[],"next_url":null}""").nextUrl)
        assertNull(PixivParsers.parseRecommendBatch("""{"illusts":[],"next_url":""}""").nextUrl)
        assertNull(PixivParsers.parseRecommendBatch("").nextUrl)
    }

    // ── parseWebSearch ────────────────────────────────────────────────────

    @Test
    fun parseWebSearch_parses_illustManga_data_and_drops_null_tags() {
        val body = """
            {"body":{"illustManga":{"data":[
              {"id":"777","title":"网页","userName":"作者","userId":"88","tags":["x",null,"y"],
               "width":100,"height":200,"url":"https://i.pximg.net/c/250x250_80_a2/img-master/x.jpg",
               "bookmarkCount":55}
            ]}}}
        """.trimIndent()
        val list = PixivParsers.parseWebSearch(body)
        assertEquals(1, list.size)
        val illust = list[0]
        assertEquals(1, illust.rank)
        assertEquals(777L, illust.id)
        assertEquals("网页", illust.title)
        assertEquals("作者", illust.userName)
        assertEquals(88L, illust.userId)
        assertEquals(listOf("x", "y"), illust.tags)
        assertEquals(0, illust.viewCount)
        assertEquals(55, illust.bookmarkCount)
    }

    @Test
    fun parseWebSearch_missing_body_returns_empty() {
        assertTrue(PixivParsers.parseWebSearch("{}").isEmpty())
        assertTrue(PixivParsers.parseWebSearch("""{"body":{}}""").isEmpty())
    }

    // ── parseWebIllust ────────────────────────────────────────────────────

    @Test
    fun parseWebIllust_parses_object_tags_and_thumb() {
        val body = """
            {"body":{"id":"555","title":"详情","userName":"作者","userId":"66",
             "tags":{"tags":[{"tag":"初音ミク"},{"tag":""}]},
             "width":1000,"height":1500,"viewCount":900,
             "urls":{"thumb":"https://i.pximg.net/t.jpg"},"bookmarkCount":77}}
        """.trimIndent()
        val illust = PixivParsers.parseWebIllust(body)
        assertEquals(555L, illust?.id)
        assertEquals(1, illust?.rank)
        assertEquals("详情", illust?.title)
        assertEquals("作者", illust?.userName)
        assertEquals(66L, illust?.userId)
        assertEquals(listOf("初音ミク"), illust?.tags)
        assertEquals(900, illust?.viewCount)
        assertEquals("https://i.pximg.net/t.jpg", illust?.thumbUrl)
        assertEquals(77, illust?.bookmarkCount)
    }

    @Test
    fun parseWebIllust_parses_commentCount() {
        val body = """
            {"body":{"id":"901","title":"评论数","userId":"1","userName":"作者",
             "commentCount":128,"tags":{"tags":[]},"urls":{"thumb":"https://i.pximg.net/t.jpg"}}}
        """.trimIndent()
        assertEquals(128, PixivParsers.parseWebIllust(body)?.commentCount)
        // 没带 commentCount 的响应按 0 处理
        val plain = """{"body":{"id":"902","title":"无评论数","tags":{"tags":[]}}}"""
        assertEquals(0, PixivParsers.parseWebIllust(plain)?.commentCount)
    }

    /**
     * 回归：`seriesNavData` 无系列时是 JSON null。
     * 以前直接 getAsJsonObject 会 ClassCastException，被上层 runCatching 吞掉后
     * 整条详情都解析失败 —— 页码、发布时间、点赞、简介全丢，只剩列表里的旧字段。
     */
    @Test
    fun parseWebIllust_tolerates_null_seriesNavData() {
        val body = """
            {"body":{"id":"777","title":"多页","userId":"88","userName":"作者",
             "pageCount":3,"likeCount":646,"createDate":"2026-05-29T12:35:00+00:00",
             "xRestrict":1,"aiType":2,"illustComment":"<p>简介<br />换行</p>",
             "seriesNavData":null,
             "tags":{"tags":[]},"urls":{"thumb":"https://i.pximg.net/t.jpg"}}}
        """.trimIndent()
        val illust = PixivParsers.parseWebIllust(body)
        assertEquals(3, illust?.pageCount)
        assertEquals(646, illust?.likeCount)
        assertEquals("2026-05-29", illust?.createDateLabel)
        assertEquals("R-18", illust?.ratingLabel)
        assertEquals(2, illust?.aiType)
        assertEquals(0L, illust?.seriesId)
        assertNull(illust?.seriesLabel)
    }

    @Test
    fun parseWebIllust_reads_official_title_and_caption_translation() {
        val body = """
            {"body":{"id":"888","title":"テスト","userName":"作者","userId":"99",
             "illustComment":"<p>説明</p>","seriesNavData":null,
             "titleCaptionTranslation":{"workTitle":"测试标题","workCaption":"测试简介"},
             "tags":{"tags":[]},"urls":{"thumb":"https://i.pximg.net/t.jpg"}}}
        """.trimIndent()
        val illust = PixivParsers.parseWebIllust(body)
        assertEquals("测试标题", illust?.titleTranslation)
        assertEquals("测试简介", illust?.captionTranslation)
    }

    @Test
    fun parseWebIllust_official_translation_may_be_null() {
        val body = """
            {"body":{"id":"889","title":"テスト","userId":"99","userName":"作者",
             "titleCaptionTranslation":{"workTitle":null,"workCaption":null},
             "seriesNavData":null,"tags":{"tags":[]},"urls":{"thumb":"https://i.pximg.net/t.jpg"}}}
        """.trimIndent()
        val illust = PixivParsers.parseWebIllust(body)
        assertEquals("", illust?.titleTranslation)
        assertEquals("", illust?.captionTranslation)
    }

    @Test
    fun parseWebIllust_missing_body_or_zero_id_returns_null() {
        assertNull(PixivParsers.parseWebIllust("{}"))
        assertNull(PixivParsers.parseWebIllust("""{"error":true}"""))
        assertNull(PixivParsers.parseWebIllust("""{"body":{"id":"0","title":"x"}}"""))
        assertNull(PixivParsers.parseWebIllust("""{"body":{"title":"无 id"}}"""))
    }

    // ── 标签 / 用户 / 头像 ─────────────────────────────────────────────────

    @Test
    fun parseTrendingTags_parses_tag_names() {
        val body = """{"trend_tags":[{"tag":"A","translated_name":"a"},{"tag":"B"}]}"""
        assertEquals(listOf("A", "B"), PixivParsers.parseTrendingTags(body))
        assertTrue(PixivParsers.parseTrendingTags("{}").isEmpty())
    }

    @Test
    fun parseUserPreviews_parses_user_fields() {
        val body = """
            {"user_previews":[{"user":{"id":5,"name":"画师",
             "profile_image_urls":{"medium":"https://i.pximg.net/m.jpg","px_170x170":"https://i.pximg.net/u.jpg"}}}]}
        """.trimIndent()
        val users = PixivParsers.parseUserPreviews(body)
        assertEquals(1, users.size)
        assertEquals(5L, users[0].userId)
        assertEquals("画师", users[0].name)
        assertEquals("https://i.pximg.net/m.jpg", users[0].avatarUrl)
        // 没有 medium 时退回 px_170x170
        val fallback = PixivParsers.parseUserPreviews(
            """{"user_previews":[{"user":{"id":5,"name":"画师","profile_image_urls":{"px_170x170":"https://i.pximg.net/u.jpg"}}}]}""",
        )
        assertEquals("https://i.pximg.net/u.jpg", fallback[0].avatarUrl)
        assertEquals(null, users[0].isFollowed)
        val followed = PixivParsers.parseUserPreviews(
            """{"user_previews":[{"user":{"id":5,"name":"画师","is_followed":true,"profile_image_urls":{}}},
               {"user":{"id":6,"name":"没关注","is_followed":false,"profile_image_urls":{}}}]}""",
        )
        assertEquals(listOf(true, false), followed.map { it.isFollowed })
        assertTrue(PixivParsers.parseUserPreviews("{}").isEmpty())
    }

    @Test
    fun parseUserPreviews_reads_work_previews_fallback_to_novels() {
        val body = """
            {"user_previews":[
              {"user":{"id":5,"name":"画师","profile_image_urls":{"px_170x170":"https://i.pximg.net/u.jpg"}},
               "illusts":[
                 {"id":"1","image_urls":{"square_medium":"https://i.pximg.net/s1.jpg","medium":"https://i.pximg.net/m1.jpg"}},
                 {"id":"2","image_urls":{"square_medium":"https://i.pximg.net/s2.jpg"}},
                 {"id":"3","image_urls":{"large":"https://i.pximg.net/l3.jpg"}},
                 {"id":"4","image_urls":{"medium":"https://i.pximg.net/m4.jpg"}}
               ]},
              {"user":{"id":6,"name":"只发小说","profile_image_urls":{"px_170x170":""}},
               "illusts":[],"novels":[{"id":"9","image_urls":{"medium":"https://i.pximg.net/n9.jpg"}}]}
            ]}
        """.trimIndent()
        val users = PixivParsers.parseUserPreviews(body)
        assertEquals(
            listOf("https://i.pximg.net/m1.jpg", "https://i.pximg.net/s2.jpg", "https://i.pximg.net/l3.jpg"),
            users[0].previews.map { it.url },
        )
        assertEquals(listOf("https://i.pximg.net/n9.jpg"), users[1].previews.map { it.url })
    }

    @Test
    fun parseUserPreviews_marks_r18_preview_rating() {
        val body = """
            {"user_previews":[{"user":{"id":5,"name":"画师","profile_image_urls":{"medium":"https://i.pximg.net/m.jpg"}},
             "illusts":[
               {"id":"1","x_restrict":1,"image_urls":{"medium":"https://i.pximg.net/r18.jpg"}},
               {"id":"2","tags":[{"name":"R-18G"}],"image_urls":{"medium":"https://i.pximg.net/r18g.jpg"}},
               {"id":"3","image_urls":{"medium":"https://i.pximg.net/safe.jpg"}}
             ]}]}
        """.trimIndent()
        val previews = PixivParsers.parseUserPreviews(body)[0].previews
        assertEquals(listOf(1, 2, 0), previews.map { it.rating })
    }

    @Test
    fun malformedPreviewPageCountPreservesUsersAndOtherThumbnails() {
        val body = """
            {"user_previews":[
              {"user":{"id":1},"illusts":[
                {"page_count":"","image_urls":{"medium":"a"}},
                {"page_count":{},"image_urls":{"medium":"b"}},
                {"page_count":9,"image_urls":{"medium":"c"}}
              ]},
              {"user":{"id":2},"illusts":[
                {"page_count":2.5,"image_urls":{"medium":"d"}},
                {"page_count":-2,"image_urls":{"medium":"e"}},
                {"page_count":2147483649,"image_urls":{"medium":"f"}}
              ]}
            ]}
        """.trimIndent()
        val users = PixivParsers.parseUserPreviews(body)
        assertEquals(listOf(1L, 2L), users.map { it.userId })
        assertEquals(listOf(1, 1, 9), users.first().previews.map { it.pageCount })
        assertEquals(listOf(1, 1, 1), users.last().previews.map { it.pageCount })
    }

    @Test
    fun parseUserPreviews_reads_pages_for_illusts_only() {
        val body = """
            {"user_previews":[
              {"user":{"id":5,"name":"画师","profile_image_urls":{}},
               "illusts":[
                 {"id":"1","page_count":7,"image_urls":{"medium":"https://i.pximg.net/p7.jpg"}},
                 {"id":"2","page_count":"12","image_urls":{"medium":"https://i.pximg.net/p12.jpg"}},
                 {"id":"3","image_urls":{"medium":"https://i.pximg.net/p1.jpg"}}
               ]},
              {"user":{"id":6,"name":"只发小说","profile_image_urls":{}},
               "illusts":[],"novels":[
                 {"id":"9","page_count":99,"image_urls":{"medium":"https://i.pximg.net/n9.jpg"}}
               ]}
            ]}
        """.trimIndent()
        val users = PixivParsers.parseUserPreviews(body)
        assertEquals(listOf(7, 12, 1), users[0].previews.map { it.pageCount })
        // 小说没有插画页数，即使接口返回 page_count 也不能显示成 P 数
        assertEquals(listOf(1), users[1].previews.map { it.pageCount })
    }

    @Test
    fun parseUserAvatar_parses_body_image() {
        assertEquals(
            "https://i.pximg.net/av.jpg",
            PixivParsers.parseUserAvatar("""{"body":{"image":"https://i.pximg.net/av.jpg"}}"""),
        )
        assertEquals("", PixivParsers.parseUserAvatar("""{"body":{}}"""))
        assertEquals("", PixivParsers.parseUserAvatar("{}"))
    }

    @Test
    fun parseAppIllusts_keeps_manga_type_and_page_count() {
        val body = """
            {"illusts":[
              {"id":1,"title":"manga","illustType":1,"pageCount":6,"width":800,"height":1200,
               "total_view":10,"total_bookmarks":20,"user":{"id":9,"name":"u"},
               "image_urls":{"medium":"https://i.pximg.net/c/540x540/img-master/a_p0_master1200.jpg"}},
              {"id":2,"title":"illust","illustType":0,"pageCount":1,"width":800,"height":1200,
               "total_view":1,"total_bookmarks":2,"user":{"id":9,"name":"u"},
               "image_urls":{"medium":"https://i.pximg.net/c/540x540/img-master/b_p0_master1200.jpg"}}
            ]}
        """.trimIndent()
        val items = PixivParsers.parseAppRanking(body)
        assertEquals(2, items.size)
        assertTrue(items[0].isManga)
        assertEquals(6, items[0].pageCount)
        assertEquals("6P", items[0].pageLabel)
        assertFalse(items[1].isManga)
        assertNull(items[1].pageLabel)
    }

    @Test
    fun parseRankingWeb_accepts_string_page_count() {
        val body = """
            {"contents":[
              {"rank":1,"illust_id":3,"title":"t","user_name":"u","user_id":1,"tags":[],
               "width":800,"height":1200,"view_count":0,"illust_type":1,"illust_page_count":"12",
               "url":"https://i.pximg.net/c/240x480/img-master/c_p0_master1200.jpg","bookmark_count":5}
            ]}
        """.trimIndent()
        val items = PixivParsers.parseRankingWeb(body)
        assertEquals(1, items.size)
        assertEquals(1, items[0].type)
        assertEquals(12, items[0].pageCount)
        assertEquals("12P", items[0].pageLabel)
    }

    // ── 三态过滤依赖的分级字段 ─────────────────────────────────────────────

    @Test
    fun parseAppRanking_reads_x_restrict_and_ai_type() {
        val body = """{"illusts":[{"id":1,"x_restrict":2,"ai_type":2,"width":1,"height":1,"image_urls":{}}]}"""
        val illust = PixivParsers.parseAppRanking(body).single()
        assertEquals(2, illust.xRestrict)
        assertEquals(2, illust.aiType)
    }

    @Test
    fun parseWebSearch_reads_camel_case_rating_fields() {
        val body = """{"body":{"illustManga":{"data":[{"id":"9","xRestrict":1,"aiType":1,
            "width":1,"height":1,"url":"https://i.pximg.net/x.jpg"}]}}}"""
        val illust = PixivParsers.parseWebSearch(body).single()
        assertEquals(1, illust.xRestrict)
        assertEquals(1, illust.aiType)
    }

    @Test
    fun parseTrendingTagPreviews_reads_official_preview_images() {
        val body = """
            {"trend_tags":[
              {"tag":"初音ミク","translated_name":"初音未来","illust":{"id":"1","image_urls":{"px_170":"https://i.pximg.net/170.jpg","px_540":"https://i.pximg.net/540.jpg"}}},
              {"tag":"短編","novel":{"id":"2","image_urls":{"px_360":"https://i.pximg.net/n360.jpg"}}},
              {"tag":"没有预览"}
            ]}
        """.trimIndent()
        val list = PixivParsers.parseTrendingTagPreviews(body)
        assertEquals(listOf("初音ミク", "短編", "没有预览"), list.map { it.tag })
        assertEquals("https://i.pximg.net/540.jpg", list[0].thumbUrl)
        assertEquals("https://i.pximg.net/n360.jpg", list[1].thumbUrl)
        assertEquals("", list[2].thumbUrl)
        assertEquals(0, list[0].rating)
        assertEquals(listOf("初音ミク", "短編", "没有预览"), PixivParsers.parseTrendingTags(body))
    }

    @Test
    fun parseTrendingTagPreviews_reads_preview_rating() {
        val body = """
            {"trend_tags":[
              {"tag":"A","illust":{"id":"1","x_restrict":1,"image_urls":{"px_540":"https://i.pximg.net/a.jpg"}}},
              {"tag":"B","novel":{"id":"2","tags":[{"name":"R-18G"}],"image_urls":{"px_540":"https://i.pximg.net/b.jpg"}}},
              {"tag":"C","illust":{"id":"3","image_urls":{"px_540":"https://i.pximg.net/c.jpg"}}}
            ]}
        """.trimIndent()
        val list = PixivParsers.parseTrendingTagPreviews(body)
        assertEquals(listOf(1, 2, 0), list.map { it.rating })
    }

    @Test
    fun parseRecommendedUsers_reads_user_previews_and_next_url() {
        val body = """
            {"user_previews":[
              {"user":{"id":7,"name":"A","profile_image_urls":{"px_170x170":"https://i.pximg.net/a.jpg"}}},
              {"user":{"id":8,"name":"B","profile_image_urls":{"px_170x170":""}}}
            ],"next_url":"https://app-api.pixiv.net/v1/user/recommended?filter=for_android&offset=30"}
        """.trimIndent()
        val batch = PixivParsers.parseRecommendedUsers(body)
        assertEquals(listOf(7L, 8L), batch.users.map { it.userId })
        assertEquals("https://i.pximg.net/a.jpg", batch.users[0].avatarUrl)
        assertEquals("https://app-api.pixiv.net/v1/user/recommended?filter=for_android&offset=30", batch.nextUrl)
        assertTrue(PixivParsers.parseRecommendedUsers("{}").users.isEmpty())
    }

    @Test
    fun appFeedPreservesAnimationSeriesAndMuteFieldsWithoutWebDetail() {
        val works = PixivParsers.parseAppRanking(
            """{"illusts":[{"id":11,"type":"ugoira","series":null,"tags":null},
                {"id":12,"type":"manga","page_count":"7","tags":["雲",{"name":"猫"},null],
                "illust_ai_type":2,"series":{"id":"42","title":"四季","order":5}}]}""",
        )
        assertTrue(works[0].isUgoira)
        assertTrue(works[1].isManga)
        assertEquals(7, works[1].pageCount)
        assertEquals(42L, works[1].seriesId)
        assertEquals("四季", works[1].seriesTitle)
        assertEquals(5, works[1].seriesOrder)
        assertEquals(2, works[1].aiType)
        assertEquals(listOf("雲", "猫"), works[1].tags)
    }

    @Test
    fun userWorkTotalCountsIllustsMangaAndNovels() {
        val body = """
            {"body":{"illusts":{"1":{},"2":{},"3":{}},"manga":{"4":{}},"novels":{"5":{},"6":{}}}}
        """.trimIndent()
        assertEquals(6, PixivParsers.parseUserWorkTotal(body))
        assertEquals(3, PixivParsers.parseUserWorkTotal("""{"body":{"illusts":{"1":{},"2":{},"3":{}}}}"""))
        assertEquals(0, PixivParsers.parseUserWorkTotal("not json"))
        assertEquals(0, PixivParsers.parseUserWorkTotal("{}"))
    }

    @Test
    fun tagCandidatesReadOriginalAndTranslation() {
        val body = """
            {"candidates":[
              {"tag_name":"バーチャルYouTuber","access_count":"9402232263","tag_translation":"虚拟主播","type":"tag_translation"},
              {"tag_name":"VTuber","access_count":"6838285147","tag_translation":"虚拟主播","type":"tag_translation"},
              {"tag_name":"初音ミク","access_count":"1","type":"prefix"},
              {"tag_name":"初音ミク","type":"prefix"},
              {"tag_name":""}
            ]}
        """.trimIndent()
        val list = PixivParsers.parseTagCandidates(body)
        assertEquals(3, list.size)
        assertEquals(TagCandidate("バーチャルYouTuber", "虚拟主播", "tag_translation"), list[0])
        assertEquals("虚拟主播", list[1].translation)
        assertEquals("", list[2].translation)
        assertEquals(emptyList<TagCandidate>(), PixivParsers.parseTagCandidates("not json"))
        assertEquals(emptyList<TagCandidate>(), PixivParsers.parseTagCandidates("""{"candidates":[]}"""))
    }

    @Test
    fun parseFollowDetailReadsNestedAndTopLevelFlag() {
        // app-api 的真实响应：is_followed 包在 follow_detail 里
        assertEquals(true, PixivParsers.parseFollowDetail("""{"follow_detail":{"is_followed":true}}"""))
        assertEquals(false, PixivParsers.parseFollowDetail("""{"follow_detail":{"is_followed":false}}"""))
        assertEquals(true, PixivParsers.parseFollowDetail("""{"error":false,"body":{"is_followed":true}}"""))
        assertEquals(false, PixivParsers.parseFollowDetail("""{"body":{"is_followed":false}}"""))
        assertEquals(true, PixivParsers.parseFollowDetail("""{"is_followed":true}"""))
        assertNull(PixivParsers.parseFollowDetail("""{"follow_detail":{}}"""))
        assertNull(PixivParsers.parseFollowDetail("""{"body":{}}"""))
        assertNull(PixivParsers.parseFollowDetail("not json"))
        assertNull(PixivParsers.parseFollowDetail(""))
    }

    @Test
    fun parseAppIllustDetailFillsTitleAndThumbAndDetectsPlaceholder() {
        val body = """{"illust":{"id":153832954,"title":"うちの会社の代表が山に籠って出てきません",
            "user":{"id":25825853,"name":"露々々木もげら"},"width":903,"height":826,
            "total_view":53867,"total_bookmarks":1577,"page_count":3,"x_restrict":0,
            "image_urls":{"medium":"https://i.pximg.net/c/540x540_70/img-master/153832954_p0_master1200.jpg"},
            "tags":[{"name":"創作男女"}]}}"""
        val detail = checkNotNull(PixivParsers.parseAppIllustDetail(body))
        assertEquals(153832954L, detail.id)
        assertEquals("うちの会社の代表が山に籠って出てきません", detail.title)
        assertEquals("露々々木もげら", detail.userName)
        assertEquals(25825853L, detail.userId)
        assertEquals(53867, detail.viewCount)
        assertEquals(1577, detail.bookmarkCount)
        assertEquals(listOf("創作男女"), detail.tags)
        assertFalse(PixivParsers.isWebPlaceholder(detail))
        assertNull(PixivParsers.parseAppIllustDetail("""{"illust":{"id":0}}"""))
        assertNull(PixivParsers.parseAppIllustDetail(""))
        assertNull(PixivParsers.parseAppIllustDetail("""{"novel":{"id":1}}"""))

        val placeholder = Illust(
            rank = 1, id = 153832954, title = "", userName = "", userId = 0, tags = emptyList(),
            width = 0, height = 0, viewCount = 0, thumbUrl = "",
        )
        assertTrue(PixivParsers.isWebPlaceholder(placeholder))
    }
}
