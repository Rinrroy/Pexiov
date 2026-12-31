package com.nexio.pixiv.data

import androidx.compose.runtime.snapshots.Snapshot
import org.junit.Assert.assertEquals
import org.junit.Test

class R18ScopeFilterTest {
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

    private fun novelOf(work: Illust) = Novel(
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

    private val works = listOf(
        work(1),
        work(2, rating = 1),
        work(3, rating = 2),
        work(4, tags = listOf("R-18")),
        work(5, tags = listOf("R-18G")),
    )

    @Test
    fun accepts_table_matches_scope_semantics() {
        assertEquals(listOf(true, true, true), listOf(0, 1, 2).map { R18Scope.ALL.accepts(it, false) })
        assertEquals(listOf(true, false, false), listOf(0, 1, 2).map { R18Scope.SAFE_ONLY.accepts(it, true) })
        assertEquals(listOf(false, true, true), listOf(0, 1, 2).map { R18Scope.R18_ONLY.accepts(it, true) })
        assertEquals(listOf(false, true, false), listOf(0, 1, 2).map { R18Scope.R18_ONLY.accepts(it, false) })
        assertEquals(R18Scope.ALL, R18Scope.fromId(-1))
        assertEquals(R18Scope.SAFE_ONLY, R18Scope.fromId(1))
        assertEquals(R18Scope.R18_ONLY, R18Scope.fromId(2))
    }

    @Test
    fun scope_controls_ratings_for_illust_novel_and_rating_allowed() {
        val novels = works.map(::novelOf)
        val snapshot = Snapshot.takeMutableSnapshot()
        try {
            snapshot.enter {
                AppSettings.showAi = true
                AppSettings.r18Enabled = false
                AppSettings.r18gEnabled = false

                // ALL 跟随全局开关：全关时只剩全年龄（4、5 靠 R-18 / R-18G 标签兜底算分级 1 / 2）
                AppSettings.r18Scope = R18Scope.ALL.id
                assertEquals(0..0, ContentFilter.allowedRange())
                assertEquals(listOf(1L), ContentFilter.visible(works).map { it.id })
                assertEquals(listOf(1L), ContentFilter.visibleNovels(novels).map { it.id })

                // 仅安全：只看分级 0
                AppSettings.r18Scope = R18Scope.SAFE_ONLY.id
                assertEquals(listOf(1L), ContentFilter.visible(works).map { it.id })
                assertEquals(listOf(1L), ContentFilter.visibleNovels(novels).map { it.id })

                // 仅 R-18：全局开关关着也让路，只要分级 1；R-18G 仍被 R-18G 开关挡着
                AppSettings.r18Scope = R18Scope.R18_ONLY.id
                assertEquals(1..1, ContentFilter.allowedRange())
                assertEquals(listOf(2L, 4L), ContentFilter.visible(works).map { it.id })
                assertEquals(listOf(2L, 4L), ContentFilter.visibleNovels(novels).map { it.id })
                assertEquals(true, ContentFilter.r18Wanted())

                AppSettings.r18gEnabled = true
                // 开了 R-18G：仅 R-18 把 R-18G 也放进来
                assertEquals(1..Int.MAX_VALUE, ContentFilter.allowedRange())
                assertEquals(listOf(2L, 3L, 4L, 5L), ContentFilter.visible(works).map { it.id })
                assertEquals(listOf(2L, 3L, 4L, 5L), ContentFilter.visibleNovels(novels).map { it.id })

                AppSettings.r18Enabled = true
                // ALL 回到全局口径（含 R-18G）
                AppSettings.r18Scope = R18Scope.ALL.id
                assertEquals(listOf(1L, 2L, 3L, 4L, 5L), ContentFilter.visible(works).map { it.id })
                assertEquals(listOf(1L, 2L, 3L, 4L, 5L), ContentFilter.visibleNovels(novels).map { it.id })
                assertEquals(true, ContentFilter.r18Wanted())
                AppSettings.r18Scope = R18Scope.SAFE_ONLY.id
                assertEquals(false, ContentFilter.r18Wanted())
            }
        } finally {
            snapshot.dispose()
        }
    }

    @Test
    fun scope_keeps_ai_switch_and_author_scoped_novel_filter() {
        val ai = work(9, ai = 2, rating = 1)
        val novels = listOf(novelOf(ai))
        val snapshot = Snapshot.takeMutableSnapshot()
        try {
            snapshot.enter {
                AppSettings.r18Enabled = false
                AppSettings.r18gEnabled = false
                AppSettings.r18Scope = R18Scope.R18_ONLY.id
                AppSettings.showAi = false
                assertEquals(emptyList<Long>(), ContentFilter.visible(listOf(ai)).map { it.id })
                assertEquals(emptyList<Long>(), ContentFilter.visibleNovels(novels).map { it.id })
                assertEquals(emptyList<Long>(), ContentFilter.visibleNovels(novels, authorId = 99L).map { it.id })

                AppSettings.showAi = true
                assertEquals(listOf(9L), ContentFilter.visible(listOf(ai)).map { it.id })
                assertEquals(listOf(9L), ContentFilter.visibleNovels(novels).map { it.id })
                assertEquals(listOf(9L), ContentFilter.visibleNovels(novels, authorId = 99L).map { it.id })
            }
        } finally {
            snapshot.dispose()
        }
    }
}
