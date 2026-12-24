package com.nexio.pixiv.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.haooz.nexioui.card.Card
import com.haooz.nexioui.card.PressFeedbackType
import androidx.compose.material3.Icon
import com.haooz.nexioui.icon.NexioIcons
import com.haooz.nexioui.icon.basic.Check
import com.haooz.nexioui.icon.extended.Favorites
import com.haooz.nexioui.icon.extended.FavoritesFill
import com.haooz.nexioui.smalltitle.SmallTitle
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.softglass.shape.continuousClip
import com.nexio.pixiv.data.AppSettings
import com.nexio.pixiv.data.Illust
import com.nexio.pixiv.ui.morph.hiddenWhileMorphSource
import com.nexio.pixiv.ui.morph.morphSourceBounds
import com.nexio.pixiv.ui.morph.rememberMorphSourceBounds

/** 卡片缩略图宽度（dp）。 */
private const val THUMB_WIDTH = 76f

/** 缩略图圆角（dp）：与 continuousClip 的圆角一致，用于一镜到底的起手形状。 */
private const val THUMB_CORNER_DP = 14f

/** 缩略图高度上下限：夹住极端长条，卡片高度别失控。 */
private const val THUMB_MIN_HEIGHT = 84f
private const val THUMB_MAX_HEIGHT = 132f

/** 宽高缺失时的兜底比例（常见竖图 3:4）。 */
private const val DEFAULT_RATIO = 0.75f

/** 列表卡片：照搬 Nexio 课卡口径——NexioUI 实色 Card（连续曲率圆角 + 投影），不自绘玻璃。 */
@Composable
fun IllustCard(
    illust: Illust,
    modifier: Modifier = Modifier,
    showRank: Boolean = true,
    /** 搜索结果里显示收藏数，方便核对筛选门槛。 */
    showBookmarks: Boolean = false,
    /** 传了才在缩略图左上角显示收藏按钮（与瀑布流卡片同款）。 */
    favorites: com.nexio.pixiv.data.FavoritesStore? = null,
    /** 一镜到底从缩略图（而不是整张卡片）起手：详情页的「相关推荐」用。 */
    morphFromThumb: Boolean = false,
    onClick: () -> Unit = {},
) {
    // 一镜到底源：记住自身矩形，点击时登记给详情页形变
    val morphBounds = rememberMorphSourceBounds(if (morphFromThumb) THUMB_CORNER_DP else 20f)
    val cardMorphModifier = if (morphFromThumb) {
        Modifier
    } else {
        Modifier.hiddenWhileMorphSource(illust.id).morphSourceBounds(morphBounds)
    }
    val bulk = LocalBulkSelection.current
    val selecting = bulk?.hasSelection == true
    val selected = bulk?.isSelected(illust.id) == true
    val haptic = LocalHapticFeedback.current
    val selectModeAlpha by animateFloatAsState(
        targetValue = if (selecting) 1f else 0f,
        animationSpec = androidx.compose.animation.core.tween(durationMillis = 180),
        label = "cardSelectMode",
    )
    val selectedPop by animateFloatAsState(
        targetValue = if (selected) 1f else 0f,
        animationSpec = com.haooz.nexioui.anim.folmeSpring(damping = 0.7f, response = 0.3f),
        label = "cardSelectedPop",
    )
    Card(
        onClick = {
            if (selecting) {
                bulk.toggle(illust)
            } else {
                morphBounds.register(illust.id)
                onClick()
            }
        },
        onLongPress = bulk?.let { controller ->
            {
                haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
                controller.toggle(illust)
            }
        },
        modifier = modifier.fillMaxWidth().then(cardMorphModifier),
        pressFeedbackType = PressFeedbackType.Sink,
        showIndication = true,
        insideMargin = androidx.compose.foundation.layout.PaddingValues(12.dp),
    ) {
        Box {
            IllustCardBody(
                illust = illust,
                showRank = showRank,
                showBookmarks = showBookmarks,
                favorites = favorites,
                selecting = selecting,
                thumbMorphModifier = if (morphFromThumb) {
                    Modifier.hiddenWhileMorphSource(illust.id).morphSourceBounds(morphBounds)
                } else {
                    Modifier
                },
            )
            if (selectModeAlpha > 0.001f) {
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .graphicsLayer { alpha = selectModeAlpha * (if (selected) 0.22f else 0.06f) }
                        .background(androidx.compose.ui.graphics.Color.Black),
                )
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp)
                        .size(26.dp)
                        .graphicsLayer {
                            alpha = selectModeAlpha
                            val pop = 0.72f + 0.28f * selectedPop
                            scaleX = pop
                            scaleY = pop
                        }
                        .clip(androidx.compose.foundation.shape.CircleShape)
                        .background(
                            if (selected) NexioTheme.colorScheme.primary else androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.38f),
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = NexioIcons.Basic.Check,
                        contentDescription = com.nexio.pixiv.data.I18n.t("已选中"),
                        tint = NexioTheme.colorScheme.onPrimary,
                        modifier = Modifier
                            .size(14.dp)
                            .graphicsLayer { alpha = selectedPop },
                    )
                }
            }
        }
    }
}

