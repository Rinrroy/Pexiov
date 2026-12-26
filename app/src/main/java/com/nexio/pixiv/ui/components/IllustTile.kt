package com.nexio.pixiv.ui.components

import androidx.compose.animation.animateColorAsState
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.compose.AsyncImagePainter
import androidx.core.graphics.drawable.toBitmap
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
import com.nexio.pixiv.data.I18n
import com.nexio.pixiv.data.Illust
import com.nexio.pixiv.ui.morph.hiddenWhileMorphSource
import com.nexio.pixiv.ui.morph.morphSourceBounds
import com.nexio.pixiv.ui.morph.rememberMorphSourceBounds
import kotlinx.coroutines.delay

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
    /** 多选编辑态：点击切换选中而不进入详情，左上角换成勾选圈，不显示收藏星标。 */
    selectionMode: Boolean = false,
    /** 多选编辑态下本卡是否已选中（画压暗 + 主色描边）。 */
    selected: Boolean = false,
    /** 长按回调（收藏页长按进入编辑态）。 */
    onLongClick: (() -> Unit)? = null,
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
    // 全局单例由 PexiovApplication 提供（带 Referer），直接取即可；图片交给 Coil AsyncImage 管线
    // （硬件位图 + 统一内存/磁盘缓存），不再自走 CardCache 64px 预览 → 512px 软位图两段流程，
    // 避免列表/详情相关推荐卡在 64px 模糊预览上、或因共享图层双录而花屏。
    val imageLoader = context.imageLoader
    val master = AppSettings.masterImage
    val url = remember(illust.thumbUrl, master) { if (master) illust.masterUrl else illust.coverUrl }

    // 信息栏主色：从同一封面取一次（96px 后台解码），按 URL 缓存；信息栏始终显示，底色平滑过渡。
    var infoColor by remember(url) { mutableStateOf(TileColors.peek(url)) }
    LaunchedEffect(url) {
        if (infoColor == null) infoColor = TileColors.load(context, imageLoader, url)
    }
    val ratio = targetRatio
    val isDark = NexioTheme.colorScheme.surface.luminance() < 0.5f
    val placeholderColor = if (isDark) Color(0xFF2B2B30) else Color(0xFFE7E7EC)
    val bandColor = animateColorAsState(
        targetValue = infoColor ?: if (isDark) Color(0xFF3F3F46) else Color(0xFF6B7280),
        animationSpec = tween(durationMillis = 280),
        label = "tileBandColor",
    )
    val accent = NexioTheme.colorScheme.primary
    // 一镜到底源只挂一个稳定节点：图片槽外层 Box 或整张卡片，不再同时挂在预览图和正式图两层上。
    // 一镜到底源挂在整张卡片上（封面 + 信息栏一起形变）
    val morphBounds = rememberMorphSourceBounds(20f)
    val cardMorphModifier = Modifier.hiddenWhileMorphSource(illust.id).morphSourceBounds(morphBounds)
    Card(
        onClick = {
            if (!selectionMode) morphBounds.register(illust.id)
            onClick()
        },
        onLongPress = onLongClick,
        modifier = modifier.fillMaxWidth().then(cardMorphModifier),
        insideMargin = PaddingValues(0.dp),
        colors = CardDefaults.defaultColors(color = placeholderColor, contentColor = Color.White),
    ) {
        Box(modifier = Modifier.fillMaxWidth().clipToBounds()) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(ratio)
                        .background(placeholderColor),
                ) {
                    AsyncImage(
                        model = url,
                        contentDescription = illust.title,
                        contentScale = ContentScale.Crop,
                        filterQuality = FilterQuality.Medium,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(bandHeight)
                        // 280ms 取色过渡在绘制阶段读值：不触发整张卡片重组，颜色与动画效果完全不变。
                        .drawBehind { drawRect(bandColor.value) }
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
                            contentDescription = com.nexio.pixiv.data.I18n.t("已选"),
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

/**
 * 卡片信息栏主色缓存：从同一 URL 解码 32px 小图取主色，按 URL 记忆，滚动回来不重算。
 * 4 列网格一屏约 16 张卡，200 条只够十几屏；放宽到 512 条（每条只占一个颜色值），
 * 长列表来回滚动时尽量命中，减少重复取色解码。
 */
private object TileColors {
    private val cache = android.util.LruCache<String, Color>(512)

    fun peek(url: String): Color? = cache.get(url)

    suspend fun load(context: android.content.Context, imageLoader: coil.ImageLoader, url: String): Color {
        cache.get(url)?.let { return it }
        val loaded = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            runCatching {
                val request = coil.request.ImageRequest.Builder(context)
                    .data(url)
                    // 取主色只需要很小的降采样图，避免为取色再完整解码一张 96px 图。
                    .size(32)
                    .allowHardware(false)
                    .build()
                val drawable = (imageLoader.execute(request) as? coil.request.SuccessResult)?.drawable
                    ?: return@runCatching null
                dominantCardColor(drawable.toBitmap())
            }.getOrNull()
        }
        val color = loaded ?: Color(0xFF454C58)
        cache.put(url, color)
        return color
    }
}
