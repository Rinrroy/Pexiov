package com.nexio.pixiv.ui.components

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
 * 关注接口要 Bearer token，走 app-api（`v2/user/follow` 与 `v1/user/follow/delete`）。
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
        modifier = modifier,
    )
}

/** 统一的一行「作者 · 关注」：作者名在左，关注按钮在右。 */
@Composable
fun AuthorRow(
    userName: String,
    userId: Long,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        NexioText(
            text = userName,
            style = NexioTheme.textStyles.footnote1,
            color = NexioTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        FollowButton(userId = userId)
    }
}
