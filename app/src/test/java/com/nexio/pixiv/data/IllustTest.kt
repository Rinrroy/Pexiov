package com.nexio.pixiv.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** [Illust.masterUrl] 的纯 JVM 单测：去掉 `/c/宽x高` 裁剪段还原原图地址。 */
class IllustTest {

    private fun illustWithUrl(url: String) = Illust(
        rank = 1,
        id = 1L,
        title = "t",
        userName = "u",
        userId = 0L,
        tags = emptyList(),
        width = 0,
        height = 0,
        viewCount = 0,
        thumbUrl = url,
    )

    @Test
    fun masterUrl_strips_crop_segment() {
        val thumb = "https://i.pximg.net/c/240x480/img-master/img/2026/12/15/00/00/00/123456_p0_master1200.jpg"
        assertEquals(
            "https://i.pximg.net/img-master/img/2026/12/15/00/00/00/123456_p0_master1200.jpg",
            illustWithUrl(thumb).masterUrl,
        )
    }

    @Test
    fun masterUrl_keeps_url_without_crop_segment() {
        val original = "https://i.pximg.net/img-master/img/2026/12/15/00/00/00/123456_p0_master1200.jpg"
        assertEquals(original, illustWithUrl(original).masterUrl)
    }

    @Test
    fun masterUrl_keeps_short_or_unusual_urls() {
        assertEquals("", illustWithUrl("").masterUrl)
        assertEquals("https://i.pximg.net/a/b", illustWithUrl("https://i.pximg.net/a/b").masterUrl)
        // 第 3 段不是 c 时不动
        assertEquals(
            "https://i.pximg.net/x/240x480/img/a.jpg",
            illustWithUrl("https://i.pximg.net/x/240x480/img/a.jpg").masterUrl,
        )
        // 第 4 段不含 x 时不动
        assertEquals(
            "https://i.pximg.net/c/thumb/img/a.jpg",
            illustWithUrl("https://i.pximg.net/c/thumb/img/a.jpg").masterUrl,
        )
    }

    @Test
    fun cachedUrlsAreNotCopiedOrSerialized() {
        val art = illustWithUrl("https://host/c/240x480/img-master/1_p0_square1200.jpg")
        val before = AppJson.gson.toJson(art)
        assertEquals("https://host/img-master/1_p0_master1200.jpg", art.masterUrl)
        assertEquals("https://host/c/540x540_70/img-master/1_p0_master1200.jpg", art.coverUrl)
        assertEquals(before, AppJson.gson.toJson(art))
        val copy = art.copy(thumbUrl = "https://host/custom-thumb/2_p0_custom1200.png")
        assertEquals("https://host/img-master/2_p0_master1200.png", copy.masterUrl)
        assertEquals("https://host/c/540x540_70/img-master/2_p0_master1200.png", copy.coverUrl)
        assertEquals(art.coverUrl, AppJson.gson.fromJson(before, Illust::class.java).coverUrl)
    }

    @Test
    fun pageUrl_replaces_page_index_and_keeps_suffix() {
        val thumb = "https://i.pximg.net/c/540x540/img-master/img/2026/12/15/00/00/00/123456_p0_master1200.jpg"
        val illust = illustWithUrl(thumb)
        // 第 0 页就是原图地址（masterUrl 已去掉 /c/ 裁剪段）
        assertEquals(illust.masterUrl, illust.pageUrl(0))
        // 缩略模式第 0 页走等比小图（540 长边），不是接口给的方形裁切图
        assertEquals(
            "https://i.pximg.net/c/540x540_70/img-master/img/2026/12/15/00/00/00/123456_p0_master1200.jpg",
            illust.pageUrl(0, thumb = true),
        )
        assertEquals(
            "https://i.pximg.net/img-master/img/2026/12/15/00/00/00/123456_p3_master1200.jpg",
            illust.pageUrl(3),
        )
        assertEquals(
            "https://i.pximg.net/c/540x540_70/img-master/img/2026/12/15/00/00/00/123456_p3_master1200.jpg",
            illust.pageUrl(3, thumb = true),
        )
    }

    @Test
    fun pageUrls_covers_all_pages() {
        val thumb = "https://i.pximg.net/c/540x540/img-master/img/2026/12/15/00/00/00/123456_p0_master1200.jpg"
        val illust = illustWithUrl(thumb).copy(pageCount = 3)
        assertEquals(3, illust.pageUrls.size)
        assertTrue(illust.pageUrls[2].endsWith("_p2_master1200.jpg"))
    }

    @Test
    fun batchUrlsMatchIndividualPages() {
        for (url in listOf("", "unusual", "a_p8_b_p2_c", "https://i.pximg.net/c/250x250/img-master/123_p0_square1200.jpg")) {
            for (count in listOf(0, 1, 117)) {
                val art = illustWithUrl(url).copy(pageCount = count)
                val pages = 0 until count.coerceAtLeast(1)
                assertEquals(pages.map { art.pageUrl(it) }, art.pageUrls)
                assertEquals(pages.map { art.pageUrl(it, thumb = true) }, art.pageThumbnails)
            }
        }
    }

    @Test
    fun pageLabel_only_for_multi_page() {
        val thumb = "https://i.pximg.net/a_p0_b.jpg"
        assertNull(illustWithUrl(thumb).pageLabel)
        assertNull(illustWithUrl(thumb).copy(pageCount = 1).pageLabel)
        assertEquals("6P", illustWithUrl(thumb).copy(pageCount = 6).pageLabel)
    }

    @Test
    fun masterUrl_upgrades_square_thumb_to_full_master() {
        // 搜索/详情接口会给方形裁切版，直接去裁剪段仍然是被裁的图，必须换成 _master1200
        val square = "https://i.pximg.net/c/250x250_80_a2/img-master/img/2026/02/08/09/04/02/140911578_p0_square1200.jpg"
        assertEquals(
            "https://i.pximg.net/img-master/img/2026/02/08/09/04/02/140911578_p0_master1200.jpg",
            illustWithUrl(square).masterUrl,
        )
    }

    @Test
    fun masterUrl_rewrites_custom_thumb_path() {
        val custom = "https://i.pximg.net/c/250x250_80_a2/custom-thumb/img/2026/12/13/00/01/27/153163658_p0_custom1200.jpg"
        assertEquals(
            "https://i.pximg.net/img-master/img/2026/12/13/00/01/27/153163658_p0_master1200.jpg",
            illustWithUrl(custom).masterUrl,
        )
    }
}
