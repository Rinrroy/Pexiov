package com.nexio.pixiv.ui.screens

import android.content.ActivityNotFoundException
import android.content.Intent
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.haooz.nexioui.button.FlatTextButton
import com.haooz.nexioui.card.Card
import com.haooz.nexioui.card.CardDefaults
import com.haooz.nexioui.icon.NexioIcons
import com.haooz.nexioui.icon.extended.ChevronBackward
import com.haooz.nexioui.icon.extended.ChevronForward
import com.haooz.nexioui.progressiveblurtopbar.ProgressiveBlurTopBar
import com.haooz.nexioui.scrolledge.scrollEdge
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.nexioui.topbarmaterial.TopBarMaterialState
import com.haooz.nexioui.topbarmaterial.rememberTopBarMaterialState
import com.haooz.softglass.backdrop.GlassBackdrop
import com.haooz.softglass.shape.ContinuousCapsule
import com.haooz.softglass.shape.continuousClip
import com.haooz.softglass.shape.continuousSurface
import com.nexio.pixiv.R
import com.nexio.pixiv.data.ArticleContent
import com.nexio.pixiv.data.ArticleHtml
import com.nexio.pixiv.data.ArticleNode
import com.nexio.pixiv.data.I18n.t
import com.nexio.pixiv.data.MangaTags
import com.nexio.pixiv.data.PixivisionItem
import com.nexio.pixiv.ui.PexiovIcons
import com.nexio.pixiv.ui.components.DetailPageBackdrop
import com.nexio.pixiv.ui.components.EmptyState
import com.nexio.pixiv.ui.components.LoadingNote
import com.nexio.pixiv.ui.components.WorkArt
import com.nexio.pixiv.ui.components.WorkCover
import com.nexio.pixiv.ui.components.coverBand
import com.nexio.pixiv.ui.components.documentTopBarBlurHeight
import com.nexio.pixiv.ui.components.stateItem
import com.nexio.pixiv.ui.morph.hiddenWhileMorphSource
import com.nexio.pixiv.ui.morph.morphSourceBounds
import com.nexio.pixiv.ui.morph.rememberMorphSourceBounds
import kotlin.math.sqrt
import kotlinx.coroutines.launch

