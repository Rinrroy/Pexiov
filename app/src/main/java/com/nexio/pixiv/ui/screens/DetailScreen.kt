package com.nexio.pixiv.ui.screens

import android.content.ClipData
import android.content.Intent
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridState
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import coil.imageLoader
import coil.memory.MemoryCache
import coil.request.ImageRequest
import com.haooz.nexioui.button.ButtonDefaults
import com.haooz.nexioui.button.FlatTextButton
import com.haooz.nexioui.card.Card
import com.haooz.nexioui.navstack.LocalContentFrozen
import com.haooz.nexioui.navstack.LocalPageVisible
import com.haooz.nexioui.overlaydialog.NexioPopupHost
import com.haooz.nexioui.overlaydialog.OverlayDialog
import com.haooz.nexioui.overlaydialog.overlayDialogBackdrop
import com.haooz.nexioui.progressiveblurtopbar.ProgressiveBlurTopBar
import com.haooz.nexioui.scaffold.Scaffold
import com.haooz.nexioui.scrolledge.scrollEdge
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.nexioui.topbarmaterial.rememberTopBarMaterialState
import com.haooz.softglass.shape.ContinuousRoundedRectangle
import com.haooz.softglass.shape.continuousBorder
import com.haooz.softglass.shape.continuousClip
import com.nexio.pixiv.R
import com.nexio.pixiv.data.Analytics
import com.nexio.pixiv.data.AppSettings
import com.nexio.pixiv.data.AuthManager
import com.nexio.pixiv.data.ContentFilter
import com.nexio.pixiv.data.FavoritesStore
import com.nexio.pixiv.data.HistoryKind
import com.nexio.pixiv.data.HistoryStore
import com.nexio.pixiv.data.I18n.t
import com.nexio.pixiv.data.Illust
import com.nexio.pixiv.data.MangaTags
import com.nexio.pixiv.data.MuteStore
import com.nexio.pixiv.data.PixivRepository
import com.nexio.pixiv.data.SeriesApi
import com.nexio.pixiv.data.SeriesRef
import com.nexio.pixiv.data.SeriesStore
import com.nexio.pixiv.ui.DetailViewModel
import com.nexio.pixiv.ui.PexiovIcons
import com.nexio.pixiv.ui.components.AuthorRow
import com.nexio.pixiv.ui.components.CommentDialogs
import com.nexio.pixiv.ui.components.DetailPageBackdrop
import com.nexio.pixiv.ui.components.EmptyState
import com.nexio.pixiv.ui.components.IllustTile
import com.nexio.pixiv.ui.components.LoadFailure
import com.nexio.pixiv.ui.components.LoadingNote
import com.nexio.pixiv.ui.components.RetryNote
import com.nexio.pixiv.ui.components.ScrollablePageState
import com.nexio.pixiv.ui.components.TagFlow
import com.nexio.pixiv.ui.components.TranslatePill
import com.nexio.pixiv.ui.components.UgoiraPlayer
import com.nexio.pixiv.ui.components.documentTopBarBlurHeight
import com.nexio.pixiv.ui.components.rememberCommentComposerState
import com.nexio.pixiv.ui.components.rememberInlineComments
import com.nexio.pixiv.ui.components.rememberTranslatedText
import kotlin.math.sqrt
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** 作品在 pixiv 上的规范地址。 */
private fun Illust.worksUrl(): String = "https://www.pixiv.net/artworks/$id"

/** 分享文案：标题 + 画师 + PID + 链接（对齐 pixiv 官方客户端的口径）。 */
private fun Illust.shareText(): String = buildString {
    if (title.isNotBlank()) append(title).append('\n')
    if (userName.isNotBlank()) append(t(R.string.artist_prefix)).append(userName)
    if (userId > 0) append("（UID ").append(userId).append("）")
    if (userName.isNotBlank()) append('\n')
    append("PID：").append(id).append('\n')
    append(worksUrl())
}

/**
 * 列表里的字段常常不全（搜索接口不给页码 / 比例），进页后用详情补齐，列表已有的字段兜底。
 *
 * 图片地址：详情给的是网页缩略图，和列表图指向同一张主图时保留列表原地址 —— 模型字符串不变，
 * Coil 不会因为字符串换了而重拉一遍。
 */
internal fun mergeIllustDetail(illust: Illust, d: Illust): Illust = d.copy(
    viewCount = d.viewCount.takeIf { it > 0 } ?: illust.viewCount,
    bookmarkCount = d.bookmarkCount.takeIf { it > 0 } ?: illust.bookmarkCount,
    likeCount = d.likeCount.takeIf { it > 0 } ?: illust.likeCount,
    width = d.width.takeIf { it > 0 } ?: illust.width,
    height = d.height.takeIf { it > 0 } ?: illust.height,
    thumbUrl = when {
        illust.thumbUrl.isBlank() -> d.thumbUrl
        d.masterUrl == illust.masterUrl -> illust.thumbUrl
        d.thumbUrl.contains("_p0_") -> d.thumbUrl
        else -> illust.thumbUrl
    },
    userName = d.userName.ifBlank { illust.userName },
    userId = d.userId.takeIf { it > 0 } ?: illust.userId,
    tags = d.tags.ifEmpty { illust.tags },
    tagTranslations = d.tagTranslations.ifEmpty { illust.tagTranslations },
    title = d.title.ifBlank { illust.title },
    pageCount = maxOf(illust.pageCount, d.pageCount),
    type = d.type.takeIf { it != 0 } ?: illust.type,
    // 系列目录带来的作品可能比网页详情多出系列信息。
    seriesId = d.seriesId.takeIf { it > 0 } ?: illust.seriesId,
    seriesTitle = d.seriesTitle.ifBlank { illust.seriesTitle },
    seriesOrder = d.seriesOrder.takeIf { it > 0 } ?: illust.seriesOrder,
    seriesPrevId = d.seriesPrevId.takeIf { it > 0 } ?: illust.seriesPrevId,
    seriesNextId = d.seriesNextId.takeIf { it > 0 } ?: illust.seriesNextId,
)

