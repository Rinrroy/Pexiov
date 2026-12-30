package com.nexio.pixiv.data

import java.io.ByteArrayOutputStream
import java.io.File
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class DownloadStoreTest {
    @get:Rule val folder = TemporaryFolder()
    private fun page(index: Int) = DownloadPage(42, index, "蓝色\n天空", "https://i.pximg.net/42_p$index.jpg", "42_p$index", "漫画")

    @Test
    fun duplicateRequestsDoNotRestartCompletedPagesButReArmFailedOnes() {
        val first = page(0).copy(saved = true)
        val second = page(1).copy(failure = "offline")
        val state = DownloadState(listOf(first, second))
        // 已保存的页不重复加入；失败页再次被请求（重新点保存）清掉失败、留在原位重新排队
        val (rearmed, count) = state.enqueueCount(listOf(page(0), page(1), page(1)))
        assertEquals(1, count)
        assertEquals(listOf(first, page(1)), rearmed.pages)
        assertEquals(listOf(first, second, page(2)), state.enqueue(listOf(page(2), page(2), page(-1))).pages)
        assertEquals(listOf(second), state.clearCompleted().pages)
    }

    @Test
    fun failedPageHoldsLaterPagesOfSameWorkUntilRetriedOrRemoved() {
        val other = DownloadPage(7, 0, "另一作", "https://i.pximg.net/7_p0.jpg", "7_p0", "插画")
        val state = DownloadState(
            listOf(
                page(0).copy(saved = true),
                page(1).copy(failure = "timeout"),
                page(2),
                other,
                page(3),
            ),
        )
        // 同一作品还有失败页：先下别的作品，别让同作品的 p2/p3 抢在 p1 前面进相册
        assertEquals(other.key, state.nextRunnable()?.key)
        // 重试失败页后恢复本作品后面的页
        assertEquals(page(1).key, state.retry(page(1).key).nextRunnable()?.key)
        // 移除失败页也一样放行
        assertEquals(page(2).key, state.remove(page(1).key).nextRunnable()?.key)
        // 全部完成后没有可下的页
        val done = DownloadState(state.pages.map { it.copy(saved = true, failure = null) })
        assertEquals(null, done.nextRunnable())
    }

    @Test
    fun notificationsExcludeHistoryAndFinishWhenRemainingPagesAreBlocked() {
        val round = DownloadRound()
        val initial = DownloadState(listOf(page(0).copy(saved = true), page(1), page(2)))
        assertEquals(listOf(page(1), page(2)), round.update(initial))
        val failed = initial.replace(page(1).copy(failure = "timeout"))
        assertEquals(null, failed.nextRunnable())
        assertEquals("timeout", round.update(failed).first().failure)
        assertEquals(listOf(page(2)), round.update(failed.remove(page(1).key)))
        assertTrue(round.update(failed.clearCompleted().remove(page(2).key)).isEmpty())
    }

    @Test
    fun newRoundSkipsPreviouslyBlockedPagesUntilTheyCanRun() {
        val round = DownloadRound()
        val initial = DownloadState(listOf(page(0), page(1)))
        round.update(initial)
        val blocked = initial.replace(page(0).copy(failure = "timeout"))
        round.update(blocked)
        assertFalse(round.runnable)
        val other = page(0).copy(id = 7)
        val next = blocked.enqueue(listOf(other))
        assertEquals(listOf(other), round.update(next))
        assertEquals(listOf(other), round.update(next.copy(paused = true)))
        assertEquals(listOf(page(0), page(1), other), round.update(next.retry(null)))
    }

    @Test
    fun removeDropsSingleRequestAndKeepsOthers() {
        val state = DownloadState(listOf(page(0).copy(saved = true), page(1).copy(failure = "disk"), page(2)))
        assertEquals(listOf(page(0).copy(saved = true), page(2)), state.remove(page(1).key).pages)
        assertEquals(listOf(page(0).copy(saved = true), page(1).copy(failure = "disk")), state.remove(page(2).key).pages)
    }

    @Test
    fun restartKeepsPausedAndPendingMediaRowAndOrder() {
        val target = File(folder.root, "queue.json")
        val store = DownloadStore(target)
        assertEquals(DownloadState(), store.load())
        val state = DownloadState(listOf(page(0).copy(pendingUri = "content://media/external/images/media/5"), page(1)), true)
        store.save(state)
        assertEquals(state, DownloadStore(target).load())
        val next = state.replace(page(0).copy(saved = true))
        store.save(next)
        assertEquals(next, store.load())
        assertFalse(File(target.path + ".tmp").exists())
    }

    @Test
    fun failedRowsCanRetryIndividuallyOrTogether() {
        val state =
            DownloadState(listOf(page(0).copy(saved = true), page(1).copy(failure = "timeout"), page(2).copy(failure = "disk")), true)
        val one = state.retry(page(2).key)
        assertTrue(one.paused)
        assertEquals(listOf(2), one.pages.filter { it.waiting }.map { it.index })
        assertEquals(listOf(1, 2), one.retry(null).pages.filter { it.waiting }.map { it.index })
    }

    @Test
    fun corruptedSnapshotIsNotReplacedByAnEmptyQueue() {
        val file = folder.newFile("queue.json")
        file.writeText("{broken")
        assertTrue(runCatching { DownloadStore(file).load() }.isFailure)
        assertEquals("{broken", file.readText())
    }

    @Test
    fun transferChecksSignatureAndLengthAndRetainsPrefix() {
        val data = "RIFF1234WEBPpayload".toByteArray()
        val output = ByteArrayOutputStream()
        var received = 0L
        copyImage(data.inputStream(), output, -1) { size, _ -> received = size }
        assertArrayEquals(data, output.toByteArray())
        assertEquals(data.size.toLong(), received)
        for (invalid in listOf(data, "<html>Login</html>".toByteArray(), byteArrayOf())) {
            assertTrue(runCatching { copyImage(invalid.inputStream(), output, invalid.size + 1L) { _, _ -> } }.isFailure)
        }
        assertTrue(runCatching { copyImage("<html>Login</html>".byteInputStream(), output, -1L) { _, _ -> } }.isFailure)
    }
}
