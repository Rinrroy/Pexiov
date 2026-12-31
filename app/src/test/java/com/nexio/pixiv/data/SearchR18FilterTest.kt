package com.nexio.pixiv.data

import androidx.compose.runtime.snapshots.Snapshot
import org.junit.Assert.assertEquals
import org.junit.Test

class SearchR18FilterTest {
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
    fun accepts_table_matches_mode_semantics() {
        assertEquals(listOf(true, true, true), listOf(0, 1, 2).map { SearchR18Mode.ALL.accepts(it, false) })
        assertEquals(listOf(true, false, false), listOf(0, 1, 2).map { SearchR18Mode.SAFE_ONLY.accepts(it, true) })
        assertEquals(listOf(false, true, true), listOf(0, 1, 2).map { SearchR18Mode.R18_ONLY.accepts(it, true) })
        assertEquals(listOf(false, true, false), listOf(0, 1, 2).map { SearchR18Mode.R18_ONLY.accepts(it, false) })
        assertEquals(SearchR18Mode.ALL, SearchR18Mode.fromId(-1))
        assertEquals(SearchR18Mode.SAFE_ONLY, SearchR18Mode.fromId(1))
        assertEquals(SearchR18Mode.R18_ONLY, SearchR18Mode.fromId(2))
    }

    @Test
    fun search_modes_filter_by_rating_and_let_r18_only_bypass_global_r_switch() {
        val novels = works.map(::novelOf)
        val snapshot = Snapshot.takeMutableSnapshot()
        try {
            snapshot.enter {
                AppSettings.showAi = true
                AppSettings.r18Enabled = false
                AppSettings.r18gEnabled = false
                // ALL 跟随全局开关：全关时只剩全年龄（4、5 靠 R-18 \/ R-18G 标签兜底算分级 1 \/ 2）
                assertEquals(listOf(1L), ContentFilter.searchVisible(works, SearchR18Mode.ALL.id).map { it.id })
                // 仅安全：只看分级 0
                assertEquals(listOf(1L), ContentFilter.searchVisible(works, SearchR18Mode.SAFE_ONLY.id).map { it.id })
                // 仅 R-18：全局开关关着也让路，只要分级 1；R-18G 仍被 R-18G 开关挡着
                assertEquals(listOf(2L, 4L), ContentFilter.searchVisible(works, SearchR18Mode.R18_ONLY.id).map { it.id })
                assertEquals(listOf(2L, 4L), ContentFilter.searchVisibleNovels(novels, SearchR18Mode.R18_ONLY.id).map { it.id })
                assertEquals(
                    listOf(1L),
                    ContentFilter.searchVisibleNovels(novels, SearchR18Mode.SAFE_ONLY.id).map { it.id },
                )

                AppSettings.r18gEnabled = true
                // 开了 R-18G：仅 R-18 把 R-18G 也放进来，仅安全依旧只要全年龄
                assertEquals(listOf(2L, 3L, 4L, 5L), ContentFilter.searchVisible(works, SearchR18Mode.R18_ONLY.id).map { it.id })
                assertEquals(listOf(1L), ContentFilter.searchVisible(works, SearchR18Mode.SAFE_ONLY.id).map { it.id })

                AppSettings.r18Enabled = true
                // ALL 回到全局口径（含 R-18G）
                assertEquals(listOf(1L, 2L, 3L, 4L, 5L), ContentFilter.searchVisible(works, SearchR18Mode.ALL.id).map { it.id })
                assertEquals(
                    ContentFilter.visible(works).map {
                        it.id
                    },
                    ContentFilter.searchVisible(works, SearchR18Mode.ALL.id).map { it.id },
                )
            }
        } finally {
            snapshot.dispose()
        }
    }

    @Test
    fun search_modes_keep_ai_switch_and_rating_of_single_item_consistent() {
        val ai = work(9, ai = 2, rating = 1)
        val novels = listOf(novelOf(ai))
        val snapshot = Snapshot.takeMutableSnapshot()
        try {
            snapshot.enter {
                AppSettings.showAi = false
                AppSettings.r18Enabled = false
                AppSettings.r18gEnabled = false
                assertEquals(emptyList<Long>(), ContentFilter.searchVisible(listOf(ai), SearchR18Mode.R18_ONLY.id).map { it.id })
                assertEquals(emptyList<Long>(), ContentFilter.searchVisibleNovels(novels, SearchR18Mode.R18_ONLY.id).map { it.id })
                AppSettings.showAi = true
                assertEquals(listOf(9L), ContentFilter.searchVisible(listOf(ai), SearchR18Mode.R18_ONLY.id).map { it.id })
            }
        } finally {
            snapshot.dispose()
        }
    }
}