private val brTagRegex = Regex("<br\\s*/?>", RegexOption.IGNORE_CASE)
private val htmlTagRegex = Regex("<[^>]+>")
private val blankLinesRegex = Regex("\n{3,}")

@Composable
private fun ArtworkSummary(detail: Illust, expanded: Boolean, onOpenTag: (String) -> Unit, onToggle: () -> Unit) {
    val intro = remember(detail.comment) { stripHtml(detail.comment) }
    val hasContent = intro.isNotBlank() || detail.tags.isNotEmpty()
    Column(Modifier.fillMaxWidth()) {
        ArtworkTitle(detail, expanded, onToggle.takeIf { hasContent })
        if (!hasContent) return@Column
        val translated = if (intro.isNotBlank()) {
            val official = remember(detail.captionTranslation) { stripHtml(detail.captionTranslation) }
            rememberTranslatedText(intro, official)
        } else {
            null
        }
        AnimatedVisibility(visible = expanded) {
            Column(Modifier.fillMaxWidth().padding(top = 6.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (translated != null) {
                    NexioText(
                        text = translated.text,
                        style = NexioTheme.textStyles.body2,
                        color = NexioTheme.colorScheme.onSurface,
                    )
                    TranslatePill(state = translated)
                }
                if (detail.tags.isNotEmpty()) {
                    TagFlow(tags = detail.tags, translations = detail.tagTranslations, onPick = onOpenTag)
                }
            }
        }
    }
}

/** 去掉简介里的 HTML 标签（`illustComment` 是富文本，直接展示会看到 `<br />`）。 */
private fun stripHtml(html: String): String =
    html.replace(brTagRegex, "\n")
        .replace(htmlTagRegex, "")
        .replace("&nbsp;", " ")
        .replace("&amp;", "&")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("&quot;", "\"")
        .replace(blankLinesRegex, "\n\n")
        .trim()

/** 作品详情。轻点原图进入纯看图，纵向滚动浏览作品信息、系列、评论和推荐。 */
@Composable
fun DetailScreen(
    illust: Illust,
    isReady: () -> Boolean,
    favorites: FavoritesStore,
    onBack: () -> Unit,
    onOpenSeries: (SeriesRef) -> Unit,
    onOpenDownloads: () -> Unit,
    modifier: Modifier = Modifier,
    onOpenDetail: (Illust) -> Unit = {},
    onOpenUser: (Long) -> Unit = {},
    onOpenTag: (String) -> Unit = {},
    /** 顶栏搜索入口：压一页搜索页在详情之上，返回时回到详情。 */
    onOpenSearch: () -> Unit = {},
    /** 打开完整评论区页（详情内嵌区块的「查看更多」）。 */
    onOpenComments: () -> Unit = {},
    /** 网页登录态缺失时压登录页。 */
    onOpenLogin: () -> Unit = {},
    /** 看图器里「切换翻译引擎」跳到 AI 设置。 */
    onOpenAi: () -> Unit = {},
    recordHistory: Boolean = true,
) {
    val viewerHost = remember { ViewerOverlayState() }
    Box(modifier = modifier.fillMaxSize()) {
        // 二级页在主屏 Scaffold 外，下载弹窗必须挂到这个全屏宿主。
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = Color.Transparent,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            popupHost = { NexioPopupHost() },
        ) {
            DetailContent(
                illust = illust,
                isReady = isReady,
                favorites = favorites,
                onBack = onBack,
                viewerHost = viewerHost,
                onOpenSeries = onOpenSeries,
                onOpenDownloads = onOpenDownloads,
                onOpenDetail = onOpenDetail,
                onOpenUser = onOpenUser,
                onOpenTag = onOpenTag,
                onOpenSearch = onOpenSearch,
                onOpenComments = onOpenComments,
                onOpenLogin = onOpenLogin,
                recordHistory = recordHistory,
            )
        }
        // 看图器压在详情页整页之上（含顶栏 / 底栏 / 弹层）；再压 AI 设置页时自然被上层盖住。
        ViewerOverlayHost(state = viewerHost, onOpenAi = onOpenAi)
    }
}

