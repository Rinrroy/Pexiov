package com.nexio.pixiv.data

import android.app.Application
import android.content.Context
import androidx.core.content.edit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [34])
class FavoritesStoreTest {
    @Test
    fun privateQuickSaveRetainsTheHeartAfterRemovingTheOnlyPublicCopy() {
        val app = RuntimeEnvironment.getApplication()
        val owner = 99L
        val work = Illust(0, 42L, "", "", 1, emptyList(), 1, 1, 1, "")
        app.getSharedPreferences(PrefsKeys.FILE_AUTH, Context.MODE_PRIVATE).edit {
            putLong(PrefsKeys.USER_ID, owner)
            putString(PrefsKeys.REFRESH_TOKEN, "offline-test")
        }
        AuthManager.init(app)
        AppSettings.init(app)
        AppSettings.updateBookmarkSkipLocal(true)
        val imports = app.getSharedPreferences(PrefsKeys.FILE_BOOKMARKS, Context.MODE_PRIVATE)
        imports.edit { putString(PrefsKeys.ITEMS, AppJson.gson.toJson(mapOf(owner to listOf(work)))) }
        val scope = CoroutineScope(Dispatchers.Unconfined)
        try {
            val store = FavoritesStore(app, scope)
            assertTrue(store.contains(work.id))
            val public = BookmarkSelection(BookmarkVisibility.PUBLIC, setOf("art"))
            var changed: BookmarkSelection? = null
            store.saveWithVisibility(
                work,
                BookmarkVisibility.PRIVATE,
                detail = { _, _ -> BookmarkDetail(public, emptyList()) },
                change = { _, _, _, target -> changed = target },
            )
            assertEquals(public.copy(visibility = BookmarkVisibility.PRIVATE), changed)
            assertTrue(store.items.isEmpty())
            assertTrue(store.contains(work.id))
            assertEquals(setOf("99:42"), imports.getStringSet(PrefsKeys.BOOKMARK_ACCOUNT_LIKED, null))
            store.removeLocal(owner, work.id)
            assertFalse(store.contains(work.id))
            assertTrue(imports.getStringSet(PrefsKeys.BOOKMARK_ACCOUNT_LIKED, null).orEmpty().isEmpty())
        } finally {
            scope.cancel()
        }
    }
}
