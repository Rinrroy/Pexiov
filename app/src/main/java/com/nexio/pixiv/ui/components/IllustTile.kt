package com.nexio.pixiv.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridState
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.compose.AsyncImagePainter
import coil.request.ImageRequest
import com.haooz.nexioui.card.Card
import com.haooz.nexioui.card.CardDefaults
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.softglass.shape.ContinuousCapsule
import com.haooz.softglass.shape.continuousSurface
import com.nexio.pixiv.R
import com.nexio.pixiv.data.AppSettings
import com.nexio.pixiv.data.I18n
import com.nexio.pixiv.data.Illust
import com.nexio.pixiv.ui.PexiovIcons
import com.nexio.pixiv.ui.morph.hiddenWhileMorphSource
import com.nexio.pixiv.ui.morph.morphSourceBounds
import com.nexio.pixiv.ui.morph.rememberMorphSourceBounds
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.delay

/**
 * 瀑布流卡片按作品宽高比为封面占位。封面由 Coil 加载，封面下缘自然延展成模糊的信息栏。
 */
@Composable
fun IllustTile(
    illust: Illust,
    modifier: Modifier = Modifier,
    /** 右上角的爱心支持点按和长按。 */
    favorites: com.nexio.pixiv.data.FavoritesStore? = null,
    showRank: Boolean = false,
    rankBadge: Boolean = false,
    /** 多选编辑态：点击切换选中而不进入详情，左上角换成勾选圈，不显示收藏星标。 */
    selectionMode: Boolean = false,
    /** 多选编辑态下本卡是否已选中（画压暗 + 主色描边）。 */
    selected: Boolean = false,
    /** 长按回调（收藏页长按进入编辑态）。 */
    onLongClick: (() -> Unit)? = null,
    gridState: LazyStaggeredGridState? = null,
    onClick: () -> Unit = {},
) {
    // 封面比例：严格用作品原始宽高比。
    // 以前收窄到 0.5~1.6，长图/宽图会被 ContentScale.Crop 裁掉两头；现在只在极端值时兜底，
    // 卡片本身跟着图片比例走（瀑布流本来就是非对称的），画面完整不裁切。
    val targetRatio = remember(illust.id, illust.width, illust.height) {
        if (illust.width > 0 && illust.height > 0) {
            (illust.width.toFloat() / illust.height.toFloat()).coerceIn(0.2f, 5f)
        } else {
            0.75f
        }
    }
    // 行高系数：紧凑 0.85 / 标准 1.0 / 宽松 1.2（作用在倒影带高度上）
    val scale = when (AppSettings.gridRowScale) {
        0 -> 0.85f
        1 -> 1.0f
        2 -> 1.2f
        else -> 1.0f
    }
    val dense = AppSettings.gridColumns >= 4
    val narrowRank = rankBadge && AppSettings.gridColumns == 5
    val heartSize = if (narrowRank) 27.dp else if (dense) 32.dp else 46.dp
    val badgeInset = if (dense) 4.dp else 6.dp
    val topClearance = when {
        selectionMode -> if (dense) 30.dp else 32.dp
        favorites != null -> heartSize
        rankBadge || (showRank && !dense && illust.rank > 0) -> if (dense) 25.dp else 36.dp
        else -> badgeInset
    }
    val bandHeight = (if (dense) 42.dp else 56.dp) * scale
    val master = AppSettings.masterImage
    val art = remember(illust.thumbUrl, master) { WorkArt(if (master) illust.masterUrl else illust.coverUrl) }
    val placeholderColor = NexioTheme.colorScheme.surfaceContainer
    // 一镜到底源挂在整张卡片上（封面 + 信息栏一起形变）
    val morphBounds = rememberMorphSourceBounds(20f)
    // 内层图片和色带可以独立重绘。等两者完成再预热，避免慢网下把占位帧一直当作转场快照。
    val coverReady = remember(art) { CompletableDeferred<Unit>() }
    // 收藏状态按作品 id 派生：其他作品收藏变化时不重组本卡片，只有本卡片收藏态变化才失效。
    val starredForMorph by remember(favorites, illust.id, selectionMode) {
        derivedStateOf { if (selectionMode) false else favorites?.contains(illust.id) == true }
    }
    val isDark = NexioTheme.isDark
    val morphContentKey = remember(
        art.url, placeholderColor, starredForMorph, selectionMode, selected, isDark,
        illust.bookmarkCount, illust.pageCount, bandHeight, dense, topClearance,
    ) {
        listOf(
            art.url, placeholderColor, starredForMorph, selectionMode, selected, isDark,
            illust.bookmarkCount, illust.pageCount, bandHeight, dense, topClearance,
        )
    }
    // 沿用连续圆角遮罩。瀑布流不使用按压缩放，不为每个格子创建按压动画和交互收集器。
    Box(
        modifier = modifier
            .fillMaxWidth()
            .hiddenWhileMorphSource(illust.id)
            .morphSourceBounds(morphBounds, gridState, coverReady, contentKey = morphContentKey)
            .semantics { isTraversalGroup = true }
            .continuousSurface(placeholderColor, CardDefaults.CornerRadius),
    ) {
        Box(
            modifier = Modifier.fillMaxWidth().combinedClickable(
                interactionSource = null,
                indication = null,
                onClick = {
                    if (!selectionMode) morphBounds.register(illust.id)
                    onClick()
                },
                onLongClick = onLongClick,
            ),
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Box(Modifier.fillMaxWidth()) {
                    // 常规封面沿用原比例。窄列横图由角标实测高度和顶部按钮共同撑高，避免互相遮挡。
                    Spacer(Modifier.fillMaxWidth().aspectRatio(targetRatio))
                    WorkCover(
                        art = art,
                        title = illust.title,
                        modifier = Modifier.matchParentSize(),
                        scale = if (illust.pageCount > 1) ContentScale.Fit else ContentScale.Crop,
                        gridState = gridState,
                        allowRetry = !selectionMode,
                        onReady = { coverReady.complete(Unit) },
                    )
                    PageCountBadge(
                        illust.pageCount,
                        Modifier.align(Alignment.BottomEnd)
                            .padding(start = badgeInset, top = topClearance, end = badgeInset, bottom = badgeInset),
                        compact = dense,
                    )
                }
                Column(
                    Modifier.fillMaxWidth().heightIn(min = bandHeight).coverBand(art)
                        .padding(horizontal = if (dense) 6.dp else 12.dp, vertical = if (dense) 5.dp else 8.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterVertically),
                ) {
                    NexioText(
                        text = illust.title.ifBlank { "PID ${illust.id}" },
                        fontSize = if (dense) 12.sp else 15.sp,
                        lineHeight = if (dense) 15.sp else 19.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    val muted = Color.White.copy(alpha = 0.86f)
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(if (dense) 3.dp else 4.dp),
                        ) {
                            NexioText(
                                text = illust.userName,
                                fontSize = if (dense) 10.sp else 12.sp,
                                lineHeight = if (dense) 13.sp else 15.sp,
                                color = muted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false),
                            )
                            FollowedArtistMark(
                                illust.userId,
                                size = if (dense) 11.dp else 14.dp,
                                onCover = true,
                            )
                        }
                        if (illust.bookmarkCount > 0) {
                            Icon(PexiovIcons.HeartFilled, null, Modifier.size(if (dense) 10.dp else 12.dp), tint = muted)
                            NexioText(formatCount(illust.bookmarkCount), color = muted, fontSize = 11.sp, lineHeight = 14.sp, maxLines = 1)
                        }
                    }
                }
            }
            if (!selectionMode && rankBadge) {
                val inset = if (narrowRank) 3.dp else if (dense) 4.dp else 8.dp
                RankBadge(illust.rank, Modifier.align(Alignment.TopStart).padding(inset), compact = dense)
            } else if (!selectionMode && showRank && illust.rank > 0 && !dense) {
                NexioText(
                    "#${illust.rank}",
                    modifier = Modifier.align(Alignment.TopStart).padding(8.dp)
                        .background(Color.Black.copy(alpha = 0.45f), ContinuousCapsule).padding(horizontal = 8.dp, vertical = 4.dp),
                    fontSize = 11.sp,
                    color = Color.White,
                )
            }
            if (favorites != null && !selectionMode) {
                WorkHeart(
                    illust,
                    favorites,
                    Modifier.align(Alignment.TopEnd).size(heartSize),
                    overImage = true,
                    dense = dense,
                )
            }

            if (selectionMode) {
                IllustSelectedScrim(selected)
                IllustSelectionCheck(
                    selected = selected,
                    modifier = Modifier.align(Alignment.TopStart).padding(8.dp),
                    size = if (dense) 22.dp else 24.dp,
                    iconSize = if (dense) 13.dp else 14.dp,
                )
            }
        }
    }
}

