package com.nexio.pixiv.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** [NovelParsers] 的纯 JVM 单测：字段口径、`<br />` 清洗、正文取 `content`。 */
class NovelTest : LocalizedTest() {

    @Test
    fun parseSearch_reads_list_fields() {
        val body = """
            {"body":{"novel":{"data":[
              {"id":"29900720","title":"可怕的发情期！","userName":"作者","userId":"111",
               "description":"第一行<br />第二行","tags":["纯爱","猫耳"],"textCount":5613,
               "bookmarkCount":7,"url":"https://i.pximg.net/c/600x600/novel-cover-master/a_master1200.jpg",
               "createDate":"2026-12-16T12:40:41+09:00","isOriginal":true}
            ]}}}
        """.trimIndent()
        val items = NovelParsers.parseSearch(body)
        assertEquals(1, items.size)
        val novel = items[0]
        assertEquals(29900720L, novel.id)
        assertEquals("可怕的发情期！", novel.title)
        assertEquals("第一行\n第二行", novel.description)
        assertEquals(listOf("纯爱", "猫耳"), novel.tags)
        assertEquals(5613, novel.textCount)
        assertEquals("5613 字", novel.charLabel)
        assertTrue(novel.isOriginal)
    }

    @Test
    fun parseDetail_reads_content_and_series() {
        val body = """
            {"body":{"id":"29900720","title":"可怕的发情期！","userName":"作者","userId":"111",
              "description":"说明<br />文字","content":"正文第一段\n\n正文第二段",
              "characterCount":5613,"readingTime":841,"bookmarkCount":7,"viewCount":1234,
              "url":"https://i.pximg.net/c/600x600/novel-cover-master/a_master1200.jpg",
              "tags":{"tags":[{"tag":"纯爱"},{"tag":"猫耳"}]},
              "seriesNavData":{"seriesId":16767031,"title":"系列名","order":4}}}
        """.trimIndent()
        val novel = NovelParsers.parseDetail(body)
        requireNotNull(novel)
        assertEquals("正文第一段\n\n正文第二段", novel.content)
        assertEquals(5613, novel.characterCount)
        assertEquals(14, novel.readMinutes)
        assertEquals(listOf("纯爱", "猫耳"), novel.tags)
        assertEquals(16767031L, novel.seriesId)
        assertEquals("系列名", novel.seriesTitle)
        assertEquals(4, novel.seriesOrder)
        assertEquals("说明\n文字", novel.description)
    }

    @Test
    fun parseDetail_reads_official_tag_translations() {
        val body = """
            {"body":{"id":"29900720","title":"标题","userName":"作者","userId":"111",
              "content":"正文",
              "tags":{"tags":[
                {"tag":"魔入間【夢】","translation":{"en":"求更多后续"}},
                {"tag":"純愛"},
                {"tag":"純愛","translation":{"en":"純愛"}}
              ]}}}
        """.trimIndent()
        val novel = requireNotNull(NovelParsers.parseDetail(body))
        assertEquals(listOf("魔入間【夢】", "純愛", "純愛"), novel.tags)
        assertEquals(mapOf("魔入間【夢】" to "求更多后续"), novel.tagTranslations)
        assertTrue(NovelParsers.parseSearch("{}").isEmpty())
    }

    @Test
    fun parseUserNovelIds_sorts_newest_first_and_skips_junk() {
        val body = """
            {"error":false,"body":{"illusts":{"122483416":null},"novels":{"29923377":null,"29865840":null,"bad":null}}}
        """.trimIndent()
        assertEquals(listOf(29923377L, 29865840L), NovelParsers.parseUserNovelIds(body))
        assertTrue(NovelParsers.parseUserNovelIds("{}").isEmpty())
        assertTrue(NovelParsers.parseUserNovelIds("oops").isEmpty())
    }

    @Test
    fun author_novel_ids_distinguish_empty_profiles_from_failed_requests() {
        assertEquals(emptyList<Long>(), NovelParsers.userNovelIdsOrNull("""{"body":{"novels":[]}}"""))
        assertEquals(emptyList<Long>(), NovelParsers.userNovelIdsOrNull("""{"body":{"novels":{}}}"""))
        assertNull(NovelParsers.userNovelIdsOrNull("""{"error":true,"body":{"novels":[]}}"""))
        assertNull(NovelParsers.userNovelIdsOrNull("""{"body":{}}"""))
        assertNull(NovelParsers.userNovelIdsOrNull("oops"))
    }

