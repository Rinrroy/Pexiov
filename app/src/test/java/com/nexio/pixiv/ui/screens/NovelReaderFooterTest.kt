package com.nexio.pixiv.ui.screens

import android.os.BatteryManager
import androidx.compose.ui.text.AnnotatedString
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NovelReaderFooterTest {
    @Test
    fun chargingTakesPriorityAtLowBattery() {
        val charging = checkNotNull(readerBattery(10, 50, BatteryManager.BATTERY_STATUS_CHARGING))
        assertEquals(20, charging.percent)
        assertTrue(charging.charging)
        assertFalse(charging.low)
        assertTrue(checkNotNull(readerBattery(20, 100, BatteryManager.BATTERY_STATUS_DISCHARGING)).low)
        assertFalse(checkNotNull(readerBattery(21, 100, BatteryManager.BATTERY_STATUS_DISCHARGING)).low)
    }

    @Test
    fun missingBatteryDataDoesNotShowAnEmptyBattery() {
        assertNull(readerBattery(-1, 100, BatteryManager.BATTERY_STATUS_UNKNOWN))
        assertNull(readerBattery(30, 0, BatteryManager.BATTERY_STATUS_UNKNOWN))
    }

    @Test
    fun scrollPositionUsesPageBoundariesInsideLongParagraphs() {
        fun paragraph(offset: Int) = ReaderSlice.Paragraph(0, 0, AnnotatedString("text"), emptyMap(), offset, 100)
        val starts = listOf(
            ReaderPage(0, listOf(ReaderSlice.Heading("title", "author"), paragraph(0))),
            ReaderPage(0, listOf(paragraph(40))),
            ReaderPage(0, listOf(paragraph(80))),
            ReaderPage(1, listOf(ReaderSlice.Chapter(1, "next"))),
            ReaderPage(1, listOf(ReaderSlice.SeriesEnd(1))),
        ).scrollPageStarts()
        assertEquals(1, starts.readerPageAt(0, 0, 20, false))
        assertEquals(1, starts.readerPageAt(1, 79, 200, false))
        assertEquals(2, starts.readerPageAt(1, 80, 200, false))
        assertEquals(3, starts.readerPageAt(1, 161, 200, false))
        assertEquals(4, starts.readerPageAt(2, 0, 30, false))
        assertEquals(5, starts.readerPageAt(2, 0, 30, true))
        assertEquals(0, DoubleArray(0).readerPageAt(0, 0, 0, false))
    }
}