/** 推荐标签卡片：缩略图当底，标签名压在上面；长按收藏/取消收藏。 */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun TagTile(
    tag: String,
    thumbUrl: String,
    bookmarkCount: Int,
    modifier: Modifier = Modifier,
    /** 传 null 时用父容器给的高度，便于做纵向不对称排布。 */
    aspectRatio: Float? = 1.1f,
    /** 已收藏时右上角显示一颗实心星。 */
    favorite: Boolean = false,
    onClick: () -> Unit = {},
    onLongClick: (() -> Unit)? = null,
) {
    // 封面偶发被限流/超时拉空：失败后延迟重拉两次；用 ImageRequest 触发重试而不重建节点，单个作用域内完成计时。
    var retry by remember(tag, thumbUrl) { mutableIntStateOf(0) }
    var failed by remember(tag, thumbUrl) { mutableStateOf(false) }
    val context = LocalContext.current
    LaunchedEffect(tag, thumbUrl, failed, retry) {
        if (failed && retry < 2) {
            delay(900)
            failed = false
            retry += 1
        }
    }
    Card(
        modifier = modifier.combinedClickable(
            onClick = onClick,
            onLongClick = onLongClick,
        ),
        cornerRadius = 16.dp,
        insideMargin = PaddingValues(0.dp),
    ) {
        Box(
            modifier = if (aspectRatio != null) {
                Modifier.fillMaxWidth().aspectRatio(aspectRatio)
            } else {
                Modifier.fillMaxSize()
            },
        ) {
            // 渐变底一直垫在图片下面：加载中、加载失败都能看到颜色与标签名，不会是一块空白
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(
                        Brush.linearGradient(
                            listOf(
                                NexioTheme.colorScheme.primary.copy(alpha = 0.85f),
                                NexioTheme.colorScheme.primary.copy(alpha = 0.45f),
                            ),
                        ),
                    ),
            )
            if (thumbUrl.isNotEmpty()) {
                AsyncImage(
                    model = remember(thumbUrl, retry, context) {
                        coil.request.ImageRequest.Builder(context)
                            .data(thumbUrl)
                            // 重试计数必须体现在请求上，否则 Coil 认为 request 没变不会重发；不参与内存缓存 key。
                            .setParameter("retry", retry, memoryCacheKey = null)
                            .build()
                    },
                    contentDescription = tag,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                    onState = { state ->
                        if (state is AsyncImagePainter.State.Error) failed = true
                    },
                )
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .matchParentSize()
                    .background(
                        Brush.verticalGradient(
                            listOf(Color.Transparent, Color.Black.copy(alpha = 0.6f)),
                        ),
                    ),
            )
            if (favorite) {
                Icon(
                    imageVector = PexiovIcons.HeartFilled,
                    contentDescription = "已收藏",
                    tint = Color.White,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp)
                        .size(14.dp),
                )
            }
            Column(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(horizontal = 8.dp, vertical = 6.dp),
            ) {
                NexioText(
                    text = tag,
                    fontSize = 10.sp,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (bookmarkCount > 0) {
                    NexioText(
                        text = "${formatCount(bookmarkCount)} 收藏",
                        fontSize = 9.sp,
                        color = Color.White.copy(alpha = 0.85f),
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

/** 1.2万 / 12.3K / 1.2M 这类紧凑数字，按当前界面语言选择单位。 */
fun formatCount(value: Int): String = when {
    I18n.locale.language == "en" -> when {
        value >= 1_000_000 -> compactDecimal(value, 1_000_000) + "M"
        value >= 1_000 -> compactDecimal(value, 1_000) + "K"
        else -> value.toString()
    }
    value >= 10000 -> compactDecimal(value, 10000) + "万"
    value >= 1000 -> compactDecimal(value, 1000) + "k"
    else -> value.toString()
}

/**
 * 四舍五入保留一位小数并输出 "x.y"。
 * 列表卡片每次组合都会调用，用整数运算代替 String.format，避免滚动时反复创建 Formatter 与浮点格式化。
 */
private fun compactDecimal(value: Int, unit: Int): String {
    val tenths = (value * 10L + unit / 2) / unit
    return "${tenths / 10}.${tenths % 10}"
}
