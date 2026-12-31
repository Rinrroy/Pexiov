package com.nexio.pixiv.data

import android.app.Application
import java.util.concurrent.TimeUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [34])
class HistoryPersistenceTest {
    @Test
    fun rapidUpdatesAndClearPersistOnlyLatestState() {
        val context = RuntimeEnvironment.getApplication()
        HistoryStore.init(context)
        HistoryStore.clear()
        val prefs = context.getSharedPreferences(PrefsKeys.FILE_HISTORY, 0)
        waitUntil { prefs.getString(PrefsKeys.HISTORY_ENTRIES, null) == null }

        repeat(30) { i ->
            HistoryStore.record(HistoryKind.Artwork, "${1000 + i}", "title-$i", "cover-$i")
        }
        val expected = HistoryRecords.encode(HistoryStore.all())
        waitUntil { prefs.getString(PrefsKeys.HISTORY_ENTRIES, null) == expected }
        val persisted = checkNotNull(prefs.getString(PrefsKeys.HISTORY_ENTRIES, null))
        assertEquals(expected, persisted)
        assertEquals("title-29", HistoryRecords.decode(persisted).first().title)

        HistoryStore.clear()
        waitUntil { prefs.getString(PrefsKeys.HISTORY_ENTRIES, null) == null }
        assertNull(prefs.getString(PrefsKeys.HISTORY_ENTRIES, null))
    }

    private fun waitUntil(condition: () -> Boolean) {
        repeat(200) {
            if (condition()) return
            Thread.sleep(20)
        }
        org.junit.Assert.assertTrue(condition())
    }
}
