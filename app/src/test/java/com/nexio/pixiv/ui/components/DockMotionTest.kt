package com.nexio.pixiv.ui.components

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DockMotionTest {

    @Test
    fun dockDrawsInFullVisualRange() {
        assertTrue(dockShouldDrawLayer(0f))
        assertTrue(dockShouldDrawLayer(0.4f))
        assertTrue(dockShouldDrawLayer(0.949f))
    }

    @Test
    fun dockResumesDrawingWhenBackGestureRestoresFivePercentOpacity() {
        assertFalse(dockShouldDrawLayer(1f))
        assertFalse(dockShouldDrawLayer(0.951f))
        assertTrue(dockShouldDrawLayer(0.95f))
    }
}
