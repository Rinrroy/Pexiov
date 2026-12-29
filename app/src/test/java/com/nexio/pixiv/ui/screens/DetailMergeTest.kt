package com.nexio.pixiv.ui.screens

import com.nexio.pixiv.data.Illust
import org.junit.Assert.assertEquals
import org.junit.Test

class DetailMergeTest {
    private fun illust(thumb: String = "", width: Int = 0, height: Int = 0) = Illust(
        rank = 0,
        id = 123L,
        title = "标题",
        userName = "画师",
        userId = 9L,
        tags = listOf("tag"),
        width = width,
        height = height,
        viewCount = 0,
        thumbUrl = thumb,
    )

    @Test
    fun keepsListThumbWhenDetailPointsAtSameMasterImage() {
        val list = illust("https://i.pximg.net/c/540x540_70/img-master/img/2026/12/08/00/00/00/123_p0_master1200.jpg")
        val detail = illust("https://i.pximg.net/c/250x250_80_a2/img-master/img/2026/12/08/00/00/00/123_p0_square1200.jpg")
        assertEquals(list.thumbUrl, mergeIllustDetail(list, detail).thumbUrl)
    }

    @Test
    fun keepsListThumbForCustomThumbnailToo() {
        val list = illust("https://i.pximg.net/c/540x540_70/img-master/img/2026/12/08/00/00/00/123_p0_master1200.jpg")
        val detail = illust("https://i.pximg.net/c/250x250_80_a2/custom-thumb/img/2026/12/08/00/00/00/123_p0_custom1200.jpg")
        assertEquals(list.thumbUrl, mergeIllustDetail(list, detail).thumbUrl)
    }

    @Test
    fun takesDetailThumbWhenListHadNone() {
        val list = illust("")
        val detail = illust("https://i.pximg.net/c/250x250_80_a2/img-master/img/2026/12/08/00/00/00/123_p0_master1200.jpg")
        assertEquals(detail.thumbUrl, mergeIllustDetail(list, detail).thumbUrl)
    }

    @Test
    fun fillsDimensionsAndCountsFromDetailButKeepsListFallback() {
        val list = illust("https://i.pximg.net/a_p0_master1200.jpg", width = 100, height = 200)
        val detail = illust("https://i.pximg.net/a_p0_master1200.jpg", width = 1092, height = 1403).copy(
            viewCount = 16000,
            bookmarkCount = 2200,
        )
        val merged = mergeIllustDetail(list, detail)
        assertEquals(1092, merged.width)
        assertEquals(1403, merged.height)
        assertEquals(16000, merged.viewCount)
        assertEquals(2200, merged.bookmarkCount)

        val blank = mergeIllustDetail(list, detail.copy(width = 0, height = 0, viewCount = 0, bookmarkCount = 0))
        assertEquals(100, blank.width)
        assertEquals(200, blank.height)
    }

    @Test
    fun keepsKnownLikeCountUntilDetailProvidesAnUpdatedCount() {
        val list = illust().copy(likeCount = 19)
        assertEquals(19, mergeIllustDetail(list, illust()).likeCount)
        assertEquals(21, mergeIllustDetail(list, illust().copy(likeCount = 21)).likeCount)
    }

    @Test
    fun keepsSeriesInfoFromListWhenDetailOmitsIt() {
        val list = illust("https://i.pximg.net/a_p0_master1200.jpg").copy(seriesId = 77L, seriesTitle = "连载", seriesOrder = 3)
        val detail = illust("https://i.pximg.net/a_p0_master1200.jpg")
        val merged = mergeIllustDetail(list, detail)
        assertEquals(77L, merged.seriesId)
        assertEquals("连载", merged.seriesTitle)
        assertEquals(3, merged.seriesOrder)
    }

    @Test
    fun convertsBreaksAndStripsTags() {
        assertEquals("第一行\n第二行", stripHtml("第一行<br />第二行"))
        assertEquals("第一行\n第二行", stripHtml("第一行<BR/>第二行"))
        assertEquals("加粗文字", stripHtml("<p><b>加粗文字</b></p>"))
    }

    @Test
    fun decodesBasicHtmlEntities() {
        assertEquals("a b & < > \"", stripHtml("a&nbsp;b &amp; &lt; &gt; &quot;"))
    }

    @Test
    fun collapsesExcessBlankLinesAndTrims() {
        assertEquals("甲\n\n乙", stripHtml("  甲\n\n\n\n乙  "))
        assertEquals("", stripHtml("   <br />  "))
    }

    @Test
    fun fallbackRatioHandlesMissingOrInvalidDimensions() {
        assertEquals(0.7f, fallbackArtworkRatio(0, 0))
        assertEquals(0.7f, fallbackArtworkRatio(100, 0))
        assertEquals(0.7f, fallbackArtworkRatio(0, -5))
        assertEquals(0.5f, fallbackArtworkRatio(500, 1000))
        assertEquals(1.5f, fallbackArtworkRatio(1500, 1000))
    }
}
