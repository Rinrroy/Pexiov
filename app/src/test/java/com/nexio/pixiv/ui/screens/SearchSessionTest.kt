package com.nexio.pixiv.ui.screens

import com.nexio.pixiv.data.Illust
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** 搜索结果里再点标签搜索时保存/恢复上一次搜索。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SearchSessionTest {
    private fun illust(id: Long) = Illust(0, id, "标题$id", "作者", 1, emptyList(), 1, 1, 1, "")

    @Test
    fun snapshotRestoresPreviousSearchState() {
        SearchSession.clearSnapshots()
        SearchSession.clearSearch()
        SearchSession.query = "#初音ミク"
        SearchSession.lastQuery = "#初音ミク"
        SearchSession.searched = true
        SearchSession.searchType = 0
        SearchSession.resultPages.replace(listOf(illust(1), illust(2)), keepAsIs = true)
        SearchSession.page = 2
        SearchSession.nextUrl = "https://example.test/next"
        SearchSession.pushSnapshot()

        // 新搜索覆盖当前状态
        SearchSession.query = "#猫"
        SearchSession.lastQuery = "#猫"
        SearchSession.resultPages.replace(listOf(illust(9)), keepAsIs = true)
        SearchSession.page = 1
        SearchSession.nextUrl = null

        assertTrue(SearchSession.restoreSnapshot())
        assertEquals("#初音ミク", SearchSession.query)
        assertEquals("#初音ミク", SearchSession.lastQuery)
        assertTrue(SearchSession.searched)
        assertEquals(listOf(1L, 2L), SearchSession.results.map { it.id })
        assertEquals(2, SearchSession.page)
        assertEquals("https://example.test/next", SearchSession.nextUrl)
        // 快照已取走，再返回交给正常退出
        assertFalse(SearchSession.restoreSnapshot())
        SearchSession.clearSearch()
        assertEquals("", SearchSession.query)
        assertFalse(SearchSession.searched)
        assertTrue(SearchSession.results.isEmpty())
    }
}
