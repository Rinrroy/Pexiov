package com.nexio.pixiv.ui.screens

import com.nexio.pixiv.R
import com.nexio.pixiv.ui.components.followedOnlySummaryRes
import org.junit.Assert.assertEquals
import org.junit.Test

class SearchFollowedOnlyFilterTest {
    @Test
    fun disabledFilterDoesNotSuggestAnActiveSync() {
        assertEquals(
            R.string.followed_only_summary,
            followedOnlySummaryRes(false, true, 99L, 0L, 0, false, false),
        )
    }
}
