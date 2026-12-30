package com.nexio.pixiv.ui.components

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class WorkArtTest {
    @Test
    fun stripUsesTheDisplayedBottomEdgeAndSurvivesCoverEviction() = runBlocking {
        val art = WorkArt("local-cover")
        val cover = Bitmap.createBitmap(320, 480, Bitmap.Config.ARGB_8888)
        cover.eraseColor(Color.BLUE)
        cover.setPixels(IntArray(320 * 40) { Color.RED }, 0, 320, 0, 440, 320, 40)
        art.reveal(cover, fromMemory = true)
        assertEquals(1f, art.progress, 0f)
        cover.recycle()

        val strip = checkNotNull(art.strip)
        assertEquals(160, strip.width)
        assertEquals(64, strip.height)
        assertEquals(Color.RED, strip.asAndroidBitmap().getPixel(80, 0))
        assertEquals(Color.BLUE, strip.asAndroidBitmap().getPixel(80, 63))
        val cached = WorkArt(art.url)
        assertSame(strip, cached.strip)
        assertEquals(0f, cached.progress, 0f)
        cached.reveal(null, fromMemory = true)
        assertEquals(1f, cached.progress, 0f)
        clearCoverStripCache()
        assertNull(WorkArt(art.url).strip)
        assertEquals(Color.RED, strip.asAndroidBitmap().getPixel(80, 0))
    }

    @Test
    fun scrollingGateCancelsOffscreenWorkAndDelegatesVisibleRequests() = runBlocking {
        val idle = async(start = CoroutineStart.UNDISPATCHED) { scrollingCoverFetcher(isScrolling = { false }).fetch() }
        assertTrue(idle.isCompleted)
        assertNull(idle.await())
        var delegated = false
        val skipped = async(start = CoroutineStart.UNDISPATCHED) {
            // 放宽等待上限，避免慢机器上快照初始化耗时超过 64ms 让超时先到、取消来不及生效
            scrollingCoverFetcher(isScrolling = { true }, waitMillis = 60_000L).fetch()
            delegated = true
        }
        assertTrue(skipped.isActive)
        skipped.cancelAndJoin()
        assertFalse(delegated)
        assertNull(withTimeout(2_000) { scrollingCoverFetcher(isScrolling = { true }).fetch() })
    }
}
