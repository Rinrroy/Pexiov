package com.nexio.pixiv.ui.components

import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridState
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import coil.ImageLoader
import coil.compose.AsyncImage
import coil.compose.AsyncImagePainter
import coil.imageLoader
import coil.request.CachePolicy
import coil.request.ImageRequest
import coil.request.SuccessResult
import coil.transition.CrossfadeTransition
import coil.transition.Transition
import com.haooz.nexioui.card.Card
import com.haooz.nexioui.card.CardDefaults
import com.haooz.nexioui.icon.NexioIcons
import com.haooz.nexioui.icon.basic.Check
import com.haooz.nexioui.icon.extended.Favorites
import com.haooz.nexioui.icon.extended.FavoritesFill
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.softglass.shape.continuousSurface
import com.nexio.pixiv.R
import com.nexio.pixiv.data.AppSettings
import com.nexio.pixiv.data.I18n
import com.nexio.pixiv.data.I18n.t
import com.nexio.pixiv.data.Illust
import com.nexio.pixiv.ui.morph.hiddenWhileMorphSource
import com.nexio.pixiv.ui.morph.morphSourceBounds
import com.nexio.pixiv.ui.morph.rememberMorphSourceBounds
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 瀑布流卡片按作品宽高比为封面占位。封面由 Coil 加载，下方信息栏的底色渐变到封面主色。
 */
