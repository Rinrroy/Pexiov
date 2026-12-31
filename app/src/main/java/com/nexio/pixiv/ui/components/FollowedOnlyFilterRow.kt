package com.nexio.pixiv.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.softglass.shape.continuousClip
import com.nexio.pixiv.R
import com.nexio.pixiv.data.AppSettings
import com.nexio.pixiv.data.AuthManager
import com.nexio.pixiv.data.FollowedArtistsStore
import com.nexio.pixiv.data.I18n.t
import com.nexio.pixiv.data.PixivRepository
import com.nexio.pixiv.ui.components.switches.Switch
import kotlinx.coroutines.launch

/** 筛选区与搜索菜单共用的状态文案，按登录态、同步态与当前账号缓存是否就绪决定。 */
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
        syncing -> R.string.followed_only_syncing
        failed && ready -> R.string.followed_only_sync_failed_cached
        failed -> R.string.followed_only_sync_failed
        !ready -> R.string.followed_only_syncing
        enabled && count == 0 -> R.string.followed_only_empty_hint
        enabled -> R.string.followed_only_summary_count
        else -> R.string.followed_only_summary
    }
}

/**
 * 浏览列表筛选区的「只看已关注画师」开关：展示同步状态，失败时可重试。
 * 未登录时开关禁用并提示登录；开关偏好本身持久化在 [AppSettings]。
 */
@Composable
internal fun FollowedOnlyFilterRow(modifier: Modifier = Modifier, compact: Boolean = false) {
    val loggedIn = AuthManager.isLoggedIn
    val account = AuthManager.userId
    val enabled = AppSettings.followedOnly
    val syncing = FollowedArtistsStore.syncing
    val failed = FollowedArtistsStore.failed
    val cacheOwner = FollowedArtistsStore.owner
    val count = FollowedArtistsStore.ids.size
    val ready = loggedIn && account > 0L && cacheOwner == account
    val repository = remember { PixivRepository() }
    val scope = rememberCoroutineScope()
    val colors = NexioTheme.colorScheme
    val retry = loggedIn && !syncing && (failed || !ready)
    val summary = when (val res = followedOnlySummaryRes(enabled, loggedIn, account, cacheOwner, count, syncing, failed)) {
        R.string.followed_only_sync_failed_cached, R.string.followed_only_summary_count -> t(res, count)
        else -> t(res)
    }
    Row(
        modifier = modifier.fillMaxWidth()
            .continuousClip(16.dp)
            .background(colors.surfaceVariant.copy(alpha = 0.72f))
            .padding(horizontal = 14.dp, vertical = if (compact) 8.dp else 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            NexioText(
                text = t(R.string.followed_only_filter),
                style = NexioTheme.textStyles.body2,
                color = colors.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            NexioText(
                text = summary,
                style = NexioTheme.textStyles.footnote1,
                color = if (failed) colors.error else colors.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (retry) {
            Box(
                Modifier.continuousClip(10.dp)
                    .background(colors.primary.copy(alpha = 0.14f))
                    .clickable(role = Role.Button) {
                        if (!syncing) scope.launch { FollowedArtistsStore.sync(repository) }
                    }
                    .padding(horizontal = 10.dp, vertical = 6.dp),
            ) {
                NexioText(t(R.string.followed_only_retry), style = NexioTheme.textStyles.footnote1, color = colors.primary)
            }
        }
        Switch(
            checked = enabled,
            onCheckedChange = { value ->
                AppSettings.updateFollowedOnly(value)
                if (value && loggedIn && (!ready || failed) && !syncing) {
                    scope.launch { FollowedArtistsStore.sync(repository) }
                }
            },
            enabled = loggedIn,
        )
    }
}