@Composable
private fun DetailContent(
    illust: Illust,
    isReady: () -> Boolean,
    favorites: FavoritesStore,
    onBack: () -> Unit,
    viewerHost: ViewerOverlayState,
    onOpenSeries: (SeriesRef) -> Unit,
    onOpenDownloads: () -> Unit,
    onOpenDetail: (Illust) -> Unit,
    onOpenUser: (Long) -> Unit,
    onOpenTag: (String) -> Unit,
    onOpenSearch: () -> Unit,
    onOpenComments: () -> Unit,
    onOpenLogin: () -> Unit,
    recordHistory: Boolean,
) {
    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboard.current
    val repository = remember { PixivRepository() }
    // 详情补齐、相关推荐、作者其他作品都在 ViewModel 里拉，页面出栈随 ViewModel 一起清掉
    val viewModel: DetailViewModel = viewModel(key = "detail-${illust.id}") { DetailViewModel(illust) }
    val contentReady = remember(illust.id) { mutableStateOf(false) }
    val currentReady = rememberUpdatedState(isReady)
    // 只观察「是否落定」这个布尔结果；转场进度逐帧变化时不会每帧唤醒协程。
    val readyState = remember { derivedStateOf { currentReady.value() } }
    // 转场/一镜到底落定前只提交初始列表数据：详情补齐与二屏列表都等动画结束，
    // 避免网络结果在动画中途改写整页状态、触发大范围重组与重新布局。
    LaunchedEffect(viewModel) {
        snapshotFlow { readyState.value }.first { it }
        // 落定那一帧还要把底栏从冻结位图切回实时玻璃、主图原图贴上来：详情补齐提交与二屏网络请求
        // 推迟两帧错开，避免全挤在同一帧里掉出一帧长帧（画面会顿一下）。
        withFrameNanos { }
        withFrameNanos { }
        viewModel.commitPendingDetail()
        contentReady.value = true
        withFrameNanos { }
        withFrameNanos { }
        viewModel.startLoadingExtras()
    }
    val detail = viewModel.detail
    // 从引文/特辑作品卡进入时，卡片封面已经加载过：详情主图就绪前直接复用，不再等详情接口回来再拉图。
    val previewCoverUrl = remember(illust.id) { illust.previewCoverUrl }
    var likeLoginPrompt by remember(illust.id) { mutableStateOf<String?>(null) }
    var titleExpanded by remember(illust.id) { mutableStateOf(AppSettings.detailDefaultExpanded) }

    if (MuteStore.hidden(detail.id, detail.userId, detail.tags)) {
        ScrollablePageState {
            EmptyState(t(R.string.this_work_muted)) {
                MuteActions(detail)
                FlatTextButton(text = t(R.string.back), onClick = onBack)
            }
        }
        return
    }
    // 埋点、历史和系列足迹都等转场/形变落定后再写，避免动画中途更新全局状态或做磁盘编码。
    DetailLifecycleEffects(detail = detail, contentReady = contentReady, recordHistory = recordHistory)
    val series = detail.seriesId.takeIf { it > 0 }?.let { SeriesRef(it, detail.seriesTitle, novel = false) }
    SeriesReadMarker(
        series = series,
        detailId = detail.id,
        contentReady = contentReady,
        recordHistory = recordHistory,
    )

    val recommendations = viewModel.recommendations
    val relatedLoading = viewModel.relatedLoading
    val relatedLoadingMore = viewModel.relatedLoadingMore
    val relatedEndReached = viewModel.relatedEndReached
    val otherWorks = viewModel.otherWorks
    // 过滤结果只在数据源/屏蔽/分级开关变化时重算，不随翻页、收藏等无关重组重复遍历。
    val related = remember(
        recommendations,
        MuteStore.version,
        AppSettings.r18Enabled,
        AppSettings.r18gEnabled,
        AppSettings.showAi,
    ) {
        ContentFilter.visible(recommendations).filterNot { it.id == detail.id }.distinctBy { it.id }
    }
    val authorWorks = remember(
        otherWorks,
        MuteStore.version,
        AppSettings.r18Enabled,
        AppSettings.r18gEnabled,
        AppSettings.showAi,
    ) {
        ContentFilter.visible(otherWorks).filterNot { it.id == detail.id }.distinctBy { it.id }
    }

    // 详情页内嵌评论区（作者的其他作品下面、相关推荐上面，同官方布局）：转场落定后再拉前 3 条
    val inlineComments = rememberInlineComments(novel = false, id = detail.id, enabled = contentReady.value)
    // 写评论 / 回复 / 贴纸 / 删除 的弹层状态（弹层在 overlay 里画）
    val commentComposer = rememberCommentComposerState()
    val context = LocalContext.current

    fun showNotice(message: String) {
        Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
    }

    val gridState = rememberLazyStaggeredGridState()
    val density = LocalDensity.current
    // 超长画幅在首屏内等比完整呈现，点图仍可放大查看原图。
    val window = LocalWindowInfo.current.containerSize
    val maxArtworkHeight = with(LocalDensity.current) {
        window.height.toDp() * if (window.width > window.height) 0.9f else 0.78f
    }
    val topInset = WindowInsets.systemBars.asPaddingValues().calculateTopPadding()
    val toolbarEdge = with(LocalDensity.current) { (topInset + 46.dp).roundToPx() }
    val pastArtwork by remember(gridState, toolbarEdge) {
        derivedStateOf {
            val first = gridState.layoutInfo.visibleItemsInfo.firstOrNull()
            first != null && (first.index != 0 || first.offset.y + first.size.height <= toolbarEdge)
        }
    }
    DetailSystemBars(lightStatusIcons = !pastArtwork || NexioTheme.isDark, viewerHost = viewerHost)
    val material = rememberTopBarMaterialState(pastArtwork)
    val pagerState = rememberPagerState(pageCount = { detail.pageCount.coerceAtLeast(1) })
    // 多页作品每页比例可能不同：图片加载成功后按该页真实比例占位，避免被裁或留大白边
    val pageRatios = remember(detail.id) { mutableStateMapOf<Int, Float>() }
    // 主图绘制位置登记表：点图进看图器时以该页原图实际显示的矩形作为放大起点
    val artworkOrigins = remember(detail.id) { ViewerOriginResolver() }
    artworkOrigins.ratioProvider = { page ->
        pageRatios[page] ?: fallbackArtworkRatio(detail.width, detail.height)
    }
    val detailWindow = LocalWindowInfo.current.containerSize
    artworkOrigins.viewport = Rect(0f, 0f, detailWindow.width.toFloat(), detailWindow.height.toFloat())
    val openViewer: (Illust, Int, Boolean) -> Unit = { work, index, translate ->
        viewerHost.open(
            ViewerRequest(
                urls = work.pageUrls,
                startIndex = index,
                aspectRatio = pageRatios[index] ?: fallbackArtworkRatio(work.width, work.height),
                thumbs = work.pageThumbnails,
                illustId = work.id,
                title = work.title,
                userName = work.userName,
                illustType = work.type,
                mangaTag = !work.isUgoira && MangaTags.anyManga(work.tags),
                startTranslation = translate && !work.isUgoira,
                onPageChange = { page ->
                    if (page in 0 until pagerState.pageCount && page != pagerState.currentPage) {
                        pagerState.requestScrollToPage(page)
                    }
                },
            ),
            originResolver = artworkOrigins,
        )
    }
    LaunchedEffect(detail.pageCount) {
        if (pagerState.currentPage > detail.pageCount - 1) pagerState.animateScrollToPage(0)
    }
    // 相关推荐滚到底自动续下一批（放在列表作用域外：LazyVerticalStaggeredGrid 内容 lambda 不是 @Composable）
    LaunchedEffect(gridState, related.size, relatedLoadingMore, relatedEndReached) {
        if (relatedLoadingMore || relatedEndReached || related.isEmpty()) return@LaunchedEffect
        snapshotFlow {
            val info = gridState.layoutInfo
            (info.visibleItemsInfo.maxOfOrNull { it.index } ?: -1) to info.totalItemsCount
        }.distinctUntilChanged().collect { (last, total) ->
            if (total > 0 && last >= total - 4) viewModel.loadMoreRelated()
        }
    }
    // 首图加载/占位切换后补录一帧采样层；页码变化也在绘制期补录，不订阅组合。
    val artworkVersion = remember { mutableIntStateOf(0) }
    val backdropMustRecord = remember(pagerState, contentReady) {
        var lastPage = -1
        var lastReady = false
        var lastArtwork = -1
        {
            val page = pagerState.currentPage
            val ready = contentReady.value
            val artwork = artworkVersion.intValue
            val changed = page != lastPage || ready != lastReady || artwork != lastArtwork
            lastPage = page
            lastReady = ready
            lastArtwork = artwork
            changed
        }
    }

    DetailPageBackdrop(
        recordKey = listOf(detail, MuteStore.version, titleExpanded, viewModel.liked),
        overlayTopBar = false,
        extraMustRecord = backdropMustRecord,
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
            val edge = 16.dp
            LazyVerticalStaggeredGrid(
                columns = StaggeredGridCells.Fixed(2),
                state = gridState,
                modifier = Modifier.fillMaxSize().scrollEdge(gridState, scrollBehavior),
                contentPadding = PaddingValues(start = edge, end = edge, bottom = 128.dp),
                verticalItemSpacing = 10.dp,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                // ── 主图：多 P 可左右滑，点击进全屏 ─────────────────────────
                item(key = "artwork", span = StaggeredGridItemSpan.FullLine) {
                    ArtworkHeader(
                        modifier = Modifier.bleedArtwork(edge),
                        detail = detail,
                        previewCoverUrl = previewCoverUrl,
                        pagerState = pagerState,
                        pageRatios = pageRatios,
                        originResolver = artworkOrigins,
                        viewerHost = viewerHost,
                        maxArtworkHeight = maxArtworkHeight,
                        contentReady = contentReady,
                        onArtworkLoaded = { artworkVersion.intValue++ },
                        onOpenViewer = openViewer,
                    )
                }

                if (detail.pageCount > 1) {
                    item(key = "artwork-thumbs", span = StaggeredGridItemSpan.FullLine) {
                        ArtworkThumbnailStrip(
                            detail = detail,
                            pagerState = pagerState,
                            contentReady = contentReady,
                            modifier = Modifier.bleedArtwork(edge),
                        ) {
                            scope.launch { gridState.animateToTopSmooth(density) }
                        }
                    }
                }
                item(key = "artwork-info", span = StaggeredGridItemSpan.FullLine) {
                    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        ArtworkSummary(detail, titleExpanded, onOpenTag) { titleExpanded = !titleExpanded }
                        ArtworkStats(detail)
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            val copyPid: () -> Unit = {
                                scope.launch {
                                    clipboard.setClipEntry(ClipEntry(ClipData.newPlainText("pid", detail.id.toString())))
                                }
                            }
                            NexioText(
                                text = "PID ${detail.id}",
                                style = NexioTheme.textStyles.footnote1,
                                color = NexioTheme.colorScheme.onSurface.copy(alpha = 0.7f),
                                modifier = Modifier.weight(1f).continuousClip(12.dp)
                                    .combinedClickable(onLongClick = copyPid, onClick = copyPid)
                                    .padding(vertical = 12.dp),
                            )
                            DetailAction(
                                icon = PexiovIcons.Links,
                                description = t(R.string.open_browser),
                                onClick = { com.nexio.pixiv.data.ExternalOpen.open(context, detail.worksUrl()) },
                                buttonSize = 40.dp,
                                iconSize = 20.dp,
                            )
                            MuteActions(detail)
                        }
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            insideMargin = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                        ) {
                            AuthorRow(
                                userName = detail.userName,
                                userId = detail.userId,
                                onOpenUser = onOpenUser,
                                modifier = Modifier.padding(vertical = 4.dp),
                            )
                        }
                    }
                }

                if (authorWorks.isNotEmpty() && detail.userId > 0) {
                    item(key = "artist", span = StaggeredGridItemSpan.FullLine) {
                        MoreFromArtist(
                            works = authorWorks,
                            onOpenArtist = { onOpenUser(detail.userId) },
                            onOpenDetail = onOpenDetail,
                            modifier = Modifier.bleedArtwork(edge),
                        )
                    }
                }

                if (series != null) {
                    item(key = "series", span = StaggeredGridItemSpan.FullLine) {
                        DetailSeriesCard(detail, series, repository, onOpenSeries, onOpenDetail)
                    }
                }

                item(key = "comments", span = StaggeredGridItemSpan.FullLine) {
                    ArtworkDiscussion(
                        state = inlineComments,
                        composer = commentComposer,
                        onOpenAll = onOpenComments,
                        onOpenUser = onOpenUser,
                        collapsible = AppSettings.detailCommentsCollapsed,
                    )
                }

                if (related.isNotEmpty()) {
                    item(key = "related-title", span = StaggeredGridItemSpan.FullLine) {
                        ArtworkSectionHeader(
                            title = t(R.string.related_works),
                            action = t(R.string.shuffle),
                            onAction = if (relatedEndReached && !relatedLoadingMore) viewModel::refreshRelated else null,
                            refresh = true,
                        )
                    }
                    items(count = related.size, key = { index -> related[index].id }) { index ->
                        val item = related[index]
                        // 一镜到底从整张卡片起手（与排行 / 推荐等列表同一套源），不再只从封面图起手
                        IllustTile(
                            illust = remember(item) { if (item.rank == 0) item else item.copy(rank = 0) },
                            gridState = gridState,
                            showRank = false,
                            favorites = favorites,
                            onClick = { onOpenDetail(item) },
                        )
                    }
                    item(key = "related-tail", span = StaggeredGridItemSpan.FullLine) {
                        RelatedTail(
                            loadingMore = relatedLoadingMore,
                            failed = viewModel.relatedFailed,
                            endReached = relatedEndReached,
                            onLoadMore = { viewModel.loadMoreRelated() },
                        )
                    }
                } else if (relatedLoading || viewModel.relatedFailed) {
                    // 首屏还在拉 / 拉失败了：保留「相关推荐」标题位，失败时给一颗重试，别让整块静默消失
                    item(key = "related-pending", span = StaggeredGridItemSpan.FullLine) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            ArtworkSectionHeader(t(R.string.related_works))
                            if (viewModel.relatedFailed) {
                                LoadFailure(title = t(R.string.local_ui_0099)) { viewModel.refreshRelated() }
                            } else {
                                LoadingNote(text = t(R.string.loading_related))
                            }
                        }
                    }
                }
            }
        },
        overlay = { _, backdrop ->
            CommentDialogs(
                state = commentComposer,
                novel = false,
                workId = detail.id,
                backdrop = backdrop,
                onPosted = { inlineComments.refresh() },
                onDeleted = { inlineComments.refresh() },
                onOpenLogin = onOpenLogin,
            )
            ArtworkTopBar(
                title = detail.title,
                pastArtwork = pastArtwork,
                material = material,
                backdrop = backdrop,
                onBack = onBack,
                onOpenSearch = onOpenSearch,
                onReturnToTop = { scope.launch { gridState.animateToTopSmooth(density) } },
                onViewCover = if (detail.isUgoira) ({ openViewer(detail, 0, false) }) else null,
                onTranslate = if (!detail.isUgoira && (detail.isManga || MangaTags.anyManga(detail.tags))) {
                    { openViewer(detail, pagerState.currentPage, true) }
                } else {
                    null
                },
            )

            OverlayDialog(
                show = likeLoginPrompt != null,
                title = t(R.string.local_ui_0091),
                summary = likeLoginPrompt,
                onDismissRequest = { likeLoginPrompt = null },
                liquidGlassBackdrop = overlayDialogBackdrop(backdrop),
                renderInRootScaffold = false,
            ) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    FlatTextButton(text = t(R.string.cancel), onClick = { likeLoginPrompt = null }, modifier = Modifier.weight(1f))
                    FlatTextButton(
                        text = t(R.string.sign_web),
                        onClick = {
                            likeLoginPrompt = null
                            onOpenLogin()
                        },
                        colors = ButtonDefaults.textButtonColorsPrimary(),
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            // 进场时复用工具栏的首帧，落定后再实时采样。
            TransitionFrozenBar(
                contentReady = contentReady,
                modifier = Modifier.align(Alignment.BottomCenter),
            ) {
                DetailBottomBar(
                    detail = detail,
                    pagerState = pagerState,
                    favorites = favorites,
                    liked = viewModel.liked,
                    liking = viewModel.liking,
                    onLike = {
                        if (!AuthManager.isLoggedIn) {
                            onOpenLogin()
                        } else {
                            scope.launch {
                                val notice = viewModel.likeArtwork() ?: return@launch
                                if (notice.needLogin) likeLoginPrompt = notice.message else showNotice(notice.message)
                            }
                        }
                    },
                    backdrop = backdrop,
                    onNotice = ::showNotice,
                    onShare = {
                        val send = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_TEXT, detail.shareText())
                        }
                        try {
                            context.startActivity(Intent.createChooser(send, t(R.string.share_work)))
                        } catch (_: android.content.ActivityNotFoundException) {
                            showNotice(t(R.string.local_ui_0048))
                        }
                    },
                )
            }
        },
    )
}

