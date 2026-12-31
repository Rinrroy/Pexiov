package com.nexio.pixiv.ui.screens

import android.app.Application
import android.graphics.RenderNode
import android.os.Looper
import android.os.SystemClock
import android.view.MotionEvent
import androidx.activity.ComponentActivity
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.BroadcastFrameClock
import androidx.compose.runtime.Recomposer
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getAllSemanticsNodes
import androidx.compose.ui.semantics.getOrNull
import com.haooz.softglass.backdrop.backdrops.rememberLayerBackdrop
import com.nexio.pixiv.data.I18n
import com.nexio.pixiv.data.SearchPeriod
import com.nexio.pixiv.ui.glass.AppMaterialSettings
import com.nexio.pixiv.ui.theme.NexioPixivTheme
import java.time.Duration
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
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
@Config(application = Application::class, sdk = [34], qualifiers = "en-w800dp-h360dp-land-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SearchFilterGestureTest {
    @Test
    fun swipePastHeadersThenTapLastYear() {
        val activity = Robolectric.buildActivity(ComponentActivity::class.java).setup()
        val clock = BroadcastFrameClock()
        val scope = CoroutineScope(Dispatchers.Main.immediate + clock)
        val recomposer = Recomposer(scope.coroutineContext)
        scope.launch { recomposer.runRecomposeAndApplyChanges() }
        try {
            val view = ComposeView(activity.get())
            AppMaterialSettings.lockTo(AppMaterialSettings.NONE)
            I18n.init(activity.get().application)
            view.setParentCompositionContext(recomposer)
            activity.get().setContentView(view)
            val shown = mutableStateOf(false)
            val selections = mutableListOf<Int>()
            view.setContent {
                NexioPixivTheme(isDark = false) {
                    BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.TopEnd) {
                        SearchFilterMenu(
                            show = shown.value,
                            backdrop = rememberLayerBackdrop(),
                            fraction = remember { Animatable(0f) },
                            materialAlpha = 1f,
                            sortMode = 0,
                            availableHeight = maxHeight,
                            onShowChange = { shown.value = it },
                            onSort = { error("滚动时误选排序") },
                            onMinBookmarks = {},
                            onMinViews = {},
                            onPeriod = {
                                selections.add(it)
                                shown.value = false
                            },
                        )
                    }
                }
            }
            val frame = RenderNode("filter")
            fun advance(count: Int) = repeat(count) {
                shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(40))
                clock.sendFrame(SystemClock.uptimeMillis() * 1_000_000L)
                view.draw(frame.beginRecording(800, 360))
                frame.endRecording()
            }

            fun touch(action: Int, x: Float, y: Float, start: Long) {
                val event = MotionEvent.obtain(start, SystemClock.uptimeMillis(), action, x, y, 0)
                try {
                    view.dispatchTouchEvent(event)
                } finally {
                    event.recycle()
                }
                advance(1)
            }

            advance(4)
            shown.value = true
            advance(40)
            // 从面板下部向上滑过「检索范围」，抬手不应展开分组或选择排序。
            val swipe = SystemClock.uptimeMillis()
            touch(MotionEvent.ACTION_DOWN, 670f, 275f, swipe)
            for (step in 1..9) touch(MotionEvent.ACTION_MOVE, 670f, 275f - step * 20, swipe)
            touch(MotionEvent.ACTION_UP, 670f, 95f, swipe)
            advance(50)

            val owner = (view.getChildAt(0) as RootForTest).semanticsOwner
            val year = owner.getAllSemanticsNodes(mergingEnabled = false).first {
                it.config.getOrNull(SemanticsProperties.Text)?.firstOrNull()?.text == periodLabel(SearchPeriod.YEAR)
            }
            assertTrue(year.boundsInRoot.height > 0)
            val center = year.boundsInRoot.center
            val tap = SystemClock.uptimeMillis()
            touch(MotionEvent.ACTION_DOWN, center.x, center.y, tap)
            touch(MotionEvent.ACTION_UP, center.x, center.y, tap)
            advance(5)
            assertEquals(listOf(SearchPeriod.YEAR), selections)
        } finally {
            recomposer.cancel()
            scope.cancel()
            activity.pause().stop().destroy()
        }
    }
}
