package com.nexio.pixiv.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.compose.AsyncImagePainter
import coil.imageLoader
import com.haooz.nexioui.card.Card
import com.haooz.nexioui.card.CardDefaults
import com.haooz.nexioui.icon.NexioIcons
import com.haooz.nexioui.icon.basic.Check
import com.haooz.nexioui.icon.extended.Favorites
import com.haooz.nexioui.icon.extended.FavoritesFill
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
import com.nexio.pixiv.data.AppSettings
import com.nexio.pixiv.data.Illust
import com.nexio.pixiv.ui.morph.hiddenWhileMorphSource
import com.nexio.pixiv.ui.morph.morphSourceBounds
import com.nexio.pixiv.ui.morph.rememberMorphSourceBounds
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * 网格卡片：照搬 MGAide「近期上新」卡片的倒影玻璃口径，并按瀑布流改成「完整封面 + 下方倒影带」：
 *
 * · 封面按作品自身比例完整铺满上方，不裁切；
 * · 封面 2/3 高度处起柔化淡入倒影（封面镜像 + mesh 扭曲 + 模糊），接缝处不硬切；
 * · 信息区底色 = 封面主色压暗 48%，倒影淡出后露出底色衬托文字；
 * · 文字（标题 / 名次 / 作者 / 收藏数）全部编排在倒影带内，不压在封面图上。
 *
 * 加载渐进（像戴眼镜一样从模糊到清晰）：
 * 1. 占位：直接按作品自身比例占位，加载完成前为灰卡 + 脉冲；
 * 2. 预览：64px 极小图先回来 → 淡入一层模糊色块，信息带底色渐染成主色；
 * 3. 完整：512px 封面 + 倒影 + 主色全部就绪后，整卡淡入清晰样式。
 */
