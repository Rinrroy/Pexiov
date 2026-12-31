package com.nexio.pixiv.widget

import android.app.Application
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.appwidget.AppWidgetProviderInfo
import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.os.Bundle
import android.widget.TextView
import com.nexio.pixiv.R
import com.nexio.pixiv.data.I18n
import com.nexio.pixiv.data.PrefsKeys
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * 用真实 AppWidgetManager 实例注册与 RemoteViews 渲染验证标准/小米多尺寸组件：
 * 注册枚举、默认快照共享、实例自己的取图 PID 与文件，以及重置/删除互不影响。
 * 取图器注入为本地图，不访问网络，也不触发 provider 的异步广播。
 */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [34], qualifiers = "mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class WidgetInstanceIsolationTest {
    private val app: Application get() = RuntimeEnvironment.getApplication()
    private val manager: AppWidgetManager get() = AppWidgetManager.getInstance(app)
    private val prefs get() = app.getSharedPreferences(PrefsKeys.FILE_WIDGET, Context.MODE_PRIVATE)

    @Before
    fun resetWidgetState() {
        I18n.init(app)
        prefs.edit().clear().commit()
        File(app.filesDir, "widget").deleteRecursively()
    }

    private fun register(id: Int, providerClass: Class<out AppWidgetProvider>, widthDp: Int = 0, heightDp: Int = 0) {
        val info = AppWidgetProviderInfo().apply { provider = ComponentName(app, providerClass) }
        shadowOf(manager).putWidgetInfo(id, info)
        if (widthDp > 0 && heightDp > 0) {
            manager.updateAppWidgetOptions(
                id,
                Bundle().apply {
                    putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, widthDp)
                    putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, heightDp)
                },
            )
        }
    }

    private fun titleOf(id: Int): String? =
        shadowOf(manager).getViewFor(id).findViewById<TextView>(R.id.widget_title).text.toString()

    private fun instanceFile(id: Int) = File(app.filesDir, widgetInstanceSnapshotPath(id))
    private val defaultFile get() = File(app.filesDir, WIDGET_DEFAULT_SNAPSHOT_PATH)

    private fun seedConfig(defaultPid: Long = 0L, vararg overrides: Pair<Int, Long>) {
        prefs.edit().apply {
            if (defaultPid > 0L) putLong(PrefsKeys.WIDGET_CUSTOM_PID, defaultPid)
            if (overrides.isNotEmpty()) {
                putStringSet(PrefsKeys.WIDGET_INSTANCE_PIDS, overrides.map { "${it.first}:${it.second}" }.toSet())
            }
        }.commit()
    }

    private fun snapshot(pid: Long) = WidgetSnapshot(
        illustId = 1000L + pid,
        title = "cover-$pid",
        author = "author-$pid",
        updatedAt = 1_700_000_000_000L + pid,
        cover = Bitmap.createBitmap(16, 16, Bitmap.Config.ARGB_8888).also { it.eraseColor(Color.rgb(40, 80, 120)) },
        custom = pid > 0L,
        views = 123,
        bookmarks = 45,
    )

    private suspend fun refresh(
        provider: Class<out AppWidgetProvider>,
        ids: IntArray,
        requested: MutableList<Long>,
    ) {
        RankingWidget.refreshWithFetcher(app, manager, ids, provider) { pid, _ ->
            requested += pid
            snapshot(pid)
        }
    }

    @Test
    fun everyStandardAndXiaomiSizeEnumeratesOwnInstancesAndRendersDefaults() = runBlocking {
        val sizes = listOf(
            Triple(RankingWidgetProvider::class.java, 100, 101),
            Triple(RankingWideWidgetProvider::class.java, 110, 111),
            Triple(RankingLargeWidgetProvider::class.java, 120, 121),
            Triple(XiaomiRankingCompactWidgetProvider::class.java, 200, 201),
            Triple(XiaomiRankingWideWidgetProvider::class.java, 210, 211),
            Triple(XiaomiRankingLargeWidgetProvider::class.java, 220, 221),
        )
        assertEquals(sizes.map { it.first }, RankingWidget.providers)
        sizes.forEach { (provider, first, second) ->
            register(first, provider)
            register(second, provider)
        }

        sizes.forEach { (provider, first, second) ->
            val component = ComponentName(app, provider)
            assertEquals(setOf(first, second), manager.getAppWidgetIds(component).toSet())
            val xiaomi = provider.name.startsWith("com.nexio.pixiv.widget.Xiaomi")
            listOf(first, second).forEach { id ->
                assertTrue(RankingWidget.widgetExists(app, id))
                assertEquals(xiaomi, RankingWidget.isXiaomiWidget(app, id))
            }
            val requested = mutableListOf<Long>()
            refresh(provider, intArrayOf(first, second), requested)
            assertEquals("默认主图只取一次，由该 provider 的两个实例共享", listOf(0L), requested)
            assertEquals("cover-0", titleOf(first))
            assertEquals("cover-0", titleOf(second))
        }

        assertFalse(RankingWidget.widgetExists(app, 999))
        assertFalse(RankingWidget.isXiaomiWidget(app, 100))
        assertTrue(defaultFile.exists())
    }

    @Test
    fun xiaomiOverridesOnlyFetchOwnPidsAndKeepSeparateSnapshotFiles() = runBlocking {
        val provider = XiaomiRankingWideWidgetProvider::class.java
        register(301, provider, widthDp = 250, heightDp = 110)
        register(302, provider, widthDp = 250, heightDp = 110)
        seedConfig(defaultPid = 500L, 301 to 900L, 302 to 901L)

        val requested = mutableListOf<Long>()
        refresh(provider, intArrayOf(301, 302), requested)

        assertEquals("只取两个覆盖 PID，各取一次；不取默认或因另一个实例重取", setOf(900L, 901L), requested.toSet())
        assertEquals(2, requested.size)
        assertEquals("cover-900", titleOf(301))
        assertEquals("cover-901", titleOf(302))
        assertTrue(instanceFile(301).exists())
        assertTrue(instanceFile(302).exists())
        assertFalse("都指定了主图的实例不写入共享默认快照", defaultFile.exists())
        assertEquals("cover-900", RankingWidget.cached(app, 301)?.title)
        assertEquals("cover-901", RankingWidget.cached(app, 302)?.title)
    }

    @Test
    fun resettingOneXiaomiInstanceRestoresSharedDefaultWithoutTouchingSiblingOverride() = runBlocking {
        val provider = XiaomiRankingWideWidgetProvider::class.java
        listOf(311, 312, 313).forEach { register(it, provider, widthDp = 300, heightDp = 110) }
        seedConfig(defaultPid = 500L, 311 to 900L, 312 to 901L)

        val requested = mutableListOf<Long>()
        refresh(provider, intArrayOf(311, 312, 313), requested)
        assertEquals(setOf(500L, 900L, 901L), requested.toSet())
        assertEquals(3, requested.size)
        assertEquals("cover-900", titleOf(311))
        assertEquals("cover-901", titleOf(312))
        assertEquals("cover-500", titleOf(313))
        assertEquals("默认快照必须可读，重置后才能离线回退", "cover-500", RankingWidget.cached(app, 313)?.title)

        val restored = RankingWidget.clearWidgetCustomPid(app, 311)

        assertEquals("cover-500", restored?.title)
        assertEquals("cover-500", titleOf(311))
        assertEquals("另一个覆盖实例保持自己的图", "cover-901", titleOf(312))
        assertEquals("cover-500", titleOf(313))
        assertEquals(setOf("312:901"), prefs.getStringSet(PrefsKeys.WIDGET_INSTANCE_PIDS, emptySet()))
        assertEquals(500L, prefs.getLong(PrefsKeys.WIDGET_CUSTOM_PID, 0L))
        assertFalse(instanceFile(311).exists())
        assertTrue(instanceFile(312).exists())
        assertTrue(defaultFile.exists())
        assertEquals("cover-901", RankingWidget.cached(app, 312)?.title)
    }

    @Test
    fun deletingOneStandardInstanceRemovesOnlyItsOwnOverrideAndSnapshot() = runBlocking {
        val provider = RankingWideWidgetProvider::class.java
        listOf(411, 412, 413).forEach { register(it, provider, widthDp = 250, heightDp = 110) }
        seedConfig(defaultPid = 500L, 411 to 900L, 412 to 901L)

        val requested = mutableListOf<Long>()
        refresh(provider, intArrayOf(411, 412, 413), requested)
        assertEquals(setOf(500L, 900L, 901L), requested.toSet())
        assertEquals(3, requested.size)
        assertTrue(instanceFile(411).exists())
        assertTrue(instanceFile(412).exists())

        RankingWidget.deleteWidgets(app, intArrayOf(411))

        assertEquals(setOf("412:901"), prefs.getStringSet(PrefsKeys.WIDGET_INSTANCE_PIDS, emptySet()))
        assertEquals(500L, prefs.getLong(PrefsKeys.WIDGET_CUSTOM_PID, 0L))
        assertFalse(instanceFile(411).exists())
        assertTrue(instanceFile(412).exists())
        assertTrue(defaultFile.exists())
        assertEquals("cover-901", titleOf(412))
        assertEquals("cover-500", titleOf(413))
        assertEquals("cover-901", RankingWidget.cached(app, 412)?.title)
        assertEquals("删除未覆盖实例的缓存后仍回退默认，而不是串走相邻实例的覆盖", "cover-500", RankingWidget.cached(app, 411)?.title)
    }

    @Test
    fun resettingOneStandardInstanceRestoresSharedDefaultWithoutTouchingSiblingOverride() = runBlocking {
        val provider = RankingWideWidgetProvider::class.java
        listOf(321, 322, 323).forEach { register(it, provider, widthDp = 250, heightDp = 110) }
        seedConfig(defaultPid = 500L, 321 to 900L, 322 to 901L)

        val requested = mutableListOf<Long>()
        refresh(provider, intArrayOf(321, 322, 323), requested)
        assertEquals(setOf(500L, 900L, 901L), requested.toSet())
        assertEquals(3, requested.size)
        assertEquals("cover-900", titleOf(321))
        assertEquals("cover-901", titleOf(322))
        assertEquals("cover-500", titleOf(323))

        val restored = RankingWidget.clearWidgetCustomPid(app, 321)

        assertEquals("cover-500", restored?.title)
        assertEquals("cover-500", titleOf(321))
        assertEquals("cover-901", titleOf(322))
        assertEquals("cover-500", titleOf(323))
        assertEquals(setOf("322:901"), prefs.getStringSet(PrefsKeys.WIDGET_INSTANCE_PIDS, emptySet()))
        assertEquals(500L, prefs.getLong(PrefsKeys.WIDGET_CUSTOM_PID, 0L))
        assertFalse(instanceFile(321).exists())
        assertTrue(instanceFile(322).exists())
        assertTrue(defaultFile.exists())
        assertEquals("cover-901", RankingWidget.cached(app, 322)?.title)
    }

    @Test
    fun deletingOneXiaomiInstanceRemovesOnlyItsOwnOverrideAndSnapshot() = runBlocking {
        val provider = XiaomiRankingWideWidgetProvider::class.java
        listOf(421, 422, 423).forEach { register(it, provider, widthDp = 300, heightDp = 110) }
        seedConfig(defaultPid = 500L, 421 to 900L, 422 to 901L)

        val requested = mutableListOf<Long>()
        refresh(provider, intArrayOf(421, 422, 423), requested)
        assertEquals(setOf(500L, 900L, 901L), requested.toSet())
        assertEquals(3, requested.size)
        assertEquals("cover-900", titleOf(421))
        assertEquals("cover-901", titleOf(422))
        assertEquals("cover-500", titleOf(423))

        RankingWidget.deleteWidgets(app, intArrayOf(421))

        assertEquals(setOf("422:901"), prefs.getStringSet(PrefsKeys.WIDGET_INSTANCE_PIDS, emptySet()))
        assertEquals(500L, prefs.getLong(PrefsKeys.WIDGET_CUSTOM_PID, 0L))
        assertFalse(instanceFile(421).exists())
        assertTrue(instanceFile(422).exists())
        assertTrue(defaultFile.exists())
        assertEquals("cover-901", titleOf(422))
        assertEquals("cover-500", titleOf(423))
        assertEquals("cover-901", RankingWidget.cached(app, 422)?.title)
        assertEquals("cover-500", RankingWidget.cached(app, 421)?.title)
    }
}