    @Test
    fun parseUserNovels_reads_works_map_in_request_order() {
        val body = """
            {"error":false,"body":{"works":{
              "29865840":{"id":"29865840","title":"旧篇","userName":"アミ","userId":"23917949",
                "url":"https://i.pximg.net/a.jpg","tags":["夢術廻戦","HQ夢"],"textCount":8480,"readingTime":1017,
                "bookmarkCount":12,"description":"说明<br />换行","createDate":"2026-07-25T06:29:48+09:00",
                "isOriginal":false,"xRestrict":0,"seriesId":"16836740","seriesTitle":"魔入間詰め","seriesContentOrder":7},
              "29923377":{"id":"29923377","title":"新篇","userName":"アミ","userId":"23917949",
                "url":"https://i.pximg.net/b.jpg","tags":["魔入間【夢】"],"textCount":14606,"readingTime":1752,
                "bookmarkCount":823,"description":"简介","createDate":"2026-12-19T06:19:31+09:00",
                "isOriginal":false,"seriesId":"","seriesTitle":"","seriesContentOrder":0}
            }}}
        """.trimIndent()
        val list = NovelParsers.parseUserNovels(body, listOf(29923377L, 29865840L, 999L))
        assertEquals(listOf(29923377L, 29865840L), list.map { it.id })
        val first = list[0]
        assertEquals("新篇", first.title)
        assertEquals("アミ", first.userName)
        assertEquals(23917949L, first.userId)
        assertEquals(14606, first.characterCount)
        assertEquals("14606 字", first.charLabel)
        assertEquals(29, first.readMinutes)
        assertEquals(823, first.bookmarkCount)
        assertEquals("https://i.pximg.net/b.jpg", first.coverUrl)
        assertNull(first.seriesRef)
        val second = list[1]
        assertEquals("说明\n换行", second.description)
        assertEquals(listOf("夢術廻戦", "HQ夢"), second.tags)
        assertEquals(16836740L, second.seriesRef?.id)
        assertEquals("魔入間詰め", second.seriesTitle)
        assertEquals(7, second.seriesOrder)
        assertTrue(NovelParsers.parseUserNovels("{}", listOf(1L)).isEmpty())
    }

    @Test
    fun parseAppNovels_reads_app_api_fields_and_next_url() {
        val body = """
            {"novels":[
              {"id":29923377,"title":"新篇","caption":"简介<br />第二行","x_restrict":0,"is_original":false,
               "image_urls":{"square_medium":"https://i.pximg.net/sq.jpg","medium":"https://i.pximg.net/md.jpg"},
               "create_date":"2026-12-19T06:19:31+09:00",
               "tags":[{"name":"魔入間【夢】","translated_name":"魔入间【梦】"},{"name":"猫"}],
               "text_length":14606,"user":{"id":"23917949","name":"アミ"},
               "series":{"id":"16836740","title":"魔入間詰め"},
               "total_bookmarks":823,"total_view":12345}
            ],
            "next_url":"https://app-api.pixiv.net/v1/novel/recommended?offset=30"}
        """.trimIndent()
        val batch = NovelParsers.parseAppNovels(body)
        assertEquals(1, batch.items.size)
        val novel = batch.items[0]
        assertEquals(29923377L, novel.id)
        assertEquals("新篇", novel.title)
        assertEquals("アミ", novel.userName)
        assertEquals(23917949L, novel.userId)
        assertEquals("https://i.pximg.net/md.jpg", novel.coverUrl)
        assertEquals(listOf("魔入間【夢】", "猫"), novel.tags)
        assertEquals(mapOf("魔入間【夢】" to "魔入间【梦】"), novel.tagTranslations)
        assertEquals(14606, novel.characterCount)
        assertEquals("14606 字", novel.charLabel)
        assertEquals(823, novel.bookmarkCount)
        assertEquals(12345, novel.viewCount)
        assertEquals("简介\n第二行", novel.description)
        assertEquals(16836740L, novel.seriesRef?.id)
        assertEquals("魔入間詰め", novel.seriesTitle)
        assertEquals("https://app-api.pixiv.net/v1/novel/recommended?offset=30", batch.nextUrl)
        assertTrue(NovelParsers.parseAppNovels("{}").items.isEmpty())
    }

