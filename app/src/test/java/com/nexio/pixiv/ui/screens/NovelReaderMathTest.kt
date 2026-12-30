package com.nexio.pixiv.ui.screens

import androidx.compose.ui.text.AnnotatedString
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 小说翻页手势与翻页动画的纯计算函数。 */
class NovelReaderMathTest {

    @Test
    fun restore_uses_the_matching_slice_even_when_the_paragraph_starts_mid_page() {
        fun slice(start: Int, paired: Boolean = false) = ReaderSlice.Paragraph(
            1,
            1,
            AnnotatedString("text"),
            emptyMap(),
            start,
            if (paired) 40 else 100,
            original = !paired,
            paired = paired,
        )
        val pages = listOf(
            ReaderPage(0, listOf(ReaderSlice.Chapter(0, "chapter"), slice(0))),
            ReaderPage(1, listOf(slice(30))),
            ReaderPage(1, listOf(slice(80), slice(0, paired = true))),
            ReaderPage(1, listOf(slice(20, paired = true))),
            ReaderPage(1, listOf(ReaderSlice.SeriesEnd(1))),
        )
        val lines = listOf("chapter", "paragraph")
        assertEquals(0, pages.pageForBlock(1))
        for (index in 1..3) {
            val saved = checkNotNull(pages[index].progress(lines, intArrayOf(0, 1)))
            assertEquals(index, pages.pageForBlock(1, saved, lines[1]))
        }
    }

    @Test
    fun tap_zones_split_screen_in_thirds_and_flip_in_rtl() {
        assertEquals(PagedTapZone.PREV, resolvePagedTapZone(x = 50f, width = 300f, isRtl = false))
        assertEquals(PagedTapZone.CENTER, resolvePagedTapZone(x = 150f, width = 300f, isRtl = false))
        assertEquals(PagedTapZone.NEXT, resolvePagedTapZone(x = 250f, width = 300f, isRtl = false))
        assertEquals(PagedTapZone.NEXT, resolvePagedTapZone(x = 50f, width = 300f, isRtl = true))
        assertEquals(PagedTapZone.PREV, resolvePagedTapZone(x = 250f, width = 300f, isRtl = true))
        assertEquals(PagedTapZone.CENTER, resolvePagedTapZone(x = 10f, width = 0f, isRtl = false))
    }

    @Test
    fun consecutive_taps_accumulate_target_page() {
        // 静止时从当前页 +1
        assertEquals(
            1,
            computeNextPagedTarget(
                currentPage = 0,
                targetPage = 0,
                pendingTargetPage = null,
                isScrollInProgress = false,
                pageCount = 5,
                delta = 1,
            ),
        )
        // 动画途中再次点击：以尚未完成的目标页为基准再 +1
        assertEquals(
            2,
            computeNextPagedTarget(
                currentPage = 0,
                targetPage = 1,
                pendingTargetPage = 1,
                isScrollInProgress = false,
                pageCount = 5,
                delta = 1,
            ),
        )
        // 手指拖动中按 Pager 的目标页算
        assertEquals(
            3,
            computeNextPagedTarget(
                currentPage = 1,
                targetPage = 2,
                pendingTargetPage = null,
                isScrollInProgress = true,
                pageCount = 5,
                delta = 1,
            ),
        )
    }

    @Test
    fun paged_target_clamps_and_returns_null_at_boundary() {
        assertNull(
            computeNextPagedTarget(
                currentPage = 0,
                targetPage = 0,
                pendingTargetPage = null,
                isScrollInProgress = false,
                pageCount = 5,
                delta = -1,
            ),
        )
        assertNull(
            computeNextPagedTarget(
                currentPage = 3,
                targetPage = 4,
                pendingTargetPage = 4,
                isScrollInProgress = false,
                pageCount = 4,
                delta = 1,
            ),
        )
        assertNull(
            computeNextPagedTarget(
                currentPage = 0,
                targetPage = 0,
                pendingTargetPage = null,
                isScrollInProgress = false,
                pageCount = 1,
                delta = 1,
            ),
        )
        assertNull(
            computeNextPagedTarget(
                currentPage = 0,
                targetPage = 0,
                pendingTargetPage = null,
                isScrollInProgress = false,
                pageCount = 5,
                delta = 0,
            ),
        )
    }

    @Test
    fun paragraph_wave_offsets_top_leads_and_center_drifts_zero() {
        val atRest = computeParagraphWaveExtraOffsetPx(
            pageOffset = 0f,
            sliceFraction = 0f,
            pageWidthPx = 1000f,
            waveDirection = 1f,
            isRtl = false,
        )
        assertEquals(0f, atRest, 0.001f)
        val offPage = computeParagraphWaveExtraOffsetPx(
            pageOffset = 1.2f,
            sliceFraction = 0f,
            pageWidthPx = 1000f,
            waveDirection = 1f,
            isRtl = false,
        )
        assertEquals(0f, offPage, 0.001f)
        val top = computeParagraphWaveExtraOffsetPx(
            pageOffset = -0.5f,
            sliceFraction = 0f,
            pageWidthPx = 1000f,
            waveDirection = 1f,
            isRtl = false,
        )
        val bottom = computeParagraphWaveExtraOffsetPx(
            pageOffset = -0.5f,
            sliceFraction = 1f,
            pageWidthPx = 1000f,
            waveDirection = 1f,
            isRtl = false,
        )
        val center = computeParagraphWaveExtraOffsetPx(
            pageOffset = -0.5f,
            sliceFraction = 0.5f,
            pageWidthPx = 1000f,
            waveDirection = 1f,
            isRtl = false,
        )
        assertEquals(0f, center, 0.001f)
        assertTrue("上半部分应该向一侧偏移", top < -1f)
        assertTrue("下半部分应该反向偏移", bottom > 1f)
        assertEquals(-top, bottom, 0.01f)
        // RTL 方向翻转
        val rtlTop = computeParagraphWaveExtraOffsetPx(
            pageOffset = -0.5f,
            sliceFraction = 0f,
            pageWidthPx = 1000f,
            waveDirection = 1f,
            isRtl = true,
        )
        assertEquals(-top, rtlTop, 0.01f)
    }

    @Test
    fun cover_shadow_anchors_to_top_page_edge() {
        assertEquals(500f, computeCoverShadowStartX(0.5f, 1000f, 26f, isRtl = false), 0.01f)
        assertEquals(474f, computeCoverShadowStartX(0.5f, 1000f, 26f, isRtl = true), 0.01f)
    }
}
