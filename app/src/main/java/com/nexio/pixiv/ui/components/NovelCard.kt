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
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.haooz.nexioui.card.Card
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.softglass.shape.ContinuousCapsule
import com.haooz.softglass.shape.ContinuousRoundedRectangle
import com.haooz.softglass.shape.continuousBorder
import com.haooz.softglass.shape.continuousClip
import com.nexio.pixiv.R
import com.nexio.pixiv.data.I18n.t
import com.nexio.pixiv.data.Novel
import com.nexio.pixiv.data.NovelFavorites
import com.nexio.pixiv.ui.PexiovIcons
import com.nexio.pixiv.ui.morph.LocalDetailMorphLayerKey
import com.nexio.pixiv.ui.morph.LocalNovelCoverClick
import com.nexio.pixiv.ui.morph.NovelCardRadius
import com.nexio.pixiv.ui.morph.NovelCoverSource

/** 小说列表项：封面 + 标题 + 作者 + 突出的字数/收藏徽标 + 喜欢按钮 + 标签；[rank] > 0 时带榜单名次徽标。 */
@Composable
fun NovelCard(
    novel: Novel,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    rank: Int = 0,
) {
    val scheme = NexioTheme.colorScheme
    val art = remember(novel.coverUrl) { WorkArt(novel.coverUrl) }
    val coverShape = remember { ContinuousRoundedRectangle(NovelCardRadius) }
    val coverBorder = if (NexioTheme.isDark) Color.White.copy(alpha = 0.10f) else Color.Black.copy(alpha = 0.06f)
    val open = LocalNovelCoverClick.current
    // 记录源卡片所在的宿主层：主界面与二级页面栈各有一套封面形变会话。
    val layerKey = LocalDetailMorphLayerKey.current
    val source = remember(novel.id, art, layerKey) { NovelCoverSource(layerKey = layerKey) }
    DisposableEffect(source) { onDispose { source.update(null) } }
    Card(modifier = modifier.fillMaxWidth(), onClick = { open?.invoke(source, onClick) ?: onClick() }) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (novel.coverUrl.isNotEmpty()) {
                WorkCover(
                    art,
                    novel.title,
                    Modifier
                        .width(90.dp)
                        .height(124.dp)
                        .onGloballyPositioned(source::update)
                        .drawWithContent { if (!source.hidden) drawContent() }
                        .continuousClip(NovelCardRadius)
                        .continuousBorder(0.8.dp, coverBorder, coverShape),
                    needsStrip = false,
                    onBitmap = { source.bitmap = it },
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
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (rank > 0) {
                        RankBadge(rank, compact = true, modifier = Modifier.padding(end = 6.dp))
                    }
                    NexioText(
                        text = novel.title,
                        fontWeight = FontWeight.SemiBold,
                        style = NexioTheme.textStyles.body1,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    NovelLikeButton(novel)
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    NexioText(
                        text = novel.userName,
                        modifier = Modifier.weight(1f, fill = false),
                        style = NexioTheme.textStyles.footnote2,
                        color = scheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    FollowedArtistMark(novel.userId, size = 13.dp)
                }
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
            .clip(ContinuousCapsule)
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
    val liked by remember(novel.id) { derivedStateOf { NovelFavorites.contains(novel.id) } }
    val scheme = NexioTheme.colorScheme
    val context = LocalContext.current
    Box(
        modifier = modifier
            .size(44.dp)
            .clip(ContinuousCapsule)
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
            imageVector = if (liked) PexiovIcons.HeartFilled else PexiovIcons.Heart,
            contentDescription = if (liked) t(R.string.unlike) else t(R.string.like),
            tint = if (liked) Color(0xFFED527B) else scheme.onSurface.copy(alpha = 0.8f),
            modifier = Modifier.size(20.dp),
        )
    }
}
