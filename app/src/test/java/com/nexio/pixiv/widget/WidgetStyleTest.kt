package com.nexio.pixiv.widget

import com.nexio.pixiv.data.AppHttp
import com.nexio.pixiv.data.Illust
import com.nexio.pixiv.data.executeCancellable
import java.io.DataInputStream
import java.io.IOException
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import okhttp3.Call
import okhttp3.Request
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class WidgetStyleTest {
    @get:Rule val folder = TemporaryFolder()

    @Test
    fun failedOrCancelledCoverWriteKeepsPreviousSnapshotForSameWork() = runBlocking {
        val file = folder.root.resolve("snapshot")
        val original = WidgetSnapshot(42, "旧标题", "作者", 123, null, 7, 3)
        RankingWidget.store(file, original) {
            it.writeByte(10)
            true
        }
        val before = file.readBytes()
        val next = original.copy(title = "新标题")
        val failure = runCatching { RankingWidget.store(file, next) { false } }
        assertTrue(failure.isFailure)
        assertArrayEquals(before, file.readBytes())
        launch {
            RankingWidget.store(file, next) {
                it.writeByte(22)
                cancel()
                true
            }
        }.join()
        assertArrayEquals(before, file.readBytes())
        assertEquals(listOf(file), folder.root.listFiles()?.toList())
        DataInputStream(file.inputStream()).use {
            assertEquals(42L, it.readLong())
            assertEquals("旧标题", it.readUTF())
            assertEquals("作者", it.readUTF())
            assertEquals(123L, it.readLong())
            assertEquals(7, it.readInt())
            assertEquals(3, it.readInt())
            assertEquals(10, it.read())
        }
    }

    @Test
    fun cancellingRefreshCancelsActiveCall() = runBlocking {
        val started = CompletableDeferred<Call>()
        val release = CountDownLatch(1)
        val client = AppHttp.client.newBuilder().addInterceptor { chain ->
            started.complete(chain.call())
            release.await(5, TimeUnit.SECONDS)
            throw IOException("stopped")
        }.build()
        val job = launch(Dispatchers.IO) {
            val request = Request.Builder().url("https://example.invalid/").build()
            client.newCall(request).executeCancellable { error("unexpected response") }
        }
        try {
            val call = withTimeout(5_000) { started.await() }
            job.cancel()
            assertTrue(call.isCanceled())
        } finally {
            release.countDown()
        }
    }

    @Test
    fun renderDownscaleKeepsRemoteViewsBitmapUnderLimit() {
        // 1440×480 的 4×2 卡：按面积缩到 16.5 万像素内，ARGB_8888 约 660KB
        val scale = RankingWidget.renderDownscale(1440f, 480f)
        val pixels = (1440f * scale) * (480f * scale)
        assertTrue(pixels <= 165_000f + 1f)
        assertEquals(1f, RankingWidget.renderDownscale(200f, 100f), 0.0001f)
    }

    private fun work(
        id: Long,
        rank: Int,
        type: Int = 0,
        tags: List<String> = emptyList(),
    ) = Illust(
        rank = rank,
        id = id,
        title = "w$id",
        userName = "u",
        userId = 1L,
        tags = tags,
        width = 100,
        height = 100,
        viewCount = 0,
        thumbUrl = "",
        type = type,
    )

    @Test
    fun widgetTopPickSkipsMangaAtMostTwice() {
        val illust = work(1, 1)
        val manga = work(2, 2, type = 1)
        val taggedManga = work(3, 3, tags = listOf("漫画"))
        // 第 1 名就是插画：照常取第 1
        assertEquals(illust.id, WidgetTopPick.pick(listOf(illust, manga, taggedManga))?.id)
        // 第 1 名漫画 → 取第 2 名
        assertEquals(illust.id, WidgetTopPick.pick(listOf(manga, illust, taggedManga))?.id)
        // 前两名漫画 → 取第 3 名
        assertEquals(illust.id, WidgetTopPick.pick(listOf(manga, taggedManga, illust))?.id)
        // 前两名漫画、第 3 名也是漫画（tagged）：最多往后看两次，退回第 1 名
        assertEquals(manga.id, WidgetTopPick.pick(listOf(manga, taggedManga, work(4, 4, type = 1), illust))?.id)
        // 空列表没有可挑的
        assertEquals(null, WidgetTopPick.pick(emptyList()))
    }

    @Test
    fun styleForPicksLayoutByWidgetSize() {
        assertEquals(WidgetStyle.SMALL, RankingWidget.styleFor(150, 150))
        assertEquals(WidgetStyle.SMALL, RankingWidget.styleFor(0, 0))
        assertEquals(WidgetStyle.WIDE, RankingWidget.styleFor(300, 150))
        assertEquals(WidgetStyle.WIDE, RankingWidget.styleFor(230, 130))
        assertEquals(WidgetStyle.LARGE, RankingWidget.styleFor(300, 300))
        assertEquals(WidgetStyle.LARGE, RankingWidget.styleFor(160, 300))
        assertEquals(WidgetStyle.WIDE, RankingWidget.styleFor(250, 180))
        // 很宽的 4×1 / 5×2 仍然走左右版
        assertEquals(WidgetStyle.WIDE, RankingWidget.styleFor(420, 110))
    }
}
