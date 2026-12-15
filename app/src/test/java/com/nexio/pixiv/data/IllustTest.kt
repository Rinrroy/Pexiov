package com.nexio.pixiv.data

import org.junit.Assert.assertEquals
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
}
