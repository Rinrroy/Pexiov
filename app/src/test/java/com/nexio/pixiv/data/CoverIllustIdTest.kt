package com.nexio.pixiv.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CoverIllustIdTest {
    @Test
    fun readsIdFromIllustThumbUrl() {
        assertEquals(
            123456789L,
            coverIllustIdFromUrl("https://i.pximg.net/c/360x360_70/img-master/img/2024/01/02/03/04/05/123456789_p0_master1200.jpg"),
        )
        assertEquals(
            42L,
            coverIllustIdFromUrl("https://i.pximg.net/c/360x360_70/img-master/img/2024/01/02/03/04/05/42_p2_square1200.jpg"),
        )
    }

    @Test
    fun rejectsNonIllustUrls() {
        assertNull(coverIllustIdFromUrl(""))
        assertNull(coverIllustIdFromUrl("https://i.pximg.net/c/360x360_70/novel-cover-master/img/2024/01/02/03/04/05/abc_master1200.jpg"))
        assertNull(coverIllustIdFromUrl("https://i.pximg.net/user-profile/img/2024/01/02/03/04/05/7_170.png"))
    }
}
