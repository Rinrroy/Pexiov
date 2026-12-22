package com.nexio.pixiv.ui.components.switches

import androidx.compose.runtime.MonotonicFrameClock
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SwitchMotionTest {
    private class Clock : MonotonicFrameClock {
        var frames = 0

        override suspend fun <R> withFrameNanos(onFrame: (Long) -> R): R {
            check(++frames < 1000)
            return onFrame(frames * 8_333_333L)
        }
    }

    @Test
    fun fractionalAndIntegerEndpointsStayIdle() {
        for (travel in listOf(22f, 45.125f, 60.5f, 63.999f)) {
            for (rtl in listOf(true, false)) {
                for (checked in listOf(true, false)) {
                    val clock = Clock()
                    runBlocking(clock) {
                        val state = CouiSwitchMotion(checked, travel, rtl, this)
                        repeat(10) { state.reconcile(checked) }
                    }
                    assertEquals(0, clock.frames)
                }
            }
        }
    }

    @Test
    fun toggleSettlesOnceInBothDirections() {
        for (rtl in listOf(false, true)) {
            val clock = Clock()
            runBlocking(clock) {
                val state = CouiSwitchMotion(false, 60.5f, rtl, this)
                for ((index, checked) in listOf(true, false).withIndex()) {
                    val before = clock.frames
                    state.update(checked, enabled = true)
                    yield()
                    assertTrue(clock.frames > before)
                    assertEquals(index + 1, state.settled)
                    assertEquals(if (checked != rtl) 60f else 0f, state.translation, 0f)
                    val after = clock.frames
                    state.reconcile(checked)
                    yield()
                    assertEquals(after, clock.frames)
                }
            }
        }
    }
}
