package com.nexio.pixiv.ui.components

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.haooz.nexioui.icon.NexioIcons
import com.haooz.nexioui.icon.basic.Check
import com.haooz.nexioui.icon.extended.Add
import com.haooz.nexioui.progressindicator.CircularProgressIndicator
import com.haooz.nexioui.progressindicator.ProgressIndicatorDefaults
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.softglass.shape.ContinuousCapsule
import com.nexio.pixiv.R
import com.nexio.pixiv.data.AuthManager
import com.nexio.pixiv.data.FollowStatus
import com.nexio.pixiv.data.FollowedArtistsStore
import com.nexio.pixiv.data.I18n.t
import com.nexio.pixiv.data.PixivRepository
import kotlinx.coroutines.launch

/** 关注状态来自全局 [FollowStatus] 缓存：已查过就首帧直接显示，不必每次滑进屏幕都转圈重查。 */
@Composable
fun FollowButton(
    userId: Long,
    modifier: Modifier = Modifier,
    initialFollowing: Boolean? = null,
) {
    if (userId <= 0) return
    val repository = remember { PixivRepository() }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val loggedIn = AuthManager.isLoggedIn
    val owner = AuthManager.userId
    var busy by remember(userId, owner) { mutableStateOf(false) }
    var unavailable by remember(userId, owner) { mutableStateOf(false) }
    val cached = if (loggedIn) FollowStatus.cached(userId) else null
    val following: Boolean? = when {
        !loggedIn -> false
        cached != null -> cached
        initialFollowing != null -> initialFollowing
        unavailable -> false
        else -> null
    }
    LaunchedEffect(userId, owner, loggedIn, initialFollowing) {
        if (!loggedIn) return@LaunchedEffect
        if (initialFollowing != null) {
            // 列表接口已带关注状态，写进缓存给其他入口复用
            FollowStatus.seed(userId, initialFollowing)
        } else if (FollowStatus.cached(userId) == null) {
            // 同一画师的并发请求由 FollowStatus 合并；失败也不写负缓存，下次还能重试
            if (FollowStatus.resolve(userId) { repository.isFollowing(userId) } == null) {
                unavailable = true
            }
        }
    }

    val followed = following == true
    val colors = NexioTheme.colorScheme
    val background = if (followed) colors.onSurface.copy(alpha = 0.07f) else colors.primary
    val tint = if (followed) colors.onSurface.copy(alpha = 0.72f) else colors.onPrimary
    Row(
        modifier = modifier
            .widthIn(min = 78.dp)
            .heightIn(min = 32.dp)
            .clip(ContinuousCapsule)
            .background(background)
            .clickable(
                enabled = !busy && following != null,
                role = Role.Button,
                onClickLabel = if (followed) t(R.string.local_ui_0022) else t(R.string.follow),
            ) {
                if (!loggedIn) {
                    Toast.makeText(context, t(R.string.local_ui_0107), Toast.LENGTH_SHORT).show()
                    return@clickable
                }
                val requestSession = AuthManager.currentSessionSnapshot()
                if (!requestSession.isLoggedIn) {
                    Toast.makeText(context, t(R.string.local_ui_0107), Toast.LENGTH_SHORT).show()
                    return@clickable
                }
                busy = true
                val target = !followed
                scope.launch {
                    try {
                        val succeeded = repository.setFollowing(userId, target).isSuccess
                        // 网络请求可能跨过退出、换号或同账号重新登录，旧会话的结果不能写入新会话缓存。
                        if (AuthManager.isCurrentSession(requestSession)) {
                            if (succeeded) {
                                FollowStatus.set(userId, target)
                                FollowedArtistsStore.applyLocal(userId, target)
                                unavailable = false
                            } else {
                                Toast.makeText(context, t(R.string.action_failed_please_try_again), Toast.LENGTH_SHORT).show()
                            }
                        }
                    } finally {
                        busy = false
                    }
                }
            }
            .padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterHorizontally),
    ) {
        if (busy || following == null) {
            CircularProgressIndicator(
                modifier = Modifier.size(16.dp),
                strokeWidth = 2.dp,
                size = 16.dp,
                colors = ProgressIndicatorDefaults.progressIndicatorColors(
                    foregroundColor = tint,
                    backgroundColor = tint.copy(alpha = 0.2f),
                ),
            )
        } else {
            Icon(
                imageVector = if (followed) NexioIcons.Basic.Check else NexioIcons.Add,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(16.dp),
            )
        }
        NexioText(
            text = if (followed) t(R.string.following) else t(R.string.follow),
            style = NexioTheme.textStyles.footnote1,
            fontWeight = FontWeight.SemiBold,
            color = tint,
            maxLines = 1,
        )
    }
}

@Composable
fun AuthorRow(
    userName: String,
    userId: Long,
    modifier: Modifier = Modifier,
    onOpenUser: (Long) -> Unit = {},
) {
    val repository = remember { PixivRepository() }
    var avatar by remember(userId) { mutableStateOf("") }
    LaunchedEffect(userId) {
        if (userId > 0) avatar = repository.userAvatar(userId)
    }

    AuthorIdentity(
        name = userName,
        avatarUrl = avatar,
        subtitle = if (userId > 0) "UID $userId" else t(R.string.unknown_uid),
        markUserId = userId,
        modifier = modifier.quietClick(enabled = userId > 0) { onOpenUser(userId) },
    ) {
        FollowButton(userId = userId)
    }
}