/**
 * 转场（一镜到底 / 页面推入）动画期间把底部操作栏缓存在单一离屏 GPU 图层：
 * - 未落定：首帧录进 [GraphicsLayer]，后续帧直接重放图层（不再逐帧跑玻璃着色器 / 模糊）；
 * - 落定后：直接画实时内容。
 *
 * 不再调用 `toImageBitmap()`，避免进入动画时创建 ImageReader 并同步回读 RenderThread；
 * 图层重放与原来的位图冻结观感一致。
 */
@Composable
private fun TransitionFrozenBar(
    contentReady: State<Boolean>,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    key(contentReady) {
        val ready = contentReady.value
        val layer = rememberGraphicsLayer()
        val recorded = remember { BooleanArray(1) }
        Box(
            modifier = modifier.drawWithContent {
                if (ready) {
                    recorded[0] = false
                    drawContent()
                } else {
                    if (!recorded[0]) {
                        layer.record { this@drawWithContent.drawContent() }
                        recorded[0] = true
                    }
                    drawLayer(layer)
                }
            },
        ) {
            content()
        }
    }
}

/**
 * 转场落定后的详情页副作用：只记作品类型、历史和系列足迹；放在独立节点里读取 [contentReady]，
 * 避免 ready 翻转时把整张详情页重组一遍。
 */
