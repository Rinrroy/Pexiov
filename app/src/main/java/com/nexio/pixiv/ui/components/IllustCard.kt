package com.nexio.pixiv.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.haooz.nexioui.card.Card
import com.haooz.nexioui.card.CardDefaults
import com.haooz.nexioui.card.PressFeedbackType
import com.haooz.nexioui.icon.NexioIcons
import com.haooz.nexioui.icon.basic.Check
import com.haooz.nexioui.smalltitle.SmallTitle
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.softglass.shape.ContinuousCapsule
import com.haooz.softglass.shape.ContinuousRoundedRectangle
import com.haooz.softglass.shape.continuousClip
import com.nexio.pixiv.R
import com.nexio.pixiv.data.AppSettings
import com.nexio.pixiv.data.I18n.t
import com.nexio.pixiv.data.Illust
import com.nexio.pixiv.ui.PexiovIcons
import com.nexio.pixiv.ui.morph.hiddenWhileMorphSource
import com.nexio.pixiv.ui.morph.morphSourceBounds
import com.nexio.pixiv.ui.morph.rememberMorphSourceBounds

/** 卡片缩略图宽度（dp）。 */
private const val THUMB_WIDTH = 96f

/** 缩略图圆角（dp）：与 continuousClip 的圆角一致，用于一镜到底的起手形状。 */
private const val THUMB_CORNER_DP = 14f

/** 缩略图高度上下限：夹住极端长条，卡片高度别失控。 */
private const val THUMB_MIN_HEIGHT = 104f
private const val THUMB_MAX_HEIGHT = 144f

/** 宽高缺失时的兜底比例（常见竖图 3:4）。 */
private const val DEFAULT_RATIO = 0.75f