@Composable
fun IllustTile(
    illust: Illust,
    modifier: Modifier = Modifier,
    /** 传了才显示左上角收藏按钮（详情页已有星标，列表页要能就地收藏）。 */
    favorites: com.nexio.pixiv.data.FavoritesStore? = null,
    showRank: Boolean = true,
    /** 传了才让一镜到底从封面图片起手（详情页相关推荐用），否则从整张卡片起手。 */
    morphFromImage: Boolean = false,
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
    val bandHeight = (if (dense) 42.dp else 54.dp) * scale

    val context = LocalContext.current
    // 全局单例由 PexiovApplication 提供（带 Referer），直接取即可
    val imageLoader = context.imageLoader
    // 缩略图用等比版：thumbUrl 常是方形裁切图，会切掉画面
    val master = AppSettings.masterImage
    val url = remember(illust.thumbUrl, master) { if (master) illust.masterUrl else illust.coverUrl }

    val cachedArtwork = remember(url) { CardCache.peek(url) }
    var artwork by remember(url) { mutableStateOf(cachedArtwork) }
    var preview by remember(url) {
        mutableStateOf(if (cachedArtwork != null) null else CardCache.peekPreview(url))
    }
    // 尺寸直接按作品比例固定（不做占位比例 → 真实比例的变形动画）
    val ratio = targetRatio
    if (cachedArtwork == null) {
        LaunchedEffect(url) {
            artwork = CardCache.load(context, imageLoader, url) { p -> preview = p }
        }
    }

    val previewFade = if (cachedArtwork != null) null else animateFloatAsState(
        targetValue = if (preview != null || artwork != null) 1f else 0f,
        animationSpec = tween(durationMillis = 300),
        label = "tilePreviewFade",
    )
    // 完整就绪（图片 + 主色 + 倒影 + 模糊都在）才整体淡入；
    // 淡入结束后撤掉底下那层预览图，少画一层（外观不变）
    val fade = if (cachedArtwork != null) null else animateFloatAsState(
        targetValue = if (artwork != null) 1f else 0f,
        animationSpec = tween(durationMillis = 260),
        finishedListener = { alpha -> if (alpha >= 1f && preview != null) preview = null },
        label = "tileFade",
    )
    val isDark = NexioTheme.colorScheme.surface.luminance() < 0.5f
    val placeholderColor = if (isDark) Color(0xFF2B2B30) else Color(0xFFE7E7EC)
    // 卡片底色：占位灰 → 预览主色 → 完整主色，平滑过渡。
    // 不做 by 解包：颜色只在 drawBehind 阶段读 .value，渐变期间不触发卡片重组。
    val cardColor = if (cachedArtwork != null) null else animateColorAsState(
        targetValue = artwork?.infoColor ?: preview?.infoColor ?: placeholderColor,
        animationSpec = tween(durationMillis = 360),
        label = "tileCardColor",
    )
    val waiting = artwork == null && preview == null
    // Card 自身只给静态占位色，动画底色由下方独立绘制节点盖在上面（同色不透明，观感一致）
    val cardColors = CardDefaults.defaultColors(color = placeholderColor, contentColor = Color.White)
    // 一镜到底源：默认整张卡片；morphFromImage 时源挂在封面图片上（只从图片起手）
    val morphBounds = rememberMorphSourceBounds(if (morphFromImage) 14f else 20f)
    val imageMorphModifier = if (morphFromImage) {
        Modifier.hiddenWhileMorphSource(illust.id).morphSourceBounds(morphBounds)
    } else {
        Modifier
    }
    val cardMorphModifier = if (morphFromImage) {
        Modifier
    } else {
        Modifier.hiddenWhileMorphSource(illust.id).morphSourceBounds(morphBounds)
    }

    // 长按批量选择：仅在设置开启时生效；选中后单击改为勾选/取消，不再进详情。
    val bulk = LocalBulkSelection.current
    val selecting = bulk?.hasSelection == true
    val selected = bulk?.isSelected(illust.id) == true
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    // 选择态淡入 / 勾选弹一下：跟 NexioUI folmeSpring 同一套弹簧口径
    val selectModeAlpha by animateFloatAsState(
        targetValue = if (selecting) 1f else 0f,
        animationSpec = tween(durationMillis = 180),
        label = "tileSelectMode",
    )
    val selectedPop by animateFloatAsState(
        targetValue = if (selected) 1f else 0f,
        animationSpec = com.haooz.nexioui.anim.folmeSpring(damping = 0.7f, response = 0.3f),
        label = "tileSelectedPop",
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
        insideMargin = PaddingValues(0.dp),
        colors = cardColors,
    ) {
        Box(modifier = Modifier.fillMaxWidth().clipToBounds()) {
            // 动画底色：独立节点 + 绘制期读值，颜色渐变只失效这一层的绘制，不牵连内容重绘
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .drawBehind { drawRect(color = cardColor?.value ?: cachedArtwork?.infoColor ?: placeholderColor) },
            )
            // 尺寸占位：封面按作品比例 + 底部信息栏
            Column {
                Spacer(modifier = Modifier.fillMaxWidth().aspectRatio(ratio))
                Spacer(modifier = Modifier.fillMaxWidth().height(bandHeight))
            }
            // 1) 占位脉冲（预览还没回来时；脉冲动画只在等待期间存在，加载完即停，省电）
            if (waiting) {
                TilePulseOverlay(
                    isDark = isDark,
                    pulse = rememberTilePulse(),
                    modifier = Modifier.matchParentSize(),
                )
            }
            // 2) 清晰小图预览：完整封面还在解码时先铺出不模糊的低分辨率图
            preview?.let { p ->
                Image(
                    bitmap = p.bitmap.asImageBitmap(),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(ratio)
                        .then(imageMorphModifier)
                        .graphicsLayer { alpha = previewFade?.value ?: 1f },
                )
            }
            // 3) 完整卡片：清晰完整封面 + 封面主色信息栏（降饱和）。
            artwork?.let { card ->
                Column(
                    modifier = Modifier
                        .matchParentSize()
                        .then(if (fade == null) Modifier else Modifier.graphicsLayer { alpha = fade.value }),
                ) {
                    Image(
                        bitmap = card.bitmap.asImageBitmap(),
                        contentDescription = illust.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxWidth().aspectRatio(ratio).then(imageMorphModifier),
                    )
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(bandHeight)
                            .background(card.infoColor)
                            .padding(
                                start = if (dense) 8.dp else 12.dp,
                                end = if (dense) 8.dp else 12.dp,
                                top = if (dense) 2.dp else 4.dp,
                                bottom = if (dense) 0.dp else 8.dp,
                            ),
                        verticalArrangement = if (dense) Arrangement.Top else Arrangement.Center,
                    ) {
                        NexioText(
                            text = illust.title,
                            style = if (dense) NexioTheme.textStyles.footnote1 else NexioTheme.textStyles.body2,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            lineHeight = if (dense) 15.sp else TextUnit.Unspecified,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            if (showRank && illust.rank > 0) {
                                NexioText(
                                    text = "#${illust.rank}",
                                    style = NexioTheme.textStyles.footnote2,
                                    color = Color.White.copy(alpha = 0.72f),
                                    lineHeight = if (dense) 13.sp else TextUnit.Unspecified,
                                    maxLines = 1,
                                )
                            }
                            if (!dense) {
                                NexioText(
                                    text = illust.userName,
                                    style = NexioTheme.textStyles.footnote2,
                                    color = Color.White.copy(alpha = 0.72f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false),
                                )
                            }
                            if (illust.bookmarkCount > 0) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                                ) {
                                    Icon(
                                        imageVector = NexioIcons.Favorites,
                                        contentDescription = null,
                                        tint = Color.White.copy(alpha = 0.72f),
                                        modifier = Modifier.size(if (dense) 10.dp else 12.dp),
                                    )
                                    NexioText(
                                        text = formatCount(illust.bookmarkCount),
                                        style = NexioTheme.textStyles.footnote2,
                                        color = Color.White.copy(alpha = 0.72f),
                                        lineHeight = if (dense) 13.sp else TextUnit.Unspecified,
                                        maxLines = 1,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 左上角收藏：就地加星，不用进详情页。没有按压高亮，点一下只切状态。
            favorites?.let { store ->
                val starred = store.contains(illust.id)
                val retry = store.needsRetry(illust.id)
                val syncing = store.syncing(illust.id)
                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(8.dp)
                        .size(if (dense) 26.dp else 30.dp)
                        .clip(androidx.compose.foundation.shape.CircleShape)
                        .background(Color.Black.copy(alpha = if (starred) 0.55f else 0.34f))
                        .then(if (selecting) Modifier else Modifier.bookmarkGesture(store, illust)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = if (starred) NexioIcons.FavoritesFill else NexioIcons.Favorites,
                        contentDescription = com.nexio.pixiv.data.I18n.t(
                            when {
                                retry -> "同步未确认，长按爱心可重试"
                                syncing -> "同步中…"
                                starred -> "取消星标"
                                else -> "加星标"
                            },
                        ),
                        tint = if (starred) Color.White else Color.White.copy(alpha = 0.9f),
                        modifier = Modifier.size(if (dense) 14.dp else 16.dp),
                    )
                    if (retry || syncing) {
                        Box(
                            Modifier.align(Alignment.TopEnd).padding(3.dp).size(7.dp)
                                .background(if (retry) Color(0xFFFFB64A) else Color.White, androidx.compose.foundation.shape.CircleShape),
                        )
                    }
                }
            }

            // 多页作品角标（漫画 6P \/ 12P）：画在卡片最上层，加载中也显示
            illust.pageLabel?.let { label ->
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        // 批量选择时右上角让给对勾，页数角标往下挪一格
                        .padding(top = if (selecting) (if (dense) 38.dp else 44.dp) else 8.dp, end = 8.dp)
                        .clip(RoundedCornerShape(50))
                        .background(Color.Black.copy(alpha = 0.42f))
                        .padding(horizontal = 7.dp, vertical = 2.dp),
                ) {
                    NexioText(
                        text = label,
                        style = NexioTheme.textStyles.footnote2,
                        color = Color.White,
                        lineHeight = 13.sp,
                        maxLines = 1,
                    )
                }
            }

            // 批量选择态：选中时盖一层淡遮罩 + 右上角主色对勾；未选中的卡片也轻压暗提示可点
            if (selectModeAlpha > 0.001f) {
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .graphicsLayer { alpha = selectModeAlpha * (if (selected) 0.3f else 0.1f) }
                        .background(Color.Black),
                )
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(8.dp)
                        .size(if (dense) 24.dp else 28.dp)
                        .graphicsLayer {
                            alpha = selectModeAlpha
                            val pop = 0.72f + 0.28f * selectedPop
                            scaleX = pop
                            scaleY = pop
                        }
                        .clip(androidx.compose.foundation.shape.CircleShape)
                        .background(
                            if (selected) NexioTheme.colorScheme.primary else Color.Black.copy(alpha = 0.38f),
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = NexioIcons.Basic.Check,
                        contentDescription = com.nexio.pixiv.data.I18n.t("已选中"),
                        tint = NexioTheme.colorScheme.onPrimary,
                        modifier = Modifier
                            .size(if (dense) 13.dp else 15.dp)
                            .graphicsLayer { alpha = selectedPop },
                    )
                }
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
    // 封面偶发被限流/超时拉空：失败后换个 key 再拉两次，别让格子留白。
    var retry by remember(tag, thumbUrl) { mutableIntStateOf(0) }
    val scope = rememberCoroutineScope()
    Card(
        modifier = modifier.combinedClickable(
            onClick = onClick,
            onLongClick = onLongClick,
        ),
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
                key(retry) {
                    AsyncImage(
                        model = thumbUrl,
                        contentDescription = tag,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                        onState = { state ->
                            if (state is AsyncImagePainter.State.Error && retry < 2) {
                                scope.launch {
                                    delay(900)
                                    retry += 1
                                }
                            }
                        },
                    )
                }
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
                    imageVector = NexioIcons.FavoritesFill,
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

/** 1.2万 这类紧凑数字。 */
fun formatCount(value: Int): String = when {
    value >= 10000 -> "%.1f万".format(value / 10000f)
    value >= 1000 -> "%.1fk".format(value / 1000f)
    else -> value.toString()
}