    @Test
    fun parseCachedAppNovelBatch_reads_shared_cache_and_rejects_unsafe_next_url() {
        val body = """
            {"novels":[
              {"id":"29923377","title":"新篇","image_urls":{"medium":"https://i.pximg.net/md.jpg"},
               "user":{"id":"1","name":"アミ"},"tags":[{"name":"猫"}],"text_length":1200,"total_bookmarks":12}
            ],"next_url":"https://app-api.pixiv.net/v1/search/novel?offset=30"}
        """.trimIndent()
        val batch = NovelParsers.parseCachedAppNovelBatch(body)
        assertNotNull(batch)
        assertEquals(1, batch!!.items.size)
        assertEquals(29923377L, batch.items[0].id)
        assertEquals("https://app-api.pixiv.net/v1/search/novel?offset=30", batch.nextUrl)

        // 外部域名的游标会让借来的 token 被带走：整页视作不可用
        val external = body.replace(
            "https://app-api.pixiv.net/v1/search/novel?offset=30",
            "https://evil.example.com/v1/search/novel?offset=30",
        )
        assertNull(NovelParsers.parseCachedAppNovelBatch(external))
        assertNull(NovelParsers.parseCachedAppNovelBatch("{}"))
        assertNull(NovelParsers.parseCachedAppNovelBatch("not json"))
        // 没有 next_url 的最后一页仍然有效
        val last = NovelParsers.parseCachedAppNovelBatch("""{"novels":[{"id":"1","title":"t"}]}""")
        assertNotNull(last)
        assertNull(last!!.nextUrl)
    }

    @Test
    fun parseDetail_returns_null_for_empty_body() {
        assertNull(NovelParsers.parseDetail("{}"))
        assertNull(NovelParsers.parseDetail("not json"))
        assertTrue(NovelParsers.parseSearch("{}").isEmpty())
    }

    @Test
    fun parseWebviewNovel_reads_text_from_embedded_json() {
        val html = """
            <!DOCTYPE html><html><head><script>
            Object.defineProperty(window, 'pixiv', {
                value: {
                    novel:
            {"id":"22531487","title":"R-18 测试","userId":"32020681","coverUrl":"https://i.pximg.net/c/240x480_80/a.jpg",
             "tags":["R-18","百合"],"caption":"简介<br />第二行","cdate":"2026-12-20T10:00:00+09:00",
             "text":"第一段\n\n「括号 } 与引号 \" 都在字符串里」"},
                    isOwnWork: false,
                }
            });
        </script></head></html>
        """.trimIndent()
        val novel = requireNotNull(NovelParsers.parseWebviewNovel(html))
        assertEquals(22531487L, novel.id)
        assertEquals("R-18 测试", novel.title)
        assertEquals(32020681L, novel.userId)
        assertEquals(listOf("R-18", "百合"), novel.tags)
        assertEquals("简介\n第二行", novel.description)
        assertEquals("第一段\n\n「括号 } 与引号 \" 都在字符串里」", novel.content)
        assertEquals("https://i.pximg.net/c/240x480_80/a.jpg", novel.coverUrl)
    }

    @Test
    fun parseWebviewNovel_returns_null_without_novel_json() {
        assertNull(NovelParsers.parseWebviewNovel("<html><body>login required</body></html>"))
        assertNull(NovelParsers.parseWebviewNovel("novel: {broken"))
    }

    @Test
    fun mergeDetail_takes_blank_content_from_app() {
        val web = Novel(
            id = 22531487,
            title = "R-18 测试",
            userName = "作者",
            userId = 32020681,
            description = "简介",
            tags = listOf("R-18"),
            textCount = 0,
            bookmarkCount = 454,
            coverUrl = "",
            createDate = "",
            content = "",
        )
        val app = Novel(
            id = 22531487,
            title = "",
            userName = "",
            userId = 0,
            description = "",
            tags = emptyList(),
            textCount = 0,
            bookmarkCount = 0,
            coverUrl = "https://i.pximg.net/cover.jpg",
            createDate = "",
            content = "正文第一段",
        )
        val merged = requireNotNull(NovelParsers.mergeDetail(web, app))
        assertEquals("正文第一段", merged.content)
        assertEquals(454, merged.bookmarkCount)
        assertEquals("R-18 测试", merged.title)
        assertEquals("https://i.pximg.net/cover.jpg", merged.coverUrl)
        assertEquals(listOf("R-18"), merged.tags)
        assertEquals("正文第一段", requireNotNull(NovelParsers.mergeDetail(null, app)).content)
        assertEquals(454, requireNotNull(NovelParsers.mergeDetail(web, null)).bookmarkCount)
        assertNull(NovelParsers.mergeDetail(null, null))
    }

    @Test
    fun mergeDetail_keeps_web_content_when_present() {
        val web = Novel(
            id = 1,
            title = "a",
            userName = "u",
            userId = 1,
            description = "",
            tags = emptyList(),
            textCount = 0,
            bookmarkCount = 0,
            coverUrl = "",
            createDate = "",
            content = "网页正文",
        )
        val app = Novel(
            id = 1,
            title = "",
            userName = "",
            userId = 0,
            description = "",
            tags = emptyList(),
            textCount = 0,
            bookmarkCount = 0,
            coverUrl = "",
            createDate = "",
            content = "app 正文",
        )
        assertEquals("网页正文", requireNotNull(NovelParsers.mergeDetail(web, app)).content)
    }