@Composable
private fun DetailLifecycleEffects(
    detail: Illust,
    contentReady: State<Boolean>,
    recordHistory: Boolean,
) {
    val ready = contentReady.value
    var analyticsLogged by remember(detail.id) { mutableStateOf(false) }

    // 只记作品类型，不记作品 id、标题与作者
    LaunchedEffect(detail.id, ready) {
        if (ready && !analyticsLogged) {
            analyticsLogged = true
            com.nexio.pixiv.data.FeatureLog.trace("详情", "open", "type=${detail.type} id=${detail.id}")
            Analytics.log(
                "detail_view",
                mapOf(
                    "kind" to when (detail.type) {
                        1 -> "manga"
                        2 -> "ugoira"
                        else -> "illust"
                    },
                ),
            )
        }
    }
    // 落定后写一次；若详情补齐后才拿到标题/作者/封面，字段变化时再更新一次（此时已不在动画期间）。
    LaunchedEffect(detail.id, detail.title, detail.userId, detail.thumbUrl, detail.tags, ready, recordHistory) {
        if (ready && recordHistory && detail.title.isNotBlank()) {
            HistoryStore.record(HistoryKind.Artwork, detail.id.toString(), detail.title, detail.thumbUrl, detail.userId, detail.tags)
        }
    }
}

