package com.nexio.pixiv.data

import androidx.compose.runtime.snapshots.Snapshot
import org.junit.Assert.assertEquals
import org.junit.Test

class ContentFilterTest {
    private val works = listOf(
        work(1),
        work(2, ai = 2),
        work(3, tags = listOf("r-18")),
        work(4, tags = listOf("R-18", "other", "r-18G")),
        work(5, rating = 1, tags = listOf("R-18G")),
        work(6, rating = 2, ai = 2),
        work(7, rating = 3),
        work(8, tags = listOf("R-18G extra")),
    )

    private fun work(id: Long, ai: Int = 0, rating: Int = 0, tags: List<String> = emptyList()) = Illust(
        rank = 1,
        id = id,
        title = "work-$id",
        userName = "author",
        userId = 99,
        tags = tags,
        width = 100,
        height = 100,
        viewCount = 0,
        thumbUrl = "",
        aiType = ai,
        xRestrict = rating,
    )

    @Test
    fun batch_filter_matches_expected_works_novels_and_feed_for_all_switches() {
        val novels = works.map { work ->
            Novel(
                id = work.id,
                title = work.title,
                userName = work.userName,
                userId = work.userId,
                description = "",
                tags = work.tags,
                textCount = 0,
                bookmarkCount = 0,
                coverUrl = "",
                createDate = "",
                aiType = work.aiType,
                xRestrict = work.xRestrict,
            )
        }
        val entries = works.map { FeedEntry(it, "avatar-${it.id}") }
        val snapshot = Snapshot.takeMutableSnapshot()
        try {
            snapshot.enter {
                repeat(8) { flags ->
                    val allowR = flags and 1 != 0
                    val allowG = flags and 2 != 0
                    val showAi = flags and 4 != 0
                    AppSettings.r18Enabled = allowR
                    AppSettings.r18gEnabled = allowG
                    AppSettings.showAi = showAi
                    val expected = buildList {
                        add(1L)
                        if (showAi) add(2L)
                        if (allowR) add(3L)
                        if (allowR && allowG) add(4L)
                        if (allowR) add(5L)
                        if (allowR && allowG && showAi) add(6L)
                        if (allowR && allowG) add(7L)
                        add(8L)
                    }
                    assertEquals(expected, ContentFilter.visible(works).map { it.id })
                    assertEquals(expected, ContentFilter.visibleNovels(novels).map { it.id })
                    assertEquals(expected, ContentFilter.visibleEntries(entries).map { it.work.id })
                    assertEquals(expected, works.filter { ContentFilter.visible(it) }.map { it.id })
                    assertEquals(expected, novels.filter { ContentFilter.visible(it) }.map { it.id })
                }
            }
        } finally {
            snapshot.dispose()
        }
    }

    @Test
    fun strongest_exact_tag_wins_regardless_of_order() {
        assertEquals(2, ContentFilter.ratingOfTags(listOf("r-18", "R-18g")))
        assertEquals(2, ContentFilter.ratingOfTags(listOf("r-18g", "R-18")))
        assertEquals(1, ContentFilter.ratingOfTags(listOf("r-18", "R-18G ")))
        assertEquals(0, ContentFilter.ratingOfTags(listOf("r-18plus", " R-18")))
        assertEquals(0, ContentFilter.ratingOfTags(emptyList()))
    }
}