/**
 * 特辑正文：抓原文 HTML，转成原生节点渲染（标题 / 段落 / 引用 / 图片 / 链接）。
 *
 * 不套 WebView：没有站点导航、公告弹层，也不会闪；站点改版只影响排版语义，
 * 文字与图片照样能取到。实在解析不出内容时，退回浏览器打开原文。
 *
 * 页面壳与作品详情页一致：封面全宽顶到状态栏，顶栏叠在封面上，滚过封面后
 * 顶部出现渐变模糊并切换为玻璃材质按钮；「本文标签」里漫画相关的标签会高亮并标出「漫画特辑」。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PixivisionDetailScreen(
    item: PixivisionItem,
    onBack: () -> Unit,
    onOpenIllust: (Long) -> Unit,
    modifier: Modifier = Modifier,
    /** 作品卡片点击：额外带上已加载的封面信息与真实宽高，供详情页复用封面并提前加载主图。 */
    onOpenWork: ((Long, ArticleNode.Work, Int, Int) -> Unit)? = null,
    onOpenLink: (String) -> Unit = {},
    onOpenTag: (String) -> Unit = {},
) {
    val url = item.url.ifBlank { "https://www.pixivision.net/zh/a/${item.id}" }
    val context = LocalContext.current
    var content by remember(item.id) { mutableStateOf<ArticleContent?>(null) }
    var loading by remember(item.id) { mutableStateOf(true) }
    val listState = remember { LazyListState() }
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current

    LaunchedEffect(url) {
        content = ArticleHtml.fetch(url)
        loading = false
    }

    val nodes = content?.nodes.orEmpty()
    val tags = content?.tags.orEmpty()
    val title = content?.title?.ifBlank { item.title } ?: item.title
    val hasCover = item.coverUrl.isNotBlank()
    // 头图已经展示封面内容时，正文里的同款 eyecatch 图不再重复渲染。
    val contentNodes = remember(nodes, hasCover, item.coverUrl, item.id) {
        if (!hasCover) {
            nodes
        } else {
            nodes.filterNot { node ->
                node is ArticleNode.Image && isCoverImage(node.url, item.coverUrl, item.id)
            }
        }
    }
    // 正文开头的导语段落作为「说明」提到标题之后，其余节点继续按原文顺序渲染。
    // 无头图时正文仍保留 eyecatch 图，提取说明时跳过它，避免导语段落被挡在图片之后。
    val leadingImage = if (!hasCover && contentNodes.firstOrNull() is ArticleNode.Image) 1 else 0
    val descriptionNodes = remember(contentNodes, hasCover) {
        contentNodes.drop(leadingImage).takeWhile { it is ArticleNode.Text }
    }
    val bodyNodes = remember(contentNodes, descriptionNodes, hasCover) {
        if (hasCover) {
            contentNodes.drop(descriptionNodes.size)
        } else {
            contentNodes.take(leadingImage) + contentNodes.drop(leadingImage + descriptionNodes.size)
        }
    }
    val mangaFeature = remember(item.category, tags) {
        MangaTags.isManga(item.category) || MangaTags.anyManga(tags)
    }

    fun share() {
        try {
            val send = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, "$title\n$url")
            }
            context.startActivity(Intent.createChooser(send, t(R.string.share_feature)))
        } catch (_: ActivityNotFoundException) {
        }
    }

    val statusBarTop = WindowInsets.systemBars.asPaddingValues().calculateTopPadding()
    val toolbarEdge = with(density) { (statusBarTop + 46.dp).roundToPx() }
    val pastCover by remember(listState, toolbarEdge, hasCover) {
        derivedStateOf {
            if (!hasCover) return@derivedStateOf true
            val first = listState.layoutInfo.visibleItemsInfo.firstOrNull()
            first != null && (first.index != 0 || first.offset + first.size <= toolbarEdge)
        }
    }
    ArtworkSystemBars(lightStatusIcons = (hasCover && !pastCover) || NexioTheme.isDark)
    val material = rememberTopBarMaterialState(pastCover)

    val window = LocalWindowInfo.current.containerSize
    val maxCoverHeight = with(density) {
        window.height.toDp() * if (window.width > window.height) 0.9f else 0.78f
    }

    DetailPageBackdrop(
        modifier = modifier,
        recordKey = listOf(content, loading, item.id, item.category),
        overlayTopBar = false,
        headerBlur = { scrollBehavior, backdrop ->
            ProgressiveBlurTopBar(
                backdrop = backdrop,
                height = documentTopBarBlurHeight(),
                tintIntensity = 0.12f,
                sampleTrack = {
                    scrollBehavior.edge.scrolledPx + scrollBehavior.edge.overScrollPx
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
                    .graphicsLayer { alpha = material.alpha() },
            ) {}
        },
        content = { scrollBehavior, _ ->
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .scrollEdge(listState, scrollBehavior),
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = if (hasCover) 0.dp else statusBarTop + 58.dp,
                    bottom = SubPageBottomPadding,
                ),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (hasCover) {
                    item(key = "cover") {
                        PixivisionCover(
                            url = item.coverUrl,
                            title = item.title,
                            maxHeight = maxCoverHeight,
                            modifier = Modifier.bleedArtwork(16.dp),
                        )
                    }
                }
                item(key = "title") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = if (hasCover) 4.dp else 0.dp)
                            .heightIn(min = 44.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        NexioText(
                            text = title,
                            style = NexioTheme.textStyles.title3,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f),
                        )
                        if (mangaFeature) {
                            NexioText(
                                text = t(R.string.manga_feature),
                                style = NexioTheme.textStyles.footnote2,
                                color = NexioTheme.colorScheme.primary,
                                maxLines = 1,
                                modifier = Modifier
                                    .clip(ContinuousCapsule)
                                    .background(NexioTheme.colorScheme.tertiaryContainer)
                                    .padding(horizontal = 10.dp, vertical = 5.dp),
                            )
                        }
                    }
                }
                if (descriptionNodes.isNotEmpty()) {
                    item(key = "description") {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            descriptionNodes.forEach { node ->
                                NexioText(
                                    text = (node as ArticleNode.Text).text,
                                    style = NexioTheme.textStyles.body2,
                                    color = NexioTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
                if (tags.isNotEmpty()) {
                    item(key = "tags") {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            tags.forEach { tag ->
                                val manga = MangaTags.isManga(tag)
                                val pill = when {
                                    manga -> NexioTheme.colorScheme.primary.copy(
                                        alpha = if (NexioTheme.isDark) 0.24f else 0.14f,
                                    )
                                    NexioTheme.isDark -> Color.White.copy(alpha = 0.10f)
                                    else -> Color.Black.copy(alpha = 0.06f)
                                }
                                NexioText(
                                    text = "#$tag",
                                    style = NexioTheme.textStyles.footnote1,
                                    color = if (manga) {
                                        NexioTheme.colorScheme.primary
                                    } else {
                                        NexioTheme.colorScheme.onSurface
                                    },
                                    maxLines = 1,
                                    modifier = Modifier
                                        .clip(ContinuousCapsule)
                                        .background(pill)
                                        .clickable(role = Role.Button) { onOpenTag(tag) }
                                        .padding(horizontal = 11.dp, vertical = 6.dp),
                                )
                            }
                        }
                    }
                }
                if (nodes.isEmpty()) {
                    stateItem(listState) {
                        if (loading) LoadingNote() else EmptyState(t(R.string.local_ui_0064)) {
                            FlatTextButton(text = t(R.string.open_in_browser), onClick = {
                                com.nexio.pixiv.data.ExternalOpen.open(context, url)
                            })
                        }
                    }
                }
                itemsIndexed(bodyNodes, key = { index, node -> "$index-${nodeKey(node)}" }) { _, node ->
                    when (node) {
                        is ArticleNode.Heading -> NexioText(
                            text = node.text,
                            style = if (node.level <= 2) {
                                NexioTheme.textStyles.headline2
                            } else {
                                NexioTheme.textStyles.body1
                            },
                            modifier = Modifier.padding(top = 8.dp),
                        )

                        is ArticleNode.Text -> NexioText(
                            text = node.text,
                            style = NexioTheme.textStyles.body2,
                            color = NexioTheme.colorScheme.onSurfaceVariant,
                        )

                        is ArticleNode.Quote -> Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .continuousClip(14.dp)
                                .background(NexioTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f))
                                .padding(14.dp),
                        ) {
                            NexioText(
                                text = node.text,
                                style = NexioTheme.textStyles.footnote1,
                                color = NexioTheme.colorScheme.onSurfaceVariant,
                            )
                        }

                        is ArticleNode.Bullet -> Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            NexioText(
                                text = "·",
                                style = NexioTheme.textStyles.body2,
                                color = NexioTheme.colorScheme.onSurfaceVariant,
                            )
                            NexioText(
                                text = node.text,
                                style = NexioTheme.textStyles.body2,
                                color = NexioTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(1f),
                            )
                        }

                        is ArticleNode.Image -> PixivisionArticleImage(node.url)

                        is ArticleNode.Work -> PixivisionWorkCard(
                            work = node,
                            onOpenIllust = onOpenIllust,
                            onOpenWork = onOpenWork,
                            onOpenLink = onOpenLink,
                        )

                        is ArticleNode.Link -> {
                            val isIllust = com.nexio.pixiv.data.PixivLink.parse(node.url)
                            val morphBounds = rememberMorphSourceBounds(12f)
                            val morphIllustId = (isIllust as? com.nexio.pixiv.data.PixivLink.Artwork)?.id ?: 0L
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .hiddenWhileMorphSource(morphIllustId)
                                    .morphSourceBounds(morphBounds)
                                    .continuousClip(14.dp)
                                    .background(NexioTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f))
                                    .clickable {
                                        if (isIllust is com.nexio.pixiv.data.PixivLink.Artwork) {
                                            morphBounds.register(isIllust.id)
                                            onOpenIllust(isIllust.id)
                                        } else {
                                            onOpenLink(node.url)
                                        }
                                    }
                                    .padding(horizontal = 12.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                NexioText(
                                    text = node.text,
                                    style = NexioTheme.textStyles.footnote1,
                                    color = NexioTheme.colorScheme.primary,
                                    modifier = Modifier.weight(1f),
                                    maxLines = 3,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Icon(
                                    imageVector = NexioIcons.ChevronForward,
                                    contentDescription = null,
                                    tint = NexioTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                        }
                    }
                }
                if (nodes.isNotEmpty()) {
                    item(key = "source") {
                        Box(modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
                            NexioText(
                                text = "原文：pixivision",
                                style = NexioTheme.textStyles.footnote2,
                                color = NexioTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.clickable {
                                    com.nexio.pixiv.data.ExternalOpen.open(context.applicationContext, url)
                                },
                            )
                        }
                    }
                }
            }
        },
        overlay = { _, backdrop ->
            PixivisionTopBar(
                title = title,
                pastCover = pastCover,
                material = material,
                backdrop = backdrop,
                onBack = onBack,
                onShare = ::share,
                onReturnToTop = { scope.launch { listState.animateToTopSmooth(density) } },
            )
        },
    )
}