    @Test
    fun parseDetail_reads_embedded_images_and_next_chapter() {
        val body = """
            {"body":{"id":"29900720","title":"标题","userName":"作者","userId":"111","content":"正文",
              "textEmbeddedImages":{
                "555":{"novelImageId":"555","width":600,"height":800,
                  "urls":{"480mw":"https://i.pximg.net/480.jpg","1200x1200":"https://i.pximg.net/1200.jpg"}}
              },
              "illusts":{
                "888":{"illust":{"images":{"medium":"https://i.pximg.net/m.jpg","original":"https://i.pximg.net/o.jpg"}}}
              },
              "seriesNavData":{"seriesId":100,"title":"系列","order":2,
                "next":{"id":"29900721","title":"下一话标题"}}}}
        """.trimIndent()
        val novel = requireNotNull(NovelParsers.parseDetail(body))
        assertEquals("https://i.pximg.net/480.jpg", novel.embeddedImages["555"]?.displayUrl)
        assertEquals("https://i.pximg.net/1200.jpg", novel.embeddedImages["555"]?.originalUrl)
        assertEquals(600, novel.embeddedImages["555"]?.width)
        assertEquals(0.75f, novel.embeddedImages["555"]?.aspectRatio ?: 0f, 0.0001f)
        assertEquals("https://i.pximg.net/m.jpg", novel.embeddedImages["888"]?.displayUrl)
        assertEquals("https://i.pximg.net/o.jpg", novel.embeddedImages["888"]?.originalUrl)
        assertEquals(29900721L, novel.nextNovelId)
        assertEquals("下一话标题", novel.nextNovelTitle)
        assertTrue(!novel.seriesLatest)

        val lastBody = """
            {"body":{"id":"29900721","title":"标题","content":"正文",
              "seriesNavData":{"seriesId":100,"title":"系列","order":3,"next":null}}}
        """.trimIndent()
        val last = requireNotNull(NovelParsers.parseDetail(lastBody))
        assertNull(last.nextNovelId)
        assertTrue(last.seriesLatest)

        // 老响应没有 next 字段时不能瞎判成最新话
        val oldBody = """
            {"body":{"id":"29900722","title":"标题","content":"正文",
              "seriesNavData":{"seriesId":100,"title":"系列","order":4}}}
        """.trimIndent()
        assertTrue(!requireNotNull(NovelParsers.parseDetail(oldBody)).seriesLatest)
    }

    @Test
    fun parseRankingWeb_reads_items_metadata_and_ranks() {
        val html = """
            <html><head><script id="__NEXT_DATA__" type="application/json">{"props":{"pageProps":{"assign":{
              "date":"2026年12月26日","display_a":{"page":1,"prev_date":"20261225","next_date":"20261227","next":2,
              "meta_ogp":{"title":"[2026.12.26] 小説 デイリーランキング"},"rank_a":[
                {"rank":"1","id":"29975205","title":"标题","user_id":"8167923","comment":"第一行<br />第二行",
                 "x_restrict":"1","is_original":"1","character_count":"21192","ai_type":"1","user_name":"猫丸",
                 "tag_a":["HQ夢","猫"],"url":"https://i.pximg.net/c/100x100/novel-cover-master/a_master1200.jpg",
                 "series_id":"0","series_title":null,"bookmark_count":"1775","reading_time":"2543"},
                {"rank":"2","id":"29986467","title":"第二","user_id":"1","comment":"","x_restrict":"0",
                 "is_original":"0","character_count":"100","ai_type":"2","user_name":"b","tag_a":[],
                 "url":"https://i.pximg.net/c/100x100/novel-cover-master/b_master1200.jpg",
                 "series_id":"12","series_title":"系列","bookmark_count":"20","reading_time":"60"}
              ]}}}}}</script></head></html>
        """.trimIndent()
        val page = NovelParsers.parseRankingWeb(html)
        assertEquals("20261226", page.date)
        assertEquals("20261225", page.prevDate)
        assertEquals("20261227", page.nextDate)
        assertTrue(page.hasNextPage)
        assertEquals(2, page.items.size)
        val first = page.items[0]
        assertEquals(1, first.rank)
        assertEquals("标题", first.title)
        assertEquals("猫丸", first.userName)
        assertEquals(8167923L, first.userId)
        assertEquals("第一行\n第二行", first.description)
        assertEquals(listOf("HQ夢", "猫"), first.tags)
        assertEquals("https://i.pximg.net/c/540x540_70/novel-cover-master/a_master1200.jpg", first.coverUrl)
        assertEquals(21192, first.characterCount)
        assertEquals(21192, first.textCount)
        assertEquals(1775, first.bookmarkCount)
        assertEquals(2543, first.readingTime)
        assertEquals(1, first.xRestrict)
        assertTrue(first.isOriginal)
        val second = page.items[1]
        assertEquals(2, second.rank)
        assertEquals(12L, second.seriesId)
        assertEquals("系列", second.seriesTitle)
        assertEquals(2, second.aiType)
        assertTrue(NovelParsers.parseRankingWeb("<html></html>").items.isEmpty())
    }

