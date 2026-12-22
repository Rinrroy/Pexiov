package com.nexio.pixiv.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.haooz.nexioui.card.Card
import com.haooz.nexioui.card.PressFeedbackType
import com.haooz.nexioui.icon.NexioIcons
import com.haooz.nexioui.icon.extended.ChevronForward
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.softglass.shape.continuousClip
import com.nexio.pixiv.data.AppSettings
import com.nexio.pixiv.data.UserPreviewThumb

/**
 * 用户预览卡（照「关注的作者」页的卡片）：头像 + 名字 + UID/@account + 关注按钮 + 最多 3 张作品缩略图。
 * 搜索结果的「用户」和推荐用户共用；整张卡点进画师主页。
 */
@Composable
fun UserPreviewCard(
    name: String,
    userId: Long,
    avatarUrl: String,
    previews: List<UserPreviewThumb>,
    modifier: Modifier = Modifier,
    account: String = "",
    isFollowed: Boolean? = null,
    onClick: () -> Unit,
) {
    // 预览图也按 R-18 / R-18G 开关过滤，和作品列表一个规矩
    val r18 = AppSettings.r18Enabled
    val r18g = AppSettings.r18gEnabled
    val shown = remember(previews, r18, r18g) {
        previews
            .filter { it.url.isNotBlank() }
            .filter { it.rating < 1 || (r18 && (it.rating < 2 || r18g)) }
            .map { it.url }
            .take(3)
    }
    Card(
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
        pressFeedbackType = PressFeedbackType.Sink,
    ) {
        Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(
                    Modifier.size(44.dp).clip(CircleShape).background(NexioTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    NexioText(
                        text = name.take(name.offsetByCodePoints(0, 1)).ifEmpty { "?" },
                        style = NexioTheme.textStyles.body1,
                        color = NexioTheme.colorScheme.onPrimaryContainer,
                    )
                    if (avatarUrl.isNotBlank()) {
                        AsyncImage(avatarUrl, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                    }
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    NexioText(name, style = NexioTheme.textStyles.body1, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    NexioText(
                        text = if (account.isBlank()) "UID $userId" else "@$account",
                        style = NexioTheme.textStyles.footnote2,
                        color = NexioTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                FollowButton(userId = userId, initialFollowing = isFollowed)
                Icon(
                    NexioIcons.ChevronForward,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                    tint = NexioTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (shown.isNotEmpty()) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    shown.forEach { url ->
                        AsyncImage(
                            model = url,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .weight(1f)
                                .aspectRatio(1f)
                                .continuousClip(10.dp)
                                .background(NexioTheme.colorScheme.surfaceVariant),
                        )
                    }
                    repeat(3 - shown.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}