/** 正文作品卡片：对齐首页瀑布流卡片，封面下缘延展 coverBand 信息带，标题白字写在带内，作者「by xxx」在卡片外右下。 */
@Composable
private fun PixivisionWorkCard(
    work: ArticleNode.Work,
    onOpenIllust: (Long) -> Unit,
    onOpenWork: ((Long, ArticleNode.Work, Int, Int) -> Unit)?,
    onOpenLink: (String) -> Unit,
) {
    val artwork = com.nexio.pixiv.data.PixivLink.parse(work.artworkUrl) as? com.nexio.pixiv.data.PixivLink.Artwork
    val artworkId = artwork?.id ?: 0L
    val morphBounds = rememberMorphSourceBounds(20f)
    val art = remember(work.imageUrl) { WorkArt(work.imageUrl) }
    var imageSize by remember(work.imageUrl) { mutableStateOf(IntSize.Zero) }
    val targetRatio = if (imageSize.width > 0 && imageSize.height > 0) {
        (imageSize.width.toFloat() / imageSize.height.toFloat()).coerceIn(0.2f, 5f)
    } else {
        0.75f
    }
    val title = work.title.ifBlank { if (artworkId > 0) "PID $artworkId" else "作品" }
    val placeholderColor = NexioTheme.colorScheme.surfaceContainer
    // 卡片底部留 10dp，与列表项间距叠加。
    Column(modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp)) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .hiddenWhileMorphSource(artworkId)
                .morphSourceBounds(morphBounds)
                .continuousSurface(placeholderColor, CardDefaults.CornerRadius),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .combinedClickable(
                        interactionSource = null,
                        indication = null,
                        onClick = {
                            if (artwork != null) {
                                morphBounds.register(artwork.id)
                                if (onOpenWork != null) {
                                    onOpenWork(artwork.id, work, imageSize.width, imageSize.height)
                                } else {
                                    onOpenIllust(artwork.id)
                                }
                            } else {
                                work.artworkUrl?.let(onOpenLink)
                            }
                        },
                    ),
            ) {
                WorkCover(
                    art = art,
                    title = title,
                    modifier = Modifier.fillMaxWidth().aspectRatio(targetRatio),
                    onSize = { width, height ->
                        if (width > 0 && height > 0) imageSize = IntSize(width, height)
                    },
                )
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 56.dp)
                        .coverBand(art)
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterVertically),
                ) {
                    NexioText(
                        text = title,
                        fontSize = 15.sp,
                        lineHeight = 19.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        if (work.author.isNotBlank()) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 6.dp, start = 4.dp, end = 4.dp),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                NexioText(
                    text = "by ${work.author}",
                    style = NexioTheme.textStyles.footnote1,
                    color = NexioTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = if (work.authorUrl != null) {
                        Modifier
                            .clip(ContinuousCapsule)
                            .clickable {
                                onOpenLink(work.authorUrl)
                            }
                            .padding(horizontal = 2.dp, vertical = 2.dp)
                    } else {
                        Modifier
                    },
                )
            }
        }
    }
}

