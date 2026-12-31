package com.nexio.pixiv.ui

import androidx.compose.ui.unit.Density
import com.nexio.pixiv.data.NovelRankingMode
import com.nexio.pixiv.ui.components.rankingDateKey
import com.nexio.pixiv.ui.components.rankingDateLabel
import com.nexio.pixiv.ui.screens.rankingBarShiftPx
import com.nexio.pixiv.ui.screens.rankingPeriodOffsetPx
import com.nexio.pixiv.ui.screens.rankingTitleAlpha
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RankingControlsTest {
    @Test
    fun titleFadesBeforeTheTransparentRowMovesIntoTheBar() {
        with(Density(1f)) {
            assertEquals(1f, rankingTitleAlpha(0f))
            assertEquals(0.5f, rankingTitleAlpha(37f))
            assertEquals(0f, rankingTitleAlpha(58f))
            assertEquals(0f, rankingBarShiftPx(58f))
            assertEquals(27f, rankingBarShiftPx(85f))
            assertEquals(54f, rankingBarShiftPx(112f))
            assertEquals(54f, rankingBarShiftPx(100_000f))
        }
    }

    @Test
    fun periodSwitchKeepsTheCurrentCollapseButStartsAtTheFirstResult() {
        with(Density(1f)) {
            assertEquals(0, rankingPeriodOffsetPx(0f))
            assertEquals(37, rankingPeriodOffsetPx(37f))
            assertEquals(86, rankingPeriodOffsetPx(86f))
            assertEquals(112, rankingPeriodOffsetPx(100_000f))
        }
        assertEquals(309, Density(2.75f).rankingPeriodOffsetPx(100_000f))
    }

    @Test
    fun onlyWorkTypesAreSegmentsAndEachHasItsOwnTopics() {
        assertEquals(listOf(RankingKind.ILLUST, RankingKind.MANGA, RankingKind.NOVEL), RankingKind.entries)
        assertEquals(
            listOf(FeaturedRanking.CONVERSION, FeaturedRanking.WALLPAPER, FeaturedRanking.SINGLE, FeaturedRanking.GALLERY),
            RankingKind.ILLUST.topics,
        )
        assertEquals(listOf(FeaturedRanking.GALLERY, FeaturedRanking.CONVERSION), RankingKind.MANGA.topics)
        assertEquals(emptyList<FeaturedRanking>(), RankingKind.NOVEL.topics)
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
    fun datePickerClampsFutureDatesAndPreservesLeapDay() {
        val latest = LocalDate.of(2024, 3, 1)
        assertNull(rankingDateKey(latest.plusDays(1), latest))
        assertNull(rankingDateKey(latest, latest))
        val previous = rankingDateKey(latest.minusDays(1), latest)
        assertEquals("20240229", previous)
        assertEquals("2/29", rankingDateLabel(previous))
    }
}
