package com.nexio.pixiv.data

import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 评论区与云端追更解析的纯 JVM 单测。 */
class CommentsTest : LocalizedTest() {

    private val rootsBody = """
        {"error":false,"message":"","body":{"comments":[
          {"userId":"76814531","userName":"kumono","pixivId":"user_mahg3383","isDeletedUser":false,
           "img":"https://s.pximg.net/common/images/no_profile.png","id":"181442533",
           "comment":"想看老师画优菈(heart)(heart)","stampId":null,"commentDate":"2024-08-07 17:56",
           "commentParentId":null,"commentUserId":"76814531","editable":false,"hasReplies":true,"translation":null},
          {"userId":"0","userName":"","pixivId":"","isDeletedUser":true,"img":"",
           "id":"181442534","comment":"写得真好","stampId":null,"commentDate":"2024-08-08 09:00",
           "commentParentId":null,"commentUserId":"0","editable":false,"hasReplies":false,"translation":null}
        ],"hasNext":true}}
    """.trimIndent()

    @Test
    fun parseComments_reads_items_and_hasNext() {
        val page = CommentsApi.parseComments(rootsBody)
        assertEquals(2, page.items.size)
        assertTrue(page.hasNext)
        val first = page.items[0]
        assertEquals(181442533L, first.id)
        assertEquals(76814531L, first.userId)
        assertEquals("kumono", first.userName)
        assertEquals("想看老师画优菈(heart)(heart)", first.text)
        assertEquals("2024-08-07 17:56", first.date)
        assertEquals("https://s.pximg.net/common/images/no_profile.png", first.avatarUrl)
        assertTrue(first.hasReplies)
        assertNull(first.replyToName)
        val second = page.items[1]
        assertEquals("已注销用户", second.userName)
        assertFalse(second.hasReplies)
    }

    @Test
    fun parseComments_reads_reply_target() {
        val body = """
            {"error":false,"message":"","body":{"comments":[
              {"userId":"13829843","userName":"千千結","img":"https://i.pximg.net/a.jpg","id":"161742792",
               "comment":"(normal2)","commentDate":"2023-08-20 00:35","commentRootId":"161597048",
               "commentParentId":"161597048","commentUserId":"13829843","replyToUserId":"4301639",
               "replyToUserName":"小夏","editable":false,"translation":null}
            ],"hasNext":false}}
        """.trimIndent()
        val page = CommentsApi.parseComments(body)
        assertEquals(1, page.items.size)
        assertFalse(page.hasNext)
        assertEquals("小夏", page.items[0].replyToName)
        assertFalse(page.items[0].hasReplies)
    }

    @Test
    fun parseComments_handles_error_and_missing_body() {
        assertTrue(runCatching { CommentsApi.parseComments("{\"error\":true,\"message\":\"404\",\"body\":[]}") }.isFailure)
        val noBody = CommentsApi.parseComments("{\"error\":false,\"body\":{}}")
        assertTrue(noBody.items.isEmpty())
        assertFalse(noBody.hasNext)
    }

    @Test
    fun parseComments_marks_closed_comments_as_closed_state() {
        val ja = CommentsApi.parseComments("{\"error\":true,\"message\":\"コメントは締め切られています\",\"body\":[]}")
        assertTrue(ja.closed)
        assertTrue(ja.items.isEmpty())
        assertFalse(ja.hasNext)

        val zh = CommentsApi.parseComments("{\"error\":true,\"message\":\"评论区已关闭\",\"body\":[]}")
        assertTrue(zh.closed)

        val flag = CommentsApi.parseComments(
            "{\"error\":false,\"message\":\"\",\"body\":{\"comments\":[],\"hasNext\":false,\"commentsClosed\":true}}",
        )
        assertTrue(flag.closed)
        assertTrue(flag.items.isEmpty())

        val open = CommentsApi.parseComments("{\"error\":false,\"message\":\"\",\"body\":{\"comments\":[],\"hasNext\":false}}")
        assertFalse(open.closed)
        assertTrue(CommentsApi.isCommentsClosedBody("{\"error\":true,\"message\":\"Comments are closed\"}"))
        assertFalse(CommentsApi.isCommentsClosedBody("{\"error\":true,\"message\":\"404\"}"))
    }