/** 正文普通插图卡片：沿用首页卡片的 NexioUI Card（20dp 连续圆角 + 表面色卡片底）与内层 10dp 留白、14dp 圆角图。 */
@Composable
private fun PixivisionArticleImage(url: String) {
    Card(
        // 卡片底部留 10dp，与列表项间距叠加。
        modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp),
        insideMargin = PaddingValues(0.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
        ) {
            AsyncImage(
                model = url,
                contentDescription = null,
                // 按图片自身比例铺满整行，太高就封顶，不裁画面
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 540.dp)
                    .continuousClip(14.dp),
            )
        }
    }
}

/** 正文首图（eyecatch）与进入页面的头图展示同一张封面时只保留头图。 */
private fun isCoverImage(url: String, coverUrl: String, articleId: Long): Boolean =
    url == coverUrl ||
        url.contains("/a/$articleId/ogimage") ||
        (url.contains("embed.pixiv.net/pixivision") && url.contains("ogimage"))

/** 全宽特辑封面：顶到状态栏，和详情页主图一样不留左右边距与圆角。 */
@Composable
private fun PixivisionCover(
    url: String,
    title: String,
    maxHeight: Dp,
    modifier: Modifier = Modifier,
) {
    BoxWithConstraints(modifier = modifier.fillMaxWidth().background(Color.Black)) {
        val frameHeight = (maxWidth / (16f / 10f)).coerceAtMost(maxHeight)
        AsyncImage(
            model = url,
            contentDescription = title,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxWidth().height(frameHeight),
        )
    }
}

