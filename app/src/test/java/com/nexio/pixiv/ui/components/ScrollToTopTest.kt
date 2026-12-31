package com.nexio.pixiv.ui.components

import org.junit.Assert.assertEquals
import org.junit.Test

class ScrollToTopTest {
    @Test
    fun triggerCallsEveryRegisteredTargetUntilUnregistered() {
        val controller = ScrollToTopController()
        var first = 0
        var second = 0
        controller.register { first++ }
        val removeSecond = controller.register { second++ }

        controller.scrollToTop()
        assertEquals(1, first)
        assertEquals(1, second)

        removeSecond()
        controller.scrollToTop()
        assertEquals(2, first)
        assertEquals(1, second)
    }

    @Test
    fun registeringDuringTriggerWaitForNextTrigger() {
        val controller = ScrollToTopController()
        var late = 0
        var registered = false
        controller.register {
            if (!registered) {
                registered = true
                controller.register { late++ }
            }
        }

        controller.scrollToTop()
        assertEquals(0, late)

        controller.scrollToTop()
        assertEquals(1, late)
    }
}
