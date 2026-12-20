package com.nexio.pixiv.data

import java.time.LocalTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NotifySettingsTest {
    @Test
    fun intervalFallsBackToTwoHours() {
        NotifySettings.INTERVAL_OPTIONS.forEach { assertEquals(it, NotifySettings.normalizeInterval(it)) }
        assertEquals(120, NotifySettings.normalizeInterval(0))
        assertEquals(120, NotifySettings.normalizeInterval(45))
        assertEquals(120, NotifySettings.normalizeInterval(-30))
    }

    @Test
    fun quietWindowCoversNightAcrossMidnight() {
        assertTrue(NotifySettings.inQuietWindow(LocalTime.of(23, 0)))
        assertTrue(NotifySettings.inQuietWindow(LocalTime.of(23, 59)))
        assertTrue(NotifySettings.inQuietWindow(LocalTime.of(0, 0)))
        assertTrue(NotifySettings.inQuietWindow(LocalTime.of(6, 59)))
        assertFalse(NotifySettings.inQuietWindow(LocalTime.of(7, 0)))
        assertFalse(NotifySettings.inQuietWindow(LocalTime.of(12, 0)))
        assertFalse(NotifySettings.inQuietWindow(LocalTime.of(22, 59)))
    }

    @Test
    fun seriesNotificationLinkDecodesNovelAndManga() {
        assertEquals(SeriesRef(123, "", true), seriesRefFromLink("pexiov://series/n123"))
        assertEquals(SeriesRef(456, "", false), seriesRefFromLink("pexiov://series/m456"))
        assertNull(seriesRefFromLink("pexiov://series/x1"))
        assertNull(seriesRefFromLink("pexiov://series/n0"))
        assertNull(seriesRefFromLink("https://www.pixiv.net/artworks/1"))
    }
}
