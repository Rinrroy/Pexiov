package com.nexio.pixiv.ui.components

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.haooz.nexioui.card.Card
import com.haooz.nexioui.icon.NexioIcons
import com.haooz.nexioui.icon.extended.Favorites
import com.haooz.nexioui.icon.extended.FavoritesFill
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.softglass.shape.continuousClip
import com.nexio.pixiv.R
import com.nexio.pixiv.data.I18n.t
import com.nexio.pixiv.data.Novel
import com.nexio.pixiv.data.NovelFavorites

/** 小说列表项：封面 + 标题 + 作者 + 突出的字数/收藏徽标 + 喜欢按钮 + 标签。 */
@Composable
fun NovelCard(
    novel: Novel,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = NexioTheme.colorScheme
    Card(modifier = modifier.fillMaxWidth(), onClick = onClick) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (novel.coverUrl.isNotEmpty()) {
                AsyncImage(
                    model = novel.coverUrl,
                    contentDescription = novel.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .width(64.dp)
                        .height(88.dp)
                        .continuousClip(10.dp),
                )
            } else {
                Box(
                    modifier = Modifier
                        .width(64.dp)
                        .height(88.dp)
                        .continuousClip(10.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(text = t(R.string.novel), color = Color.Gray, fontSize = 11.sp)
                }
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Row(verticalAlignment = Alignment.Top) {
                    NexioText(
                        text = novel.title,
                        style = NexioTheme.textStyles.body1,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    NovelLikeButton(novel)
                }
                NexioText(
                    text = novel.userName,
                    style = NexioTheme.textStyles.footnote2,
                    color = scheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    NovelMetaBadge(
                        text = novel.charLabel.ifEmpty { "— " + t(R.string.chars) },
                        primary = true,
                    )
                    if (novel.bookmarkCount > 0) {
                        NovelMetaBadge(text = formatCount(novel.bookmarkCount) + " " + t(R.string.bookmark), primary = false)
                    }
                }
                if (novel.tags.isNotEmpty()) {
                    NexioText(
                        text = novel.tags.take(4).joinToString("  ") { "#$it" },
                        style = NexioTheme.textStyles.footnote2,
                        color = scheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (novel.description.isNotEmpty()) {
                    NexioText(
                        text = novel.description,
                        style = NexioTheme.textStyles.footnote2,
                        color = scheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

/** 字数 / 收藏徽标：小胶囊，字数和收藏一眼能看到。 */
@Composable
private fun NovelMetaBadge(text: String, primary: Boolean) {
    val scheme = NexioTheme.colorScheme
    val bg = if (primary) scheme.primary.copy(alpha = 0.12f) else scheme.onSurfaceVariant.copy(alpha = 0.10f)
    val fg = if (primary) scheme.primary else scheme.onSurfaceVariant
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(bg)
            .padding(horizontal = 8.dp, vertical = 2.dp),
        contentAlignment = Alignment.Center,
    ) {
        NexioText(text = text, fontSize = 11.sp, color = fg, fontWeight = FontWeight.Medium, maxLines = 1)
    }
}

/** 列表卡上的喜欢按钮：点亮后本地立即生效（登录时同步到 pixiv 小说收藏）。 */
@Composable
internal fun NovelLikeButton(novel: Novel, modifier: Modifier = Modifier) {
    val liked = NovelFavorites.contains(novel.id)
    val scheme = NexioTheme.colorScheme
    val context = LocalContext.current
    Box(
        modifier = modifier
            .size(34.dp)
            .clip(CircleShape)
            .clickable(role = Role.Button) {
                val nowLiked = NovelFavorites.toggle(novel)
                Toast.makeText(
                    context.applicationContext,
                    if (nowLiked) t(R.string.liked) else t(R.string.removed_from_liked),
                    Toast.LENGTH_SHORT,
                ).show()
            },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = if (liked) NexioIcons.FavoritesFill else NexioIcons.Favorites,
            contentDescription = if (liked) t(R.string.unlike) else t(R.string.like),
            tint = if (liked) scheme.primary else scheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp),
        )
    }
}
