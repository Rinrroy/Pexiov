package com.nexio.pixiv.data

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * 喜欢 / 下载联动的自动动作（各自在设置里开关）：
 * - 喜欢后关注画师；
 * - 喜欢时自动下载作品原图；
 * - 下载时自动喜欢。
 *
 * 自动下载触发的自动喜欢不再反过来触发「喜欢时自动下载」或「喜欢后关注画师」，
 * 由 [FavoritesStore.likeAutomatically] 跳过联动，避免递归。
 */
internal object LikeAutomation {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** 应用级 FavoritesStore（NexioPixivApp 加载完后登记），供下载队列反向触发「下载时自动喜欢」。 */
    @Volatile
    var favorites: FavoritesStore? = null

    /** 真正加上喜欢之后调用：按设置自动关注画师 / 自动下载。 */
    fun onLiked(illust: Illust) {
        if (illust.id <= 0) return
        if (AppSettings.autoFollowOnLike && illust.userId > 0) followArtist(illust.userId)
        if (AppSettings.autoDownloadOnLike) {
            DownloadQueue.enqueue(illust, (0 until illust.pageCount.coerceAtLeast(1)).toList())
        }
    }

    /** 喜欢小说后只联动关注画师（小说没有原图下载）。 */
    fun onNovelLiked(novel: Novel) {
        if (AppSettings.autoFollowOnLike && novel.userId > 0) followArtist(novel.userId)
    }

    /** 下载入队后调用：按设置补上喜欢（已喜欢时直接跳过）。 */
    fun onDownload(illust: Illust) {
        if (!AppSettings.autoLikeOnDownload || illust.id <= 0) return
        val store = favorites ?: return
        if (store.contains(illust.id)) return
        store.likeAutomatically(illust)
    }

    private fun followArtist(userId: Long) {
        if (userId <= 0 || FollowStatus.cached(userId) == true) return
        scope.launch {
            if (FollowStatus.cached(userId) == true) return@launch
            val result = runCatching { PixivRepository().setFollowing(userId, true) }
            if (result.isSuccess) FollowStatus.set(userId, true)
        }
    }
}
