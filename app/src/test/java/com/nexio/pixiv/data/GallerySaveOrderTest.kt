package com.nexio.pixiv.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class GallerySaveOrderTest {
    @Test
    fun forwardIsDefaultAndOrderingCoversBothChoices() {
        assertEquals(0, GallerySaveOrder.PAGE_ORDER)
        assertEquals(GallerySaveOrder.PAGE_ORDER, GallerySaveOrder.normalize(GallerySaveOrder.PAGE_ORDER))
        assertEquals(listOf(GallerySaveOrder.PAGE_ORDER, GallerySaveOrder.REVERSE), GallerySaveOrder.all)
        // 相册最新保存在前：默认正序从最后一页写回，第一页就留在最上面。
        assertEquals(listOf(4, 2, 0), GallerySaveOrder.writeOrder(listOf(0, 2, 4), GallerySaveOrder.PAGE_ORDER))
        // 倒序按软件页序写入，最新保存的最后一页排在最上面。
        assertEquals(listOf(0, 2, 4), GallerySaveOrder.writeOrder(listOf(4, 0, 2), GallerySaveOrder.REVERSE))
    }

    @Test
    fun unknownStoredValueFallsBackToForward() {
        assertEquals(GallerySaveOrder.PAGE_ORDER, GallerySaveOrder.normalize(-1))
        assertEquals(GallerySaveOrder.PAGE_ORDER, GallerySaveOrder.normalize(99))
        assertEquals(GallerySaveOrder.REVERSE, GallerySaveOrder.normalize(GallerySaveOrder.REVERSE))
        assertEquals(listOf(3, 1), GallerySaveOrder.writeOrder(listOf(1, 3), 99))
    }

    @Test
    fun duplicatesAndInvalidIndicesDoNotProduceExtraSaves() {
        assertEquals(listOf(2, 0), GallerySaveOrder.writeOrder(listOf(-1, 2, 0, 2, -4, 0), GallerySaveOrder.PAGE_ORDER))
        assertEquals(listOf(0, 2), GallerySaveOrder.writeOrder(listOf(-1, 2, 0, 2, -4, 0), GallerySaveOrder.REVERSE))
        assertEquals(emptyList<Int>(), GallerySaveOrder.writeOrder(listOf(-1), GallerySaveOrder.PAGE_ORDER))
    }

    @Test
    fun partialSelectionKeepsItsRequestedPagesAndTheirOriginalNames() {
        val saved = listOf(1, 3)
        assertEquals(listOf(3, 1), GallerySaveOrder.writeOrder(saved, GallerySaveOrder.PAGE_ORDER))
        assertEquals("pixiv_42_p3", SaveFileName.base("标题", "作者", 42, 3, false))
        assertEquals("pixiv_42_p1", SaveFileName.base("标题", "作者", 42, 1, false))
    }

    @Test
    fun galleryFolderSanitizesRelativePathUnderPictures() {
        assertEquals(SaveFileName.DEFAULT_GALLERY_FOLDER, SaveFileName.galleryFolder(""))
        assertEquals(SaveFileName.DEFAULT_GALLERY_FOLDER, SaveFileName.galleryFolder("  "))
        assertEquals("Pexiov", SaveFileName.galleryFolder("/Pexiov/"))
        assertEquals("Pexiov/子目录", SaveFileName.galleryFolder("Pexiov//子目录/"))
        // 逐段清掉 . 与 ..，段数最多保留三层
        assertEquals("safe/evil/x", SaveFileName.galleryFolder("../safe/../evil/./x"))
        assertEquals("a/b/c", SaveFileName.galleryFolder("a/b/c/d"))
        assertEquals("Pictures/NexioPixiv", SaveFileName.galleryRelativePath("", ""))
        assertEquals(
            "Pictures/Pexiov/插画",
            SaveFileName.galleryRelativePath("Pexiov", SaveFileName.imageSubDir(0, true)),
        )
    }

    @Test
    fun forwardOrderWritesLastPageFirstAndStillHoldsOnFailure() {
        val pages = GallerySaveOrder.writeOrder(listOf(0, 1, 2), GallerySaveOrder.PAGE_ORDER).map { index ->
            DownloadPage(42, index, "标题", "https://i.pximg.net/42_p$index.jpg", "pixiv_42_p$index", "")
        }
        var state = DownloadState().enqueue(pages)
        // 一次只写一页：先完成 p2，再轮到 p1；p1 失败不能越过它去写 p0。
        assertEquals(listOf(2, 1, 0), state.pages.map { it.index })
        state = state.replace(state.nextRunnable()!!.copy(saved = true))
        state = state.replace(state.nextRunnable()!!.copy(failure = "连接超时"))
        assertNull(state.nextRunnable())
        // 与失败页重试一致：清掉失败标记后该页恢复可运行；不能把它当作已完成而跳过。
        state = state.replace(state.pages.first { it.index == 1 }.copy(failure = null))
        state = state.replace(state.nextRunnable()!!.copy(saved = true))
        assertEquals(0, state.nextRunnable()?.index)
        state = state.replace(state.nextRunnable()!!.copy(saved = true))
        assertNull(state.nextRunnable())
        assertEquals(listOf(2, 1, 0), state.pages.filter { it.saved }.map { it.index })
        // 重新请求已完成页不重下，不会再次插进相册打乱顺序。
        val again = state.enqueue(pages)
        assertEquals(state, again)
    }

    @Test
    fun reverseOrderWritesFirstPageFirstWithoutChangingQueuedTasks() {
        val queued = listOf(1, 0).map { index ->
            DownloadPage(42, index, "标题", "https://i.pximg.net/42_p$index.jpg", "pixiv_42_p$index", "")
        }
        val state = DownloadState().enqueue(queued)
        // 新的倒序设置只影响后续入队；改变偏好本身不重排已在队列里的页。
        assertEquals(listOf(1, 0), state.pages.map { it.index })
        val incoming = GallerySaveOrder.writeOrder(listOf(0, 1, 2), GallerySaveOrder.REVERSE).map { index ->
            DownloadPage(7, index, "新作", "https://i.pximg.net/7_p$index.jpg", "pixiv_7_p$index", "")
        }
        val merged = state.enqueue(incoming)
        assertEquals(listOf(1, 0), merged.pages.take(2).map { it.index })
        assertEquals(listOf(0, 1, 2), merged.pages.drop(2).map { it.index })
    }
}