    @Test
    fun urls_match_pixiv_web_endpoints() {
        val prev = I18n.locale
        try {
            I18n.applyLocale(Locale.SIMPLIFIED_CHINESE)
            assertEquals(
                "https://www.pixiv.net/ajax/illusts/comments/roots?illust_id=120332388&offset=0&limit=30&lang=zh-CN",
                CommentsApi.rootsUrl(novel = false, id = 120332388L, offset = 0),
            )
            assertEquals(
                "https://www.pixiv.net/ajax/novels/comments/roots?novel_id=29980919&offset=30&limit=30&lang=zh-CN",
                CommentsApi.rootsUrl(novel = true, id = 29980919L, offset = 30),
            )
            assertEquals(
                "https://www.pixiv.net/ajax/illusts/comments/replies?comment_id=161742792&page=1",
                CommentsApi.repliesUrl(novel = false, commentId = 161742792L),
            )
            assertEquals(
                "https://www.pixiv.net/ajax/novels/comments/replies?comment_id=42&page=2",
                CommentsApi.repliesUrl(novel = true, commentId = 42L, page = 2),
            )
        } finally {
            I18n.applyLocale(prev)
        }
    }

    @Test
    fun watchlist_parseWatchedIds_accepts_numbers_and_strings() {
        val body = """
            {"error":false,"message":"","body":{"page":{"watchedSeriesIds":["1001",1002,1001]},
             "novelSeries":[]}}
        """.trimIndent()
        assertEquals(listOf(1001L, 1002L), WatchlistApi.parseWatchedIds(body))
        assertTrue(runCatching { WatchlistApi.parseWatchedIds("""{"error":false,"body":{}}""") }.isFailure)
        assertTrue(
            runCatching {
                WatchlistApi.parseWatchedIds("""{"error":false,"body":{"page":{"watchedSeriesIds":[1001,"bad"]}}}""")
            }.isFailure,
        )
    }

    @Test
    fun watchlist_parseWatchedIds_throws_on_api_error() {
        val failed = runCatching { WatchlistApi.parseWatchedIds("{\"error\":true,\"message\":\"need login\"}") }
        assertTrue(failed.isFailure)
    }

    @Test
    fun followNovels_url_stays_on_app_api() {
        assertEquals(
            "https://app-api.pixiv.net/v1/novel/follow?restrict=all",
            PixivUrls.followNovels(),
        )
        assertEquals(
            "https://app-api.pixiv.net/v1/novel/follow?restrict=all&offset=30",
            PixivUrls.followNovels("https://app-api.pixiv.net/v1/novel/follow?restrict=all&offset=30"),
        )
        // 别的域名的 next_url 一律回落首屏，不把账号令牌带出去
        assertEquals(
            "https://app-api.pixiv.net/v1/novel/follow?restrict=all",
            PixivUrls.followNovels("https://evil.example/v1/novel/follow?offset=30"),
        )
    }

    @Test
    fun parseComments_keeps_stamp_id_for_sticker_comment() {
        val body = """
            {"error":false,"message":"","body":{"comments":[
              {"userId":"1","userName":"Bobby","img":"","id":"9001","comment":"","stampId":"203",
               "commentDate":"2026-11-04 07:50","hasReplies":false}
            ],"hasNext":false}}
        """.trimIndent()
        val page = CommentsApi.parseComments(body)
        assertEquals(1, page.items.size)
        assertEquals("203", page.items[0].stampId)
        assertEquals("", page.items[0].text)
        assertEquals("https://s.pximg.net/common/images/stamp/generated-stamps/203_s.jpg", CommentsApi.stampUrl("203"))
    }

