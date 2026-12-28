package com.nexio.pixiv.ui

import com.nexio.pixiv.data.RankingMode
import com.nexio.pixiv.ui.components.rankingDateKey
import com.nexio.pixiv.ui.components.rankingDateLabel
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RankingControlsTest {
    @Test
    fun standardBoardsMapToFirstFourSegments() {
        val boards = listOf(RankingMode.DAILY, RankingMode.WEEKLY, RankingMode.MONTHLY, RankingMode.ORIGINAL)
        boards.forEachIndexed { index, mode -> assertEquals(index, rankingSegmentIndex(mode, null)) }
    }

    @Test
    fun extraBoardsHighlightTheMenuInsteadOfThePreviousBoard() {
        FeaturedRanking.entries.forEach { assertEquals(4, rankingSegmentIndex(RankingMode.MONTHLY, it)) }
        RankingMode.entries.filter { it.r18 }.forEach { assertEquals(4, rankingSegmentIndex(it, null)) }
    }

    @Test
    fun openingAndDismissingTheMenuOnlyMovesTheCapsule() {
        MainRankingNormalModes.forEachIndexed { index, mode ->
            assertEquals(4, rankingSegmentIndex(mode, null, menuOpen = true))
            assertEquals(index, rankingSegmentIndex(mode, null, menuOpen = false))
            assertEquals(4, rankingSegmentIndex(mode, FeaturedRanking.WALLPAPER, menuOpen = false))
        }
    }

    @Test
    fun titleOpensTheFilterForTheDisplayedBoard() {
        assertEquals(RankingPanel.DATE, rankingFilterPanel(null))
        FeaturedRanking.entries.forEach { assertEquals(RankingPanel.FILTER, rankingFilterPanel(it)) }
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