@Composable
fun IllustTile(
    illust: Illust,
    modifier: Modifier = Modifier,
    /** 传了才显示左上角收藏按钮（详情页已有星标，列表页要能就地收藏）。 */
    favorites: com.nexio.pixiv.data.FavoritesStore? = null,
    showRank: Boolean = true,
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
    val bandHeight = (if (dense) 42.dp else 54.dp) * scale

    val context = LocalContext.current
    val imageLoader = context.imageLoader
    val master = AppSettings.masterImage
    val url = remember(illust.thumbUrl, master) { if (master) illust.masterUrl else illust.coverUrl }
    // 在图片实际加载完成时再按当前滚动状态决定是否淡入：滑动中完成省去逐帧混合，滑入后已停稳的慢网卡片仍保留柔和淡入。
    val transitionFactory = remember(gridState) {
        val crossfade = CrossfadeTransition.Factory()
        Transition.Factory { target, result ->
            if (Snapshot.withoutReadObservation { gridState?.isScrollInProgress == true }) {
                Transition.Factory.NONE.create(target, result)
            } else {
                crossfade.create(target, result)
            }
        }
    }
    val request = remember(context, url, transitionFactory) {
        ImageRequest.Builder(context)
            .data(url)
            .transitionFactory(transitionFactory)
            .build()
    }

    // 等封面加载成功再取色，避免两个请求同时下载同一张图。换图或离屏时取消旧任务。
    var infoColor by remember(url) { mutableStateOf(TileColors.peek(url)) }
    val colorScope = key(url) { rememberCoroutineScope() }
    val isDark = NexioTheme.colorScheme.surface.luminance() < 0.5f
    val placeholderColor = if (isDark) Color(0xFF2B2B30) else Color(0xFFE7E7EC)
    val bandPlaceholder = if (isDark) Color(0xFF3F3F46) else Color(0xFF6B7280)
    val accent = NexioTheme.colorScheme.primary
    // 一镜到底源挂在整张卡片上（封面 + 信息栏一起形变）
    val morphBounds = rememberMorphSourceBounds(20f)
    // 内层图片和色带可以独立重绘。等两者完成再预热，避免慢网下把占位帧一直当作转场快照。
    val coverReady = remember(url) { CompletableDeferred<Unit>() }
    val starredForMorph = if (!selectionMode) favorites?.contains(illust.id) == true else false
    val morphContentKey = remember(url, infoColor, starredForMorph, selectionMode, selected, isDark) {
        listOf(url, infoColor, starredForMorph, selectionMode, selected, isDark)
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
                AsyncImage(
                    model = request,
                    contentDescription = illust.title,
                    contentScale = ContentScale.Crop,
                    filterQuality = FilterQuality.Medium,
                    onError = { coverReady.complete(Unit) },
                    onSuccess = { state ->
                        if (infoColor != null) {
                            coverReady.complete(Unit)
                        } else {
                            colorScope.launch {
                                // 快速滑过的卡片离屏时由 colorScope 取消，停稳后只给留下的封面取色。
                                if (gridState != null && gridState.isScrollInProgress) {
                                    snapshotFlow { gridState.isScrollInProgress }.first { !it }
                                }
                                val color = TileColors.load(imageLoader, url, state.result)
                                animate(0f, 1f, animationSpec = tween(280)) { fraction, _ ->
                                    infoColor = lerp(bandPlaceholder, color, fraction)
                                }
                                coverReady.complete(Unit)
                            }
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(targetRatio),
                )
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(bandHeight)
                        .drawBehind { drawRect(infoColor ?: bandPlaceholder) }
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

            // 左上角收藏：就地加星，不用进详情页。没有按压高亮，点一下只切状态。
            // 多选编辑态让位给勾选圈（否则点星标会误触收藏），不渲染收藏钮。
            favorites?.takeIf { !selectionMode }?.let { store ->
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
                        .bookmarkGesture(store, illust),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = if (starred) NexioIcons.FavoritesFill else NexioIcons.Favorites,
                        contentDescription = t(
                            when {
                                retry -> R.string.sync_retry_hint
                                syncing -> R.string.syncing
                                starred -> R.string.remove_favorite
                                else -> R.string.add_favorite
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

            // 多页作品角标（漫画 6P / 12P）：画在卡片最上层，加载中也显示
            illust.pageLabel?.let { label ->
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(top = 8.dp, end = 8.dp)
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

            // 多选编辑态：选中压暗 + 主色描边 + 左上角勾选圈（与收藏星标同位，进编辑态即替换）
            if (selectionMode) {
                IllustSelectedScrim(selected = selected)
                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(8.dp)
                        .size(if (dense) 22.dp else 24.dp)
                        .clip(CircleShape)
                        .background(if (selected) accent else Color.Black.copy(alpha = 0.34f))
                        .then(if (selected) Modifier else Modifier.border(1.5.dp, Color.White.copy(alpha = 0.9f), CircleShape)),
                    contentAlignment = Alignment.Center,
                ) {
                    if (selected) {
                        Icon(
                            imageVector = NexioIcons.Basic.Check,
                            contentDescription = t(R.string.selected),
                            tint = NexioTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(if (dense) 13.dp else 14.dp),
                        )
                    }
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
                    imageVector = NexioIcons.FavoritesFill,
                    contentDescription = t(R.string.bookmarked),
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
                        text = t(R.string.bookmark_count, formatCount(bookmarkCount)),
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
        value >= 1_000_000 -> compactDecimal(value, 1_000_000) + t(R.string.million_unit)
        value >= 1_000 -> compactDecimal(value, 1_000) + t(R.string.thousand_unit)
        else -> value.toString()
    }
    value >= 10000 -> compactDecimal(value, 10000) + t(R.string.count_ten_thousand)
    value >= 1000 -> compactDecimal(value, 1000) + t(R.string.thousand_unit)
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

/** 信息栏主色按 URL 缓存。软件位图直接交给 Palette 缩小采样，硬件位图优先从磁盘缓存解码小图。 */
private object TileColors {
    private val cache = android.util.LruCache<String, Color>(512)
    private val dispatcher = Dispatchers.Default.limitedParallelism(2)

    fun peek(url: String): Color? = cache.get(url)

    suspend fun load(imageLoader: ImageLoader, url: String, cover: SuccessResult): Color {
        cache.get(url)?.let { return it }
        val color = try {
            withContext(dispatcher) {
                val bitmap = (cover.drawable as? BitmapDrawable)?.bitmap
                if (bitmap != null && bitmap.config != Bitmap.Config.HARDWARE) {
                    return@withContext dominantCardColor(bitmap)
                }
                val sample = cover.diskCacheKey?.let { diskKey ->
                    val request = ImageRequest.Builder(cover.request.context)
                        .data(url)
                        .diskCacheKey(diskKey)
                        .size(32)
                        .allowHardware(false)
                        .memoryCachePolicy(CachePolicy.DISABLED)
                        .networkCachePolicy(CachePolicy.DISABLED)
                        .build()
                    (imageLoader.execute(request) as? SuccessResult)?.drawable?.toBitmap()
                }
                if (sample != null) return@withContext dominantCardColor(sample)

                // 封面不允许落盘或缓存已淘汰时，只读回本次显示的位图，不再下载。
                val copy = bitmap?.copy(Bitmap.Config.ARGB_8888, false) ?: return@withContext null
                try {
                    dominantCardColor(copy)
                } finally {
                    copy.recycle()
                }
            }
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (_: Exception) {
            null
        }
        if (color != null) cache.put(url, color)
        return color ?: Color(0xFF454C58)
    }
}
