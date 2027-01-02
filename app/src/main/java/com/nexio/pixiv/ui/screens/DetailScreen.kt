package com.nexio.pixiv.ui.screens

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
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
import androidx.compose.runtime.MutableState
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.snapshots.Snapshot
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
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import coil.imageLoader
import coil.memory.MemoryCache
import coil.request.ImageRequest
import com.haooz.nexioui.button.ButtonDefaults
import com.haooz.nexioui.button.FlatTextButton
import com.haooz.nexioui.navstack.LocalContentFrozen
import com.haooz.nexioui.navstack.LocalPageVisible
import com.haooz.nexioui.overlaydialog.NexioPopupHost
import com.haooz.nexioui.overlaydialog.OverlayDialog
import com.haooz.nexioui.overlaydialog.overlayDialogBackdrop
import com.haooz.nexioui.progressiveblurtopbar.ProgressiveBlurTopBar
import com.haooz.nexioui.scaffold.Scaffold
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.nexioui.topappbar.SharedScrollBehavior
import com.haooz.nexioui.topbarmaterial.TopBarMaterialState
import com.haooz.nexioui.topbarmaterial.rememberTopBarMaterialState
import com.haooz.softglass.backdrop.GlassBackdrop
import com.haooz.softglass.shape.ContinuousRoundedRectangle
import com.haooz.softglass.shape.continuousBorder
import com.haooz.softglass.shape.continuousClip
import com.nexio.pixiv.R
import com.nexio.pixiv.data.Analytics
import com.nexio.pixiv.data.AppSettings
import com.nexio.pixiv.data.AuthManager
import com.nexio.pixiv.data.ContentFilter
import com.nexio.pixiv.data.ExternalOpen
import com.nexio.pixiv.data.FavoritesStore
import com.nexio.pixiv.data.FeatureLog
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
import com.nexio.pixiv.ui.DetailBrowse
import com.nexio.pixiv.ui.DetailViewModel
import com.nexio.pixiv.ui.PexiovIcons
import com.nexio.pixiv.ui.components.AuthorRow
import com.nexio.pixiv.ui.components.CommentDialogs
import com.nexio.pixiv.ui.components.DetailPageBackdrop
import com.nexio.pixiv.ui.components.EmptyState
import com.nexio.pixiv.ui.components.IllustTile
import com.nexio.pixiv.ui.components.InlineCommentsState
import com.nexio.pixiv.ui.components.LinkedSelectableText
import com.nexio.pixiv.ui.components.LoadFailure
import com.nexio.pixiv.ui.components.LoadingNote
import com.nexio.pixiv.ui.components.RetryNote
import com.nexio.pixiv.ui.components.ScrollablePageState
import com.nexio.pixiv.ui.components.SkeletonParagraph
import com.nexio.pixiv.ui.components.TagActionSheet
import com.nexio.pixiv.ui.components.TagFlow
import com.nexio.pixiv.ui.components.TranslatePill
import com.nexio.pixiv.ui.components.UgoiraPlayer
import com.nexio.pixiv.ui.components.documentTopBarBlurHeight
import com.nexio.pixiv.ui.components.followLoadMore
import com.nexio.pixiv.ui.components.rememberCommentComposerState
import com.nexio.pixiv.ui.components.rememberInlineComments
import com.nexio.pixiv.ui.components.rememberTranslatedText
import com.nexio.pixiv.ui.components.scrollEdge
import com.nexio.pixiv.ui.components.smoothScrollToTop
import com.nexio.pixiv.ui.morph.DetailRestoreFullStage
import com.nexio.pixiv.ui.morph.LocalDetailMorphRetarget
import com.nexio.pixiv.ui.morph.LocalDetailRestoreStage
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

// ── 作品详情页：入口、页面骨架、瀑布流列表与顶/底浮层 ─────────────────────────────────

/** 详情页网格左右留白；横向滚动行用 `bleedArtwork` 跨过这段边距。 */
private val DetailHorizontalPadding = 16.dp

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

/** 调系统分享面板分享作品；没有可接收的应用时提示。 */
private fun shareIllust(context: Context, detail: Illust) {
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, detail.shareText())
    }
    try {
        context.startActivity(Intent.createChooser(send, t(R.string.share_work)))
    } catch (_: ActivityNotFoundException) {
        Toast.makeText(context, t(R.string.local_ui_0048), Toast.LENGTH_SHORT).show()
    }
}

