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
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getAllSemanticsNodes
import androidx.compose.ui.semantics.getOrNull
import com.haooz.softglass.backdrop.backdrops.rememberLayerBackdrop
import com.nexio.pixiv.R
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
    fun swipePastHeadersThenTapLastYear() = selectPeriod(800, 360, SearchPeriod.YEAR, scroll = true)

    @Test
    @Config(qualifiers = "en-w411dp-h850dp-port-mdpi")
    fun lastYearOutsideParentPanelIsClickable() = selectPeriod(411, 850, SearchPeriod.YEAR)

    @Test
    fun lastMonthIsClickableInLandscape() = selectPeriod(800, 360, SearchPeriod.MONTH, scroll = true)

    @Test
    @Config(qualifiers = "en-w411dp-h850dp-port-mdpi")
    fun lastWeekOutsideParentPanelIsClickable() = selectPeriod(411, 850, SearchPeriod.WEEK)

    private fun selectPeriod(width: Int, height: Int, period: Int, scroll: Boolean = false) {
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
                // 仅点按时没有滑选动画，手动帧时钟也要提交输入期间的状态变化。
                Snapshot.sendApplyNotifications()
                clock.sendFrame(SystemClock.uptimeMillis() * 1_000_000L)
                view.draw(frame.beginRecording(width, height))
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
            if (scroll) {
                // 从面板下部向上滑过「检索范围」，抬手不应展开分组或选择排序。
                val swipe = SystemClock.uptimeMillis()
                touch(MotionEvent.ACTION_DOWN, 670f, 275f, swipe)
                for (step in 1..9) touch(MotionEvent.ACTION_MOVE, 670f, 275f - step * 20, swipe)
                touch(MotionEvent.ACTION_UP, 670f, 95f, swipe)
                advance(50)
            }

            val owner = (view.getChildAt(0) as RootForTest).semanticsOwner
            fun findText(text: String) = owner.getAllSemanticsNodes(mergingEnabled = false).firstOrNull {
                it.config.getOrNull(SemanticsProperties.Text)?.firstOrNull()?.text == text
            }

            fun tapText(text: String) {
                val node = checkNotNull(findText(text)) { "找不到 $text" }
                assertTrue("$text ${node.boundsInRoot}", node.boundsInRoot.height > 0)
                val center = node.boundsInRoot.center
                assertTrue("$text $center", center.y in 0f..view.height.toFloat())
                val tap = SystemClock.uptimeMillis()
                touch(MotionEvent.ACTION_DOWN, center.x, center.y, tap)
                touch(MotionEvent.ACTION_UP, center.x, center.y, tap)
                advance(25)
            }

            assertTrue(findText(periodLabel(period)) == null)
            tapText(I18n.t(R.string.time_range))
            tapText(periodLabel(period))
            assertEquals(listOf(period), selections)
        } finally {
            recomposer.cancel()
            scope.cancel()
            activity.pause().stop().destroy()
        }
    }
}
