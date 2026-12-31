package com.nexio.pixiv.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.haooz.nexioui.card.Card
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.softglass.shape.continuousClip
import com.nexio.pixiv.data.AppSettings
import com.nexio.pixiv.data.ContentFilter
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
    // 预览图也按 R-18 / R-18G 开关与全局「R-18 限制」口径过滤，和作品列表一个规矩
    val r18 = AppSettings.r18Enabled
    val r18g = AppSettings.r18gEnabled
    val r18Scope = AppSettings.r18Scope
    val shown = remember(previews, r18, r18g, r18Scope) {
        previews
            .filter { it.url.isNotBlank() }
            .filter { ContentFilter.ratingAllowed(it.rating) }
            .take(3)
    }
    Card(
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            AuthorIdentity(
                name = name,
                avatarUrl = avatarUrl,
                subtitle = if (account.isBlank()) "UID $userId" else "@$account",
            ) {
                FollowButton(userId = userId, initialFollowing = isFollowed)
            }
            if (shown.isNotEmpty()) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    shown.forEach { thumb ->
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .aspectRatio(1f)
                                .continuousClip(10.dp)
                                .background(NexioTheme.colorScheme.surfaceVariant),
                        ) {
                            AsyncImage(
                                model = thumb.url,
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
                            PageCountBadge(
                                pageCount = thumb.pageCount,
                                modifier = Modifier.align(Alignment.BottomEnd).padding(4.dp),
                                compact = true,
                            )
                        }
                    }
                    repeat(3 - shown.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}
