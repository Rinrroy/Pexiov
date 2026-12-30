package com.nexio.pixiv.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** ShaftImg 双 CDN 路径校验、改写与分片策略单测。 */
class ShaftImgTest {

    private val original = "https://i.pximg.net/img-original/img/2021/02/18/00/30/00/87856718_p0.jpg"

    @Test
    fun eligible_original_path_only() {
        assertTrue(ShaftImg.isEligiblePath("/img-original/img/2021/02/18/00/30/00/87856718_p0.jpg"))
        assertTrue(ShaftImg.isEligiblePath("/img-original/img/2021/02/18/00/30/00/abc_DEF-1_p12.PNG"))
        assertFalse(ShaftImg.isEligiblePath("/img-master/img/2021/02/18/00/30/00/87856718_p0_master1200.jpg"))
        assertFalse(ShaftImg.isEligiblePath("/c/540x540_70/img-master/img/2021/02/18/00/30/00/87856718_p0.jpg"))
        assertTrue(ShaftImg.isEligiblePath("/img-original/img/2021/02/18/00/30/00/87856718_p0.webp"))
        assertFalse(ShaftImg.isEligiblePath("/img-original/img/../2021/87856718_p0.jpg"))
        assertFalse(ShaftImg.isEligiblePath("/user-profile/img/123.jpg"))
    }

    @Test
    fun rewrite_uses_primary_and_secondary_hosts() {
        assertEquals(
            "https://cdn.shaftimg.com/img-original/img/2021/02/18/00/30/00/87856718_p0.jpg",
            ShaftImg.rewrite(original),
        )
        assertEquals(
            "https://edge.shaftimg.com/img-original/img/2021/02/18/00/30/00/87856718_p0.jpg",
            ShaftImg.rewrite(original, secondary = true),
        )
        assertNull(ShaftImg.rewrite("https://i.pximg.net/img-master/img/2021/02/18/00/30/00/87856718_p0_master1200.jpg"))
        assertFalse(ShaftImg.eligibleUrl("https://i.pximg.net/c/540x540_70/img-master/img/2021/02/18/00/30/00/87856718_p0.jpg"))
    }

    @Test
    fun plan_follows_documented_thresholds() {
        assertEquals(ShaftImg.Plan.SINGLE, ShaftImg.plan(255 * 1024L, true, "HIT"))
        assertEquals(ShaftImg.Plan.SINGLE, ShaftImg.plan(8L * 1024 * 1024, false, "HIT"))
        assertEquals(ShaftImg.Plan.DUAL, ShaftImg.plan(256 * 1024L, true, "HIT"))
        assertEquals(ShaftImg.Plan.DUAL, ShaftImg.plan(1024 * 1024L, true, "MISS"))
        assertEquals(ShaftImg.Plan.QUAD, ShaftImg.plan(2 * 1024 * 1024L, true, "HIT"))
        assertEquals(ShaftImg.Plan.QUAD, ShaftImg.plan(3 * 1024 * 1024L, true, "REVALIDATED"))
        assertEquals(ShaftImg.Plan.COLD_DUAL, ShaftImg.plan(3 * 1024 * 1024L, true, "MISS"))
        assertEquals(ShaftImg.Plan.COLD_DUAL, ShaftImg.plan(3 * 1024 * 1024L, true, "BYPASS"))
        assertEquals(ShaftImg.Plan.COLD_DUAL, ShaftImg.plan(3 * 1024 * 1024L, true, null))
    }

    @Test
    fun slices_cover_whole_file_without_gaps() {
        val total = 1_481_610L
        val slices = ShaftImg.slices(total)
        assertEquals(0L, slices.first().first)
        assertEquals(total - 1, slices.last().last)
        for (i in 1 until slices.size) assertEquals(slices[i - 1].last + 1, slices[i].first)
    }

    @Test
    fun content_range_parsing() {
        assertEquals(
            Triple(740805L, 1481609L, 1481610L),
            ShaftImgDownloader.parseContentRange("bytes 740805-1481609/1481610"),
        )
        assertNull(ShaftImgDownloader.parseContentRange("bytes 0-10,20-30/100"))
        assertNull(ShaftImgDownloader.parseContentRange("bytes */100"))
        assertNull(ShaftImgDownloader.parseContentRange("bytes 20-10/100"))
        assertNull(ShaftImgDownloader.parseContentRange("bytes 0-100/100"))
    }

    @Test
    fun gate_cools_after_consecutive_failures_and_resets_on_success() {
        val gate = ShaftImg.Gate()
        assertTrue(gate.available(false, 0L))
        assertTrue(gate.failure(false, 0L))
        assertTrue(gate.available(false, 1000L))
        assertFalse(gate.failure(false, 10L))
        assertFalse(gate.available(false, 20L))
        assertTrue(gate.available(true, 20L))
        assertTrue(gate.available(false, 10L + 30_000L))
        gate.success(false)
        assertTrue(gate.failure(false, 0L))
        val longGate = ShaftImg.Gate()
        assertTrue(longGate.failure(false, 0L))
        assertFalse(longGate.failure(false, 10L))
        assertTrue(longGate.available(false, 10L + 30_000L))
        assertFalse(longGate.failure(false, 40_000L))
        assertTrue(longGate.available(false, 70_000L))
        assertFalse(longGate.failure(false, 70_000L))
        assertFalse(longGate.available(false, 129_999L))
        assertTrue(longGate.available(false, 130_000L))
    }
}
