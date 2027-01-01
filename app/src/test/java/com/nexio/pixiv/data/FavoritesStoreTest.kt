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

    @Test
    fun localFeaturesOffReadsHeartsFromCloudAndStopsLocalRecording() {
        val app = RuntimeEnvironment.getApplication()
        val owner = 99L
        val work = Illust(0, 42L, "", "", 1, emptyList(), 1, 1, 1, "")
        app.getSharedPreferences(PrefsKeys.FILE_AUTH, Context.MODE_PRIVATE).edit {
            putLong(PrefsKeys.USER_ID, owner)
            putString(PrefsKeys.REFRESH_TOKEN, "offline-test")
        }
        AuthManager.init(app)
        AppSettings.init(app)
        AppSettings.updateLocalFeaturesEnabled(false)
        val imports = app.getSharedPreferences(PrefsKeys.FILE_BOOKMARKS, Context.MODE_PRIVATE)
        imports.edit { putString(PrefsKeys.ITEMS, AppJson.gson.toJson(mapOf(owner to listOf(work)))) }
        val scope = CoroutineScope(Dispatchers.Unconfined)
        try {
            val store = FavoritesStore(app, scope)
            // 关闭本地功能后，本地喜欢 / 旧快照不再算作已点爱心
            assertFalse(store.contains(work.id))
            var changed: BookmarkSelection? = null
            store.saveWithVisibility(
                work,
                BookmarkVisibility.PUBLIC,
                detail = { _, _ -> BookmarkDetail(null, emptyList()) },
                change = { _, _, _, target -> changed = target },
            )
            assertEquals(BookmarkSelection(BookmarkVisibility.PUBLIC, emptySet()), changed)
            assertTrue(store.contains(work.id))
            // 不再往本机写点击记录
            assertTrue(imports.getStringSet(PrefsKeys.BOOKMARK_ACCOUNT_LIKED, null).orEmpty().isEmpty())
            store.removeLocal(owner, work.id)
            assertFalse(store.contains(work.id))
        } finally {
            AppSettings.updateLocalFeaturesEnabled(true)
            scope.cancel()
        }
    }

    @Test
    fun secondTapCancelsLikeInPublicAndPrivateModes() {
        val app = RuntimeEnvironment.getApplication()
        AuthManager.init(app)
        if (AuthManager.isLoggedIn) AuthManager.logout()
        AppSettings.init(app)
        AppSettings.updateLocalFeaturesEnabled(true)
        AppSettings.updateBookmarkSkipLocal(false)
        val scope = CoroutineScope(Dispatchers.Unconfined)
        try {
            listOf(BookmarkQuick.PUBLIC, BookmarkQuick.PRIVATE).forEach { action ->
                AppSettings.updateBookmarkQuickAction(action)
                val store = FavoritesStore(app, scope)
                val work = Illust(0, 70L + action, "", "", 1, emptyList(), 1, 1, 1, "")
                store.quickBookmark(work)
                assertTrue(store.contains(work.id))
                store.quickBookmark(work)
                assertFalse(store.contains(work.id))
            }
        } finally {
            AppSettings.updateBookmarkQuickAction(BookmarkQuick.DEFAULT)
            scope.cancel()
        }
    }

    @Test
    fun localFeaturesSwitchOverridesLocalRelatedOptions() {
        val app = RuntimeEnvironment.getApplication()
        AppSettings.init(app)
        try {
            AppSettings.updateLocalFeaturesEnabled(true)
            AppSettings.updateBookmarkSkipLocal(false)
            AppSettings.updateFavoritesHideLocal(false)
            AppSettings.updateBookmarkHideSyncLocal(false)
            AppSettings.updateHideLocalHistory(false)
            assertFalse(AppSettings.effectiveBookmarkSkipLocal)
            assertFalse(AppSettings.effectiveFavoritesHideLocal)
            assertFalse(AppSettings.effectiveBookmarkHideSyncLocal)
            assertFalse(AppSettings.effectiveHideLocalHistory)

            AppSettings.updateLocalFeaturesEnabled(false)
            assertTrue(AppSettings.effectiveBookmarkSkipLocal)
            assertTrue(AppSettings.effectiveFavoritesHideLocal)
            assertTrue(AppSettings.effectiveBookmarkHideSyncLocal)
            assertTrue(AppSettings.effectiveHideLocalHistory)

            // 重新打开总开关后回到各项自己的设定
            AppSettings.updateBookmarkHideSyncLocal(true)
            AppSettings.updateLocalFeaturesEnabled(true)
            assertFalse(AppSettings.effectiveBookmarkSkipLocal)
            assertTrue(AppSettings.effectiveBookmarkHideSyncLocal)
        } finally {
            AppSettings.updateBookmarkSkipLocal(false)
            AppSettings.updateFavoritesHideLocal(false)
            AppSettings.updateBookmarkHideSyncLocal(false)
            AppSettings.updateHideLocalHistory(false)
            AppSettings.updateLocalFeaturesEnabled(true)
        }
    }

    @Test
    fun localFeaturesOffHidesLocalQuickActionAndDefaultsToPublic() {
        val app = RuntimeEnvironment.getApplication()
        AppSettings.init(app)
        try {
            AppSettings.updateBookmarkQuickAction(BookmarkQuick.DEFAULT)
            AppSettings.updateLocalFeaturesEnabled(true)
            assertEquals(BookmarkQuick.DEFAULT, AppSettings.effectiveBookmarkQuickAction)
            AppSettings.updateLocalFeaturesEnabled(false)
            assertEquals(BookmarkQuick.PUBLIC, AppSettings.effectiveBookmarkQuickAction)
            AppSettings.updateBookmarkQuickAction(BookmarkQuick.PRIVATE)
            assertEquals(BookmarkQuick.PRIVATE, AppSettings.effectiveBookmarkQuickAction)
        } finally {
            AppSettings.updateBookmarkQuickAction(BookmarkQuick.DEFAULT)
            AppSettings.updateLocalFeaturesEnabled(true)
        }
    }

    @Test
    fun localSeriesSwitchFollowsLocalFeaturesMasterSwitch() {
        val app = RuntimeEnvironment.getApplication()
        AppSettings.init(app)
        try {
            AppSettings.updateLocalFeaturesEnabled(true)
            AppSettings.updateLocalSeriesEnabled(true)
            assertTrue(AppSettings.effectiveLocalSeries)
            AppSettings.updateLocalSeriesEnabled(false)
            assertFalse(AppSettings.effectiveLocalSeries)
            AppSettings.updateLocalSeriesEnabled(true)
            assertTrue(AppSettings.effectiveLocalSeries)
            // 关闭本地功能总开关时，本地追更也按关闭处理
            AppSettings.updateLocalFeaturesEnabled(false)
            assertFalse(AppSettings.effectiveLocalSeries)
        } finally {
            AppSettings.updateLocalSeriesEnabled(true)
            AppSettings.updateLocalFeaturesEnabled(true)
        }
    }
}
