package com.nexio.pixiv.ui.components

import org.junit.Assert.assertEquals
import org.junit.Test

class PageStateTest {
    @Test
    fun asymmetricInsetsAndHeadersDoNotShiftTheScreenCenter() {
        for (top in listOf(0, 84, 220, 336)) {
            val offset = StateSpace(height = 960, top = top, bottom = 135).leadingSpace(180)
            assertEquals(480, top + offset + 90)
        }
    }

    @Test
    fun stateKeepsItsPositionInTheListDuringScroll() {
        val rest = StateSpace(800, StateSpace.itemTop(800, 96, firstOffset = 0, itemOffset = 128), 60)
        val scrolled = StateSpace(800, StateSpace.itemTop(800, 96, firstOffset = -56, itemOffset = 72), 60)
        assertEquals(116, rest.leadingSpace(120))
        assertEquals(rest.leadingSpace(120), scrolled.leadingSpace(120))
        val longHeader = StateSpace(800, StateSpace.itemTop(800, 96, firstOffset = null, itemOffset = 128), 60)
        assertEquals(0, longHeader.leadingSpace(120))
    }

    @Test
    fun retainedHeaderOffsetKeepsLoadingCenteredAndScrollable() {
        for (scroll in listOf(32, 112)) {
            val space = StateSpace(height = 940, top = 230, bottom = 120, reservedScrollPx = scroll)
            assertEquals(940 + scroll, space.top + space.itemHeight(128) + space.bottom)
            assertEquals(470, space.top - scroll + space.leadingSpace(128) + 64)
            assertEquals(1200, space.itemHeight(1200))
        }
    }

    @Test
    fun tabletRailIsBalancedWhenThereIsRoomForTheMessage() {
        val space = StateSpace(height = 800, top = 120, bottom = 0, viewportWidth = 900)
        assertEquals(100, space.railCompensation(windowWidth = 1000, availableWidth = 868, minContentWidth = 320))
        assertEquals(0, space.railCompensation(windowWidth = 1000, availableWidth = 300, minContentWidth = 320))
    }

    @Test
    fun shortViewportAvoidsControlsAndAllowsOversizedContentToScroll() {
        assertEquals(0, StateSpace(400, 192, 24).leadingSpace(120))
        assertEquals(40, StateSpace(400, 40, 200).leadingSpace(120))
        assertEquals(0, StateSpace(400, 80, 40).leadingSpace(520))
        assertEquals(0, StateSpace(0, 0, 0).leadingSpace(100))
    }
}
