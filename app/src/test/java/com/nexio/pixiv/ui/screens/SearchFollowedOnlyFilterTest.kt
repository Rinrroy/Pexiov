package com.nexio.pixiv.ui.screens

import com.nexio.pixiv.R
import com.nexio.pixiv.ui.components.followedOnlySummaryRes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchFollowedOnlyFilterTest {
    @Test
    fun disabledFilterDoesNotSuggestAnActiveSync() {
        assertEquals(
            R.string.followed_only_summary,
            followedOnlySummaryRes(false, true, 99L, 0L, 0, false, false),
        )
    }

    @Test
    fun followedOnlySwitchIsInlineWithR18AndTogglesWithoutExpandingGroup() {
        val visible = visibleSearchFilterGroups(
            showR18Mode = true,
            loggedIn = true,
            novelMode = false,
            showTargetScope = true,
        )
        val illustrativeSwitch = followedOnlyFilterControl(
            visibleGroups = visible,
            loggedIn = true,
            current = false,
        )
        assertTrue(illustrativeSwitch.visible)
        assertEquals(true, illustrativeSwitch.toggleValue)

        val turnsOff = followedOnlyFilterControl(
            visibleGroups = visible,
            loggedIn = true,
            current = true,
        )
        assertEquals(false, turnsOff.toggleValue)

        val novelVisible = visibleSearchFilterGroups(
            showR18Mode = true,
            loggedIn = true,
            novelMode = true,
            showTargetScope = true,
        )
        val novelSwitch = followedOnlyFilterControl(
            visibleGroups = novelVisible,
            loggedIn = true,
            current = false,
        )
        assertTrue(novelSwitch.visible)
        assertEquals(true, novelSwitch.toggleValue)

        // 单开手风琴只改变展开组，开关仍内联可见、点击结果不受影响。
        val expandedR18 = toggleExpandedFilterGroup(null, SearchFilterGroup.R18, visible)
        val expandedViews = toggleExpandedFilterGroup(expandedR18, SearchFilterGroup.VIEWS, visible)
        assertEquals(SearchFilterGroup.VIEWS, expandedViews)
        assertEquals(
            illustrativeSwitch,
            followedOnlyFilterControl(visible, loggedIn = true, current = false),
        )
    }

    @Test
    fun followedOnlySwitchIsHiddenForUserSearchAndDisabledLoggedOut() {
        val userVisible = visibleSearchFilterGroups(
            showR18Mode = false,
            loggedIn = true,
            novelMode = false,
            showTargetScope = false,
        )
        val userControl = followedOnlyFilterControl(userVisible, loggedIn = true, current = false)
        assertFalse(userControl.visible)
        assertNull(userControl.toggleValue)

        val loggedOutVisible = visibleSearchFilterGroups(
            showR18Mode = true,
            loggedIn = false,
            novelMode = false,
            showTargetScope = true,
        )
        val loggedOutControl = followedOnlyFilterControl(loggedOutVisible, loggedIn = false, current = false)
        assertTrue(loggedOutControl.visible)
        assertNull(loggedOutControl.toggleValue)
    }
}
