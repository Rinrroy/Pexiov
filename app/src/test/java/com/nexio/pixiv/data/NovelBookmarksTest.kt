package com.nexio.pixiv.data

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** [NovelBookmarkRecords] 的纯 JVM 单测：编解码、去重与上限。 */
class NovelBookmarksTest {

    private fun bookmark(
        id: String,
        novelId: Long = 10L,
        block: Int = 3,
        ts: Long = 100L,
    ) = ReaderBookmark(
        id = id,
        novelId = novelId,
        blockIndex = block,
        paragraphIndex = block,
        chapterTitle = "第一话",
        excerpt = "摘录 $id",
        createdAt = ts,
    )

    @Test
    fun flush_takes_latest_snapshot_before_queued_writer_resumes() = runBlocking {
        val scope = CoroutineScope(coroutineContext + kotlinx.coroutines.Job())
        try {
            val saved = mutableListOf<Int>()
            val writer = NovelSnapshotWriter<Int>(scope) { saved.add(it) }
            writer.enqueue(1)
            writer.enqueue(2)
            writer.flush()
            assertEquals(listOf(2), saved)
            yield()
            writer.enqueue(3)
            yield()
            writer.flush()
            assertEquals(listOf(2, 3), saved)
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun encode_decode_round_trip() {
        val items = listOf(bookmark("a", block = 5, ts = 200L), bookmark("b", novelId = 11L, block = 0, ts = 100L))
        val decoded = NovelBookmarkRecords.decode(NovelBookmarkRecords.encode(items))
        assertEquals(items, decoded)
        assertTrue(NovelBookmarkRecords.decode(null).isEmpty())
        assertTrue(NovelBookmarkRecords.decode("not json").isEmpty())
        assertEquals(1, NovelBookmarkRecords.decode("""[{"id":"x","novel":1,"block":2,"para":2,"ts":9},{"bad":1}]""").size)
    }

    @Test
    fun add_replaces_same_position_and_sorts_newest_first() {
        val first = bookmark("a", block = 3, ts = 100L)
        val second = bookmark("b", block = 7, ts = 200L)
        val merged = NovelBookmarkRecords.add(NovelBookmarkRecords.add(emptyList(), first), second)
        assertEquals(listOf("b", "a"), merged.map { it.id })

        val replaced = NovelBookmarkRecords.add(merged, bookmark("c", block = 3, ts = 300L))
        assertEquals(listOf("c", "b"), replaced.map { it.id })

        val otherNovel = NovelBookmarkRecords.add(replaced, bookmark("d", novelId = 99L, ts = 50L))
        assertEquals(3, otherNovel.size)
        assertTrue(otherNovel.any { it.novelId == 99L && it.id == "d" })
    }

    @Test
    fun add_keeps_per_novel_limit_and_remove_filters_one_novel() {
        var items = emptyList<ReaderBookmark>()
        repeat(NovelBookmarkRecords.PER_NOVEL_LIMIT + 5) { index ->
            items = NovelBookmarkRecords.add(items, bookmark("id$index", block = index, ts = index.toLong()))
        }
        val kept = items.filter { it.novelId == 10L }
        assertEquals(NovelBookmarkRecords.PER_NOVEL_LIMIT, kept.size)
        assertEquals("id${NovelBookmarkRecords.PER_NOVEL_LIMIT + 4}", kept.first().id)
        assertTrue(kept.none { it.id == "id0" })

        val removed = NovelBookmarkRecords.remove(items + bookmark("other", novelId = 11L), 10L, kept.first().id)
        assertTrue(removed.none { it.id == kept.first().id })
        assertTrue(removed.any { it.id == "other" })
    }
}
