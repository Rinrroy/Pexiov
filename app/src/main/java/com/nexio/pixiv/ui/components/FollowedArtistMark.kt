package com.nexio.pixiv.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.haooz.nexioui.icon.NexioIcons
import com.haooz.nexioui.icon.basic.Check
import com.haooz.nexioui.theme.NexioTheme
import com.nexio.pixiv.data.AuthManager
import com.nexio.pixiv.data.FollowedArtistsStore

/** 该画师是不是当前登录账号已关注的画师（取自已同步的关注快照，未登录/未同步时为 false）。 */
@Composable
internal fun rememberIsFollowedArtist(userId: Long): Boolean {
    val loggedIn = AuthManager.isLoggedIn
    val account = AuthManager.userId
    val owner = FollowedArtistsStore.owner
    val ids = FollowedArtistsStore.ids
    return remember(loggedIn, account, owner, ids, userId) {
        userId > 0L && loggedIn && account > 0L && owner == account && userId in ids
    }
}

/**
 * 已关注画师标记：跟在作者名后面的小 ✓，没关注不占位。
 *
 * 默认主色圆底 + 反色对勾；[onCover] 为 true 时改成半透明黑底白勾，贴在封面图上更清楚。
 */
@Composable
internal fun FollowedArtistMark(
    userId: Long,
    modifier: Modifier = Modifier,
    size: Dp = 14.dp,
    onCover: Boolean = false,
) {
    if (!rememberIsFollowedArtist(userId)) return
    val colors = NexioTheme.colorScheme
    Box(
        modifier = modifier
            .size(size)
            .background(if (onCover) Color.Black.copy(alpha = 0.5f) else colors.primary, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = NexioIcons.Basic.Check,
            contentDescription = null,
            tint = if (onCover) Color.White else colors.onPrimary,
            modifier = Modifier.size(size * 0.7f),
        )
    }
}