/**
 * 作品详情。轻点原图进入纯看图，纵向滚动浏览作品信息、系列、评论和推荐。
 *
 * 页面结构：
 * - 外层 [Scaffold] 承载弹窗宿主；看图器完全盖住整屏时（[ViewerOverlayState.detailCovered]）
 *   在绘制期跳过详情页，避免每帧叠画整页；
 * - 内容由 [DetailPageBackdrop] 包一份采样层，顶栏 / 底栏玻璃都采这一层；
 * - 看图器由页内 [ViewerOverlayHost] 以共享元素动画展开 / 收回，压在详情页（含顶栏 / 底栏 / 弹层）之上，
 *   再压 AI 设置页时自然被上层盖住。
 *
 * @param isReady 进入转场（含一镜到底形变）是否已落定；落定前只提交列表初始数据，避免动画中途大范围重组。
 * @param recordHistory 私密入口传 false：不写浏览历史，也不记系列阅读足迹。
 * @param onOpenDownloads 打开下载页（保留给调用方；底栏下载按钮已直接入队、不跳页）。
 * @param onOpenSearch 顶栏搜索入口：压一页搜索页在详情之上，返回时回到详情。
 * @param onOpenComments 打开完整评论区页（详情内嵌区块的「查看更多」）。
 * @param onOpenLogin 网页登录态缺失时压登录页。
 * @param onOpenAi 看图器里「切换翻译引擎」跳到 AI 设置。
 */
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
    onOpenSearch: () -> Unit = {},
    onOpenComments: (Long, String) -> Unit = { _, _ -> },
    onOpenLogin: () -> Unit = {},
    onOpenAi: () -> Unit = {},
    recordHistory: Boolean = true,
) {
    val viewerHost = remember { ViewerOverlayState() }
    // 打开详情时把来源列表冻结下来：左右滑就是在这个列表里换作品，像翻页一样整页跟随手指滑动。
    val browse = remember { DetailBrowse.source }
    val startIndex = remember(browse, illust.id) { browse.indexOfFirst { it.id == illust.id } }
    val browseMode = startIndex >= 0 && browse.size > 1
    val pagerState = rememberPagerState(
        initialPage = if (startIndex >= 0) startIndex else 0,
        pageCount = { if (browseMode) browse.size else 1 },
    )
    // 一镜到底打开的详情：滑到别的作品后，返回不再缩回打开时那张卡片（改整页向右滑出）。
    // 用 targetPage 提前通知：手滑很快、还没停稳就按返回时，返回目标也已经切过去，不会缩回旧卡片。
    val morphRetarget = LocalDetailMorphRetarget.current
    if (browseMode && morphRetarget != null) {
        LaunchedEffect(pagerState, morphRetarget) {
            snapshotFlow {
                Triple(pagerState.currentPage, pagerState.targetPage, pagerState.settledPage)
            }.collect { (current, target, settled) ->
                val page = when {
                    target in browse.indices -> target
                    settled in browse.indices -> settled
                    else -> current
                }
                browse.getOrNull(page)?.let(morphRetarget)
            }
        }
    }
    // 点顶栏返回按钮时再同步确认一次目标页，避免返回前最后一帧的竞态。
    val retargetBeforeBack: () -> Unit = {
        if (morphRetarget != null) {
            val page = pagerState.targetPage.takeIf { it in browse.indices } ?: pagerState.currentPage
            browse.getOrNull(page)?.let(morphRetarget)
        }
        onBack()
    }
    Box(modifier = modifier.fillMaxSize()) {
        // 二级页在主屏 Scaffold 外，下载弹窗必须挂到这个全屏宿主。
        // detailCovered 只在绘制 lambda 里读取（不进组合），看图器落定时不会重组详情页。
        Scaffold(
            modifier = Modifier
                .fillMaxSize()
                .drawWithContent { if (!viewerHost.detailCovered) drawContent() },
            containerColor = Color.Transparent,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            popupHost = { NexioPopupHost() },
        ) {
            if (!browseMode) {
                DetailContent(
                    illust = illust,
                    isReady = isReady,
                    favorites = favorites,
                    onBack = retargetBeforeBack,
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
            } else {
                // 每页是一张完整详情。主图分 P 的内层 HorizontalPager 会先吃掉横向手势（含边缘回弹），
                // 所以多 P 在图上滑仍然只翻页；在页面其它区域滑才是切换上一个/下一个作品。
                HorizontalPager(
                    state = pagerState,
                    modifier = Modifier.fillMaxSize(),
                    beyondViewportPageCount = 1,
                ) { page ->
                    val work = browse[page]
                    key(work.id) {
                        DetailContent(
                            illust = work,
                            // 只有滑到/停到这一页才开始计数、写历史、加载评论区（预载的邻页先不触发）。
                            isReady = { isReady() && pagerState.currentPage == page },
                            favorites = favorites,
                            onBack = retargetBeforeBack,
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
                }
            }
        }
        // 看图器压在详情页整页之上（含顶栏 / 底栏 / 弹层）；再压 AI 设置页时自然被上层盖住。
        ViewerOverlayHost(state = viewerHost, onOpenAi = onOpenAi)
    }
}

/**
 * 详情页主体：准备页面状态、启动落定后的网络提交，并把列表 / 浮层分给各自的小节点。
 *
 * 性能约定：高频状态（当前页、是否滚过主图、顶栏按钮透明度、列表加载标志、评论加载开关等）
 * 一律交给子节点或状态对象延迟读取，主函数体不因它们重组；回调与派生状态用 remember 固定实例，
 * 让列表项和浮层参数保持稳定、便于跳过重组。
 */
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
    onOpenComments: (Long, String) -> Unit,
    onOpenLogin: () -> Unit,
    recordHistory: Boolean,
) {
    val scope = rememberCoroutineScope()
    val repository = remember { PixivRepository() }
    // 详情页顶栏左右按钮在看图器开合期间隐藏；看图器关闭动画结束后再淡入。
    val topActionsAlpha = remember { Animatable(1f) }
    LaunchedEffect(viewerHost) {
        snapshotFlow { viewerHost.session != null }.collect { active ->
            if (active) topActionsAlpha.snapTo(0f) else topActionsAlpha.animateTo(1f, tween(180))
        }
    }
    val actionsAlpha = remember(topActionsAlpha) { { topActionsAlpha.value } }
    // 详情补齐、相关推荐、作者其他作品都在 ViewModel 里拉，页面出栈随 ViewModel 一起清掉
    val viewModel: DetailViewModel = viewModel(key = "detail-${illust.id}") { DetailViewModel(illust) }
    // 从埋层恢复挂载时 ViewModel 已落定，首帧即就绪，避免重复冻结底栏与 4 帧空等。
    val initialReady = remember(viewModel) {
        viewModel.isSettled || Snapshot.withoutReadObservation { isReady() }
    }
    val contentReady = remember(illust.id) { mutableStateOf(initialReady) }
    val currentReady = rememberUpdatedState(isReady)
    // 只观察「是否落定」这个布尔结果；转场进度逐帧变化时不会每帧唤醒协程。
    val readyState = remember { derivedStateOf { currentReady.value() } }
    // 转场/一镜到底落定前只提交初始列表数据：详情补齐与二屏列表都等动画结束，
    // 避免网络结果在动画中途改写整页状态、触发大范围重组与重新布局。
    LaunchedEffect(viewModel) {
        if (viewModel.isSettled) {
            contentReady.value = true
            viewModel.commitPendingDetail()
            viewModel.startLoadingExtras()
            return@LaunchedEffect
        }
        snapshotFlow { readyState.value }.first { it }
        // 落定那一帧还要把底栏从冻结图层切回实时玻璃、主图原图贴上来：详情补齐提交与二屏网络请求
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
    // 弹窗 / 标题展开状态用状态对象往下传，读写落在实际使用的小节点里，避免整页重组。
    val likeLoginPrompt = remember(illust.id) { mutableStateOf<String?>(null) }
    val titleExpanded = rememberSaveable(illust.id) { mutableStateOf(AppSettings.detailDefaultExpanded) }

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
    DetailLifecycleEffects(detail = detail, viewModel = viewModel, contentReady = contentReady, recordHistory = recordHistory)
    val series = detail.seriesId.takeIf { it > 0 }?.let { SeriesRef(it, detail.seriesTitle, novel = false) }
    SeriesReadMarker(
        series = series,
        detailId = detail.id,
        contentReady = contentReady,
        recordHistory = recordHistory,
    )

    // 屏蔽 / 分级过滤结果放进 derivedState：只在列表真正读取时计算，
    // 推荐分页、作者其他作品加载完成时不会把整张详情页重组一遍。
    val relatedState = remember(viewModel) {
        derivedStateOf {
            ContentFilter.visible(viewModel.recommendations)
                .filterNot { it.id == viewModel.detail.id }
                .distinctBy { it.id }
        }
    }
    val authorWorksState = remember(viewModel) {
        derivedStateOf {
            ContentFilter.visible(viewModel.otherWorks)
                .filterNot { it.id == viewModel.detail.id }
                .distinctBy { it.id }
        }
    }

    // 详情页内嵌评论区（作者的其他作品下面、相关推荐上面，同官方布局）：转场落定后再拉前 3 条。
    val inlineComments = rememberArtworkComments(detail.id, contentReady, viewModel.commentsState)
    // 写评论 / 回复 / 贴纸 / 删除 的弹层状态（弹层在 overlay 里画）
    val commentComposer = rememberCommentComposerState()

    val context = LocalContext.current
    val showNotice: (String) -> Unit = remember(context) {
        { message -> Toast.makeText(context, message, Toast.LENGTH_SHORT).show() }
    }
    val onLike: () -> Unit = remember(scope, viewModel, onOpenLogin, likeLoginPrompt, showNotice) {
        {
            if (!AuthManager.isLoggedIn) {
                onOpenLogin()
            } else {
                scope.launch {
                    val notice = viewModel.likeArtwork() ?: return@launch
                    if (notice.needLogin) likeLoginPrompt.value = notice.message else showNotice(notice.message)
                }
            }
        }
    }
    val onShare: () -> Unit = remember(context, detail) { { shareIllust(context, detail) } }

    val gridState = rememberLazyStaggeredGridState()
    val density = LocalDensity.current
    // 超长画幅在首屏内等比完整呈现，点图仍可放大查看原图。
    val window = LocalWindowInfo.current.containerSize
    val maxArtworkHeight = with(density) {
        window.height.toDp() * if (window.width > window.height) 0.9f else 0.78f
    }
    val topInset = WindowInsets.systemBars.asPaddingValues().calculateTopPadding()
    val toolbarEdge = with(density) { (topInset + 46.dp).roundToPx() }
    // 顶部图片区滑出屏幕后，顶栏切到玻璃材质；高度由主图区实测
    val mediaHeightPx = remember { mutableIntStateOf(0) }
    // 只创建状态不读取：滚过主图后由系统栏层 / 顶栏层各自读取，阈值翻转不重组主函数。
    val pastArtwork = remember(gridState, toolbarEdge) {
        derivedStateOf {
            val first = gridState.layoutInfo.visibleItemsInfo.firstOrNull()
            val media = mediaHeightPx.intValue
            first != null && (first.index != 0 || (media > 0 && first.offset.y + media <= toolbarEdge))
        }
    }
    val pastArtworkProvider = remember(pastArtwork) { { pastArtwork.value } }
    // 传 lambda 版本：内部用 derivedStateOf 观察，滚过主图时不重组调用方。
    val material = rememberTopBarMaterialState(pastArtworkProvider)
    DetailSystemBarsHost(pastArtwork = pastArtwork, viewerHost = viewerHost)

    val pagerState = rememberPagerState(pageCount = { detail.pageCount.coerceAtLeast(1) })
    // 多页作品每页比例可能不同：图片加载成功后按该页真实比例占位，避免被裁或留大白边
    val pageRatios = remember(detail.id) { mutableStateMapOf<Int, Float>() }
    // 主图绘制位置登记表：点图进看图器时以该页原图实际显示的矩形作为放大起点
    val artworkOrigins = remember(detail.id) { ViewerOriginResolver() }
    val ratioProvider = remember(pageRatios, detail.width, detail.height) {
        { page: Int -> pageRatios[page] ?: fallbackArtworkRatio(detail.width, detail.height) }
    }
    artworkOrigins.ratioProvider = ratioProvider
    artworkOrigins.viewport = Rect(0f, 0f, window.width.toFloat(), window.height.toFloat())
    val openViewer: (Illust, Int, Boolean) -> Unit = remember(viewerHost, artworkOrigins, pageRatios, pagerState) {
        { work, index, translate ->
            viewerHost.open(
                ViewerRequest(
                    urls = work.pageUrls,
                    startIndex = index,
                    aspectRatio = pageRatios[index] ?: fallbackArtworkRatio(work.width, work.height),
                    thumbs = work.pageThumbnails,
                    illustId = work.id,
                    userId = work.userId,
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
    }
    LaunchedEffect(detail.pageCount) {
        if (pagerState.currentPage > detail.pageCount - 1) pagerState.animateScrollToPage(0)
    }
    // R-18 请求口径变了：相关推荐按新 filter 重拉
    OnR18FeedModeChange { viewModel.refreshRelated() }
    // 相关推荐被过滤（R-18 限制 / AI / 屏蔽）整页滤空时自动往后补页
    AutoRefillWhenHidden(
        key = viewModel.detail.id,
        rawCount = viewModel.recommendations.size,
        shownCount = relatedState.value.size,
        canLoadMore = !viewModel.relatedLoading && !viewModel.relatedLoadingMore &&
            !viewModel.relatedEndReached && !viewModel.relatedFailed,
        onLoadMore = viewModel::loadMoreRelated,
    )
    // 首图加载/占位切换后补录一帧采样层；页码变化也在绘制期补录，不订阅组合。
    val artworkVersion = remember { mutableIntStateOf(0) }
    val onArtworkLoaded: () -> Unit = remember(artworkVersion) { { artworkVersion.intValue++ } }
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
    val scrollToTop: () -> Unit = remember(scope, gridState, density) {
        { scope.launch { gridState.smoothScrollToTop(density) } }
    }
    val likedProvider = remember(viewModel) { { viewModel.liked } }

    DetailBackdropHost(
        detail = detail,
        titleExpanded = titleExpanded,
        liked = likedProvider,
        extraMustRecord = backdropMustRecord,
        headerBlur = { scrollBehavior, backdrop ->
            ProgressiveBlurTopBar(
                backdrop = backdrop,
                height = documentTopBarBlurHeight(),
                tintIntensity = 0.8f,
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
            LazyVerticalStaggeredGrid(
                columns = StaggeredGridCells.Fixed(2),
                state = gridState,
                modifier = Modifier
                    .fillMaxSize()
                    .scrollEdge(gridState, scrollBehavior)
                    .followLoadMore(
                        enabled = relatedState.value.isNotEmpty() && !viewModel.relatedEndReached,
                        loading = viewModel.relatedLoadingMore,
                        onLoadMore = viewModel::loadMoreRelated,
                        resetKey = detail.id,
                    ),
                contentPadding = PaddingValues(start = DetailHorizontalPadding, end = DetailHorizontalPadding, bottom = 128.dp),
                verticalItemSpacing = 10.dp,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                // ── 作者以上内容：统一放在白色 / #242424 背景块里，与作者及之后的内容区背景区分 ──
                item(key = "top-section", span = StaggeredGridItemSpan.FullLine) {
                    DetailTopSection(
                        detail = detail,
                        previewCoverUrl = previewCoverUrl,
                        pagerState = pagerState,
                        pageRatios = pageRatios,
                        originResolver = artworkOrigins,
                        viewerHost = viewerHost,
                        maxArtworkHeight = maxArtworkHeight,
                        contentReady = contentReady,
                        detailLoading = viewModel.detailLoading,
                        onArtworkLoaded = onArtworkLoaded,
                        onOpenViewer = openViewer,
                        titleExpanded = titleExpanded,
                        onOpenTag = onOpenTag,
                        onScrollToTop = scrollToTop,
                        onMediaHeight = { mediaHeightPx.intValue = it },
                    )
                }

                // ── 作者：去掉卡片背景，直接落在页面分区底色上；“作者的其他作品”紧贴作者行 ──
                item(key = "author", span = StaggeredGridItemSpan.FullLine) {
                    DetailAuthorSection(
                        detail = detail,
                        authorWorks = authorWorksState,
                        onOpenUser = onOpenUser,
                        onOpenDetail = onOpenDetail,
                    )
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
                        onOpenAll = { onOpenComments(detail.id, detail.title) },
                        onOpenUser = onOpenUser,
                        collapsible = AppSettings.detailCommentsCollapsed,
                        commentTotal = maxOf(
                            detail.commentCount,
                            if (inlineComments.loaded && !inlineComments.hasNext) inlineComments.items.size else 0,
                        ),
                    )
                }

                // 列表内容在 LazyStaggeredGrid 的 derivedState 里读取：推荐/作者作品更新只刷新对应条目。
                val related = relatedState.value
                if (related.isNotEmpty()) {
                    item(key = "related-title", span = StaggeredGridItemSpan.FullLine) {
                        DetailRelatedHeader(viewModel)
                    }
                    items(count = related.size, key = { index -> related[index].id }) { index ->
                        val item = related[index]
                        // 埋层后台恢复时按 (index mod 4) 分 4 帧放行完整卡片，未轮到前保留精确宽高比占位，
                        // 既零漂移恢复滚动位置，又消除 premeasure 单帧同步子组合 8 张卡片导致的 90ms 尖峰。
                        val restoreStage = LocalDetailRestoreStage.current
                        val tileReleased = if (restoreStage == null) {
                            true
                        } else {
                            val bucket = index and 3
                            val ready by remember(restoreStage, bucket) {
                                derivedStateOf {
                                    val stage = restoreStage.value
                                    stage >= DetailRestoreFullStage || bucket < stage
                                }
                            }
                            ready
                        }
                        if (tileReleased) {
                            // 一镜到底从整张卡片起手（与排行 / 推荐等列表同一套源），不再只从封面图起手
                            IllustTile(
                                illust = remember(item) { if (item.rank == 0) item else item.copy(rank = 0) },
                                gridState = gridState,
                                showRank = false,
                                favorites = favorites,
                                onClick = {
                                    DetailBrowse.setList(related)
                                    onOpenDetail(item)
                                },
                            )
                        } else {
                            RestoringIllustPlaceholder(item)
                        }
                    }
                    item(key = "related-tail", span = StaggeredGridItemSpan.FullLine) {
                        DetailRelatedTail(viewModel)
                    }
                } else if (viewModel.relatedLoading || viewModel.relatedFailed) {
                    // 首屏还在拉 / 拉失败了：保留「相关推荐」标题位，失败时给一颗重试，别让整块静默消失
                    item(key = "related-pending", span = StaggeredGridItemSpan.FullLine) {
                        DetailRelatedPending(viewModel)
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
            DetailTopBarHost(
                title = detail.title,
                pastArtwork = pastArtwork,
                material = material,
                backdrop = backdrop,
                actionsAlpha = actionsAlpha,
                onBack = onBack,
                onOpenSearch = onOpenSearch,
                onReturnToTop = scrollToTop,
                onViewCover = if (detail.isUgoira) ({ openViewer(detail, 0, false) }) else null,
                onTranslate = if (!detail.isUgoira && (detail.isManga || MangaTags.anyManga(detail.tags))) {
                    { openViewer(detail, pagerState.currentPage, true) }
                } else {
                    null
                },
            )
            DetailLikeLoginDialog(
                prompt = likeLoginPrompt,
                backdrop = backdrop,
                onOpenLogin = onOpenLogin,
            )
            DetailBottomBarHost(
                detail = detail,
                pagerState = pagerState,
                favorites = favorites,
                viewModel = viewModel,
                contentReady = contentReady,
                backdrop = backdrop,
                onLike = onLike,
                onNotice = showNotice,
                onShare = onShare,
                modifier = Modifier.align(Alignment.BottomCenter),
            )
        },
    )
}

/**
 * 采样层宿主：把 [DetailPageBackdrop] 的 recordKey 读取（标题展开、点赞状态等）隔离在本节点的重组范围里。
 * 这些状态变化只触发采样层按新指纹重录一帧，不带动上方列表与浮层重组。
 */
@Composable
private fun DetailBackdropHost(
    detail: Illust,
    titleExpanded: State<Boolean>,
    liked: () -> Boolean,
    extraMustRecord: () -> Boolean,
    headerBlur: @Composable BoxScope.(SharedScrollBehavior, GlassBackdrop) -> Unit,
    content: @Composable BoxScope.(SharedScrollBehavior, GlassBackdrop) -> Unit,
    overlay: @Composable BoxScope.(SharedScrollBehavior, GlassBackdrop) -> Unit,
) {
    DetailPageBackdrop(
        recordKey = listOf(detail, MuteStore.version, titleExpanded.value, liked()),
        overlayTopBar = false,
        extraMustRecord = extraMustRecord,
        headerBlur = headerBlur,
        content = content,
        overlay = overlay,
    )
}

/**
 * 内嵌评论区状态：`enabled` 读取放在本节点里，落定翻转 [contentReady] 时只重组评论区而不是整张详情页。
 */
@Composable
private fun rememberArtworkComments(
    detailId: Long,
    contentReady: State<Boolean>,
    existingState: InlineCommentsState,
): InlineCommentsState =
    rememberInlineComments(novel = false, id = detailId, enabled = contentReady.value, existingState = existingState)

/**
 * 「作者以上」整块：主图 / 分 P 缩略条 / 简介与操作。
 * 统一铺在白色（深色 #242424）背景块上，与下方落在页面底色上的作者区区分。
 */
@Composable
private fun DetailTopSection(
    detail: Illust,
    previewCoverUrl: String,
    pagerState: PagerState,
    pageRatios: MutableMap<Int, Float>,
    originResolver: ViewerOriginResolver,
    viewerHost: ViewerOverlayState,
    maxArtworkHeight: Dp,
    contentReady: State<Boolean>,
    detailLoading: Boolean,
    onArtworkLoaded: () -> Unit,
    onOpenViewer: (Illust, Int, Boolean) -> Unit,
    titleExpanded: MutableState<Boolean>,
    onOpenTag: (String) -> Unit,
    onScrollToTop: () -> Unit,
    onMediaHeight: (Int) -> Unit,
) {
    val topBackground = if (NexioTheme.isDark) Color(0xFF242424) else Color.White
    Column(
        modifier = Modifier
            .bleedArtwork(DetailHorizontalPadding)
            .background(topBackground),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        // ── 图片区：主图 + 缩略条，整块滑出屏幕后顶栏才出现 ──────────
        Column(
            modifier = Modifier.fillMaxWidth().onSizeChanged { onMediaHeight(it.height) },
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // ── 主图：多 P 可左右滑，点击进全屏 ─────────────────────────
            ArtworkHeader(
                modifier = Modifier.fillMaxWidth(),
                detail = detail,
                previewCoverUrl = previewCoverUrl,
                pagerState = pagerState,
                pageRatios = pageRatios,
                originResolver = originResolver,
                viewerHost = viewerHost,
                maxArtworkHeight = maxArtworkHeight,
                contentReady = contentReady,
                onArtworkLoaded = onArtworkLoaded,
                onOpenViewer = onOpenViewer,
            )
            if (detail.pageCount > 1) {
                ArtworkThumbnailStrip(
                    detail = detail,
                    pagerState = pagerState,
                    contentReady = contentReady,
                    modifier = Modifier.fillMaxWidth(),
                    onSelect = onScrollToTop,
                )
            }
        }
        DetailArtworkInfo(detail = detail, titleExpanded = titleExpanded, detailLoading = detailLoading, onOpenTag = onOpenTag)
    }
}

/**
 * 标题 / 简介 / 数据与 PID 操作行。
 * 标题展开状态在这里读取，折叠 / 展开只重组这一块，不带动主图与缩略条。
 */
@Composable
private fun DetailArtworkInfo(
    detail: Illust,
    titleExpanded: MutableState<Boolean>,
    detailLoading: Boolean,
    onOpenTag: (String) -> Unit,
) {
    val expanded = titleExpanded.value
    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboard.current
    val context = LocalContext.current
    val copyPid: () -> Unit = remember(scope, clipboard, detail.id) {
        {
            scope.launch {
                clipboard.setClipEntry(ClipEntry(ClipData.newPlainText("pid", detail.id.toString())))
            }
        }
    }
    val openInBrowser: () -> Unit = remember(context, detail) { { ExternalOpen.open(context, detail.worksUrl()) } }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = DetailHorizontalPadding)
            .padding(bottom = 14.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        ArtworkSummary(detail, expanded, detailLoading, onOpenTag) { titleExpanded.value = !titleExpanded.value }
        ArtworkStats(detail)
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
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
                onClick = openInBrowser,
                buttonSize = 40.dp,
                iconSize = 20.dp,
            )
            MuteActions(detail)
        }
    }
}

/** 作者行 + 紧贴其下的「作者的其他作品」横向列表；作品列表加载完成只重组这一块。 */
@Composable
private fun DetailAuthorSection(
    detail: Illust,
    authorWorks: State<List<Illust>>,
    onOpenUser: (Long) -> Unit,
    onOpenDetail: (Illust) -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        AuthorRow(
            userName = detail.userName,
            userId = detail.userId,
            onOpenUser = onOpenUser,
            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
        )
        val works = authorWorks.value
        if (works.isNotEmpty() && detail.userId > 0) {
            MoreFromArtist(
                works = works,
                onOpenArtist = { onOpenUser(detail.userId) },
                onOpenDetail = { work ->
                    DetailBrowse.setList(works)
                    onOpenDetail(work)
                },
                modifier = Modifier.bleedArtwork(DetailHorizontalPadding),
            )
        }
    }
}

/** 埋层恢复期间的轻量卡片占位：与 [IllustTile] 严格等高（同宽高比 + 同信息带高），确保网格滚动偏移零抖动。 */
@Composable
private fun RestoringIllustPlaceholder(illust: Illust) {
    val ratio = remember(illust.id, illust.width, illust.height) {
        if (illust.width > 0 && illust.height > 0) {
            (illust.width.toFloat() / illust.height.toFloat()).coerceIn(0.2f, 5f)
        } else {
            0.75f
        }
    }
    val scale = when (AppSettings.gridRowScale) {
        0 -> 0.85f
        2 -> 1.2f
        else -> 1.0f
    }
    val bandHeight = (if (AppSettings.gridColumns >= 4) 42.dp else 56.dp) * scale
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .continuousClip(20.dp)
            .background(NexioTheme.colorScheme.surfaceContainer),
    ) {
        Box(modifier = Modifier.fillMaxWidth().aspectRatio(ratio))
        Box(modifier = Modifier.fillMaxWidth().height(bandHeight))
    }
}

/** 相关推荐标题行：「换一批」只在列表滚到底且没有在翻页时露出。 */
@Composable
private fun DetailRelatedHeader(viewModel: DetailViewModel) {
    val loadingMore = viewModel.relatedLoadingMore
    val endReached = viewModel.relatedEndReached
    ArtworkSectionHeader(
        title = t(R.string.related_works),
        action = t(R.string.shuffle),
        onAction = if (endReached && !loadingMore) viewModel::refreshRelated else null,
        refresh = true,
    )
}

/** 相关推荐列表尾部：翻页中 / 失败重试 / 手动加载更多。 */
@Composable
private fun DetailRelatedTail(viewModel: DetailViewModel) {
    RelatedTail(
        loadingMore = viewModel.relatedLoadingMore,
        failed = viewModel.relatedFailed,
        endReached = viewModel.relatedEndReached,
        onLoadMore = viewModel::loadMoreRelated,
    )
}

/** 首屏相关推荐占位：加载中给进度提示，失败给重试，别让整块静默消失。 */
@Composable
private fun DetailRelatedPending(viewModel: DetailViewModel) {
    val failed = viewModel.relatedFailed
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        ArtworkSectionHeader(t(R.string.related_works))
        if (failed) {
            LoadFailure(title = t(R.string.local_ui_0099)) { viewModel.refreshRelated() }
        } else {
            LoadingNote(text = t(R.string.loading_related))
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
    if (failed) {
        RetryNote(onRetry = onLoadMore)
    }
}

/** 点赞需要网页登录时的提示弹窗；弹窗开关状态在本节点读取，不重组详情页其它层。 */
@Composable
private fun DetailLikeLoginDialog(
    prompt: MutableState<String?>,
    backdrop: GlassBackdrop,
    onOpenLogin: () -> Unit,
) {
    val message = prompt.value
    OverlayDialog(
        show = message != null,
        title = t(R.string.local_ui_0091),
        summary = message,
        onDismissRequest = { prompt.value = null },
        liquidGlassBackdrop = overlayDialogBackdrop(backdrop),
        renderInRootScaffold = false,
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            FlatTextButton(text = t(R.string.cancel), onClick = { prompt.value = null }, modifier = Modifier.weight(1f))
            FlatTextButton(
                text = t(R.string.sign_web),
                onClick = {
                    prompt.value = null
                    onOpenLogin()
                },
                colors = ButtonDefaults.textButtonColorsPrimary(),
                modifier = Modifier.weight(1f),
            )
        }
    }
}

/**
 * 底部玻璃操作栏：转场期间冻结首帧图层，落定后切回实时玻璃。
 * 收藏 / 点赞状态在本节点读取，状态变化只重组底栏。
 */
@Composable
private fun DetailBottomBarHost(
    detail: Illust,
    pagerState: PagerState,
    favorites: FavoritesStore,
    viewModel: DetailViewModel,
    contentReady: State<Boolean>,
    backdrop: GlassBackdrop,
    onLike: () -> Unit,
    onNotice: (String) -> Unit,
    onShare: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val liked = viewModel.liked
    val liking = viewModel.liking
    TransitionFrozenBar(
        contentReady = contentReady,
        modifier = modifier,
    ) {
        DetailBottomBar(
            detail = detail,
            pagerState = pagerState,
            favorites = favorites,
            backdrop = backdrop,
            liked = liked,
            liking = liking,
            onLike = onLike,
            onNotice = onNotice,
            onShare = onShare,
        )
    }
}

// ── 作品图与简介：主图、占位封面、分 P 缩略条、简介富文本 ─────────────────────────────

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
    commentCount = d.commentCount.takeIf { it > 0 } ?: illust.commentCount,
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

/** 去掉简介里的 HTML 标签（`illustComment` 是富文本，直接展示会看到 `<br />`）。 */
internal fun stripHtml(html: String): String =
    html.replace(brTagRegex, "\n")
        .replace(htmlTagRegex, "")
        .replace("&nbsp;", " ")
        .replace("&amp;", "&")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("&quot;", "\"")
        .replace(blankLinesRegex, "\n\n")
        .trim()

/** 作品宽高缺失或非法时兜底一个略偏竖的默认比例，避免主图画框算成 0 高。 */
internal fun fallbackArtworkRatio(width: Int, height: Int): Float =
    if (width > 0 && height > 0) width.toFloat() / height.toFloat() else 0.7f

@Composable
private fun ArtworkSummary(
    detail: Illust,
    expanded: Boolean,
    loading: Boolean,
    onOpenTag: (String) -> Unit,
    onToggle: () -> Unit,
) {
    val intro = remember(detail.comment) { stripHtml(detail.comment) }
    val hasContent = intro.isNotBlank() || detail.tags.isNotEmpty()
    var tagMenu by remember { mutableStateOf<String?>(null) }
    Column(Modifier.fillMaxWidth()) {
        ArtworkTitle(detail, expanded, onToggle.takeIf { hasContent || loading })
        if (!hasContent) {
            if (loading && expanded) {
                SkeletonParagraph(lines = 3, modifier = Modifier.padding(top = 8.dp))
            }
            return@Column
        }
        val translated = if (intro.isNotBlank()) {
            val official = remember(detail.captionTranslation) { stripHtml(detail.captionTranslation) }
            rememberTranslatedText(intro, official)
        } else {
            null
        }
        AnimatedVisibility(visible = expanded) {
            Column(Modifier.fillMaxWidth().padding(top = 6.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (translated != null) {
                    LinkedSelectableText(
                        text = translated.text,
                        style = NexioTheme.textStyles.body2,
                        color = NexioTheme.colorScheme.onSurface,
                    )
                    TranslatePill(state = translated)
                }
                if (detail.tags.isNotEmpty()) {
                    TagFlow(
                        tags = detail.tags,
                        translations = detail.tagTranslations,
                        onPick = onOpenTag,
                        onLongPress = { tagMenu = it },
                    )
                }
            }
        }
    }
    tagMenu?.let { tag -> TagActionSheet(tag) { tagMenu = null } }
}

/**
 * 主图区：多 P 横向翻页 + 页码角标；页码只在各自的小节点里读取。
 *
 * 多 P 作品用首图比例锁定画框高度（后续图片在固定高度内等比缩放），翻页时整页不跳动；
 * 单 P 直接渲染主图，省去嵌套 HorizontalPager 的 SubcomposeLayout 首帧测量。
 */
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

/**
 * 主图单页：占位封面 + 原图（动图换 [UgoiraPlayer]）。
 *
 * 两个节点：外层只负责登记未裁剪的屏幕矩形（看图器共享元素起点），内层按看图器会话显隐源图。
 * 清晰图就绪后移除底图，释放画笔与位图引用。
 */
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
    // 只要看图器会话还在（含打开、打开后、拖动退出和收回动画），详情页源图一律隐藏；
    // 只有看图器完全关闭后才恢复显示，避免转场期间出现重叠的源图。
    // 在组合阶段读取，保证点开那一帧源图就隐藏。
    val revealSource = viewerHost.session == null
    Box(
        modifier = artworkModifier.onGloballyPositioned { coords ->
            // 不能用 boundsInRoot()：它会被滚动容器裁剪，主图滑出屏幕一半时起点会被压回可见区域；
            // 用未裁剪的位置 + 尺寸，转场才能从图片真实位置（即使有一部分在屏幕外）开始。
            val position = coords.positionInRoot()
            originResolver.putContainer(
                page,
                Rect(
                    position.x,
                    position.y,
                    position.x + coords.size.width,
                    position.y + coords.size.height,
                ),
            )
        },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = if (revealSource) 1f else 0f },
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

/** 主图占位封面：卡片里加载过的封面优先复用，否则在主图与 540 缩略图之间按设置选择。 */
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
            // 只复用达到 540 缩略图级别的位图；更小的图交给 AsyncImage 按正常尺寸重新解码。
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

/** 分 P 缩略条：每个缩略图只在选中状态变化时重组；点击先回到页面顶部再切到该页。 */
@Composable
private fun ArtworkThumbnailStrip(
    detail: Illust,
    pagerState: PagerState,
    contentReady: State<Boolean>,
    modifier: Modifier = Modifier,
    onSelect: () -> Unit,
) {
    val strip = rememberLazyListState()
    val scope = rememberCoroutineScope()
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
    val pickPage: (Int) -> Unit = remember(scope, pagerState, onSelect) {
        { index ->
            onSelect()
            scope.launch { pagerState.animateScrollToPage(index) }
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
                onPick = pickPage,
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
    onPick: (Int) -> Unit,
    pagerState: PagerState,
    contentReady: State<Boolean>,
) {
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
            ) { onPick(index) },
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

// ── 详情页的副作用与性能敏感小节点 ──────────────────────────────────────────────────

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
    viewModel: DetailViewModel,
    contentReady: State<Boolean>,
    recordHistory: Boolean,
) {
    val ready = contentReady.value

    // 只记作品类型，不记作品 id、标题与作者；记录存在 ViewModel 里，埋层重挂不重复统计。
    LaunchedEffect(detail.id, ready) {
        if (ready && !viewModel.analyticsLogged) {
            viewModel.analyticsLogged = true
            FeatureLog.trace("详情", "open", "type=${detail.type} id=${detail.id}")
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
    // 指纹存在 ViewModel 里：埋层后台预恢复时跳过重复写入，避免打乱浏览历史顺序并省去无谓写盘。
    LaunchedEffect(detail.id, detail.title, detail.userId, detail.thumbUrl, detail.tags, detail.pageCount, ready, recordHistory) {
        if (ready && recordHistory && detail.title.isNotBlank()) {
            // pageCount 一并进指纹：初始列表条目可能只有缺省 1，详情补齐更多页后要再记一次。
            val historyKey = listOf(detail.id, detail.title, detail.userId, detail.thumbUrl, detail.tags, detail.pageCount)
            if (viewModel.lastRecordedHistoryKey != historyKey) {
                viewModel.lastRecordedHistoryKey = historyKey
                HistoryStore.record(
                    HistoryKind.Artwork,
                    detail.id.toString(),
                    detail.title,
                    detail.thumbUrl,
                    detail.userId,
                    detail.tags,
                    detail.pageCount,
                )
            }
        }
    }
}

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

/** 详情页自己的系统栏样式；看图器退出后重置一次，避免沿用看图器的沉浸 / 图标颜色。 */
@Composable
private fun DetailSystemBars(lightStatusIcons: Boolean, viewerHost: ViewerOverlayState) {
    val viewerActive = viewerHost.session != null
    ArtworkSystemBars(lightStatusIcons = lightStatusIcons, resetKey = viewerActive)
}

/**
 * 系统栏层：滚过主图后切换状态栏图标明暗。
 * 状态在本节点读取，滚动阈值变化只重组这一小块，不带动整页。
 */
@Composable
private fun DetailSystemBarsHost(pastArtwork: State<Boolean>, viewerHost: ViewerOverlayState) {
    DetailSystemBars(lightStatusIcons = !pastArtwork.value || NexioTheme.isDark, viewerHost = viewerHost)
}

/**
 * 顶栏层：滚过主图后切换为折叠标题 + 玻璃材质。
 * [pastArtwork] 在调用 [ArtworkTopBar] 前于本节点读取，滚动阈值变化只重组顶栏，不重组下方列表与浮层。
 */
@Composable
private fun DetailTopBarHost(
    title: String,
    pastArtwork: State<Boolean>,
    material: TopBarMaterialState,
    backdrop: GlassBackdrop,
    actionsAlpha: () -> Float,
    onBack: () -> Unit,
    onOpenSearch: () -> Unit,
    onReturnToTop: () -> Unit,
    onViewCover: (() -> Unit)?,
    onTranslate: (() -> Unit)?,
) {
    ArtworkTopBar(
        title = title,
        pastArtwork = pastArtwork.value,
        material = material,
        backdrop = backdrop,
        actionsAlpha = actionsAlpha,
        onBack = onBack,
        onOpenSearch = onOpenSearch,
        onReturnToTop = onReturnToTop,
        onViewCover = onViewCover,
        onTranslate = onTranslate,
    )
}
