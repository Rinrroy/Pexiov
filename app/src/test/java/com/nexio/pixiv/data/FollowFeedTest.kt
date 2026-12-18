package com.nexio.pixiv.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FollowFeedTest {
    private val endpoint = "https://app-api.pixiv.net/v2/illust/follow"
    private val next = "$endpoint?restrict=all&offset=30"
    private val work = """
        {"id":99,"title":"雨","type":"manga","page_count":"4","create_date":"2026-03-01T22:32:18+09:00",
         "user":{"id":"7","name":"森","profile_image_urls":{"medium":"https://i.pximg.net/avatar.jpg"}},
         "image_urls":{"medium":"https://i.pximg.net/99_p0_master1200.jpg"},"width":600,"height":900,
         "tags":[{"name":"R-18"}],"illust_ai_type":2,"total_bookmarks":105}
    """.trimIndent()

    private fun page(entries: String = work, url: String = next, offset: Int = 0) =
        FollowFeed.parse("""{"illusts":[$entries],"next_url":"$url"}""", offset)

    @Test
    fun buildsOnlyFixedAccountTimelineUrls() {
        assertEquals("$endpoint?restrict=all", FollowFeed.url(0))
        assertEquals(next, FollowFeed.url(30))
        assertTrue(runCatching { FollowFeed.url(-1) }.isFailure)
        assertEquals(30, page().nextOffset)
        assertEquals(30, page(url = "$next&filter=for_android").nextOffset)
        assertEquals(60, page(url = "$endpoint?offset=60&restrict=all", offset = 30).nextOffset)
        assertNull(FollowFeed.parse("""{"illusts":[$work],"next_url":null}""").nextOffset)
    }

    @Test
    fun rejectsForeignTargetsAndAmbiguousOrStaleCursors() {
        for (invalid in listOf(
            next.replace("https:", "http:"),
            next.replace("pixiv.net", "pixiv.net.example.org"),
            next.replace("pixiv.net", "pixiv.net:444"),
            next.replace("app-api", "guest@app-api"),
            next.replace("/v2/", "/v1/"),
            next.replace("follow?", "follow/../follow?"),
            next.replace("all", "private"),
            next.replace("restrict=all&", ""),
            "$next&offset=60",
            "$next&restrict=all",
            "$next&access_token=example",
            "$next&filter=other",
            "$next#fragment",
            next.replace("30", "-1"),
            next.replace("30", "0"),
            next.replace("30", "2147483648"),
            next.replace("30", "%33%30"),
            next.replace("30", "3.5"),
            "",
        )) {
            assertNull(invalid, page(url = invalid).nextOffset)
        }
        assertNull(page(offset = 30).nextOffset)
        assertNull(page(offset = 60).nextOffset)
        assertNull(page(entries = "").nextOffset)
    }

    @Test
    fun preservesPublicationDateCreatorPagesAndFilterMetadata() {
        val entry = page().entries.single()
        assertEquals("https://i.pximg.net/avatar.jpg", entry.avatarUrl)
        val item = entry.work
        assertEquals(7L, item.userId)
        assertEquals("森", item.userName)
        assertEquals("2026-03-01T22:32:18+09:00", item.createDate)
        assertEquals("4P", item.pageLabel)
        assertTrue(item.isManga)
        assertEquals(105, item.bookmarkCount)
        assertEquals(2, item.aiType)
        assertEquals(listOf("R-18"), item.tags)
        assertFalse(ContentFilter.visible(item))
        val restricted = page(work.replace("\"tags\":", "\"x_restrict\":2,\"tags\":"))
        assertEquals(2, restricted.entries.single().work.xRestrict)
    }

    @Test
    fun skipsHiddenAndInvalidEntriesButKeepsCursorForFilteredPages() {
        for (flag in listOf("\"visible\":false", "\"is_muted\":true", "\"is_muted\":1")) {
            val hidden = page(work.replace("\"id\":99", "\"id\":99,$flag"))
            assertTrue(hidden.entries.isEmpty())
            assertEquals(30, hidden.nextOffset)
        }
        assertTrue(page(work.replace("\"name\":", "\"is_muted\":true,\"name\":")).entries.isEmpty())
        val foreign = work.replace("99", "88").replace("i.pximg.net", "i.pximg.net.example.org")
        assertEquals(99L, page("$foreign,null,{},$work").entries.single().work.id)
        assertTrue(runCatching { page("null,{}") }.isFailure)
        assertTrue(runCatching { FollowFeed.parse("{}") }.isFailure)
        assertTrue(page("").entries.isEmpty())
    }

    @Test
    fun deduplicatesAcrossPagesInServerOrder() {
        val first = page("$work,$work")
        val older = work.replace("99", "41")
        val last = first.append(page("$work,$older,$older", "", 30))
        assertEquals(listOf(99L, 41L), last.entries.map { it.work.id })
        assertNull(last.nextOffset)
    }
}