/** 列表卡片：照搬 Nexio 课卡口径——NexioUI 实色 Card（连续曲率圆角 + 投影），不自绘玻璃。 */
@Composable
fun IllustCard(
    illust: Illust,
    modifier: Modifier = Modifier,
    showRank: Boolean = false,
    rankBadge: Boolean = false,
    /** 搜索结果里显示收藏数，方便核对筛选门槛。 */
    showBookmarks: Boolean = false,
    /** 收藏操作放在标题右侧，长按可编辑。 */
    favorites: com.nexio.pixiv.data.FavoritesStore? = null,
    /** 一镜到底从缩略图（而不是整张卡片）起手：详情页的「相关推荐」用。 */
    morphFromThumb: Boolean = false,
    /** 多选编辑态：点击切换选中而不进入详情，左上角换成勾选圈，不显示收藏星标。 */
    selectionMode: Boolean = false,
    /** 多选编辑态下本卡是否已选中（压暗 + 主色描边）。 */
    selected: Boolean = false,
    /** 长按回调（排行页长按进入编辑态）。 */
    onLongClick: (() -> Unit)? = null,
    onClick: () -> Unit = {},
) {
    // 一镜到底源：记住自身矩形，点击时登记给详情页形变
    val morphBounds = rememberMorphSourceBounds(if (morphFromThumb) THUMB_CORNER_DP else 20f)
    val cardMorphModifier = if (morphFromThumb) {
        Modifier
    } else {
        Modifier.hiddenWhileMorphSource(illust.id).morphSourceBounds(morphBounds)
    }
    val accent = NexioTheme.colorScheme.primary
    Card(
        onClick = {
            // 编辑态点击只是切换选中，不进入详情，也不登记形变源
            if (!selectionMode) morphBounds.register(illust.id)
            onClick()
        },
        onLongPress = onLongClick,
        modifier = modifier.fillMaxWidth().then(cardMorphModifier),
        pressFeedbackType = PressFeedbackType.Sink,
        showIndication = false,
        insideMargin = PaddingValues(0.dp),
    ) {
        Box(Modifier.fillMaxWidth()) {
            IllustCardBody(
                illust = illust,
                showRank = showRank && !rankBadge,
                selectionMode = selectionMode,
                rankBadge = rankBadge && !selectionMode,
                showBookmarks = showBookmarks,
                // 多选编辑态让位给勾选圈，不渲染收藏钮
                favorites = if (selectionMode) null else favorites,
                thumbMorphModifier = if (morphFromThumb) {
                    Modifier.hiddenWhileMorphSource(illust.id).morphSourceBounds(morphBounds)
                } else {
                    Modifier
                },
            )
            // 多选编辑态：主色描边 + 左上角勾选圈（与瀑布流卡片同款）；被选中的卡片不压暗
            if (selectionMode) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(16.dp).size(24.dp)
                        .clip(CircleShape)
                        .background(if (selected) accent else androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.34f))
                        .then(
                            if (selected) {
                                Modifier
                            } else {
                                Modifier.border(1.5.dp, androidx.compose.ui.graphics.Color.White.copy(alpha = 0.9f), CircleShape)
                            },
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    if (selected) {
                        Icon(
                            imageVector = NexioIcons.Basic.Check,
                            contentDescription = com.nexio.pixiv.data.I18n.t(R.string.selected),
                            tint = NexioTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(14.dp),
                        )
                    }
                }
                if (selected) {
                    Box(
                        Modifier
                            .matchParentSize()
                            .border(2.5.dp, accent, ContinuousRoundedRectangle(CardDefaults.CornerRadius)),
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
    selectionMode: Boolean,
    rankBadge: Boolean,
    showBookmarks: Boolean,
    favorites: com.nexio.pixiv.data.FavoritesStore?,
    thumbMorphModifier: Modifier = Modifier,
) {
    val ratio = if (illust.width > 0 && illust.height > 0) illust.width.toFloat() / illust.height else DEFAULT_RATIO
    val height = (THUMB_WIDTH / ratio).coerceIn(THUMB_MIN_HEIGHT, THUMB_MAX_HEIGHT)
    val scheme = NexioTheme.colorScheme
    val secondary = scheme.onSurface.copy(alpha = 0.68f)
    val master = AppSettings.masterImage
    val art = remember(illust.thumbUrl, master) { WorkArt(if (master) illust.masterUrl else illust.coverUrl) }
    Row(
        Modifier.fillMaxWidth().coverWash(art, scheme.surfaceContainer).padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(Modifier.width(THUMB_WIDTH.dp).height(height.dp).then(thumbMorphModifier).continuousClip(THUMB_CORNER_DP.dp)) {
            WorkCover(art, illust.title, Modifier.fillMaxSize(), allowRetry = !selectionMode)
            if (rankBadge || showRank) RankBadge(illust.rank, Modifier.padding(6.dp), compact = true)
            illust.pageLabel?.let {
                NexioText(
                    it,
                    modifier = Modifier.align(Alignment.BottomEnd).padding(6.dp)
                        .background(Color.Black.copy(alpha = 0.5f), ContinuousCapsule).padding(horizontal = 7.dp, vertical = 2.dp),
                    color = Color.White,
                    style = NexioTheme.textStyles.footnote2,
                )
            }
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                NexioText(
                    illust.title.ifBlank { "PID ${illust.id}" },
                    modifier = Modifier.weight(1f),
                    style = NexioTheme.textStyles.body1,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (favorites != null) WorkHeart(illust, favorites, Modifier.size(44.dp))
            }
            NexioText(
                illust.userName,
                style = NexioTheme.textStyles.footnote1,
                color = secondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (illust.tags.isNotEmpty()) {
                NexioText(
                    illust.tags.take(3).joinToString("  ") { "#$it" },
                    color = lerp(scheme.primary, scheme.onSurface, 0.25f),
                    style = NexioTheme.textStyles.footnote2,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Row(
                Modifier.fillMaxWidth().padding(top = 3.dp),
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (showBookmarks && illust.bookmarkCount > 0) {
                    Icon(PexiovIcons.HeartFilled, t(R.string.like), Modifier.size(13.dp), tint = secondary)
                    NexioText(formatCount(illust.bookmarkCount), color = secondary, fontSize = 11.sp, maxLines = 1)
                }
                if (illust.viewCount > 0) {
                    Icon(PexiovIcons.Browse, t(R.string.local_ui_0103), Modifier.size(15.dp), tint = secondary)
                    NexioText(formatCount(illust.viewCount), color = secondary, fontSize = 11.sp, maxLines = 1)
                }
                if (illust.width > 0 && illust.height > 0) {
                    NexioText(
                        "${illust.width} × ${illust.height}",
                        modifier = Modifier.weight(1f),
                        textAlign = TextAlign.End,
                        color = secondary,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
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
