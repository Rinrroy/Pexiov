package com.nexio.pixiv.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** [PixivOriginal] 单测：从 1200px 图反推原图地址。 */
class PixivOriginalTest {

    @Test
    fun candidates_build_original_url_for_each_format() {
        val master = "https://i.pximg.net/img-master/img/2026/02/08/09/04/02/140911578_p0_master1200.jpg"
        val urls = PixivOriginal.candidates(master, 0)
        assertEquals(
            listOf(
                "https://i.pximg.net/img-original/img/2026/02/08/09/04/02/140911578_p0.jpg",
                "https://i.pximg.net/img-original/img/2026/02/08/09/04/02/140911578_p0.png",
                "https://i.pximg.net/img-original/img/2026/02/08/09/04/02/140911578_p0.gif",
            ),
            urls,
        )
    }

    @Test
    fun candidates_use_requested_page_index() {
        val master = "https://i.pximg.net/img-master/img/2026/12/13/00/01/27/153163658_p0_master1200.jpg"
        val third = PixivOriginal.candidates(master, 3)
        assertTrue(third.all { it.endsWith("_p3.png") || it.endsWith("_p3.jpg") || it.endsWith("_p3.gif") })
    }

    @Test
    fun candidates_fall_back_to_source_when_unparsable() {
        assertEquals(listOf("https://example.com/a.jpg"), PixivOriginal.candidates("https://example.com/a.jpg", 0))
        assertTrue(PixivOriginal.candidates("").isEmpty())
    }

    @Test
    fun candidates_preferRecordedExtensionWithoutDroppingUrls() {
        val master = "https://i.pximg.net/img-master/img/2026/02/08/09/04/02/777001_p0_master1200.jpg"
        PixivOriginal.recordHit("https://i.pximg.net/img-original/img/2026/02/08/09/04/02/777001_p0.png")
        val urls = PixivOriginal.candidates(master, 2)
        assertEquals(
            listOf(
                "https://i.pximg.net/img-original/img/2026/02/08/09/04/02/777001_p2.png",
                "https://i.pximg.net/img-original/img/2026/02/08/09/04/02/777001_p2.jpg",
                "https://i.pximg.net/img-original/img/2026/02/08/09/04/02/777001_p2.gif",
            ),
            urls,
        )
        PixivOriginal.recordHit("https://i.pximg.net/img-original/img/2026/02/08/09/04/02/777001_p0.jpg")
        assertEquals(
            listOf(
                "https://i.pximg.net/img-original/img/2026/02/08/09/04/02/777001_p2.jpg",
                "https://i.pximg.net/img-original/img/2026/02/08/09/04/02/777001_p2.png",
                "https://i.pximg.net/img-original/img/2026/02/08/09/04/02/777001_p2.gif",
            ),
            PixivOriginal.candidates(master, 2),
        )
    }
}
