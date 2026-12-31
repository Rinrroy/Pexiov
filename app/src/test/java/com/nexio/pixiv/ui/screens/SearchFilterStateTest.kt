package com.nexio.pixiv.ui.screens

import com.nexio.pixiv.data.SearchPeriod
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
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
    fun resolveExpandedGroupOnlyAcceptsVisibleGroups() {
        val visible = listOf(SearchFilterGroup.BOOKMARKS, SearchFilterGroup.VIEWS)
        assertEquals(
            SearchFilterGroup.BOOKMARKS,
            resolveExpandedFilterGroup("BOOKMARKS", visible),
        )
        assertNull(resolveExpandedFilterGroup("R18", visible))
        assertNull(resolveExpandedFilterGroup("bogus", visible))
        assertNull(resolveExpandedFilterGroup(null, visible))
    }

    @Test
    fun toggleExpandsOneGroupAtATimeAndCollapsesSameGroup() {
        val visible = SearchFilterGroup.entries.toList()
        assertEquals(
            SearchFilterGroup.VIEWS,
            toggleExpandedFilterGroup(null, SearchFilterGroup.VIEWS, visible),
        )
        assertEquals(
            SearchFilterGroup.TARGET_SCOPE,
            toggleExpandedFilterGroup(SearchFilterGroup.VIEWS, SearchFilterGroup.TARGET_SCOPE, visible),
        )
        assertNull(
            toggleExpandedFilterGroup(
                SearchFilterGroup.TARGET_SCOPE,
                SearchFilterGroup.TARGET_SCOPE,
                visible,
            ),
        )
    }

    @Test
    fun toggleIgnoresHiddenGroupAndDropsStaleSelection() {
        val visible = listOf(SearchFilterGroup.R18, SearchFilterGroup.TARGET_SCOPE)
        assertEquals(
            SearchFilterGroup.R18,
            toggleExpandedFilterGroup(SearchFilterGroup.R18, SearchFilterGroup.BOOKMARKS, visible),
        )
        assertNull(
            toggleExpandedFilterGroup(SearchFilterGroup.BOOKMARKS, SearchFilterGroup.VIEWS, visible),
        )
        assertNull(
            toggleExpandedFilterGroup(null, SearchFilterGroup.BOOKMARKS, visible),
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