/** 主图区：多 P 横向翻页 + 页码角标；页码只在各自的小节点里读取。 */
@Composable
private fun ArtworkHeader(
    modifier: Modifier,
    detail: Illust,
    previewCoverUrl: String,
    pagerState: PagerState,
    pageRatios: MutableMap<Int, Float>,
    originResolver: ViewerOriginResolver,
    viewerHost: ViewerOverlayState,
    maxArtworkHeight: Dp,
    contentReady: State<Boolean>,
    onArtworkLoaded: () -> Unit,
    onOpenViewer: (Illust, Int, Boolean) -> Unit,
) {
    // 多 P 用首图比例锁定默认画框高度，后续图片都在这个高度内等比缩放，翻页时不再跳动。
    val multiPage = detail.pageCount > 1
    val ratio = pageRatios[0] ?: fallbackArtworkRatio(detail.width, detail.height)
    BoxWithConstraints(modifier.background(Color.Black)) {
        val frameHeight = artworkFrameHeight(maxWidth, maxArtworkHeight, ratio)
        if (!multiPage) {
            // 单页作品直接渲染主图，省去嵌套 HorizontalPager 的 SubcomposeLayout 首帧测量。
            Box(modifier = Modifier.fillMaxWidth().height(frameHeight)) {
                ArtworkPage(
                    detail = detail,
                    previewCoverUrl = previewCoverUrl,
                    page = 0,
                    pageRatios = pageRatios,
                    originResolver = originResolver,
                    viewerHost = viewerHost,
                    contentReady = contentReady,
                    onArtworkLoaded = onArtworkLoaded,
                    onOpenViewer = onOpenViewer,
                )
            }
        } else {
            HorizontalPager(
                state = pagerState,
                modifier = Modifier.fillMaxWidth().height(frameHeight),
                beyondViewportPageCount = 1,
            ) { page ->
                ArtworkPage(
                    detail = detail,
                    previewCoverUrl = previewCoverUrl,
                    page = page,
                    pageRatios = pageRatios,
                    originResolver = originResolver,
                    viewerHost = viewerHost,
                    contentReady = contentReady,
                    onArtworkLoaded = onArtworkLoaded,
                    onOpenViewer = onOpenViewer,
                )
            }
        }
    }
}