@Composable
private fun IllustCardBody(
    illust: Illust,
    showRank: Boolean,
    showBookmarks: Boolean,
    favorites: com.nexio.pixiv.data.FavoritesStore?,
    selecting: Boolean,
    thumbMorphModifier: Modifier = Modifier,
) {
    // 缩略图按作品真实宽高算框，别用固定 76×102 把竖长图切成方块；
    // 极端长条（比如 1:6 的条漫）夹在上下限里，免得一张卡占满整屏。
    val ratio = if (illust.width > 0 && illust.height > 0) {
        illust.width.toFloat() / illust.height.toFloat()
    } else {
        DEFAULT_RATIO
    }
    val thumbHeight = (THUMB_WIDTH / ratio).coerceIn(THUMB_MIN_HEIGHT, THUMB_MAX_HEIGHT)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box {
            AsyncImage(
                model = if (AppSettings.masterImage) illust.masterUrl else illust.thumbUrl,
                contentDescription = illust.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .width(THUMB_WIDTH.dp)
                    .height(thumbHeight.dp)
                    .then(thumbMorphModifier)
                    .continuousClip(THUMB_CORNER_DP.dp),
            )
            // 缩略图左上角收藏：与瀑布流卡片同款，点一下就地加星/取消
            favorites?.let { store ->
                // 只在当前卡片自己的收藏状态变化时重组，不跟随其他作品收藏变化。
                val starred by remember(store, illust.id) {
                    derivedStateOf { store.contains(illust.id) }
                }
                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(5.dp)
                        .size(24.dp)
                        .clip(androidx.compose.foundation.shape.CircleShape)
                        .background(androidx.compose.ui.graphics.Color.Black.copy(alpha = if (starred) 0.55f else 0.34f))
                        .then(if (selecting) Modifier else Modifier.bookmarkGesture(store, illust)),
                    contentAlignment = Alignment.Center,
                ) {
                    androidx.compose.material3.Icon(
                        imageVector = if (starred) NexioIcons.FavoritesFill else NexioIcons.Favorites,
                        contentDescription = com.nexio.pixiv.data.I18n.t(if (starred) "取消星标" else "加星标"),
                        tint = androidx.compose.ui.graphics.Color.White.copy(alpha = if (starred) 1f else 0.9f),
                        modifier = Modifier.size(13.dp),
                    )
                }
            }
        }
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (showRank) {
                    NexioText(
                        text = "#${illust.rank}",
                        fontSize = 16.sp,
                        maxLines = 1,
                        color = if (illust.rank <= 3) {
                            NexioTheme.colorScheme.primary
                        } else {
                            NexioTheme.colorScheme.onSurfaceVariant
                        },
                    )
                }
                NexioText(
                    text = illust.title,
                    fontSize = 14.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            NexioText(
                text = illust.userName,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                color = NexioTheme.colorScheme.onSurfaceVariant,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                illust.tags.take(2).forEach { tag ->
                    NexioText(
                        text = "#$tag",
                        fontSize = 10.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        color = NexioTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            NexioText(
                // 网页搜索接口没有浏览量/收藏数，为 0 时就不硬凑
                text = buildString {
                    if (showBookmarks && illust.bookmarkCount > 0) {
                        append("${formatCount(illust.bookmarkCount)} 收藏 · ")
                    }
                    if (illust.viewCount > 0) append("${illust.viewCount} 浏览 · ")
                    append("${illust.width}×${illust.height}")
                },
                fontSize = 10.sp,
                color = NexioTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** 空态 / 错误态。 */
@Composable
fun StateCard(
    text: String,
    modifier: Modifier = Modifier,
) {
    val body: @Composable () -> Unit = {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(120.dp),
            contentAlignment = Alignment.Center,
        ) {
            NexioText(
                text = text,
                fontSize = 12.sp,
                color = NexioTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
    Card(modifier = modifier.fillMaxWidth()) { body() }
}

/** 设置分组：小标题 + 卡片。 */
@Composable
fun SettingsGroup(
    title: String,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Column(modifier = modifier.fillMaxWidth()) {
        SmallTitle(text = title)
        // 行直接铺满卡面、首尾相贴：不额外留上下内边距或行间距，
        // 圆角由各行 preferenceClip 按 First/Middle/Last 拼接（Nexio 设置页同款）
        Card(
            modifier = Modifier.fillMaxWidth(),
            insideMargin = PaddingValues(0.dp),
        ) {
            Column(modifier = Modifier.fillMaxWidth()) { content() }
        }
    }
}
