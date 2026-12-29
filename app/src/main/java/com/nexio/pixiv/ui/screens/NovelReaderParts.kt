package com.nexio.pixiv.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.absolutePadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import coil.compose.AsyncImage
import com.haooz.nexioui.iconbutton.IconButton
import com.haooz.nexioui.slider.SliderColors
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.softglass.backdrop.GlassBackdrop
import com.haooz.softglass.shape.ContinuousCapsule
import com.haooz.softglass.shape.ContinuousRoundedRectangle
import com.haooz.softglass.shape.continuousBorder
import com.haooz.softglass.shape.continuousClip
import com.nexio.pixiv.R
import com.nexio.pixiv.data.I18n.t
import com.nexio.pixiv.data.Novel
import com.nexio.pixiv.data.ReaderPageAnimation
import com.nexio.pixiv.ui.PexiovIcons
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlinx.coroutines.launch

/** 底部工具圆钮：NexioUI 玻璃 IconButton + 小字标签。 */
@Composable
internal fun ReaderToolGlass(
    icon: ImageVector,
    label: String,
    active: Boolean,
    backdrop: GlassBackdrop,
    compact: Boolean = false,
    onClick: () -> Unit,
) {
    val tint = if (active) NexioTheme.colorScheme.primary else Color.Unspecified
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        IconButton(
            onClick = onClick,
            backdrop = backdrop,
            icon = icon,
            contentDescription = label,
            performHapticFeedback = false,
            iconSize = 20.dp,
            iconTint = tint,
            buttonHeight = if (compact) 40.dp else 42.dp,
        )
        // 横屏（compact）：只留图标，省掉 10sp 文字那一行高度（底部 chrome 要压到 64dp 内）
        if (!compact) {
            NexioText(
                text = label,
                fontSize = 10.sp,
                color = if (active) NexioTheme.colorScheme.primary else NexioTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
        }
    }
}

internal fun readerSliderColors(palette: ReaderPalette): SliderColors = SliderColors(
    activeTrack = palette.ink.copy(alpha = 0.72f),
    inactiveTrack = palette.ink.copy(alpha = 0.16f),
    thumb = palette.ink,
    activeTick = palette.ink,
    inactiveTick = palette.ink.copy(alpha = 0.35f),
    thumbShadow = Color(0x33000000),
)

