package com.nexio.pixiv.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.haooz.nexioui.button.ButtonDefaults
import com.haooz.nexioui.button.FlatTextButton
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
import com.nexio.pixiv.data.AuthManager
import com.nexio.pixiv.data.PixivRepository
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * 画师关注按钮：详情页信息卡里用。
 *
 * - 未登录：显示「登录后关注」，点一下只提示（不跳转，避免打断阅读）；
 * - 已登录：先查一次 follow/detail，点击在「关注 / 已关注」之间切换。
 * 关注接口要 Bearer token，走 app-api（`v1/user/follow/add` 与 `v1/user/follow/delete`）。
 */
@Composable
fun FollowButton(
    userId: Long,
    modifier: Modifier = Modifier,
) {
    val repository = remember { PixivRepository() }
    val scope = rememberCoroutineScope()
    var following by remember(userId) { mutableStateOf<Boolean?>(null) }
    var busy by remember(userId) { mutableStateOf(false) }
    var hint by remember(userId) { mutableStateOf<String?>(null) }

    LaunchedEffect(userId, AuthManager.isLoggedIn) {
        following = if (AuthManager.isLoggedIn) repository.isFollowing(userId) else null
    }

    val label = when {
        !AuthManager.isLoggedIn -> "登录后关注"
        busy -> "处理中…"
        following == true -> "已关注"
        else -> "关注"
    }

    // NexioUI TextButton 内部固定 fillMaxWidth，套一层定宽容器控制成胶囊小按钮；
    // backdrop 用「从不录制」的空采样层：这里在详情页采样子树内，采样真实层会递归崩溃。
    // 这里在 DetailPageBackdrop 的采样子树内，NexioUI 的玻璃 TextButton 采不到 backdrop，
    // 渲染出来是一团发白磨砂（文字几乎不可见）。改用同族的 FlatTextButton：纯实色胶囊，
    // 在这类场景里是库内推荐做法，也才看得清「关注 / 已关注」。
    FlatTextButton(
        text = hint ?: label,
        onClick = {
            if (userId <= 0) return@FlatTextButton
            if (!AuthManager.isLoggedIn) {
                hint = "先在设置里登录"
                scope.launch {
                    delay(1500)
                    hint = null
                }
                return@FlatTextButton
            }
            if (busy) return@FlatTextButton
            busy = true
            scope.launch {
                val target = following != true
                val result = repository.setFollowing(userId, target)
                if (result.isSuccess) {
                    following = target
                } else {
                    hint = "操作失败"
                    delay(1500)
                    hint = null
                }
                busy = false
            }
        },
        enabled = !busy,
        colors = if (following == true) {
            ButtonDefaults.textButtonColors()
        } else {
            ButtonDefaults.textButtonColorsPrimary()
        },
        cornerRadius = 50.dp,
        minHeight = 34.dp,
        insideMargin = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
        textStyle = NexioTheme.textStyles.footnote1,
        modifier = modifier,
    )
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
    onOpenUser: (Long) -> Unit = {},
) {
    val repository = remember { PixivRepository() }
    var avatar by remember(userId) { mutableStateOf("") }

    LaunchedEffect(userId) {
        if (userId > 0) avatar = repository.userAvatar(userId)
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
        FollowButton(userId = userId)
    }
}
