package com.nexio.pixiv.data

import com.google.gson.JsonObject
import com.google.gson.JsonParser
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BookmarkApiTest {
    private val privateMode = BookmarkVisibility.PRIVATE
    private val publicMode = BookmarkVisibility.PUBLIC
    private val original = BookmarkSelection(privateMode, setOf("海", "空"))
    private val query = BookmarkQuery(65, privateMode, "空&海+A/B")
    private val pageBase = "https://app-api.pixiv.net/v1/user/bookmarks/illust?"

    private fun next(url: String, current: BookmarkCursor? = null) =
        query.next(JsonObject().apply { addProperty("next_url", url) }, current)

    private fun detail(json: String) = BookmarkApi.parseDetail(JsonParser.parseString("""{"bookmark_detail":$json}""").asJsonObject)

    private fun work(id: Long) = Illust(0, id, "", "", 1, emptyList(), 1, 1, 1, "")

    @Test
    fun quickSaveOnlyCreatesMissingBookmarksAndDefaultsToPublic() = runBlocking {
        val writes = mutableListOf<BookmarkSelection>()
        for (visibility in BookmarkVisibility.entries) {
            val current = original.copy(visibility = visibility)
            assertFalse(BookmarkLibrary.ensureBookmark({ current }) { writes.add(it) })
        }
        assertTrue(runCatching { BookmarkLibrary.ensureBookmark({ error("offline") }) { writes.add(it) } }.isFailure)
        assertTrue(writes.isEmpty())
        assertTrue(BookmarkLibrary.ensureBookmark({ null }) { writes.add(it) })
        assertEquals(listOf(BookmarkSelection(BookmarkVisibility.PUBLIC, emptySet())), writes)
    }

    @Test
    fun retryRestoresVisibilityAndOnlyClearsMatchingActions() {
        val actions = BookmarkIntent.decode(setOf("65/4:private", "65/5:remove", "66/4:public", "65/6"))
        val privateRetry = actions.getValue("65/4")
        assertEquals(privateMode, privateRetry.visibility)
        assertFalse(privateRetry.confirmedBy(original.copy(visibility = publicMode)))
        assertFalse(privateRetry.confirmedBy(null))
        assertTrue(privateRetry.confirmedBy(original))
        assertTrue(actions.getValue("65/5").confirmedBy(null))
        assertFalse(actions.getValue("65/5").confirmedBy(original))
        assertEquals(publicMode, actions.getValue("66/4").visibility)
        assertEquals(BookmarkIntent.Legacy, actions["65/6"])
    }

    @Test
    fun detailOnlySelectsRegisteredTags() {
        val saved = detail(
            """{"restrict":"private","is_bookmarked":true,"tags":[
                {"name":"海","is_registered":true},{"name":"雲","is_registered":false},{"name":"空","is_registered":true}]}
            """.trimIndent(),
        )
        assertEquals(original, saved.saved)
        assertEquals(listOf("海", "雲", "空"), saved.suggestions)
        assertNull(detail("""{"restrict":"public","is_bookmarked":false,"tags":[]}""").saved)
    }

    @Test
    fun unknownVisibilityOrMissingFlagsCannotBecomePublicOrEmpty() {
        listOf(
            "{}",
            """{"is_bookmarked":true,"tags":[]}""",
            """{"is_bookmarked":true,"tags":[],"restrict":"unknown"}""",
            """{"is_bookmarked":true,"restrict":"private"}""",
            """{"is_bookmarked":true,"restrict":"private","tags":[{"name":"x"}]}""",
            """{"is_bookmarked":"false","restrict":"public","tags":[]}""",
            """{"is_bookmarked":false,"tags":[{"name":"x","is_registered":true}]}""",
        ).forEach { assertTrue(it, runCatching { detail(it) }.isFailure) }
    }

    @Test
    fun buildsPixezCompatibleFormsAndDeleteNeverSuppliesVisibility() {
        val form = BookmarkApi.form(42, original)
        assertEquals("42", form.value(0))
        assertEquals("private", form.value(1))
        assertEquals("tags[]", form.name(2))
        assertEquals("海 空", form.value(2))
        assertEquals(2, BookmarkApi.form(42, original.copy(tags = emptySet())).size)
        assertEquals(1, BookmarkApi.form(42, null).size)
        assertTrue(runCatching { BookmarkApi.form(42, original.copy(tags = setOf("two words"))) }.isFailure)
    }

    @Test
    fun onlyExtractsCursorAndRebuildsOriginalFilters() {
        val url = query.url(next("${pageBase}max_bookmark_id=90000000001&user_id=65&restrict=private"))
        assertEquals("90000000001", url.queryParameter("max_bookmark_id"))
        assertEquals("65", url.queryParameter("user_id"))
        assertEquals("private", url.queryParameter("restrict"))
        assertEquals("空&海+A/B", url.queryParameter("tag"))
        assertEquals(BookmarkCursor(30), next("${pageBase}offset=30"))
        assertNull(query.next(JsonObject(), null))
        val tags = BookmarkQuery(65, privateMode, listTags = true)
        assertEquals("/v1/user/bookmark-tags/illust", tags.url().encodedPath)
        assertEquals("private", tags.url().queryParameter("restrict"))
    }

    @Test
    fun malformedOrCrossAccountNextCannotFinishSyncAsSuccess() {
        listOf(
            "https://elsewhere.test/v1/user/bookmarks/illust?offset=30",
            "${pageBase}user_id=66&offset=30",
            "${pageBase}restrict=public&offset=30",
            "${pageBase}tag=other&offset=30",
            "${pageBase}offset=30&offset=60",
            "${pageBase}offset=0",
            "${pageBase}offset=-1",
            "${pageBase}offset=xxx",
            "${pageBase}max_bookmark_id=0",
        ).forEach { assertTrue(it, runCatching { next(it) }.isFailure) }
        assertTrue(runCatching { next("${pageBase}offset=30", BookmarkCursor(30)) }.isFailure)
        assertTrue(runCatching { next("${pageBase}max_bookmark_id=93", BookmarkCursor(maxId = 92)) }.isFailure)
    }

    @Test
    fun respectsMutedWorksAndAppMetadata() {
        val root = JsonParser.parseString(
            """{"illusts":[{"id":1,"is_muted":true},{"id":2,"visible":false},{"id":3,"type":"manga",
                "page_count":7,"illust_ai_type":2,"x_restrict":1},{"id":3}]}
            """.trimIndent(),
        ).asJsonObject
        val work = BookmarkApi.parseWorks(root).single()
        assertEquals(3L, work.id)
        assertEquals(7, work.pageCount)
        assertTrue(work.isManga)
        assertEquals(2, work.aiType)
        assertEquals(1, work.xRestrict)
        assertTrue(runCatching { BookmarkApi.parseWorks(JsonObject()) }.isFailure)
        val invalid = JsonParser.parseString("""{"illusts":[{"id":1},{}]}""").asJsonObject
        assertTrue(runCatching { BookmarkApi.parseWorks(invalid) }.isFailure)
        val blocked = JsonParser.parseString("""{"illusts":[{"id":1,"user":{"is_access_blocking_user":true}}]}""").asJsonObject
        assertTrue(BookmarkApi.parseWorks(blocked).isEmpty())
    }

    @Test
    fun staleOrFailedReadBlocksEditsAndPostIsNeverRetried() = runBlocking {
        var writes = 0
        val target = original.copy(visibility = publicMode)
        suspend fun change(read: suspend () -> BookmarkSelection?) = BookmarkApi.applyChange(original, target, read) { writes++ }
        assertTrue(runCatching { change { error("offline") } }.isFailure)
        assertTrue(runCatching { change { null } }.isFailure)
        assertTrue(runCatching { change { original.copy(tags = emptySet()) } }.isFailure)
        assertEquals(0, writes)
        assertTrue(runCatching { change { original } }.isFailure)
        assertEquals(1, writes)
        var reads = 0
        change { if (reads++ == 0) original else target }
        assertEquals(2, writes)
        assertEquals(2, reads)
    }

    @Test
    fun syncIsReadOnlyPublicUnfilteredAndDeduplicatedAcrossAllPages() = runBlocking {
        val first = BookmarkCursor(30)
        val result = BookmarkLibrary.pullPublic(42) { request, cursor ->
            assertEquals(BookmarkQuery(42, publicMode), request)
            if (cursor == null) {
                BookmarkPage(listOf(work(1), work(2)), first)
            } else {
                assertEquals(first, cursor)
                BookmarkPage(listOf(work(2), work(3)), null)
            }
        }
        assertEquals(listOf(1L, 2L, 3L), result.map { it.id })
        val partial = runCatching {
            BookmarkLibrary.pullPublic(42) { _, cursor ->
                if (cursor != null) error("failed second page")
                BookmarkPage(listOf(work(1)), first)
            }
        }
        assertFalse(partial.isSuccess)
        assertTrue(runCatching { BookmarkLibrary.pullPublic(42) { _, _ -> BookmarkPage(emptyList(), first) } }.isFailure)
    }

    @Test
    fun cloudHeartsPullPublicAndPrivateAcrossPages() = runBlocking {
        val second = BookmarkCursor(30)
        val result = BookmarkLibrary.pullLikedIds(42) { request, cursor ->
            when (request.visibility) {
                BookmarkVisibility.PUBLIC -> if (cursor == null) {
                    BookmarkPage(listOf(work(1), work(2)), second)
                } else {
                    assertEquals(second, cursor)
                    BookmarkPage(listOf(work(2), work(3)), null)
                }
                BookmarkVisibility.PRIVATE -> BookmarkPage(listOf(work(3), work(4)), null)
            }
        }
        assertEquals(setOf(1L, 2L, 3L, 4L), result)
        val partial = runCatching {
            BookmarkLibrary.pullLikedIds(42) { _, cursor ->
                if (cursor != null) error("failed second page")
                BookmarkPage(listOf(work(1)), second)
            }
        }
        assertTrue(partial.isFailure)
    }

    @Test
    fun tagInputHandlesUnicodeWhitespaceDuplicatesAndInvalidControls() {
        val parsed = bookmarkTags("　海\t空\n山\u00a0雲\u2002空   海 ")
        assertEquals(listOf("海", "空", "山", "雲"), parsed.toList())
        assertTrue(bookmarkTags("　 \t").isEmpty())
        assertTrue(original.copy(tags = parsed).valid)
        listOf("", "　", "a b", "a\u0000b", "a\u007fb").forEach { tag ->
            val target = original.copy(tags = setOf(tag))
            assertFalse(target.valid)
            assertTrue(runCatching { BookmarkApi.form(42, target) }.isFailure)
        }
    }

    @Test
    fun oneShotKeepsOriginalFormPayloadAndCannotBeReplayed() {
        val form = BookmarkApi.form(42, original)
        val body = BookmarkApi.oneShot(form)
        assertTrue(body.isOneShot())
        assertEquals(form.contentType(), body.contentType())
        assertEquals(form.contentLength(), body.contentLength())
        val expected = okio.Buffer().also { form.writeTo(it) }.readUtf8()
        assertEquals(expected, okio.Buffer().also { body.writeTo(it) }.readUtf8())
    }

    @Test
    fun tagListRejectsInvalidCountsAndDeduplicatesByName() {
        fun tags(items: String) = BookmarkApi.parseTags(JsonParser.parseString("""{"bookmark_tags":$items}""").asJsonObject)
        val parsed = tags("""[{"name":"海","count":3},{"name":"海","count":2},{"name":"空","count":"5"}]""")
        assertEquals(listOf(BookmarkTag("海", 3), BookmarkTag("空", 5)), parsed)
        listOf("{}", """{"name":"","count":2}""", """{"name":"海","count":-1}""", """{"name":"海"}""").forEach {
            assertTrue(runCatching { tags("[$it]") }.isFailure)
        }
    }

    @Test
    fun legacyAndIncompleteEntriesGetSafeDefaultsWithoutLosingValidNeighbors() {
        val old = """[null,{}, {"id":-1}, {"id":7,"title":null,"tags":null}, {"id":7},
            {"id":"8","pageCount":0,"tags":["雲",null,{}]}, {"id":9,"pageCount":4,"title":"空"}]
        """.trimIndent()
        val works = BookmarkLibrary.readDevice(old)
        assertEquals(listOf(7L, 8L, 9L), works.map { it.id })
        assertEquals(work(7).copy(userId = 0, width = 0, height = 0, viewCount = 0), works.first())
        assertEquals(1, works[1].pageCount)
        assertEquals(listOf("雲"), works[1].tags)
        assertEquals(4, works.last().pageCount)
        assertEquals("空", works.last().title)
        assertEquals(mapOf(4L to works), BookmarkLibrary.readCopies("""{"4":$old,"invalid":[],"0":[]}"""))
        assertTrue(BookmarkLibrary.readDevice(null).isEmpty())
        assertTrue(BookmarkLibrary.readDevice("invalid").isEmpty())
        assertTrue(BookmarkLibrary.readCopies("[]").isEmpty())
    }

    @Test
    fun completeSyncReplacesOnlyTheCurrentPublicSnapshotIncludingWhenEmpty() {
        val before = mapOf(1L to listOf(work(2), work(3)), 2L to listOf(work(4)))
        val updated = BookmarkLibrary.replacePublic(before, 1, listOf(work(3)))
        assertEquals(listOf(work(3)), updated[1L])
        val empty = BookmarkLibrary.replacePublic(updated, 1, emptyList())
        assertEquals(listOf(work(4)), empty[2L])
        assertEquals(listOf(work(2)), BookmarkLibrary.local(listOf(work(2)), empty, 1))
        assertEquals(2, before.getValue(1L).size)
        assertEquals(updated, BookmarkLibrary.readCopies(AppJson.gson.toJson(updated)))
    }

    @Test
    fun completedPageCannotOverwriteAccountChangesOrBookmarkEdits() {
        assertTrue(BookmarkLibrary.canPublish(1, 1, 3, 3, false))
        assertFalse(BookmarkLibrary.canPublish(1, 2, 3, 3, false))
        assertFalse(BookmarkLibrary.canPublish(1, 1, 3, 4, false))
        assertFalse(BookmarkLibrary.canPublish(1, 1, 3, 3, true))
        assertFalse(BookmarkLibrary.canPublish(0, 0, 3, 3, false))
    }

    @Test
    fun deviceStarsSurviveLogoutButImportsNeverCrossAccounts() {
        val device = listOf(work(1))
        val imports = mapOf(1L to listOf(work(2), work(1)), 2L to listOf(work(3)))
        assertEquals(device, BookmarkLibrary.local(device, imports, 0))
        // 本地喜欢（新收藏在前）排在同步来的公开收藏快照前面，新收藏才会出现在列表顶部
        assertEquals(listOf(work(1), work(2)), BookmarkLibrary.local(device, imports, 1))
        assertEquals(listOf(work(1), work(3)), BookmarkLibrary.local(device, imports, 2))
    }

    @Test
    fun accountLikedRowsRoundTripPerOwner() {
        val liked = mapOf(1L to setOf(11L, 12L), 2L to setOf(21L))
        val rows = BookmarkLibrary.writeAccountLiked(liked)
        assertEquals(setOf("1:11", "1:12", "2:21"), rows)
        assertEquals(liked, BookmarkLibrary.readAccountLiked(rows))
        assertEquals(
            emptyMap<Long, Set<Long>>(),
            BookmarkLibrary.readAccountLiked(setOf("bad", "1:", ":2", "0:5", "3:0")),
        )
    }
}