@Composable
private fun ArtworkPage(
    detail: Illust,
    previewCoverUrl: String,
    page: Int,
    pageRatios: MutableMap<Int, Float>,
    originResolver: ViewerOriginResolver,
    viewerHost: ViewerOverlayState,
    contentReady: State<Boolean>,
    onArtworkLoaded: () -> Unit,
    onOpenViewer: (Illust, Int, Boolean) -> Unit,
) {
    val ready = contentReady.value
    val context = LocalContext.current
    DisposableEffect(originResolver, page) {
        onDispose { originResolver.removePage(page) }
    }
    val artworkModifier = Modifier.fillMaxSize().clickable(
        interactionSource = null,
        indication = null,
        role = Role.Button,
        onClickLabel = t(if (detail.isUgoira) R.string.view_cover else R.string.view_full_image),
        onClick = { onOpenViewer(detail, page, false) },
    )
    val masterModel = remember(detail.thumbUrl, page) { detail.pageUrl(page) }
    val masterRequest = remember(masterModel, detail.isUgoira, context) {
        if (detail.isUgoira || masterModel.isBlank()) null else ImageRequest.Builder(context)
            .data(masterModel)
            .placeholderMemoryCacheKey(masterModel)
            .crossfade(false)
            .build()
    }
    var masterReady by remember(masterRequest) { mutableStateOf(false) }
    var masterFailed by remember(masterRequest) { mutableStateOf(false) }
    // 主图节点独立于落定状态。清晰图就绪后移除底图，释放画笔与位图引用。
    Box(
        modifier = artworkModifier.onGloballyPositioned { coords ->
            originResolver.putContainer(page, coords.boundsInRoot())
        },
        contentAlignment = Alignment.Center,
    ) {
        // 看图器打开后原图隐藏（只留黑框占位）：放大 / 收回都由转场层的那一张图完成，
        // 否则收回时详情原图会提前露出来形成重影；看图器关闭动画结束后再恢复。
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = if (viewerHost.session == null) 1f else 0f },
            contentAlignment = Alignment.Center,
        ) {
            if (!masterReady) {
                ArtworkCover(detail, page, masterModel, masterFailed, previewCoverUrl)
            }
            if (detail.isUgoira) {
                if (ready) UgoiraPlayer(illust = detail, modifier = Modifier.fillMaxSize())
            } else if (masterRequest != null) {
                // 原图从详情内容一出现就开始加载（不是等落定才发请求），落定时已经就绪，没有「切原图」这一步
                AsyncImage(
                    model = masterRequest,
                    contentDescription = detail.title,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize(),
                    onError = {
                        masterReady = false
                        masterFailed = true
                    },
                    onSuccess = { state ->
                        masterReady = true
                        val drawable = state.result.drawable
                        val w = drawable.intrinsicWidth
                        val h = drawable.intrinsicHeight
                        if (w > 0 && h > 0) {
                            // 每页都记下真实比例：首图用于锁画框高度，其余页给「点图进看图器」算原图实际显示矩形
                            val loaded = w.toFloat() / h
                            if (loaded != fallbackArtworkRatio(detail.width, detail.height)) pageRatios[page] = loaded
                        }
                        onArtworkLoaded()
                    },
                )
            }
        }
    }
}

@Composable
private fun ArtworkCover(
    detail: Illust,
    page: Int,
    masterModel: String,
    masterFailed: Boolean,
    previewCoverUrl: String = "",
) {
    // 卡片里已经加载过的封面优先复用；否则按原逻辑在主图与 540 缩略图之间选择。
    val useMaster = page == 0 && AppSettings.masterImage && !masterFailed
    val url = remember(masterModel, page, useMaster, previewCoverUrl) {
        when {
            page == 0 && previewCoverUrl.isNotBlank() -> previewCoverUrl
            useMaster -> masterModel
            else -> detail.pageUrl(page, thumb = true)
        }
    }
    if (url.isBlank() || (!detail.isUgoira && url == masterModel)) return
    // 列表已显示过的预览无需再按详情页宽度加载一遍，直到主图就绪前直接用这张小图。
    val context = LocalContext.current
    val cover = remember(context, url) {
        context.imageLoader.memoryCache?.get(MemoryCache.Key(url))?.bitmap
            // 只复用达到 540 缩略图级别的位图；更小的图（如色带取样）交给 AsyncImage 按正常尺寸重新解码。
            ?.takeIf { maxOf(it.width, it.height) >= 540 }
            ?.let { BitmapPainter(it.asImageBitmap()) }
    }
    if (cover != null) {
        Image(
            painter = cover,
            contentDescription = detail.title,
            contentScale = ContentScale.Fit,
            modifier = Modifier.fillMaxSize(),
        )
        return
    }
    val request = remember(url, context) {
        ImageRequest.Builder(context).data(url).crossfade(false).build()
    }
    AsyncImage(
        model = request,
        contentDescription = detail.title,
        contentScale = ContentScale.Fit,
        modifier = Modifier.fillMaxSize(),
    )
}

