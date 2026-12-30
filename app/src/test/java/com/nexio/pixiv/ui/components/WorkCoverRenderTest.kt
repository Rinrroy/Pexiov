package com.nexio.pixiv.ui.components

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.BroadcastFrameClock
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.unit.dp
import com.nexio.pixiv.ui.theme.NexioPixivTheme
import java.time.Duration
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [34], qualifiers = "mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class WorkCoverRenderTest {
    @Test
    fun cachedStripDoesNotShowBeforeCover() = runBlocking {
        val bitmap = Bitmap.createBitmap(128, 128, Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(Color.RED)
        WorkArt("render-cover").prepare(bitmap)
        val art = WorkArt("render-cover")
        val clock = BroadcastFrameClock()
        val activity = Robolectric.buildActivity(ComponentActivity::class.java).setup()
        try {
            val view = ComposeView(activity.get())
            activity.get().setContentView(view)
            view.setContent {
                NexioPixivTheme(isDark = false) {
                    Column {
                        Box(Modifier.size(128.dp).coverReveal(art).background(androidx.compose.ui.graphics.Color.Red))
                        Box(Modifier.size(128.dp, 48.dp).coverBand(art))
                    }
                }
            }
            val target = Bitmap.createBitmap(128, 176, Bitmap.Config.ARGB_8888)
            fun draw() {
                shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(50))
                view.draw(Canvas(target))
            }
            draw()
            val placeholder = target.getPixel(64, 64)
            assertEquals(255, Color.alpha(placeholder))
            assertEquals(placeholder, target.getPixel(64, 127))
            assertEquals(placeholder, target.getPixel(64, 155))

            // 慢加载开始脉冲后，接缝上下仍然必须使用完全相同的颜色。
            art.pulse = mutableFloatStateOf(0.8f)
            draw()
            val pulsing = target.getPixel(64, 64)
            assertEquals(pulsing, target.getPixel(64, 127))
            assertEquals(pulsing, target.getPixel(64, 155))

            val reveal = launch(clock, start = CoroutineStart.UNDISPATCHED) { art.reveal(bitmap, fromMemory = false) }
            clock.sendFrame(0L)
            yield()
            clock.sendFrame(64_000_000L)
            yield()
            draw()
            val mid = Color.green(target.getPixel(64, 64))
            assertTrue(mid in 1 until Color.green(pulsing))
            assertTrue(Color.green(target.getPixel(64, 155)) in 1 until Color.green(pulsing))
            clock.sendFrame(500_000_000L)
            withTimeout(2_000) { reveal.join() }
            draw()
            assertEquals(Color.RED, target.getPixel(64, 64))
            assertTrue(Color.red(target.getPixel(64, 155)) > Color.green(target.getPixel(64, 155)))
        } finally {
            activity.pause().stop().destroy()
        }
    }
}