/** 沉浸式顶栏：封面上用透明白色圆钮，滚过封面后顶部出现渐变模糊并换成玻璃材质按钮。 */
@Composable
private fun PixivisionTopBar(
    title: String,
    pastCover: Boolean,
    material: TopBarMaterialState,
    backdrop: GlassBackdrop,
    onBack: () -> Unit,
    onShare: () -> Unit,
    onReturnToTop: () -> Unit,
) {
    val solid = material.alpha()
    Row(
        Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
            .padding(start = 16.dp, end = 16.dp, bottom = (16f - 12f * solid).dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ImmersiveTopBarAction(
            icon = NexioIcons.ChevronBackward,
            description = t(R.string.back),
            onClick = onBack,
            backdrop = backdrop,
            solid = solid,
            iconSize = 25.dp,
            iconOffset = DpOffset(x = (-2).dp, y = 0.dp),
            performHapticFeedback = false,
        )
        Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
            Crossfade(
                targetState = pastCover,
                animationSpec = tween(durationMillis = 240),
                label = "pixivisionTopBarContent",
            ) { solidState ->
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    if (solidState) {
                        Row(
                            Modifier
                                .heightIn(min = 42.dp)
                                .clip(ContinuousCapsule)
                                .clickable(
                                    interactionSource = null,
                                    indication = null,
                                    role = Role.Button,
                                    onClickLabel = t(R.string.back_top),
                                    onClick = onReturnToTop,
                                ),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            NexioText(
                                text = title,
                                modifier = Modifier.weight(1f, fill = false),
                                fontSize = 17.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
        ImmersiveTopBarAction(
            icon = PexiovIcons.Share,
            description = t(R.string.share_feature),
            onClick = onShare,
            backdrop = backdrop,
            solid = solid,
            iconSize = 24.dp,
        )
    }
}

/** 与详情页一致的连续回顶：长文滑很远时也不分段停顿。 */
private suspend fun LazyListState.animateToTopSmooth(density: Density) {
    if (firstVisibleItemIndex == 0 && firstVisibleItemScrollOffset <= 0) return
    val maxSpeed = with(density) { 5200.dp.toPx() }
    val acceleration = with(density) { 26000.dp.toPx() }
    val deceleration = with(density) { 32000.dp.toPx() }
    val minSpeed = with(density) { 140.dp.toPx() }
    scroll {
        var speed = 0f
        var last = withFrameNanos { it }
        while (true) {
            val now = withFrameNanos { it }
            val dt = ((now - last) / 1_000_000_000f).coerceIn(0f, 0.032f)
            last = now
            val topItem = layoutInfo.visibleItemsInfo.firstOrNull { it.index == 0 }
            val remaining = topItem?.let { (-it.offset).coerceAtLeast(0).toFloat() }
            if (remaining != null && remaining <= 0.5f) break
            if (remaining != null) {
                val braking = sqrt(2f * deceleration * remaining)
                val desired = minOf(maxSpeed, maxOf(minSpeed, braking))
                speed = if (speed > desired) {
                    (speed - deceleration * dt).coerceAtLeast(desired)
                } else {
                    (speed + acceleration * dt).coerceAtMost(desired)
                }
            } else {
                speed = (speed + acceleration * dt).coerceAtMost(maxSpeed)
            }
            if (dt <= 0f) continue
            val consumed = scrollBy(-speed * dt)
            if (consumed >= -0.01f) break
        }
    }
}

private fun nodeKey(node: ArticleNode): String = when (node) {
    is ArticleNode.Heading -> "h-${node.level}-${node.text.take(12)}"
    is ArticleNode.Text -> "t-${node.text.take(12)}"
    is ArticleNode.Quote -> "q-${node.text.take(12)}"
    is ArticleNode.Bullet -> "b-${node.text.take(12)}"
    is ArticleNode.Image -> "i-${node.url.takeLast(24)}"
    is ArticleNode.Work -> "w-${node.imageUrl.takeLast(24)}"
    is ArticleNode.Link -> "l-${node.url}"
}