    @Test
    fun parseComments_plain_comment_has_no_stamp() {
        val page = CommentsApi.parseComments(rootsBody)
        assertNull(page.items[0].stampId)
    }

    @Test
    fun parseCsrfToken_reads_ssr_token() {
        val token = "56d0d08d0d7dcbff1f0ed77c4ad984d5"
        val html =
            """
            {"props":{"pageProps":{
                "serverSerializedPreloadedState":"{\"ads\":{\"config\":{}},\"api\":{\"token\":\"$token\",\"services\":{}}"}}}
            """.trimIndent()
        assertEquals(token, PixivWeb.parseCsrfToken(html))
        assertNull(PixivWeb.parseCsrfToken("<html>no token here</html>"))
    }

    @Test
    fun webLoginChecksTheAccountBeforeWriting() {
        val body = """{"error":false,"body":{"user_status":{"is_logged_in":true,"user_id":"123"}}}"""
        assertEquals(PixivWeb.WebLoginState.Ok, PixivWeb.parseLoginState(body, 123L))
        assertEquals(PixivWeb.WebLoginState.Mismatch(123L), PixivWeb.parseLoginState(body, 456L))
    }

    @Test
    fun parseStampSeries_reads_series_and_stamp_ids() {
        val body = "{\"error\":false,\"body\":{\"user_status\":{\"stamp_series\":[" +
            "{\"slug\":\"moemusume\",\"name\":\"萌え娘\",\"stamps\":[201,202,203]}," +
            "{\"slug\":\"kitsune\",\"name\":\"キツネ\",\"stamps\":[401]}]}}}"
        val list = CommentsApi.parseStampSeries(body)
        assertEquals(2, list.size)
        assertEquals("moemusume", list[0].slug)
        assertEquals("萌え娘", list[0].name)
        assertEquals(listOf("201", "202", "203"), list[0].stamps)
        assertEquals(emptyList<StampSeries>(), CommentsApi.parseStampSeries("{\"error\":true,\"body\":[]}"))
    }

    @Test
    fun commentFields_and_stampFields_shape() {
        assertEquals(
            listOf("type" to "comment", "illust_id" to "151", "author_user_id" to "7", "comment" to "hi"),
            CommentsApi.commentFields(novel = false, id = 151L, uid = 7L, text = "hi", parentId = null),
        )
        assertEquals(
            listOf(
                "type" to "comment",
                "novel_id" to "299",
                "author_user_id" to "7",
                "comment" to "hi",
                "parent_id" to "42",
            ),
            CommentsApi.commentFields(novel = true, id = 299L, uid = 7L, text = "hi", parentId = 42L),
        )
        assertEquals(
            listOf(
                "type" to "stamp",
                "illust_id" to "151",
                "author_user_id" to "7",
                "stamp_id" to "203",
                "parent_id" to "42",
            ),
            CommentsApi.stampFields(novel = false, id = 151L, uid = 7L, stampId = "203", parentId = 42L),
        )
        assertEquals(
            listOf("i_id" to "151", "del_id" to "181442533"),
            CommentsApi.deleteFields(151L, 181442533L),
        )
    }

    @Test
    fun commentFailureMessage_maps_common_errors() {
        val login = CommentsApi.commentFailureMessage(400, "请重新登录。如果出现的问题仍未解决，请重新启动浏览器。")
        assertTrue(login.second)
        assertTrue(login.first.contains("网页登录"))
        val empty = CommentsApi.commentFailureMessage(200, "コメント本文を入力してください")
        assertFalse(empty.second)
        assertEquals("评论内容不能为空喵", empty.first)
        assertTrue(CommentsApi.commentFailureMessage(404, "").first.contains("不存在"))
        assertTrue(CommentsApi.commentFailureMessage(429, "").first.contains("太快"))
        val other = CommentsApi.commentFailureMessage(200, "投稿者により制限されています")
        assertFalse(other.second)
        assertEquals("投稿者により制限されています", other.first)
    }
}