    @Test
    fun parseRankingWeb_reads_rank_a_object_form_used_by_daily_ranking() {
        // 桌面 UA 拿到的日榜 HTML 里 rank_a 是 {"0": {...}, "1": {...}} 对象，不是数组
        val html = """
            <script id="__NEXT_DATA__" type="application/json">{"props":{"pageProps":{"assign":{"date":"2026年12月31日","display_a":{"page":1,"prev_date":"20261230","next_date":null,"next":2,"rank_a":{"0":{"rank":1,"id":"30028680","title":"第一","user_id":"76784692","comment":"简介","x_restrict":"0","is_original":"0","character_count":"8082","ai_type":"1","user_name":"作者一","tag_a":["猫"],"url":"https://i.pximg.net/c/100x100/novel-cover-master/a_master1200.jpg","series_id":16576920,"series_title":"系列","bookmark_count":1137,"reading_time":969},"1":{"rank":2,"id":"30000002","title":"第二","user_id":"1","comment":"","x_restrict":"1","is_original":"1","character_count":"100","ai_type":"2","user_name":"作者二","tag_a":[],"url":"https://i.pximg.net/c/100x100/novel-cover-master/b_master1200.jpg","series_id":0,"series_title":null,"bookmark_count":20,"reading_time":60}}}}}}}</script>
        """.trimIndent()
        val page = NovelParsers.parseRankingWeb(html)
        assertEquals(2, page.items.size)
        assertEquals(listOf(1, 2), page.items.map { it.rank })
        assertEquals(listOf(30028680L, 30000002L), page.items.map { it.id })
        assertEquals("第一", page.items[0].title)
        assertEquals(1137, page.items[0].bookmarkCount)
        assertEquals(969, page.items[0].readingTime)
        assertEquals(16576920L, page.items[0].seriesId)
        assertEquals("20261231", page.date)
        assertEquals("20261230", page.prevDate)
        assertNull(page.nextDate)
        assertTrue(page.hasNextPage)
    }

    @Test
    fun parseRankingWeb_reads_japanese_date_and_last_page() {
        val html = """
            <script id="__NEXT_DATA__" type="application/json">{"props":{"pageProps":{"assign":{
              "date":"2026年1月5日","display_a":{"page":2,"prev_date":"20261228","next_date":null,"next":null,
              "meta_ogp":{"title":"ランキング"},"rank_a":[]}}}}}</script>
        """.trimIndent()
        val page = NovelParsers.parseRankingWeb(html)
        assertEquals("20260105", page.date)
        assertEquals("20261228", page.prevDate)
        assertNull(page.nextDate)
        assertTrue(!page.hasNextPage)
    }

    @Test
    fun parseAppNovels_reads_x_restrict_and_ai_type_for_content_filter() {
        val body = """
            {"novels":[
              {"id":301,"title":"r18","x_restrict":1,"novel_ai_type":2,"tags":[{"name":"原创"}],
               "text_length":1000,"user":{"id":"1","name":"a"},"total_bookmarks":10},
              {"id":302,"title":"tag-r18g","x_restrict":0,"novel_ai_type":1,"tags":[{"name":"R-18G"}],
               "text_length":1000,"user":{"id":"2","name":"b"},"total_bookmarks":20}
            ],"next_url":"https://app-api.pixiv.net/v1/search/novel?word=test&offset=30"}
        """.trimIndent()
        val batch = requireNotNull(NovelParsers.parseCachedAppNovelBatch(body))
        assertEquals(2, batch.items.size)
        assertEquals(1, batch.items[0].xRestrict)
        assertEquals(2, batch.items[0].aiType)
        assertEquals(1, ContentFilter.ratingOf(batch.items[0]))
        assertEquals(0, batch.items[1].xRestrict)
        assertEquals(1, batch.items[1].aiType)
        assertEquals(2, ContentFilter.ratingOf(batch.items[1]))
    }
}
