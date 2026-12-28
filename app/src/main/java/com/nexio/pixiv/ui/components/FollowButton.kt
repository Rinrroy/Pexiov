package com.nexio.pixiv.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.haooz.nexioui.icon.NexioIcons
import com.haooz.nexioui.icon.basic.Check
import com.haooz.nexioui.icon.extended.Add
import com.haooz.nexioui.progressindicator.CircularProgressIndicator
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
import com.nexio.pixiv.R
import com.nexio.pixiv.data.AuthManager
import com.nexio.pixiv.data.I18n.t
import com.nexio.pixiv.data.PixivRepository
import kotlinx.coroutines.launch

/**
 * 画师关注按钮：一颗圆形加号按钮（已关注时换成对勾）。
 *
 * - 未登录：点一下只提示，不跳转，避免打断阅读；
 * - 已登录：先查一次 follow/detail，点击在「关注 / 已关注」之间切换。
 * 关注接口要 Bearer token，走 app-api（`v1/user/follow/add` 与 `v1/user/follow/delete`）。
 * @param initialFollowing 接口已给的关注状态；非 null 时直接用，不再单独请求 follow/detail。
 */
@Composable
fun FollowButton(
    userId: Long,
    modifier: Modifier = Modifier,
    initialFollowing: Boolean? = null,
    /** 是否立即发网查关注态；详情页等转场落定后再置 true，避免动画中网络回包触发重组。 */
    loadNetwork: Boolean = true,
) {
    val repository = remember { PixivRepository() }
    val scope = rememberCoroutineScope()
    val context = androidx.compose.ui.platform.LocalContext.current
    var following by remember(userId) { mutableStateOf(initialFollowing) }
    var busy by remember(userId) { mutableStateOf(false) }
    var hint by remember(userId) { mutableStateOf<String?>(null) }

    LaunchedEffect(userId, AuthManager.isLoggedIn, initialFollowing, loadNetwork) {
        if (!loadNetwork && initialFollowing == null) return@LaunchedEffect
        following = when {
            !AuthManager.isLoggedIn -> null
            initialFollowing != null -> initialFollowing
            else -> repository.isFollowing(userId)
        }
    }

    val isFollowed = following == true
    val primary = NexioTheme.colorScheme.primary
    val container = when {
        isFollowed -> primary.copy(alpha = 0.10f)
        else -> primary
    }
    val tint = if (isFollowed) primary else Color.White
    val label = when {
        !AuthManager.isLoggedIn -> t(R.string.sign_follow)
        isFollowed -> t(R.string.following)
        else -> t(R.string.follow)
    }
    Box(
        modifier = modifier
            .size(36.dp)
            .clip(CircleShape)
            .background(container)
            .clickable(enabled = !busy, role = Role.Button, onClickLabel = label) {
                if (userId <= 0) return@clickable
                if (!AuthManager.isLoggedIn) {
                    hint = t(R.string.sign_settings_first)
                    android.widget.Toast.makeText(context, hint, android.widget.Toast.LENGTH_SHORT).show()
                    return@clickable
                }
                busy = true
                scope.launch {
                    val target = following != true
                    val result = repository.setFollowing(userId, target)
                    if (result.isSuccess) {
                        following = target
                    } else {
                        hint = t(R.string.action_failed)
                        android.widget.Toast.makeText(context, hint, android.widget.Toast.LENGTH_SHORT).show()
                    }
                    busy = false
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        when {
            busy -> CircularProgressIndicator(
                modifier = Modifier.size(16.dp),
                strokeWidth = 2.dp,
                size = 16.dp,
            )
            isFollowed -> Icon(
                imageVector = NexioIcons.Basic.Check,
                contentDescription = label,
                tint = tint,
                modifier = Modifier.size(20.dp),
            )
            else -> Icon(
                imageVector = NexioIcons.Add,
                contentDescription = label,
                tint = tint,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

/**
 * 详情页的一行作者信息：头像 + 名字 +「UID / 附加信息」，右侧关注。
 * 点整行进画师主页。
 */
@Composable
fun AuthorRow(
    userName: String,
    userId: Long,
    modifier: Modifier = Modifier,
    meta: String = "",
    /** 详情页等转场落定后再拉头像与关注态，避免动画中途回包刷新离屏缓存层。 */
    loadNetwork: Boolean = true,
    onOpenUser: (Long) -> Unit = {},
) {
    val repository = remember { PixivRepository() }
    var avatar by remember(userId) { mutableStateOf("") }

    LaunchedEffect(userId, loadNetwork) {
        if (loadNetwork && userId > 0 && avatar.isEmpty()) avatar = repository.userAvatar(userId)
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable(enabled = userId > 0) { onOpenUser(userId) },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        AsyncImage(
            model = avatar,
            contentDescription = userName,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(36.dp)
                .clip(CircleShape)
                .background(NexioTheme.colorScheme.surfaceVariant),
        )
        Column(modifier = Modifier.weight(1f)) {
            NexioText(
                text = userName,
                style = NexioTheme.textStyles.body2,
                maxLines = 1,
            )
            NexioText(
                text = buildString {
                    append("UID $userId")
                    if (meta.isNotEmpty()) append(" · $meta")
                },
                style = NexioTheme.textStyles.footnote2,
                color = NexioTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
        }
        FollowButton(userId = userId, loadNetwork = loadNetwork)
    }
}