@Composable
internal fun NovelImageViewerOverlay(
    request: NovelViewerRequest,
    backdrop: GlassBackdrop,
    imageBounds: Map<String, Rect>,
    onDismiss: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val pages = request.pages
    val startIndex = request.startIndex.coerceIn(0, (pages.size - 1).coerceAtLeast(0))
    val pagerState = rememberPagerState(initialPage = startIndex, pageCount = { pages.size.coerceAtLeast(1) })
    val progress = remember { Animatable(0f) }
    var closing by remember { mutableStateOf(false) }
    var currentIndex by remember { mutableIntStateOf(startIndex) }
    var exitAnchor by remember { mutableStateOf(request.anchor) }
    LaunchedEffect(Unit) {
        progress.animateTo(1f, spring(dampingRatio = 0.86f, stiffness = 420f, visibilityThreshold = 0.001f))
    }
    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.currentPage }.collect { currentIndex = it }
    }
    fun close() {
        if (closing) return
        closing = true
        exitAnchor = pages.getOrNull(currentIndex)?.let { imageBounds[it.imageId] } ?: request.anchor
        scope.launch {
            progress.animateTo(0f, tween(220))
            onDismiss()
        }
    }
    BackHandler(enabled = !closing) { close() }
    val p = progress.value.coerceIn(0f, 1f)
    val activeAnchor = (if (closing) exitAnchor else request.anchor)
        ?.takeIf { it.width > 1f && it.height > 1f && it.left.isFinite() && it.top.isFinite() }
    BoxWithConstraints(modifier = Modifier.fillMaxSize().zIndex(10f)) {
        val screenW = constraints.maxWidth.toFloat().coerceAtLeast(1f)
        val screenH = constraints.maxHeight.toFloat().coerceAtLeast(1f)
        val targetScaleX = if (activeAnchor != null) lerpFloat(activeAnchor.width / screenW, 1f, p) else 1f
        val targetScaleY = if (activeAnchor != null) lerpFloat(activeAnchor.height / screenH, 1f, p) else 1f
        val targetTransX = if (activeAnchor != null) (activeAnchor.center.x - screenW / 2f) * (1f - p) else 0f
        val targetTransY = if (activeAnchor != null) (activeAnchor.center.y - screenH / 2f) * (1f - p) else 0f
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.96f * p)))
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = targetScaleX
                    scaleY = targetScaleY
                    translationX = targetTransX
                    translationY = targetTransY
                    transformOrigin = TransformOrigin.Center
                    clip = activeAnchor != null && p < 0.999f
                    shape = ContinuousRoundedRectangle((10f * (1f - p)).coerceAtLeast(0f).dp)
                    alpha = if (activeAnchor != null) 1f else p
                },
        ) {
            HorizontalPager(
                state = pagerState,
                modifier = Modifier.fillMaxSize(),
                userScrollEnabled = p > 0.995f && !closing,
            ) { index ->
                val page = pages.getOrNull(index) ?: return@HorizontalPager
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(page.imageId) { detectTapGestures { close() } },
                    contentAlignment = Alignment.Center,
                ) {
                    // 先用正文里已经缓存的小图顶住，再叠加载原图（大图加载不黑屏）。
                    AsyncImage(
                        model = page.displayUrl,
                        contentDescription = t(R.string.illustration_image),
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize(),
                    )
                    if (page.originalUrl.isNotBlank() && page.originalUrl != page.displayUrl) {
                        AsyncImage(
                            model = page.originalUrl,
                            contentDescription = null,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }
            }
        }
        Row(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 10.dp, vertical = 6.dp)
                .graphicsLayer { alpha = p },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(
                onClick = { close() },
                backdrop = backdrop,
                icon = PexiovIcons.Close,
                contentDescription = t(R.string.close),
                performHapticFeedback = false,
                iconSize = 22.dp,
                buttonHeight = 40.dp,
            )
            Spacer(Modifier.weight(1f))
            NexioText(
                text = "${currentIndex + 1} / ${pages.size.coerceAtLeast(1)}",
                fontSize = 13.sp,
                color = Color.White,
                modifier = Modifier
                    .clip(ContinuousCapsule)
                    .background(Color.Black.copy(alpha = 0.45f))
                    .padding(horizontal = 12.dp, vertical = 4.dp),
            )
        }
    }
}

private fun lerpFloat(start: Float, stop: Float, fraction: Float): Float =
    start + (stop - start) * fraction.coerceIn(0f, 1f)

