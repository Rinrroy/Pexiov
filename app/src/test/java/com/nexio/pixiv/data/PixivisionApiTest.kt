package com.nexio.pixiv.data

import org.junit.Assert.assertEquals
import org.junit.Test

/** pixivision 列表分页地址。 */
class PixivisionApiTest {
    @Test
    fun pageUrlUsesHomepageForFirstPageAndQueryAfter() {
        assertEquals("https://www.pixivision.net/zh/", PixivisionApi.pageUrl("zh", 1))
        assertEquals("https://www.pixivision.net/zh/?p=2", PixivisionApi.pageUrl("zh", 2))
        assertEquals("https://www.pixivision.net/ja/?p=15", PixivisionApi.pageUrl("ja", 15))
    }
}
