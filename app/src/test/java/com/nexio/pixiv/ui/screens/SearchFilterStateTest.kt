package com.nexio.pixiv.ui.screens

import com.nexio.pixiv.data.SearchPeriod
import org.junit.Assert.assertEquals
import org.junit.Test

class SearchFilterStateTest {
    @Test
    fun visibleGroupsFollowMenuOrderForIllustrationSearch() {
        assertEquals(
            listOf(
                SearchFilterGroup.R18,
                SearchFilterGroup.BOOKMARKS,
                SearchFilterGroup.VIEWS,
                SearchFilterGroup.TARGET_SCOPE,
            ),
            visibleSearchFilterGroups(
                showR18Mode = true,
                loggedIn = true,
                novelMode = false,
                showTargetScope = true,
            ),
        )
    }

    @Test
    fun novelSearchHidesBookmarkAndViewsEvenWhenLoggedIn() {
        assertEquals(
            listOf(SearchFilterGroup.R18, SearchFilterGroup.TARGET_SCOPE),
            visibleSearchFilterGroups(
                showR18Mode = true,
                loggedIn = true,
                novelMode = true,
                showTargetScope = true,
            ),
        )
    }

    @Test
    fun loggedOutSearchHidesBookmarkAndViews() {
        assertEquals(
            listOf(SearchFilterGroup.R18, SearchFilterGroup.TARGET_SCOPE),
            visibleSearchFilterGroups(
                showR18Mode = true,
                loggedIn = false,
                novelMode = false,
                showTargetScope = true,
            ),
        )
    }

    @Test
    fun userSearchHidesR18AndTargetScope() {
        assertEquals(
            listOf(SearchFilterGroup.BOOKMARKS, SearchFilterGroup.VIEWS),
            visibleSearchFilterGroups(
                showR18Mode = false,
                loggedIn = true,
                novelMode = false,
                showTargetScope = false,
            ),
        )
        assertEquals(
            emptyList<SearchFilterGroup>(),
            visibleSearchFilterGroups(
                showR18Mode = false,
                loggedIn = false,
                novelMode = false,
                showTargetScope = false,
            ),
        )
    }

    @Test
    fun periodAndViewOptionsKeepExistingOrderAndValues() {
        assertEquals(
            listOf(SearchPeriod.ALL, SearchPeriod.WEEK, SearchPeriod.MONTH, SearchPeriod.YEAR),
            SEARCH_PERIOD_OPTIONS,
        )
        assertEquals(listOf(0, 1000, 5000, 10000), SEARCH_VIEW_LEVELS)
    }
}
