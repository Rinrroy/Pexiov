package com.nexio.pixiv.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FollowingPageTest {
    private val sample = """
        {"user":{"id":"42","name":"森","account":"mori","profile_image_urls":{"medium":"avatar"}},
         "illusts":[{"id":83,"title":"雨","type":"manga","page_count":3,"image_urls":{"medium":"image"},
                     "x_restrict":1,"illust_ai_type":2,"tags":[{"name":"R-18"}]}]}
    """.trimIndent()
    private val next = "https://app-api.pixiv.net/v1/user/following?user_id=99&restrict=public&offset=30"

    private fun page(entries: String = sample, url: String = next, offset: Int = 0) = FollowingPage.parse(
        """{"user_previews":[$entries],"next_url":"$url"}""",
        99L,
        FollowVisibility.PUBLIC,
        offset,
    )

    @Test
    fun buildsOwnAccountUrlsAndKeepsVisibilityAcrossPages() {
        assertEquals(
            "https://app-api.pixiv.net/v1/user/following?user_id=99&restrict=private&filter=for_android&offset=30",
            PixivUrls.following(99L, FollowVisibility.PRIVATE, 30),
        )
        assertTrue(PixivUrls.following(99L, FollowVisibility.PUBLIC, 0).contains("restrict=public"))
        assertTrue(runCatching { PixivUrls.following(0, FollowVisibility.PUBLIC, 0) }.isFailure)
    }

    @Test
    fun readsAuthorsAndCarriesWorkMetadataIntoDetailAndFilters() {
        val first = page()
        assertEquals(30, first.nextOffset)
        val author = first.authors.single()
        assertEquals(PixivUser(42, "森", "avatar"), author.user)
        assertEquals("mori", author.account)
        val work = author.works.single()
        assertEquals(83L, work.id)
        assertEquals(42L, work.userId)
        assertEquals("森", work.userName)
        assertEquals(3, work.pageCount)
        assertTrue(work.isManga)
        assertEquals(1, work.xRestrict)
        assertEquals(2, work.aiType)
        assertEquals(listOf("R-18"), work.tags)
        assertFalse(ContentFilter.visible(work))
    }

    @Test
    fun rejectsForeignOrNonAdvancingCursors() {
        for (invalid in listOf(
            next.replace("https:", "http:"),
            next.replace("pixiv.net", "pixiv.net.example.org"),
            next.replace("following", "follower"),
            next.replace("99", "22"),
            next.replace("public", "private"),
            next.replace("30", "not-a-number"),
            "",
        )) {
            assertNull(page(url = invalid).nextOffset)
        }
        assertNull(page(offset = 30).nextOffset)
        assertNull(page(entries = "").nextOffset)
    }

    @Test
    fun deDuplicatesUsersAndKeepsAuthorsWithoutWorks() {
        val first = page("$sample, $sample, null, {}, {\"user\":{\"id\":0}}")
        val second = page("""$sample, {"user":{"id":12,"profile_image_urls":{"px_170x170":"alt"}},"illusts":null}""", "")
        val result = first.append(second)
        assertEquals(listOf(42L, 12L), result.authors.map { it.user.userId })
        assertEquals("alt", result.authors.last().user.avatarUrl)
        assertEquals("UID 12", result.authors.last().user.name)
        assertTrue(result.authors.last().works.isEmpty())
        assertNull(result.nextOffset)
    }

    @Test
    fun hiddenWorksAreNotPreviewedAndBadDataIsNotAnEmptyList() {
        for (flag in listOf("\"is_muted\":true", "\"visible\":false")) {
            assertTrue(page(sample.replace("\"id\":83", "\"id\":83,$flag")).authors.single().works.isEmpty())
        }
        assertTrue(page(sample.replace("\"illusts\":", "\"is_muted\":true,\"illusts\":")).authors.single().works.isEmpty())
        assertTrue(page(entries = "").authors.isEmpty())
        assertTrue(runCatching { page(entries = "null,{}") }.isFailure)
        assertTrue(runCatching { FollowingPage.parse("{}", 99, FollowVisibility.PRIVATE, 0) }.isFailure)
    }
}
