package com.nexio.pixiv.data

import android.app.Application
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** 喜欢 / 下载联动开关：互相触发但不递归。 */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [34])
class LikeAutomationTest {
    private fun work(id: Long) = Illust(
        rank = 0,
        id = id,
        title = "t$id",
        userName = "u",
        userId = 7L,
        tags = emptyList(),
        width = 100,
        height = 100,
        viewCount = 0,
        thumbUrl = "https://i.pximg.net/img-master/img/2026/01/01/00/00/00/${id}_p0_master1200.jpg",
        pageCount = 2,
    )

    @Test
    fun autoLikeOnDownloadLikesWithoutTriggeringAutoDownload() {
        val app = RuntimeEnvironment.getApplication()
        AuthManager.init(app)
        if (AuthManager.isLoggedIn) AuthManager.logout()
        AppSettings.init(app)
        AppSettings.updateLocalFeaturesEnabled(true)
        AppSettings.updateBookmarkSkipLocal(false)
        AppSettings.updateAutoLikeOnDownload(true)
        AppSettings.updateAutoDownloadOnLike(false)
        val scope = CoroutineScope(Dispatchers.Unconfined)
        try {
            val store = FavoritesStore(app, scope)
            LikeAutomation.favorites = store
            val item = work(501L)
            DownloadQueue.enqueue(item, listOf(0))
            assertTrue(store.contains(item.id))
            assertEquals(1, DownloadQueue.state.value.pages.count { it.id == item.id })
        } finally {
            LikeAutomation.favorites = null
            AppSettings.updateAutoLikeOnDownload(false)
            DownloadQueue.state.value.pages.forEach { DownloadQueue.remove(it.key) }
            scope.cancel()
        }
    }

    @Test
    fun likeDownloadsOnceAndDoesNotRecurseWhenBothSwitchesOn() {
        val app = RuntimeEnvironment.getApplication()
        AuthManager.init(app)
        if (AuthManager.isLoggedIn) AuthManager.logout()
        AppSettings.init(app)
        AppSettings.updateLocalFeaturesEnabled(true)
        AppSettings.updateBookmarkSkipLocal(false)
        AppSettings.updateAutoLikeOnDownload(true)
        AppSettings.updateAutoDownloadOnLike(true)
        val scope = CoroutineScope(Dispatchers.Unconfined)
        try {
            val store = FavoritesStore(app, scope)
            LikeAutomation.favorites = store
            val item = work(502L)
            store.toggle(item)
            assertTrue(store.contains(item.id))
            assertEquals(2, DownloadQueue.state.value.pages.count { it.id == item.id })
        } finally {
            LikeAutomation.favorites = null
            AppSettings.updateAutoLikeOnDownload(false)
            AppSettings.updateAutoDownloadOnLike(false)
            DownloadQueue.state.value.pages.forEach { DownloadQueue.remove(it.key) }
            scope.cancel()
        }
    }
}
