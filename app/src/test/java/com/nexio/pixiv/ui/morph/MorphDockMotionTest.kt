package com.nexio.pixiv.ui.morph

import androidx.compose.runtime.BroadcastFrameClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MorphDockMotionTest {
    @Test
    fun fractionHandlesOvershootAndAnImmediateBack() {
        assertEquals(0f, dockReturnFraction(0f, 0f), 0f)
        assertEquals(1f, dockReturnFraction(0.4f, 0.43f), 0f)
        assertEquals(0f, dockReturnFraction(0.4f, -0.01f), 0f)
    }

    @Test
    fun interruptedEntryAndReopenKeepBothCurvesContinuous() {
        val clock = BroadcastFrameClock()
        runBlocking(clock) {
            var phase by mutableStateOf(DockPhase.Detail)
            var progress by mutableFloatStateOf(0.6f)
            val motion = MorphDockMotion({ phase }, { progress })
            val job = launch { motion.run() }
            var time = 0L
            suspend fun frames(count: Int) {
                repeat(count) {
                    Snapshot.sendApplyNotifications()
                    repeat(8) { yield() }
                    time += 16_666_667L
                    clock.sendFrame(time)
                    yield()
                }
            }
            frames(6)
            val hide = motion.away
            val blur = motion.blurFactor
            assertTrue(hide > 0f && hide < 1f && blur > 0f && blur < 1f)
            phase = DockPhase.Returning
            frames(1)
            assertEquals(hide, motion.away, 0.0001f)
            assertEquals(blur, motion.blurFactor, 0.0001f)
            progress = 0.3f
            frames(1)
            assertEquals(hide / 2f, motion.away, 0.0001f)
            assertEquals(blur / 2f, motion.blurFactor, 0.0001f)
            phase = DockPhase.Detail
            frames(1)
            assertEquals(hide / 2f, motion.away, 0.0001f)
            assertEquals(blur / 2f, motion.blurFactor, 0.0001f)
            progress = 1f
            frames(30)
            assertTrue(motion.hidden)
            phase = DockPhase.Returning
            frames(1)
            progress = 0.4f
            frames(1)
            assertEquals(0.4f, motion.away, 0.0001f)
            phase = DockPhase.Home
            frames(1)
            assertFalse(motion.hidden)
            assertEquals(0f, motion.away, 0f)
            assertEquals(0f, motion.blurFactor, 0f)
            job.cancelAndJoin()
        }
    }
}
