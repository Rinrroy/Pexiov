package com.nexio.pixiv.ui.components

import com.nexio.pixiv.R
import com.nexio.pixiv.data.AppSettings
import com.nexio.pixiv.data.AuthManager
import com.nexio.pixiv.data.FollowedArtistsStore
import com.nexio.pixiv.data.I18n.t

/** 设置页「只看已关注画师」开关的说明文案，按登录态、同步态与当前账号缓存是否就绪决定。 */
internal fun followedOnlySummaryRes(
    enabled: Boolean,
    loggedIn: Boolean,
    account: Long,
    cacheOwner: Long,
    count: Int,
    syncing: Boolean,
    failed: Boolean,
): Int {
    val ready = loggedIn && account > 0L && cacheOwner == account
    return when {
        !loggedIn -> R.string.followed_only_login_hint
        !enabled -> R.string.followed_only_summary
        syncing -> R.string.followed_only_syncing
        failed && ready -> R.string.followed_only_sync_failed_cached
        failed -> R.string.followed_only_sync_failed
        !ready -> R.string.followed_only_syncing
        count == 0 -> R.string.followed_only_empty_hint
        else -> R.string.followed_only_summary_count
    }
}

internal fun followedOnlySummary(): String {
    val count = FollowedArtistsStore.ids.size
    val res = followedOnlySummaryRes(
        enabled = AppSettings.followedOnly,
        loggedIn = AuthManager.isLoggedIn,
        account = AuthManager.userId,
        cacheOwner = FollowedArtistsStore.owner,
        count = count,
        syncing = FollowedArtistsStore.syncing,
        failed = FollowedArtistsStore.failed,
    )
    return when (res) {
        R.string.followed_only_sync_failed_cached, R.string.followed_only_summary_count -> t(res, count)
        else -> t(res)
    }
}
