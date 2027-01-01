package com.nexio.pixiv.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.softglass.shape.ContinuousCapsule
import com.haooz.softglass.shape.continuousBorder
import com.nexio.pixiv.R
import com.nexio.pixiv.data.I18n.t

/** 保留点击语义和键盘操作，作者行和作品标题本身不绘制按压效果。 */
internal fun Modifier.quietClick(
    enabled: Boolean = true,
    label: String? = null,
    onClick: () -> Unit,
) = clickable(
    interactionSource = null,
    indication = null,
    enabled = enabled,
    role = Role.Button,
    onClickLabel = label,
    onClick = onClick,
)

@Composable
internal fun AuthorAvatar(
    name: String,
    model: Any?,
    size: Dp,
    onImageAspect: (Float) -> Unit = {},
) {
    val colors = NexioTheme.colorScheme
    var loaded by remember(model) { mutableStateOf(false) }
    Box(
        modifier = Modifier.size(size)
            .clip(ContinuousCapsule)
            .background(colors.primary.copy(alpha = 0.10f))
            .continuousBorder(0.5.dp, colors.onSurface.copy(alpha = 0.09f), ContinuousCapsule)
            .clearAndSetSemantics {},
        contentAlignment = Alignment.Center,
    ) {
        if (!loaded) {
            val initial = remember(name) {
                val text = name.trim().ifEmpty { "?" }
                text.take(text.offsetByCodePoints(0, 1))
            }
            NexioText(
                text = initial,
                color = colors.primary,
                fontSize = (size.value * 0.42f).sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
            )
        }
        if (model != null && model != "") {
            AsyncImage(
                model = model,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
                onSuccess = { state ->
                    loaded = true
                    val drawable = state.result.drawable
                    val w = drawable.intrinsicWidth
                    val h = drawable.intrinsicHeight
                    if (w > 0 && h > 0) onImageAspect(w.toFloat() / h)
                },
                onError = { loaded = false },
            )
        }
    }
}

@Composable
internal fun AuthorIdentity(
    name: String,
    avatarUrl: String,
    subtitle: String,
    modifier: Modifier = Modifier,
    avatarSize: Dp = 46.dp,
    subtitleLines: Int = 1,
    /** 作者 uid：>0 且当前账号已关注时在名字旁打 ✓。 */
    markUserId: Long = 0L,
    trailing: @Composable () -> Unit = {},
) {
    val displayName = name.ifBlank { t(R.string.anonymous) }
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        AuthorAvatar(displayName, avatarUrl, avatarSize)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                NexioText(
                    text = displayName,
                    modifier = Modifier.weight(1f, fill = false),
                    style = NexioTheme.textStyles.body1,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (markUserId > 0L) FollowedArtistMark(markUserId, size = 15.dp)
            }
            if (subtitle.isNotBlank()) {
                NexioText(
                    text = subtitle,
                    style = NexioTheme.textStyles.footnote2,
                    fontSize = 12.sp,
                    color = NexioTheme.colorScheme.onSurface.copy(alpha = 0.62f),
                    maxLines = subtitleLines,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        trailing()
    }
}
