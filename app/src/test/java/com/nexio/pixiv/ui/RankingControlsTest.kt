package com.nexio.pixiv.ui

import com.nexio.pixiv.data.NovelRankingMode
import com.nexio.pixiv.data.RankingMode
import com.nexio.pixiv.ui.components.rankingDateKey
import com.nexio.pixiv.ui.components.rankingDateLabel
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RankingControlsTest {
    @Test
    fun standardBoardsMapToFirstThreeSegments() {
        val boards = listOf(RankingMode.DAILY, RankingMode.WEEKLY, RankingMode.MONTHLY)
        boards.forEachIndexed { index, mode -> assertEquals(index, rankingSegmentIndex(mode, null)) }
    }

    @Test
    fun extraBoardsHighlightTheMenuInsteadOfThePreviousBoard() {
        FeaturedRanking.entries.forEach { assertEquals(RankingMenuSlot, rankingSegmentIndex(RankingMode.MONTHLY, it)) }
        RankingMode.entries.filter { it.r18 || it == RankingMode.ORIGINAL }
            .forEach { assertEquals(RankingMenuSlot, rankingSegmentIndex(it, null)) }
    }

    @Test
    fun openingAndDismissingTheMenuOnlyMovesTheCapsule() {
        MainRankingNormalModes.forEachIndexed { index, mode ->
            assertEquals(RankingMenuSlot, rankingSegmentIndex(mode, null, menuOpen = true))
            assertEquals(index, rankingSegmentIndex(mode, null, menuOpen = false))
            assertEquals(RankingMenuSlot, rankingSegmentIndex(mode, FeaturedRanking.WALLPAPER, menuOpen = false))
        }
    }

    @Test
    fun novelBoardSlotsMirrorTheIllustRow() {
        assertEquals(0, novelRankingSegmentIndex(NovelRankingMode.DAILY))
        assertEquals(1, novelRankingSegmentIndex(NovelRankingMode.WEEKLY))
        assertEquals(2, novelRankingSegmentIndex(NovelRankingMode.MONTHLY))
        // 原创 / 新人 / AI / 男性向 / 女性向 / R-18 都收进「特色」折叠菜单
        NovelExtraRankingModes.forEach { assertEquals(RankingMenuSlot, novelRankingSegmentIndex(it)) }
        NovelR18RankingModes.forEach { assertEquals(RankingMenuSlot, novelRankingSegmentIndex(it)) }
        assertEquals(RankingMenuSlot, novelRankingSegmentIndex(NovelRankingMode.MONTHLY, menuOpen = true))
    }

    @Test
    fun novelFeatureMenuHoldsOriginalExtrasAndR18Separately() {
        assertEquals(
            setOf(
                NovelRankingMode.ORIGINAL,
                NovelRankingMode.ROOKIE,
                NovelRankingMode.AI,
                NovelRankingMode.MALE,
                NovelRankingMode.FEMALE,
            ),
            NovelExtraRankingModes.toSet(),
        )
        assertEquals(NovelRankingMode.entries.filter { it.r18 }.toSet(), NovelR18RankingModes.toSet())
        MainNovelRankingModes.forEach { assert(it !in NovelExtraRankingModes && it !in NovelR18RankingModes) }
    }

    @Test
    fun titleOpensTheFilterForTheDisplayedBoard() {
        assertEquals(RankingPanel.DATE, rankingFilterPanel(RankingKind.ILLUST, null))
        assertEquals(RankingPanel.DATE, rankingFilterPanel(RankingKind.NOVEL, FeaturedRanking.WALLPAPER))
        FeaturedRanking.entries.forEach { assertEquals(RankingPanel.FILTER, rankingFilterPanel(RankingKind.ILLUST, it)) }
    }

    @Test
    fun datePickerClampsFutureDatesAndPreservesLeapDay() {
        val latest = LocalDate.of(2024, 3, 1)
        assertNull(rankingDateKey(latest.plusDays(1), latest))
        assertNull(rankingDateKey(latest, latest))
        val previous = rankingDateKey(latest.minusDays(1), latest)
        assertEquals("20240229", previous)
        assertEquals("2/29", rankingDateLabel(previous))
    }
}
