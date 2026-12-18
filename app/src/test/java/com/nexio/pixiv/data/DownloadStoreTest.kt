package com.nexio.pixiv.data

import java.io.ByteArrayOutputStream
import java.io.File
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class DownloadStoreTest {
    @get:Rule val folder = TemporaryFolder()
    private fun page(index: Int) = DownloadPage(42, index, "蓝色\n天空", "https://i.pximg.net/42_p$index.jpg", "42_p$index", "漫画")

    @Test
    fun duplicateRequestsDoNotRestartCompletedOrFailedPages() {
        val first = page(0).copy(saved = true)
        val second = page(1).copy(failure = "offline")
        val state = DownloadState(listOf(first, second))
        assertSame(state, state.enqueue(listOf(page(0), page(1))))
        assertEquals(listOf(first, second, page(2)), state.enqueue(listOf(page(2), page(2), page(-1))).pages)
        assertEquals(listOf(second), state.clearCompleted().pages)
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
