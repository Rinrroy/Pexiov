package com.nexio.pixiv.data

import android.app.Application
import android.content.Context
import androidx.core.content.edit
import java.util.concurrent.CopyOnWriteArrayList
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** 关闭本地功能后小说爱心改读 pixiv 云端收藏，与插画保持一致。 */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [34])
class NovelFavoritesCloudTest {
    private fun novel(id: Long) = Novel(
        id = id,
        title = "标题$id",
        userName = "作者",
        userId = 7L,
        description = "简介",
        tags = listOf("纯爱"),
        textCount = 1000,
        bookmarkCount = 12,
        coverUrl = "https://example.com/cover.jpg",
        createDate = "2026-12-27T00:00:00+09:00",
        content = "正文",
    )

    @Test
    fun mergeCloudLikedAppliesPendingToggles() {
        val merged = mergeCloudLiked(setOf(1L, 2L, 3L), mapOf(3L to false, 4L to true, 2L to true))
        assertEquals(setOf(1L, 2L, 4L), merged)
        assertEquals(emptySet<Long>(), mergeCloudLiked(emptySet(), mapOf(9L to false)))
    }

    @Test
    fun localFeaturesOffReadsHeartsFromCloudAndDoesNotWriteLocalList() {
        val app = RuntimeEnvironment.getApplication()
        val owner = 97L
        app.getSharedPreferences(PrefsKeys.FILE_AUTH, Context.MODE_PRIVATE).edit {
            putLong(PrefsKeys.USER_ID, owner)
            putString(PrefsKeys.REFRESH_TOKEN, "offline-test")
        }
        AuthManager.init(app)
        AppSettings.init(app)
        val calls = CopyOnWriteArrayList<Triple<Long, Long, Boolean>>()
        val original = NovelFavorites.syncLiked
        NovelFavorites.syncLiked = { account, id, liked -> calls += Triple(account, id, liked) }
        val id = 930000001L
        try {
            AppSettings.updateLocalFeaturesEnabled(false)
            // 本地喜欢列表为空，云端收藏状态决定爱心
            assertTrue(NovelFavorites.items.isEmpty())
            val liked = novel(id)
            assertTrue(NovelFavorites.toggle(liked))
            assertTrue(NovelFavorites.contains(id))
            assertTrue(NovelFavorites.items.isEmpty())
            assertFalse(NovelFavorites.toggle(liked))
            assertFalse(NovelFavorites.contains(id))
            assertTrue(NovelFavorites.items.isEmpty())
            assertTrue(NovelFavorites.toggle(liked))
            NovelFavorites.remove(id)
            assertFalse(NovelFavorites.contains(id))
            awaitCalls(calls, 4)
            assertEquals(Triple(owner, id, false), calls.last())
        } finally {
            NovelFavorites.syncLiked = original
            AppSettings.updateLocalFeaturesEnabled(true)
            NovelFavorites.remove(id)
        }
    }

    private fun awaitCalls(calls: List<Triple<Long, Long, Boolean>>, expected: Int) {
        val deadline = System.currentTimeMillis() + 5000
        while (calls.size < expected && System.currentTimeMillis() < deadline) Thread.sleep(10)
        assertEquals(expected, calls.size)
    }
}
