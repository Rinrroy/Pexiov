package com.nexio.pixiv.ui

import com.nexio.pixiv.data.Illust
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** 详情页左右滑切换作品的相邻查找。 */
class DetailBrowseTest {
    private fun work(id: Long) = Illust(0, id, "t$id", "u", 1L, emptyList(), 1, 1, 0, "")

    @Test
    fun neighborFindsPreviousAndNextInOrder() {
        val works = listOf(work(10), work(20), work(30))
        assertEquals(10L, neighbor(works, 20, -1)?.id)
        assertEquals(30L, neighbor(works, 20, 1)?.id)
        assertNull(neighbor(works, 10, -1))
        assertNull(neighbor(works, 30, 1))
        assertNull(neighbor(works, 99, 1))
        assertNull(neighbor(emptyList(), 10, 1))
    }
}
