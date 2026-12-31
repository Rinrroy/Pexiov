package com.nexio.pixiv.data

import android.app.Application
import java.util.concurrent.TimeUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [34])
class HistoryPersistenceTest {
    @Test
    fun rapidUpdatesAndClearPersistOnlyLatestState() {
        val context = RuntimeEnvironment.getApplication()
        HistoryStore.init(context)
        HistoryStore.clear()
        shadowOf(android.os.Looper.getMainLooper()).idleFor(100, TimeUnit.MILLISECONDS)

        repeat(30) { i ->
            HistoryStore.record(HistoryKind.Artwork, "${1000 + i}", "title-$i", "cover-$i")
        }
        val latest = HistoryStore.all().first()
        val prefs = context.getSharedPreferences(PrefsKeys.FILE_HISTORY, 0)
        var persisted = prefs.getString(PrefsKeys.HISTORY_ENTRIES, null)
        repeat(100) {
            if (persisted != null) return@repeat
            Thread.sleep(20)
            persisted = prefs.getString(PrefsKeys.HISTORY_ENTRIES, null)
        }
        assertEquals(HistoryRecords.encode(HistoryStore.all()), persisted)
        assertEquals(latest.title, HistoryRecords.decode(checkNotNull(persisted)).first().title)

        HistoryStore.clear()
        repeat(100) {
            if (prefs.getString(PrefsKeys.HISTORY_ENTRIES, null) == null) return@repeat
            Thread.sleep(20)
        }
        assertNull(prefs.getString(PrefsKeys.HISTORY_ENTRIES, null))
    }
}
