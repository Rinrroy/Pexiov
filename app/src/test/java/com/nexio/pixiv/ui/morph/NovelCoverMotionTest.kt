package com.nexio.pixiv.ui.morph

import androidx.compose.runtime.BroadcastFrameClock
import androidx.compose.runtime.MonotonicFrameClock
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.unit.dp
import com.nexio.pixiv.data.Novel
import com.nexio.pixiv.ui.Page
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class NovelCoverMotionTest {
    private val card = Rect(24f, 600f, 114f, 724f)
    private val hero = Rect(100f, 60f, 308f, 348f)

    @Test
    fun coverMatchesBothEnds() {
        assertEquals(card, novelCoverBounds(card, hero, 0f))
        assertEquals(hero, novelCoverBounds(card, hero, 1f))
        assertEquals(12.dp, novelCoverRadius(0f))
        assertEquals(18.dp, novelCoverRadius(1f))
    }

    @Test
    fun sizePositionAndCornerShareProgress() {
        assertEquals(Rect(62f, 330f, 211f, 536f), novelCoverBounds(card, hero, 0.5f))
        assertEquals(15.dp, novelCoverRadius(0.5f))
    }

    @Test
    fun scrolledAwayHeroKeepsReturningCoverAtCard() {
        assertEquals(card, novelCoverBounds(card, null, 0.6f))
    }

    private class Clock(private val sample: () -> Unit) : MonotonicFrameClock {
        private var frame = 0

        override suspend fun <R> withFrameNanos(onFrame: (Long) -> R): R {
            check(++frame < 500)
            return onFrame(frame * 16_666_667L).also { sample() }
        }
    }

    @Test
    fun directAndInterruptedBackFinishAtCardWithoutRestarting() {
        for (start in listOf(1f, 0.55f, 0.02f, 0f)) {
            val playback = NovelCoverPlayback()
            val samples = mutableListOf<Float>()
            runBlocking(Clock { samples.add(playback.progress) }) {
                playback.seek(start)
                playback.close()
                playback.close()
                playback.seek(0.9f)
                assertEquals(start, playback.progress, 0f)
                playback.play()
            }
            assertEquals(0f, playback.progress, 0f)
            assertTrue(samples.zipWithNext().all { (first, next) -> next <= first })
            if (start > 0.1f) assertTrue(samples.any { it > 0f && it < start })
        }
    }

    @Test
    fun cancelledGestureRestoresDetailAndAcceptsAnotherBack() {
        val playback = NovelCoverPlayback()
        runBlocking(Clock {}) {
            playback.play()
            assertEquals(1f, playback.progress, 0f)
            playback.seek(0.65f)
            playback.play()
            assertEquals(1f, playback.progress, 0f)
            playback.close()
            playback.play()
            assertEquals(0f, playback.progress, 0f)
        }
    }

    @Test
    fun sourceIsAvailableOnlyDuringCardClick() {
        val launcher = NovelCoverLauncher()
        val source = NovelCoverSource()
        launcher.open(source) { assertTrue(launcher.pending === source) }
        assertEquals(null, launcher.pending)
    }

    private fun page(id: Long) = Page.Novel(
        Novel(
            id = id,
            title = "小说$id",
            userName = "作者",
            userId = 7L,
            description = "",
            tags = emptyList(),
            textCount = 1000,
            bookmarkCount = 12,
            coverUrl = "",
            createDate = "",
        ),
    )

    @Test
    fun closingReleasesInputAndDifferentCardsOverlapUntilEachFinishes() {
        val sessions = NovelCoverSessions()
        sessions.open(page(1), NovelCoverSource())
        val first = sessions.active!!
        runBlocking(Clock {}) {
            first.playback.play()
            assertTrue(sessions.covered)
            first.playback.close()
            assertEquals(null, sessions.active)
            assertTrue(!sessions.covered)
            sessions.open(page(2), NovelCoverSource())
            val second = sessions.active!!
            assertEquals(2, sessions.items.size)
            second.playback.seek(0.4f)
            assertEquals(1f, sessions.progress, 0f)
            first.playback.play()
            sessions.finish(first)
            assertEquals(0.4f, sessions.progress, 0f)
            assertSame(second, sessions.active)
            second.playback.close()
            second.playback.play()
            sessions.finish(second)
            assertTrue(sessions.items.isEmpty())
        }
    }

    @Test
    fun sameCardReversesAtCurrentProgressAndKeepsItsSessionAboveOlderExits() {
        val sessions = NovelCoverSessions()
        val source = NovelCoverSource()
        sessions.open(page(1), source)
        val first = sessions.active!!
        runBlocking(Clock {}) {
            first.playback.seek(0.6f)
            first.playback.close()
            sessions.open(page(2), NovelCoverSource())
            val second = sessions.active!!
            second.playback.seek(0.3f)
            second.playback.close()
            repeat(4) {
                sessions.open(page(1), source)
                assertSame(first, sessions.items.last())
                assertSame(first, sessions.active)
                assertEquals(0.6f, first.progress, 0f)
                sessions.finish(first)
                assertEquals(2, sessions.items.size)
                first.playback.close()
            }
            sessions.open(page(1), source)
            first.playback.play()
            assertEquals(1f, first.progress, 0f)
            assertTrue(second.playback.closing)
            sessions.clear()
            assertEquals(0f, sessions.progress, 0f)
        }
    }

    @Test
    fun parallelExitAndEntryCanBothReverseOnTheSameFrame() {
        val clock = BroadcastFrameClock()
        val sessions = NovelCoverSessions()
        val source = NovelCoverSource()
        runBlocking(clock) {
            var time = 0L
            suspend fun frames(count: Int) {
                repeat(count) {
                    time += 16_666_667L
                    clock.sendFrame(time)
                    yield()
                }
            }
            fun animate(layer: NovelCoverMotion) = launch(start = CoroutineStart.UNDISPATCHED) {
                layer.playback.play()
                if (layer.playback.closing) sessions.finish(layer)
            }

            sessions.open(page(1), source)
            val first = sessions.active!!
            first.playback.seek(1f)
            first.playback.close()
            val exiting = animate(first)
            sessions.open(page(2), NovelCoverSource())
            val second = sessions.active!!
            val entering = animate(second)
            frames(10)
            val a = first.progress
            val b = second.progress
            assertTrue(a > 0f && a < 1f && b > 0f && b < 1f)
            assertEquals(maxOf(a, b), sessions.progress, 0f)

            second.playback.close()
            sessions.open(page(1), source)
            exiting.cancelAndJoin()
            entering.cancelAndJoin()
            val resumed = animate(first)
            val leaving = animate(second)
            frames(1)
            assertEquals(a, first.progress, 0.0001f)
            assertEquals(b, second.progress, 0.0001f)
            frames(4)
            assertTrue(first.progress > a && second.progress < b)
            frames(45)
            assertTrue(resumed.isCompleted && leaving.isCompleted)
            assertSame(first, sessions.items.single())
            assertEquals(1f, first.progress, 0f)
        }
    }

    @Test
    fun relatedCoverClosesIntoItsOwnRowWithoutClosingTheParent() {
        val home = NovelCoverSessions()
        home.open(page(1), NovelCoverSource())
        val parent = home.active!!
        val source = NovelCoverSource(RelatedNovelRadius)
        runBlocking(Clock {}) {
            parent.playback.play()
            parent.children.open(page(2), source)
            val child = parent.children.active!!
            assertEquals(14.dp, novelCoverRadius(0f, child.source.radius))
            assertEquals(16.dp, novelCoverRadius(0.5f, child.source.radius))
            assertEquals(18.dp, novelCoverRadius(1f, child.source.radius))
            child.playback.play()
            assertTrue(parent.children.covered)
            child.playback.close()
            assertEquals(null, parent.children.active)
            assertSame(parent, home.active)
            child.playback.play()
            parent.children.finish(child)
            assertTrue(parent.children.items.isEmpty())
            assertEquals(1f, parent.progress, 0f)
        }
    }

    @Test
    fun fullPlaybackTakes540MillisInAnd380MillisOut() {
        val clock = BroadcastFrameClock()
        val playback = NovelCoverPlayback()
        runBlocking(clock) {
            suspend fun frame(millis: Long) {
                clock.sendFrame(millis * 1_000_000)
                yield()
            }
            val entering = launch(start = CoroutineStart.UNDISPATCHED) { playback.play() }
            frame(1)
            frame(540)
            assertTrue(entering.isActive)
            frame(541)
            assertTrue(entering.isCompleted)
            playback.close()
            val exiting = launch(start = CoroutineStart.UNDISPATCHED) { playback.play() }
            frame(600)
            frame(979)
            assertTrue(exiting.isActive)
            frame(980)
            assertTrue(exiting.isCompleted)
        }
    }
}