@Composable
internal fun ReaderPageBody(
    page: ReaderPage,
    bodyStyle: TextStyle,
    pairedBodyStyle: TextStyle,
    sourceStyle: TextStyle,
    chapterStyle: TextStyle,
    sourceChapterStyle: TextStyle,
    headingStyle: TextStyle,
    palette: ReaderPalette,
    paragraphSpacing: androidx.compose.ui.unit.Dp,
    pageIndex: Int = 0,
    pagerState: PagerState? = null,
    pageAnimation: ReaderPageAnimation = ReaderPageAnimation.SLIDE,
    waveDirection: () -> Float = { 1f },
    fullPageWidthPx: Float = 0f,
    isRtl: Boolean = false,
    highlightQuery: String = "",
    highlightColor: Color = Color.Unspecified,
    imageBounds: MutableMap<String, Rect>? = null,
    onOpenImage: ((String) -> Unit)? = null,
    onImageLoaded: () -> Unit = {},
    seriesEnd: (@Composable () -> Unit)? = null,
) {
    val sliceHeights = remember(page) {
        page.slices.map { slice ->
            when (slice) {
                is ReaderSlice.Heading -> slice.heightPx
                is ReaderSlice.Chapter -> slice.heightPx
                is ReaderSlice.Paragraph -> slice.heightPx
                is ReaderSlice.Notice -> slice.heightPx
                is ReaderSlice.Image -> slice.heightPx
                is ReaderSlice.SeriesEnd -> slice.heightPx
            }
        }
    }
    val sliceFractions = remember(sliceHeights) {
        val total = sliceHeights.sum().coerceAtLeast(1)
        var acc = 0
        sliceHeights.map { h ->
            val frac = acc.toFloat() / total
            acc += h
            frac
        }
    }
    val density = LocalDensity.current
    Column {
        page.slices.forEachIndexed { position, slice ->
            if (position > 0) {
                val previous = page.slices.getOrNull(position - 1)
                val gap = when {
                    slice.isPairedAfter(previous) -> BilingualPairGap
                    slice is ReaderSlice.Paragraph && slice.gapBeforePx >= 0 ->
                        with(density) { slice.gapBeforePx.toDp() }
                    else -> paragraphSpacing
                }
                Spacer(Modifier.height(gap))
            }
            val waveModifier = if (pageAnimation == ReaderPageAnimation.PARAGRAPH_WAVE && pagerState != null) {
                val yFraction = sliceFractions.getOrElse(position) { 0f }
                Modifier.graphicsLayer {
                    val pageOffset = (pageIndex - pagerState.currentPage) - pagerState.currentPageOffsetFraction
                    translationX = computeParagraphWaveExtraOffsetPx(
                        pageOffset = pageOffset,
                        sliceFraction = yFraction,
                        pageWidthPx = fullPageWidthPx,
                        waveDirection = waveDirection(),
                        isRtl = isRtl,
                    )
                }
            } else {
                Modifier
            }
            Box(waveModifier) {
                when (slice) {
                    is ReaderSlice.Heading -> Column(modifier = Modifier.padding(bottom = 4.dp)) {
                        slice.originalTitle?.let { original ->
                            NexioText(
                                text = original,
                                style = sourceChapterStyle,
                                modifier = Modifier
                                    .padding(bottom = 8.dp)
                                    .readerOriginalRule(palette.subtle),
                            )
                        }
                        NexioText(text = slice.title, style = headingStyle, color = palette.ink)
                        NexioText(
                            text = slice.author,
                            style = NexioTheme.textStyles.footnote1,
                            color = palette.subtle,
                            modifier = Modifier.padding(top = 6.dp),
                        )
                    }
                    is ReaderSlice.Chapter -> {
                        val style = when {
                            slice.original -> sourceChapterStyle
                            slice.paired -> chapterStyle
                            else -> chapterStyle
                        }
                        val inset = when {
                            slice.original -> Modifier.readerOriginalRule(palette.subtle).padding(top = 8.dp, bottom = 4.dp)
                            slice.paired -> Modifier.absolutePadding(left = OriginalRuleInset).padding(top = 8.dp, bottom = 4.dp)
                            else -> Modifier.padding(top = 8.dp, bottom = 4.dp)
                        }
                        if (highlightQuery.isNotBlank() && highlightColor != Color.Unspecified) {
                            val highlighted = remember(slice.title, highlightQuery, highlightColor) {
                                applyReaderHighlight(AnnotatedString(slice.title), highlightQuery, highlightColor)
                            }
                            BasicText(text = highlighted, style = style, modifier = inset)
                        } else {
                            NexioText(
                                text = slice.title,
                                style = style,
                                color = if (slice.original) palette.subtle else palette.ink,
                                modifier = inset,
                            )
                        }
                    }
                    is ReaderSlice.Paragraph -> {
                        val style = when {
                            slice.original -> sourceStyle
                            slice.paired -> pairedBodyStyle
                            else -> bodyStyle
                        }
                        val inset = when {
                            slice.original -> Modifier.readerOriginalRule(palette.subtle)
                            slice.paired -> Modifier.absolutePadding(left = OriginalRuleInset)
                            else -> Modifier
                        }
                        CompositionLocalProvider(
                            LocalReaderInk provides if (slice.original) palette.subtle else palette.ink,
                        ) {
                            if (slice.lines.isNotEmpty()) {
                                Column(modifier = inset.fillMaxWidth()) {
                                    slice.lines.forEach { line ->
                                        BasicText(
                                            text = line.text,
                                            inlineContent = slice.inline,
                                            style = if (line.letterSpacingSp > 0f) {
                                                style.copy(letterSpacing = line.letterSpacingSp.sp)
                                            } else {
                                                style
                                            },
                                            modifier = Modifier.fillMaxWidth(),
                                        )
                                    }
                                }
                            } else {
                                JustifiedReaderText(
                                    text = slice.text,
                                    inlineContent = slice.inline,
                                    style = style,
                                    modifier = inset.fillMaxWidth(),
                                    justifyLastLine = slice.chunkStart + slice.text.length < slice.totalChars,
                                )
                            }
                        }
                    }
                    is ReaderSlice.Notice -> NexioText(
                        text = slice.text,
                        style = NexioTheme.textStyles.footnote1,
                        color = palette.subtle,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                    )
                    is ReaderSlice.Image -> {
                        val heightDp = with(LocalDensity.current) { slice.heightPx.toDp() }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(heightDp)
                                .padding(vertical = 4.dp)
                                .continuousClip(10.dp)
                                .clickable { onOpenImage?.invoke(slice.imageId) }
                                .onGloballyPositioned {
                                    imageBounds?.put(slice.imageId, it.boundsInRoot())
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            AsyncImage(
                                model = slice.url,
                                contentDescription = t(R.string.illustration_image),
                                contentScale = ContentScale.Fit,
                                onSuccess = { onImageLoaded() },
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                    }
                    is ReaderSlice.SeriesEnd -> seriesEnd?.invoke()
                }
            }
        }
    }
}

@Composable
internal fun SeriesEndCard(
    seriesTitle: String,
    next: SeriesNextInfo?,
    isLatest: Boolean,
    fallbackCoverUrl: String,
    fallbackAuthor: String,
    palette: ReaderPalette,
    onOpenEpisode: (Novel) -> Unit,
    onOpenSeries: () -> Unit,
) {
    val accent = NexioTheme.colorScheme.primary
    val cardShape = ContinuousRoundedRectangle(20.dp)
    val coverShape = ContinuousRoundedRectangle(12.dp)
    val surface = if (palette.dark) Color.White.copy(alpha = 0.06f) else palette.ink.copy(alpha = 0.04f)
    val borderColor = palette.ink.copy(alpha = if (palette.dark) 0.12f else 0.08f)

    Column(
        modifier = Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(Modifier.weight(1f).height(0.8.dp).background(palette.subtle.copy(alpha = 0.25f)))
            NexioText(text = "◆", fontSize = 10.sp, color = palette.subtle.copy(alpha = 0.45f))
            Box(Modifier.weight(1f).height(0.8.dp).background(palette.subtle.copy(alpha = 0.25f)))
        }

        if (next != null) {
            val episode = next.novel
            val coverUrl = episode.coverUrl.ifBlank { fallbackCoverUrl }
            val author = episode.userName.ifBlank { fallbackAuthor }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(cardShape)
                    .background(surface)
                    .continuousBorder(0.8.dp, borderColor, cardShape)
                    .clickable { onOpenEpisode(episode) },
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(14.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .width(68.dp)
                            .height(94.dp)
                            .clip(coverShape)
                            .background(palette.ink.copy(alpha = 0.06f))
                            .continuousBorder(0.6.dp, borderColor, coverShape),
                    ) {
                        if (coverUrl.isNotBlank()) {
                            AsyncImage(
                                model = coverUrl,
                                contentDescription = episode.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                    }
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .clip(ContinuousCapsule)
                                    .background(accent.copy(alpha = 0.14f))
                                    .padding(horizontal = 8.dp, vertical = 2.dp),
                            ) {
                                NexioText(
                                    text = t(R.string.next_chapter),
                                    fontSize = 11.sp,
                                    color = accent,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                )
                            }
                            next.order?.let { order ->
                                NexioText(
                                    text = t(R.string.episode_number, order),
                                    fontSize = 11.sp,
                                    color = palette.subtle,
                                    maxLines = 1,
                                )
                            }
                        }
                        NexioText(
                            text = episode.title.ifBlank { "#${episode.id}" },
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            color = palette.ink,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (seriesTitle.isNotBlank()) {
                            NexioText(
                                text = seriesTitle,
                                fontSize = 12.sp,
                                color = palette.subtle,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            NexioText(
                                text = author,
                                fontSize = 12.sp,
                                color = palette.subtle,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            NexioText(
                                text = t(R.string.continue_reading) + " ›",
                                fontSize = 12.sp,
                                color = accent,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
        } else if (isLatest) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(cardShape)
                    .background(surface)
                    .continuousBorder(0.8.dp, borderColor, cardShape)
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .clip(ContinuousCapsule)
                            .background(accent.copy(alpha = 0.14f))
                            .padding(horizontal = 8.dp, vertical = 2.dp),
                    ) {
                        NexioText(
                            text = t(R.string.latest_chapter_this_series),
                            fontSize = 11.sp,
                            color = accent,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                        )
                    }
                }
                if (seriesTitle.isNotBlank()) {
                    NexioText(
                        text = seriesTitle,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = palette.ink,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                NexioText(
                    text = fallbackAuthor,
                    fontSize = 12.sp,
                    color = palette.subtle,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.height(10.dp))
        }

        Box(
            modifier = Modifier
                .clip(ContinuousCapsule)
                .clickable { onOpenSeries() }
                .padding(horizontal = 14.dp, vertical = 6.dp),
        ) {
            NexioText(text = t(R.string.view_all_series), fontSize = 12.sp, color = palette.subtle)
        }
    }
}

// ── 翻页手势 / 动画的纯计算函数（可 JVM 单测） ─────────────────

internal enum class PagedTapZone {
    PREV,
    CENTER,
    NEXT,
}

internal fun resolvePagedTapZone(x: Float, width: Float, isRtl: Boolean): PagedTapZone {
    if (width <= 0f) return PagedTapZone.CENTER
    val fraction = x / width
    return when {
        fraction < 1f / 3f -> if (isRtl) PagedTapZone.NEXT else PagedTapZone.PREV
        fraction > 2f / 3f -> if (isRtl) PagedTapZone.PREV else PagedTapZone.NEXT
        else -> PagedTapZone.CENTER
    }
}

/**
 * 连续点击左右边缘时累积目标页：动画途中再次点击会以「上一次的目标页」为基准，
 * 而不是回到当前还在滑动中的页面，连点 3 下就翻 3 页。
 */
internal fun computeNextPagedTarget(
    currentPage: Int,
    targetPage: Int,
    pendingTargetPage: Int?,
    isScrollInProgress: Boolean,
    pageCount: Int,
    delta: Int,
): Int? {
    if (pageCount <= 1 || delta == 0) return null
    val lastIndex = pageCount - 1
    val basePage = when {
        pendingTargetPage != null -> pendingTargetPage.coerceIn(0, lastIndex)
        isScrollInProgress -> targetPage.coerceIn(0, lastIndex)
        else -> currentPage.coerceIn(0, lastIndex)
    }
    val nextPage = (basePage + delta).coerceIn(0, lastIndex)
    return if (nextPage == basePage) null else nextPage
}

/**
 * 「段落接续」翻页动画里，位于页面纵向 [sliceFraction] 的切片在翻页时的额外水平位移。
 * 从拖动第一像素就响应（无死区），上半部分领先、下半部分跟随，相邻页在每个高度仍保持一页宽。
 */
internal fun computeParagraphWaveExtraOffsetPx(
    pageOffset: Float,
    sliceFraction: Float,
    pageWidthPx: Float,
    waveDirection: Float,
    isRtl: Boolean,
    amplitude: Float = 0.26f,
): Float {
    if (pageWidthPx <= 0f || pageOffset == 0f || abs(pageOffset) >= 1f) return 0f
    val y = sliceFraction.coerceIn(0f, 1f)
    val dir = waveDirection.coerceIn(-1f, 1f)
    if (abs(dir) < 0.001f) return 0f
    val u = if (pageOffset < 0f) -pageOffset else 1f - pageOffset
    val rtlSign = if (isRtl) -1f else 1f
    val wave = sin(u * PI).toFloat()
    return -dir * amplitude * (0.5f - y) * wave * pageWidthPx * rtlSign
}

/** 「覆盖」翻页动画里，底层页上阴影的起始 x 坐标（紧贴上层页滑走后的边缘）。 */
internal fun computeCoverShadowStartX(
    pageOffset: Float,
    pageWidthPx: Float,
    shadowWidthPx: Float,
    isRtl: Boolean,
): Float {
    val edgeX = if (isRtl) (1f - pageOffset) * pageWidthPx else pageOffset * pageWidthPx
    return if (isRtl) edgeX - shadowWidthPx else edgeX
}


private const val InlineContentTag = "androidx.compose.foundation.text.inlineContent"

/**
 * 正文排版：逐行做两端对齐。
 *
 * 非末行按测量出的行宽补字距，让左侧贴页面左边距、右侧贴页面右边距；
 * 段落最后一行（[justifyLastLine] = false）保持自然左对齐，不强拉字距。
 */
@Composable
internal fun JustifiedReaderText(
    text: AnnotatedString,
    style: TextStyle,
    modifier: Modifier = Modifier,
    inlineContent: Map<String, InlineTextContent> = emptyMap(),
    justifyLastLine: Boolean = false,
) {
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    BoxWithConstraints(modifier = modifier) {
        val widthPx = with(density) { maxWidth.toPx().roundToInt().coerceAtLeast(1) }
        val layout = remember(text, style, widthPx, inlineContent) {
            measurer.measure(
                text = text,
                style = style,
                placeholders = inlinePlaceholders(text, inlineContent),
                constraints = Constraints(maxWidth = widthPx),
            )
        }
        Column(modifier = Modifier.fillMaxWidth()) {
            for (line in 0 until layout.lineCount) {
                val start = layout.getLineStart(line)
                val end = layout.getLineEnd(line, visibleEnd = true).coerceAtLeast(start)
                val lineText = text.subSequence(start, end)
                val isLastLine = line == layout.lineCount - 1
                val justify = !isLastLine || justifyLastLine
                val lineStyle = if (justify && lineText.text.length > 1) {
                    val lineWidth = layout.getLineRight(line) - layout.getLineLeft(line)
                    val extraPx = widthPx - lineWidth - 0.5f
                    if (extraPx > 0.5f) {
                        style.copy(letterSpacing = with(density) { (extraPx / lineText.text.length).toSp() })
                    } else {
                        style
                    }
                } else {
                    style
                }
                BasicText(
                    text = lineText,
                    inlineContent = inlineContent,
                    style = lineStyle,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

private fun inlinePlaceholders(
    text: AnnotatedString,
    inlineContent: Map<String, InlineTextContent>,
): List<AnnotatedString.Range<Placeholder>> {
    if (inlineContent.isEmpty()) return emptyList()
    val annotations = text.getStringAnnotations(InlineContentTag, 0, text.length)
    if (annotations.isEmpty()) return emptyList()
    return annotations.mapNotNull { annotation ->
        inlineContent[annotation.item]?.let { content ->
            AnnotatedString.Range(content.placeholder, annotation.start, annotation.end)
        }
    }
}
