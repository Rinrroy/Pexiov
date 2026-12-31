package com.nexio.pixiv.ui.components

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BackToTopTest {
    @Test
    fun distanceTrackerShowsAfterThresholdAndHidesOnReturn() {
        val tracker = BackToTopDistanceTracker(thresholdPx = 100f)
        assertFalse(tracker.isVisible)

        tracker.reconcile(firstVisibleItemIndex = 0, firstVisibleItemScrollOffset = 0)
        assertFalse(tracker.isVisible)

        tracker.onScroll(60f)
        tracker.reconcile(firstVisibleItemIndex = 0, firstVisibleItemScrollOffset = 60)
        assertFalse(tracker.isVisible)

        tracker.onScroll(50f)
        tracker.reconcile(firstVisibleItemIndex = 0, firstVisibleItemScrollOffset = 110)
        assertTrue(tracker.isVisible)

        tracker.onScroll(-40f)
        tracker.reconcile(firstVisibleItemIndex = 0, firstVisibleItemScrollOffset = 70)
        assertFalse(tracker.isVisible)

        tracker.onScroll(-80f)
        tracker.reconcile(firstVisibleItemIndex = 0, firstVisibleItemScrollOffset = 0)
        assertFalse(tracker.isVisible)
    }

    @Test
    fun distanceTrackerKeepsNestedScrollDistanceWhenFirstItemLeavesViewport() {
        val tracker = BackToTopDistanceTracker(thresholdPx = 100f)
        tracker.reconcile(firstVisibleItemIndex = 0, firstVisibleItemScrollOffset = 50)

        tracker.onScroll(20f)
        tracker.reconcile(firstVisibleItemIndex = 1, firstVisibleItemScrollOffset = 0)
        assertFalse(tracker.isVisible)

        tracker.onScroll(40f)
        tracker.reconcile(firstVisibleItemIndex = 2, firstVisibleItemScrollOffset = 10)
        assertTrue(tracker.isVisible)
    }

    @Test
    fun distanceTrackerAssumesVisibleWhenRestoredDeepInList() {
        val tracker = BackToTopDistanceTracker(thresholdPx = 100f)

        tracker.reconcile(firstVisibleItemIndex = 5, firstVisibleItemScrollOffset = 0)
        assertTrue(tracker.isVisible)

        tracker.onScroll(-30f)
        tracker.reconcile(firstVisibleItemIndex = 4, firstVisibleItemScrollOffset = 50)
        assertTrue(tracker.isVisible)

        tracker.reconcile(firstVisibleItemIndex = 0, firstVisibleItemScrollOffset = 40)
        assertFalse(tracker.isVisible)
    }

    @Test
    fun distanceTrackerTreatsProgrammaticJumpWithoutScrollDeltaAsUnknown() {
        val tracker = BackToTopDistanceTracker(thresholdPx = 100f)
        tracker.reconcile(firstVisibleItemIndex = 0, firstVisibleItemScrollOffset = 0)

        tracker.reconcile(firstVisibleItemIndex = 3, firstVisibleItemScrollOffset = 0)
        assertTrue(tracker.isVisible)

        tracker.onScroll(-20f)
        tracker.reconcile(firstVisibleItemIndex = 2, firstVisibleItemScrollOffset = 0)
        assertTrue(tracker.isVisible)

        tracker.reconcile(firstVisibleItemIndex = 0, firstVisibleItemScrollOffset = 0)
        assertFalse(tracker.isVisible)
    }

    @Test
    fun distanceTrackerHidesAfterJumpBackToTopFromScrolledPosition() {
        val tracker = BackToTopDistanceTracker(thresholdPx = 100f)
        tracker.reconcile(firstVisibleItemIndex = 0, firstVisibleItemScrollOffset = 0)
        tracker.onScroll(150f)
        tracker.reconcile(firstVisibleItemIndex = 2, firstVisibleItemScrollOffset = 0)
        assertTrue(tracker.isVisible)

        tracker.reconcile(firstVisibleItemIndex = 0, firstVisibleItemScrollOffset = 0)
        assertFalse(tracker.isVisible)
    }

    @Test
    fun doubleTapTrackerRequiresTimeWindowAndNearbyPosition() {
        val tracker = TopDoubleTapTracker(
            maxDistancePx = 20f,
            minIntervalMs = 40L,
            maxIntervalMs = 300L,
        )

        assertFalse(tracker.onTap(timeMs = 1000L, x = 10f, y = 10f))
        assertFalse(tracker.onTap(timeMs = 1020L, x = 10f, y = 10f))
        assertTrue(tracker.onTap(timeMs = 1100L, x = 14f, y = 16f))
        assertFalse(tracker.onTap(timeMs = 1120L, x = 14f, y = 16f))

        tracker.reset()
        assertFalse(tracker.onTap(timeMs = 2000L, x = 0f, y = 0f))
        assertFalse(tracker.onTap(timeMs = 2100L, x = 25f, y = 0f))
        assertTrue(tracker.onTap(timeMs = 2150L, x = 30f, y = 0f))
    }

    @Test
    fun doubleTapTrackerRejectsSlowTapAndResetsAfterHit() {
        val tracker = TopDoubleTapTracker(
            maxDistancePx = 20f,
            minIntervalMs = 40L,
            maxIntervalMs = 300L,
        )

        assertFalse(tracker.onTap(timeMs = 1000L, x = 5f, y = 5f))
        assertFalse(tracker.onTap(timeMs = 1301L, x = 5f, y = 5f))

        tracker.reset()
        assertFalse(tracker.onTap(timeMs = 2000L, x = 5f, y = 5f))
        assertTrue(tracker.onTap(timeMs = 2100L, x = 5f, y = 5f))
        assertFalse(tracker.onTap(timeMs = 2200L, x = 5f, y = 5f))
        assertTrue(tracker.onTap(timeMs = 2300L, x = 5f, y = 5f))
    }

    @Test
    fun doubleTapTrackerRejectsBackwardTimestamps() {
        val tracker = TopDoubleTapTracker(maxDistancePx = 20f)

        assertFalse(tracker.onTap(timeMs = 1000L, x = 0f, y = 0f))
        assertFalse(tracker.onTap(timeMs = 999L, x = 0f, y = 0f))
        assertTrue(tracker.onTap(timeMs = 1050L, x = 0f, y = 0f))
    }

    @Test
    fun trackedRegistrationsAggregateVisibilityAndIgnoreUpdatesAfterUnregister() {
        val controller = ScrollToTopController()
        var tapped = 0
        controller.register { tapped++ }
        val first = controller.registerTracked()
        val second = controller.registerTracked()
        assertFalse(controller.canScrollToTop)

        first.updateScrolled(true)
        assertTrue(controller.canScrollToTop)

        second.updateScrolled(true)
        first.updateScrolled(false)
        assertTrue(controller.canScrollToTop)

        second.unregister()
        assertFalse(controller.canScrollToTop)

        first.unregister()
        first.unregister()
        first.updateScrolled(true)
        assertFalse(controller.canScrollToTop)

        controller.scrollToTop()
        assertTrue(tapped == 1)
    }
}
