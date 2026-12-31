package com.nexio.pixiv.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PageCountBadgeTest {
    @Test
    fun singleAndUnknownPagesHaveNoBadge() {
        assertNull(pageCountBadgeLabel(1))
        assertNull(pageCountBadgeLabel(0))
        assertNull(pageCountBadgeLabel(-1))
    }

    @Test
    fun multiPageArtworksUseUpperP() {
        assertEquals("2P", pageCountBadgeLabel(2))
        assertEquals("12P", pageCountBadgeLabel(12))
        assertEquals("1000P", pageCountBadgeLabel(1000))
    }
}
