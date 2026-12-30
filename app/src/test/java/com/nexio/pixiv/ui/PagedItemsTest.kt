package com.nexio.pixiv.ui

import androidx.compose.runtime.derivedStateOf
import com.nexio.pixiv.data.Illust
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class PagedItemsTest {
    private fun work(id: Long, rank: Int = 0) = Illust(
        rank = rank,
        id = id,
        title = "work-$id",
        userName = "author",
        userId = 1L,
        tags = emptyList(),
        width = 600,
        height = 800,
        viewCount = 0,
        thumbUrl = "",
    )

    @Test
    fun appending_keeps_first_occurrence_and_only_ranks_new_works() {
        val pages = rankedIllustPages()
        pages.replace(listOf(work(9), work(9), work(7)))
        val old = pages.items
        pages.append(listOf(work(7), work(8), work(8).copy(title = "duplicate"), work(5)))

        assertEquals(listOf(work(9, 1), work(7, 2)), old)
        assertEquals(old + listOf(work(8, 3), work(5, 4)), pages.items)
        assertSame(old[0], pages.items[0])
        assertSame(old[1], pages.items[1])
    }

    @Test
    fun raw_first_page_keeps_first_server_rank_and_unique_ids() {
        val pages = rankedIllustPages()
        val original = listOf(work(4, 8), work(4, 9), work(2, 10))
        pages.replace(original, keepAsIs = true)
        pages.append(listOf(work(4), work(2), work(1)))
        assertEquals(listOf(work(4, 8), work(2, 10), work(1, 3)), pages.items)
    }

    @Test
    fun empty_or_duplicate_page_keeps_the_snapshot_and_does_not_consume_ranks() {
        val pages = rankedIllustPages()
        pages.append(listOf(work(10)))
        val first = pages.items
        pages.append(emptyList())
        pages.append(listOf(work(10), work(10)))
        assertSame(first, pages.items)
        pages.append(listOf(work(9)))
        assertEquals(work(9, 2), pages.items.last())
    }

    @Test
    fun replacing_and_clearing_reset_only_their_own_stream() {
        val left = PagedItems<Long>({ it })
        val right = PagedItems<Long>({ it })
        val ids = listOf(0L, 1L, 1L + (1L shl 32))
        left.append(ids)
        right.append(ids)
        left.replace(listOf(1L, 1L))
        left.append(listOf(0L, 1L))
        assertEquals(listOf(1L, 0L), left.items)
        left.clear()
        assertTrue(left.items.isEmpty())
        left.append(ids)
        right.append(listOf(1L))
        assertEquals(ids, left.items)
        assertEquals(ids, right.items)
    }

    @Test
    fun compose_observers_see_append_refresh_and_clear() {
        val pages = rankedIllustPages()
        val titles = derivedStateOf { pages.items.map { it.title } }
        assertEquals(emptyList<String>(), titles.value)
        pages.append(listOf(work(3)))
        assertEquals(listOf("work-3"), titles.value)
        pages.replace(listOf(work(3).copy(title = "refreshed")))
        assertEquals(listOf("refreshed"), titles.value)
        pages.clear()
        assertTrue(titles.value.isEmpty())
    }

    @Test
    fun appending_reads_each_incoming_id_once_regardless_of_history_size() {
        var reads = 0
        var prepared = 0
        val pages = PagedItems<Long>(
            idOf = {
                reads++
                it
            },
        ) { id, _ ->
            prepared++
            id
        }
        repeat(100) { page ->
            pages.append(List(60) { page * 54L + it })
        }
        assertEquals(6_000, reads)
        assertEquals(5_406, prepared)
        assertEquals((0L..5_405L).toList(), pages.items)
    }
}