/** 分 P 缩略条：每个缩略图只在选中状态变化时重组。 */
@Composable
private fun ArtworkThumbnailStrip(
    detail: Illust,
    pagerState: PagerState,
    contentReady: State<Boolean>,
    modifier: Modifier = Modifier,
    onSelect: () -> Unit,
) {
    val strip = rememberLazyListState()
    LaunchedEffect(pagerState, strip) {
        snapshotFlow { pagerState.settledPage }.collect { page ->
            val layout = strip.layoutInfo
            val visible = layout.visibleItemsInfo.any {
                it.index == page && it.offset >= 0 && it.offset + it.size <= layout.viewportEndOffset
            }
            if (!visible && page in 0 until detail.pageCount) {
                strip.animateScrollToItem((page - 1).coerceAtLeast(0))
            }
        }
    }
    LazyRow(
        state = strip,
        modifier = modifier,
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        items(detail.pageCount, key = { it }) { index ->
            ArtworkThumbnail(
                detail = detail,
                index = index,
                onSelect = onSelect,
                pagerState = pagerState,
                contentReady = contentReady,
            )
        }
    }
}

@Composable
private fun ArtworkThumbnail(
    detail: Illust,
    index: Int,
    onSelect: () -> Unit,
    pagerState: PagerState,
    contentReady: State<Boolean>,
) {
    val scope = rememberCoroutineScope()
    val selected by remember(pagerState, index) { derivedStateOf { pagerState.currentPage == index } }
    val ready = contentReady.value
    val thumbSize = 54.dp
    val ringWidth = 2.dp
    val frame = remember { ContinuousRoundedRectangle(10.dp) }
    val thumbUrl = remember(detail.masterUrl, detail.coverUrl, detail.thumbUrl, index) {
        detail.pageUrl(index, thumb = true)
    }
    Box(
        modifier = Modifier
            .size(thumbSize + ringWidth * 2)
            .semantics { this.selected = selected }
            .clickable(
                interactionSource = null,
                indication = null,
            ) {
                onSelect()
                scope.launch { pagerState.animateScrollToPage(index) }
            },
        contentAlignment = Alignment.Center,
    ) {
        AsyncImage(
            model = if (ready) thumbUrl else null,
            contentDescription = t(R.string.page_number).format(index + 1),
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(thumbSize)
                .clip(frame),
        )
        if (selected) {
            // 描边沿图片外侧绘制，不占图片尺寸也不压暗/缩小图片
            Box(
                modifier = Modifier
                    .size(thumbSize + ringWidth * 2)
                    .continuousBorder(
                        width = ringWidth,
                        color = NexioTheme.colorScheme.primary,
                        cornerRadius = 12.dp,
                    ),
            )
        }
    }
}

/** 详情页自己的系统栏样式；看图器退出后重置一次，避免沿用看图器的沉浸 / 图标颜色。 */
@Composable
private fun DetailSystemBars(lightStatusIcons: Boolean, viewerHost: ViewerOverlayState) {
    val viewerActive = viewerHost.session != null
    ArtworkSystemBars(lightStatusIcons = lightStatusIcons, resetKey = viewerActive)
}

private fun fallbackArtworkRatio(width: Int, height: Int): Float =
    if (width > 0 && height > 0) width.toFloat() / height.toFloat() else 0.7f

/** 系列阅读足迹：单独读页面可见/冻结局部状态，转场冻结时只重组这个小节点而不是整张详情页。 */
@Composable
private fun SeriesReadMarker(
    series: SeriesRef?,
    detailId: Long,
    contentReady: State<Boolean>,
    recordHistory: Boolean,
) {
    val owner = SeriesApi.owner
    // 私密收藏入口同时跳过系列阅读足迹，避免从追更页反推出浏览记录；转场落定后再写。
    val visible = LocalPageVisible.current && !LocalContentFrozen.current
    val ready = contentReady.value
    LaunchedEffect(owner, series, detailId, visible, ready, recordHistory) {
        if (recordHistory && ready && visible && series != null && owner > 0 && owner == SeriesApi.owner) {
            SeriesStore.markRead(series, detailId)
        }
    }
}

@Composable
private fun RelatedTail(
    loadingMore: Boolean,
    failed: Boolean,
    endReached: Boolean,
    onLoadMore: () -> Unit,
) {
    when {
        loadingMore -> com.nexio.pixiv.ui.components.LoadingMoreNote()
        failed -> RetryNote(onRetry = onLoadMore)
        !endReached -> Box(modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
            FlatTextButton(text = t(R.string.load_more), onClick = onLoadMore)
        }
    }
}

/**
 * 一次连续动画回到顶部。
 *
 * 框架自带的 animateScrollToItem 每次最多按 2500dp 分段，远距离时每段都重新从 0 加速再减速，
 * 看起来是一截一截地停。这里在同一段滚动会话里连续控制速度：远离顶部时加速到上限，
 * 顶部进入视口后按剩余距离连续减速到 0，全程只改变一次方向。
 */
private suspend fun LazyStaggeredGridState.animateToTopSmooth(density: Density) {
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
            val info = layoutInfo
            val topItem = info.visibleItemsInfo.firstOrNull { it.index == 0 }
            val remaining = topItem?.let { (-it.offset.y).coerceAtLeast(0).toFloat() }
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
