package com.nexio.pixiv.ui.screens

import com.nexio.pixiv.data.I18n
import com.nexio.pixiv.data.LocalizedTest
import com.nexio.pixiv.data.PixShaftArtistRank
import java.util.Locale
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

/** 无废片画师卡第二行文案的纯规则单测。 */
class ArtistRankStatsTest : LocalizedTest() {

    private val originalLocale = Locale.getDefault()

    @Before
    fun setUp() {
        // 固定为简体中文，避免 CI 默认英文环境影响“万”单位断言。
        I18n.applyLocale(Locale.SIMPLIFIED_CHINESE)
    }

    @After
    fun tearDown() {
        I18n.applyLocale(originalLocale)
    }

    @Test
    fun formatsAllStatsWithCompactCounts() {
        val artist = PixShaftArtistRank(
            rank = 1,
            artistId = 67836452,
            artistName = "溺　英恵",
            workCount = 26,
            p50Bookmarks = 64340,
            p25Bookmarks = 53979,
            hitRate = 1.0,
            consistencyScore = 0.775813,
        )
        assertEquals("作品 26 · 中位 6.4万 · 达标率 100% · 下四分位 5.4万", artistRankStats(artist))
    }

    @Test
    fun skipsMissingFields() {
        val artist = PixShaftArtistRank(
            rank = 2,
            artistId = 1,
            artistName = "A",
            workCount = 12,
            p50Bookmarks = 950,
            hitRate = 0.256,
        )
        assertEquals("作品 12 · 中位 950 · 达标率 26%", artistRankStats(artist))
    }

    @Test
    fun emptyArtistGivesEmptyLine() {
        assertEquals("", artistRankStats(PixShaftArtistRank()))
    }
}
