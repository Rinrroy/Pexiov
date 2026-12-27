package com.nexio.pixiv.ui.screens

import android.content.ClipData
import android.content.Intent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitLongPressOrCancellation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridState
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import coil.imageLoader
import coil.memory.MemoryCache
import coil.request.ImageRequest
import com.haooz.nexioui.button.ButtonDefaults
import com.haooz.nexioui.button.FlatTextButton
import com.haooz.nexioui.card.Card
import com.haooz.nexioui.icon.NexioIcons
import com.haooz.nexioui.icon.basic.Search
import com.haooz.nexioui.icon.extended.ChevronBackward
import com.haooz.nexioui.icon.extended.Favorites
import com.haooz.nexioui.icon.extended.FavoritesFill
import com.haooz.nexioui.icon.extended.Link
import com.haooz.nexioui.icon.extended.Share
import com.haooz.nexioui.icon.extended.Translate
import com.haooz.nexioui.iconbutton.IconButton
import com.haooz.nexioui.navstack.LocalContentFrozen
import com.haooz.nexioui.navstack.LocalPageVisible
import com.haooz.nexioui.overlaydialog.NexioPopupHost
import com.haooz.nexioui.progressiveblurtopbar.ProgressiveBlurTopBar
import com.haooz.nexioui.scaffold.Scaffold
import com.haooz.nexioui.scrolledge.scrollEdge
import com.haooz.nexioui.smalltitle.SmallTitle
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.textbutton.TextButton
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.nexioui.topappbar.CollapsibleTopAppBar
import com.haooz.nexioui.topappbar.collapsibleTopInset
import com.haooz.nexioui.topbarmaterial.LocalTopBarMaterial
import com.haooz.softglass.backdrop.GlassBackdrop
import com.haooz.softglass.shape.continuousClip
import com.nexio.pixiv.R
import com.nexio.pixiv.data.Analytics
import com.nexio.pixiv.data.AppSettings
import com.nexio.pixiv.data.ContentFilter
import com.nexio.pixiv.data.FavoritesStore
import com.nexio.pixiv.data.HistoryKind
import com.nexio.pixiv.data.HistoryStore
import com.nexio.pixiv.data.I18n.t
import com.nexio.pixiv.data.Illust
import com.nexio.pixiv.data.MuteStore
import com.nexio.pixiv.data.PixivRepository
import com.nexio.pixiv.data.SeriesApi
import com.nexio.pixiv.data.SeriesRef
import com.nexio.pixiv.data.SeriesStore
import com.nexio.pixiv.ui.DetailViewModel
import com.nexio.pixiv.ui.components.AuthorRow
import com.nexio.pixiv.ui.components.CommentDialogs
import com.nexio.pixiv.ui.components.DetailPageBackdrop
import com.nexio.pixiv.ui.components.ExpandToggle
import com.nexio.pixiv.ui.components.IllustTile
import com.nexio.pixiv.ui.components.InlineCommentsSection
import com.nexio.pixiv.ui.components.StatPill
import com.nexio.pixiv.ui.components.TagFlow
import com.nexio.pixiv.ui.components.TranslatePill
import com.nexio.pixiv.ui.components.UgoiraPlayer
import com.nexio.pixiv.ui.components.documentTopBarBlurHeight
import com.nexio.pixiv.ui.components.formatCount
import com.nexio.pixiv.ui.components.rememberCommentComposerState
import com.nexio.pixiv.ui.components.rememberInlineComments
import com.nexio.pixiv.ui.components.rememberTranslatedText
import com.nexio.pixiv.ui.morph.hiddenWhileMorphSource
import com.nexio.pixiv.ui.morph.morphSourceBounds
import com.nexio.pixiv.ui.morph.rememberMorphSourceBounds
import kotlin.math.roundToInt
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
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

/**
 * 作品二级预览页。
 *
 * 结构（自上而下）：多 P 主图（可左右滑）→ 浏览 / 收藏 / 点赞数据卡 → 标题 · 作者 · 标签 ·
 * PID · 简介 → 系列连读 → 保存 → 作者其他作品 → 相关推荐。
 * 底部常驻操作栏：下载 / 浏览器打开 / 分享（玻璃圆钮，采内容层）+ 主按钮在「查看大图」与
 * 「回顶」之间随滚动粘滞切换。
 */
@Composable
fun DetailScreen(
    illust: Illust,
    isReady: () -> Boolean,
    favorites: FavoritesStore,
    onBack: () -> Unit,
    onOpenViewer: (Illust, Int, Boolean) -> Unit,
    onOpenSeries: (SeriesRef) -> Unit,
    onOpenDownloads: () -> Unit,
    onOpenDetail: (Illust) -> Unit = {},
    onOpenUser: (Long) -> Unit = {},
    onOpenTag: (String) -> Unit = {},
    /** 顶栏搜索入口：压一页搜索页在详情之上，返回时回到详情。 */
    onOpenSearch: () -> Unit = {},
    /** 打开完整评论区页（详情内嵌区块的「查看更多」）。 */
    onOpenComments: () -> Unit = {},
    /** 网页登录态缺失时压登录页。 */
    onOpenLogin: () -> Unit = {},
    modifier: Modifier = Modifier,
    recordHistory: Boolean = true,
) {
    // 二级页在主屏 Scaffold 外，下载弹窗必须挂到这个全屏宿主。
    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = Color.Transparent,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        popupHost = { NexioPopupHost() },
    ) {
        DetailContent(
            illust = illust,
            isReady = isReady,
            favorites = favorites,
            onBack = onBack,
            onOpenViewer = onOpenViewer,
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

@Composable
private fun DetailContent(
    illust: Illust,
    isReady: () -> Boolean,
    favorites: FavoritesStore,
    onBack: () -> Unit,
    onOpenViewer: (Illust, Int, Boolean) -> Unit,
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
        viewModel.onTransitionSettled()
        contentReady.value = true
    }
    val detail = viewModel.detail
    var saveNotice by remember(illust.id) { mutableStateOf<String?>(null) }
    var noticeJob by remember { mutableStateOf<Job?>(null) }
    // 标题 · 作者 · 标签 · PID · 简介 卡片默认折叠，只露标题与作者行，点蓝字「展开」再摊开；
    // 设置里开了「详情页默认展开」就直接摊开
    var infoExpanded by remember(illust.id) { mutableStateOf(AppSettings.detailDefaultExpanded) }
    val barTitle = remember(detail.title) { shortenForTopBar(detail.title) }

    if (MuteStore.hidden(detail.id, detail.userId, detail.tags)) {
        Column(
            modifier = Modifier.fillMaxSize().padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            NexioText(text = t(R.string.this_work_muted))
            MuteActions(detail)
            FlatTextButton(text = t(R.string.back), onClick = onBack)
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
        ContentFilter.visible(recommendations).distinctBy { it.id }
    }
    val authorWorks = remember(
        otherWorks,
        MuteStore.version,
        AppSettings.r18Enabled,
        AppSettings.r18gEnabled,
        AppSettings.showAi,
    ) {
        ContentFilter.visible(otherWorks).distinctBy { it.id }
    }

    // 详情页内嵌评论区（作者的其他作品下面、相关推荐上面，同官方布局）：转场落定后再拉前 3 条
    val inlineComments = rememberInlineComments(novel = false, id = detail.id, enabled = contentReady.value)
    // 写评论 / 回复 / 贴纸 / 删除 的弹层状态（弹层在 overlay 里画）
    val commentComposer = rememberCommentComposerState()
    val context = LocalContext.current

    fun showSaveNotice(message: String) {
        noticeJob?.cancel()
        saveNotice = message
        noticeJob = scope.launch {
            delay(3000)
            saveNotice = null
        }
    }

    val gridState = rememberLazyStaggeredGridState()
    // 横屏（含手机横屏与平板横屏）：主图按宽度铺满会被 aspectRatio 拉得很高（一张 3:4 的图
    // 在 800dp 宽的横屏里高达 1066dp，首屏只看得到图、看不到任何信息），这里把主图高度限制在
    // 可视高度以内，保持原比例缩放（居中留边），信息卡与主图同屏可见 —— MGAide 横屏适配的同一思路。
    val windowForm = com.nexio.pixiv.ui.components.rememberPexiovWindowForm()
    val windowDp = with(LocalDensity.current) {
        LocalWindowInfo.current.containerSize.height.toDp()
    }
    val maxArtworkHeight = if (windowForm.isPhoneLandscape || windowForm.isWideUi) {
        (windowDp * 0.62f).coerceAtLeast(200.dp)
    } else {
        Dp.Unspecified
    }
    val pagerState = rememberPagerState(pageCount = { detail.pageCount.coerceAtLeast(1) })
    // 多页作品每页比例可能不同：图片加载成功后按该页真实比例占位，避免被裁或留大白边
    val pageRatios = remember(detail.id) { mutableStateMapOf<Int, Float>() }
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
        recordKey = listOf(detail, MuteStore.version),
        extraMustRecord = backdropMustRecord,
        content = { scrollBehavior, _ ->
            LazyVerticalStaggeredGrid(
                columns = StaggeredGridCells.Fixed(2),
                state = gridState,
                modifier = Modifier
                    .fillMaxSize()
                    .scrollEdge(gridState, scrollBehavior)
                    .collapsibleTopInset(scrollBehavior)
                    .nestedScroll(scrollBehavior.nestedScrollConnection)
                    .padding(horizontal = 16.dp),
                contentPadding = PaddingValues(top = subPageTopPadding(hasSmallTitle = false), bottom = 200.dp),
                verticalItemSpacing = 10.dp,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                // ── 主图：多 P 可左右滑，点击进全屏 ─────────────────────────
                item(key = "artwork", span = StaggeredGridItemSpan.FullLine) {
                    ArtworkHeader(
                        detail = detail,
                        pagerState = pagerState,
                        pageRatios = pageRatios,
                        maxArtworkHeight = maxArtworkHeight,
                        contentReady = contentReady,
                        onArtworkLoaded = { artworkVersion.intValue++ },
                        onOpenViewer = onOpenViewer,
                    )
                }

                // 分 P 缩略条（多 P 才有），点一下跳对应页
                if (detail.pageCount > 1) {
                    item(key = "artwork-thumbs", span = StaggeredGridItemSpan.FullLine) {
                        ArtworkThumbnailStrip(
                            detail = detail,
                            pagerState = pagerState,
                            contentReady = contentReady,
                        )
                    }
                }

                // ── 数据卡：浏览 / 收藏 / 点赞 + 类型 · 比例 · 时间 ─────────
                item(span = StaggeredGridItemSpan.FullLine) {
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceEvenly,
                            ) {
                                StatPill(value = formatCount(detail.viewCount), label = t(R.string.browse))
                                StatPill(value = formatCount(detail.bookmarkCount), label = t(R.string.bookmark))
                                if (detail.likeCount > 0) {
                                    StatPill(value = formatCount(detail.likeCount), label = t(R.string.like_work))
                                }
                            }
                            val meta = buildList {
                                add(detail.typeLabel)
                                add("${detail.width}×${detail.height}")
                                detail.createDateLabel.takeIf { it.isNotEmpty() }?.let { add(it) }
                                detail.ratingLabel?.let { add(it) }
                                if (detail.aiType == 2) add(t(R.string.ai_generated))
                            }.joinToString(" · ")
                            NexioText(
                                text = meta,
                                style = NexioTheme.textStyles.footnote2,
                                color = NexioTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }

                // ── 标题 · 作者 · 标签 · PID · 简介 ─────────────────────────
                item(span = StaggeredGridItemSpan.FullLine) {
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            NexioText(text = detail.title, style = NexioTheme.textStyles.headline1)
                            AuthorRow(
                                userName = detail.userName,
                                userId = detail.userId,
                                meta = if (detail.userId > 0) "" else t(R.string.unknown_uid),
                                onOpenUser = onOpenUser,
                            )
                            if (infoExpanded) {
                                TagFlow(
                                    tags = detail.tags,
                                    translations = detail.tagTranslations,
                                    onPick = onOpenTag,
                                )
                                // PID：点一下或长按复制
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    NexioText(
                                        text = "PID ${detail.id}",
                                        style = NexioTheme.textStyles.footnote2,
                                        color = NexioTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.weight(1f).pointerInput(detail.id) {
                                            detectTapGestures(
                                                onLongPress = {
                                                    scope.launch {
                                                        clipboard.setClipEntry(
                                                            ClipEntry(ClipData.newPlainText("pid", detail.id.toString())),
                                                        )
                                                    }
                                                },
                                                onTap = {
                                                    scope.launch {
                                                        clipboard.setClipEntry(
                                                            ClipEntry(ClipData.newPlainText("pid", detail.id.toString())),
                                                        )
                                                    }
                                                },
                                            )
                                        },
                                    )
                                    MuteActions(detail)
                                }
                                val intro = remember(detail.comment) { stripHtml(detail.comment) }
                                if (intro.isNotEmpty()) {
                                    // pixiv 官方简介译文（有就优先用，没有走谷歌）
                                    val officialCaption = remember(detail.captionTranslation) {
                                        stripHtml(detail.captionTranslation)
                                    }
                                    val introText = rememberTranslatedText(intro, officialCaption)
                                    NexioText(
                                        text = introText.text,
                                        style = NexioTheme.textStyles.footnote1,
                                        color = NexioTheme.colorScheme.onSurface,
                                        maxLines = 6,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    TranslatePill(state = introText)
                                }
                            }
                            // 只有标题 + 作者行露在外面，其余收起来；蓝字切换（整行都能点，不用瞄准字）
                            ExpandToggle(
                                expanded = infoExpanded,
                                onToggle = { infoExpanded = !infoExpanded },
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                }

                if (series != null) {
                    item(key = "series", span = StaggeredGridItemSpan.FullLine) {
                        DetailSeriesCard(detail, series, repository, onOpenSeries, onOpenDetail)
                    }
                }

                // 保存入口统一收到左下角圆钮，这里只保留「开始阅读」（多 P 时）
                if (detail.pageCount > 1) {
                    item(span = StaggeredGridItemSpan.FullLine) {
                        FlatTextButton(
                            text = t(R.string.start_reading_pages, detail.pageCount),
                            onClick = { onOpenViewer(detail, pagerState.currentPage, false) },
                            colors = ButtonDefaults.textButtonColorsPrimary(),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }

                if (detail.type == 1 || com.nexio.pixiv.data.MangaTags.anyManga(detail.tags)) {
                    item(key = "manga-translate-hint", span = StaggeredGridItemSpan.FullLine) {
                        NexioText(
                            text = t(R.string.manga_translation_hint),
                            style = NexioTheme.textStyles.footnote1,
                            color = NexioTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 4.dp),
                        )
                    }
                }

                // ── 作者的其他作品 ─────────────────────────────────────────
                if (authorWorks.isNotEmpty()) {
                    item(span = StaggeredGridItemSpan.FullLine) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            SmallTitle(text = t(R.string.more_by_this_artist), modifier = Modifier.weight(1f))
                            FlatTextButton(
                                text = t(R.string.all),
                                onClick = { if (detail.userId > 0) onOpenUser(detail.userId) },
                            )
                        }
                    }
                    item(span = StaggeredGridItemSpan.FullLine) {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(authorWorks, key = { it.id }) { work ->
                                val morphBounds = rememberMorphSourceBounds(14f)
                                AsyncImage(
                                    model = work.coverUrl,
                                    contentDescription = work.title,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .width(96.dp)
                                        .aspectRatio(0.72f)
                                        .hiddenWhileMorphSource(work.id)
                                        .morphSourceBounds(morphBounds)
                                        .continuousClip(14.dp)
                                        .pointerInput(work.id) {
                                            detectTapGestures {
                                                morphBounds.register(work.id)
                                                onOpenDetail(work)
                                            }
                                        },
                                )
                            }
                        }
                    }
                }

                // ── 评论（参考官方布局：作者的其他作品下方、相关推荐上方） ─────────
                item(key = "comments", span = StaggeredGridItemSpan.FullLine) {
                    InlineCommentsSection(
                        state = inlineComments,
                        onAddComment = { commentComposer.open(null) },
                        onReply = { target -> commentComposer.open(target) },
                        onDelete = { target -> commentComposer.askDelete(target) },
                        onOpenAll = onOpenComments,
                        collapsible = AppSettings.detailCommentsCollapsed,
                    )
                }

                // ── 相关推荐 ───────────────────────────────────────────────
                if (related.isNotEmpty()) {
                    item(key = "related-title", span = StaggeredGridItemSpan.FullLine) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(end = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            SmallTitle(text = t(R.string.related_works))
                            if (!relatedLoadingMore && relatedEndReached) {
                                FlatTextButton(
                                    text = t(R.string.shuffle),
                                    onClick = { viewModel.refreshRelated() },
                                    textColor = NexioTheme.colorScheme.primary,
                                )
                            }
                        }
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
                            SmallTitle(text = t(R.string.related_works))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                NexioText(
                                    text = t(if (viewModel.relatedFailed) R.string.related_load_failed else R.string.loading_related),
                                    style = NexioTheme.textStyles.footnote1,
                                    color = NexioTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.weight(1f),
                                )
                                if (viewModel.relatedFailed) {
                                    FlatTextButton(
                                        text = t(R.string.retry),
                                        onClick = { viewModel.refreshRelated() },
                                        textColor = NexioTheme.colorScheme.primary,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        overlay = { scrollBehavior, backdrop ->
            val material = checkNotNull(LocalTopBarMaterial.current)
            CommentDialogs(
                state = commentComposer,
                novel = false,
                workId = detail.id,
                backdrop = backdrop,
                onPosted = { inlineComments.refresh() },
                onDeleted = { inlineComments.refresh() },
                onOpenLogin = onOpenLogin,
            )
            ProgressiveBlurTopBar(
                backdrop = backdrop,
                height = documentTopBarBlurHeight(),
                tintIntensity = 0.12f,
                // 只在内容结构变化时换采样键；连续滚动由 sampleTrack 在绘制期驱动，不能订阅滚动状态。
                resampleKey = detail.id.hashCode(),
                sampleTrack = {
                    scrollBehavior.state.heightOffset + scrollBehavior.edge.scrolledPx +
                        scrollBehavior.edge.overScrollPx
                },
                modifier = Modifier.align(Alignment.TopCenter),
            ) {
                CollapsibleTopAppBar(
                    title = barTitle,
                    largeTitle = barTitle,
                    // 顶栏右侧有两颗圆钮（搜索 + 收藏）：库里标题按整屏居中排，只留对称边距时长标题会压到搜索钮上。
                    // 左右不对称留白（左 18dp / 右 66dp，差 48dp = 右侧比左侧多出的那颗 42dp 圆钮 + 6dp 间距）
                    // 把标题文字的中心挪到「返回」和右侧两颗钮之间的空白正中，可用宽度也一并收进这段空白里。
                    titleModifier = Modifier.padding(start = 18.dp, end = 66.dp),
                    scrollBehavior = scrollBehavior,
                    materialState = material,
                    startAction = { backdropAlpha, shadowAlpha ->
                        IconButton(
                            onClick = onBack,
                            backdrop = backdrop,
                            icon = NexioIcons.ChevronBackward,
                            contentDescription = t(R.string.back),
                            performHapticFeedback = false,
                            iconSize = 25.dp,
                            iconOffset = DpOffset(x = (-2).dp, y = 0.dp),
                            backdropAlpha = backdropAlpha,
                            shadowAlpha = shadowAlpha,
                        )
                    },
                    endAction = { backdropAlpha, shadowAlpha ->
                        // 搜索与收藏两颗玻璃钮挨得近（6dp < 融球距离），关掉这一组的融球避免粘成一颗
                        com.haooz.softglass.melt.GlassMeltGroup(
                            config = com.haooz.softglass.melt.GlassMeltConfig(enabled = false),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                IconButton(
                                    onClick = onOpenSearch,
                                    backdrop = backdrop,
                                    icon = NexioIcons.Basic.Search,
                                    contentDescription = t(R.string.search),
                                    performHapticFeedback = false,
                                    iconSize = 22.dp,
                                    backdropAlpha = backdropAlpha,
                                    shadowAlpha = shadowAlpha,
                                )
                                BookmarkTopBarButton(
                                    detail = detail,
                                    favorites = favorites,
                                    backdrop = backdrop,
                                    backdropAlpha = backdropAlpha,
                                    shadowAlpha = shadowAlpha,
                                )
                            }
                        }
                    },
                )
            }

            // 保存提示：浮在底部栏上方，几秒后自己收走
            AnimatedVisibility(
                visible = saveNotice != null,
                enter = fadeIn() + slideInVertically { it / 2 },
                exit = fadeOut() + slideOutVertically { it / 2 },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(bottom = 84.dp, start = 24.dp, end = 24.dp),
            ) {
                Card {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        NexioText(text = "🐾", style = NexioTheme.textStyles.body1)
                        NexioText(
                            text = saveNotice.orEmpty(),
                            style = NexioTheme.textStyles.footnote1,
                            color = NexioTheme.colorScheme.onSurface,
                        )
                    }
                }
            }

            // 底部操作栏：底色铺到屏幕底边（否则内容会从栏下沿漏出来），
            // 圆钮采内容层（在 overlay 里，安全）；主按钮粘滞「查看大图 ↔ 回顶」。
            // 转场动画期间整栏固化成一帧位图（见 TransitionFrozenBar）：玻璃模糊 / 运行时着色器逐帧重绘太贵，
            // 而转场期间栏内容静态不变，贴图与实时渲染像素一致；落定后恢复真实控件（可点、玻璃实时采样）。
            TransitionFrozenBar(
                contentReady = contentReady,
                modifier = Modifier.align(Alignment.BottomCenter),
            ) {
                DetailBottomBar(
                    detail = detail,
                    pagerState = pagerState,
                    gridState = gridState,
                    backdrop = backdrop,
                    onNotice = ::showSaveNotice,
                    onOpenDownloads = onOpenDownloads,
                    onOpenViewer = onOpenViewer,
                )
            }
        },
    )
}

/**
 * 转场（一镜到底 / 页面推入）动画期间把底部操作栏的渲染结果固化成一帧位图：
 * - 未落定且位图未就绪：录进 [GraphicsLayer] 并直接画（录层 → 下一帧栅格化）；
 * - 未落定且位图就绪：只画位图（单次贴图，不再逐帧跑玻璃着色器 / 模糊）；
 * - 落定后：直接画实时内容并释放位图。
 *
 * 位图按栏自身尺寸（整宽 × 栏高）栅格化，等尺寸贴回原位，观感与实时渲染一致。
 */
@Composable
private fun TransitionFrozenBar(
    contentReady: State<Boolean>,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val ready = contentReady.value
    val layer = rememberGraphicsLayer()
    // 以 contentReady 实例为 key：同一详情页复用同一个 State，换作品（新 State）时位图自然失效重录
    var frozen by remember(contentReady) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(contentReady, ready) {
        if (ready) {
            frozen = null
            return@LaunchedEffect
        }
        // 等两帧：第一帧 draw 把操作栏录进 layer，之后再栅格化
        withFrameNanos { }
        withFrameNanos { }
        if (frozen == null) {
            frozen = runCatching { layer.toImageBitmap() }.getOrNull()
        }
    }
    Box(
        modifier = modifier.drawWithContent {
            val bitmap = frozen
            when {
                ready -> drawContent()
                bitmap != null -> drawImage(
                    image = bitmap,
                    srcOffset = IntOffset.Zero,
                    srcSize = IntSize(bitmap.width, bitmap.height),
                    dstOffset = IntOffset.Zero,
                    dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt()),
                    filterQuality = FilterQuality.Low,
                )
                else -> {
                    layer.record { this@drawWithContent.drawContent() }
                    drawLayer(layer)
                }
            }
        },
    ) {
        content()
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
    detail: Illust,
    pagerState: PagerState,
    pageRatios: MutableMap<Int, Float>,
    maxArtworkHeight: Dp,
    contentReady: State<Boolean>,
    onArtworkLoaded: () -> Unit,
    onOpenViewer: (Illust, Int, Boolean) -> Unit,
) {
    Box {
        Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            HorizontalPager(
                state = pagerState,
                modifier = Modifier.fillMaxWidth(),
                // 预取相邻页：横滑到下一页时封面与主图已在加载 / 命中缓存，减少白屏等待。
                beyondViewportPageCount = 1,
            ) { page ->
                ArtworkPage(
                    detail = detail,
                    page = page,
                    pageRatios = pageRatios,
                    ratio = pageRatios[page] ?: fallbackArtworkRatio(detail.width, detail.height),
                    maxArtworkHeight = maxArtworkHeight,
                    contentReady = contentReady,
                    onArtworkLoaded = onArtworkLoaded,
                    onOpenViewer = onOpenViewer,
                )
            }
        }
        if (detail.pageCount > 1) {
            ArtworkPageBadge(
                pagerState = pagerState,
                pageCount = detail.pageCount,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(8.dp)
                    .continuousClip(10.dp)
                    .background(Color.Black.copy(alpha = 0.42f))
                    .padding(horizontal = 8.dp, vertical = 3.dp),
            )
        }
    }
}

@Composable
private fun ArtworkPage(
    detail: Illust,
    page: Int,
    pageRatios: MutableMap<Int, Float>,
    ratio: Float,
    maxArtworkHeight: Dp,
    contentReady: State<Boolean>,
    onArtworkLoaded: () -> Unit,
    onOpenViewer: (Illust, Int, Boolean) -> Unit,
) {
    val ready = contentReady.value
    val context = LocalContext.current
    // 横屏：限高后按原比例缩放（主图宽度 = 限高 × 原比例，居中），竖屏保持铺满宽度
    val artwork = if (maxArtworkHeight != Dp.Unspecified) {
        Modifier
            .heightIn(max = maxArtworkHeight)
            .aspectRatio(ratio)
            .continuousClip(20.dp)
    } else {
        Modifier.fillMaxWidth().aspectRatio(ratio).continuousClip(20.dp)
    }
    val artworkModifier = artwork.pointerInput(detail, page) {
        detectTapGestures { onOpenViewer(detail, page, false) }
    }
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
        modifier = artworkModifier.background(NexioTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)),
        contentAlignment = Alignment.Center,
    ) {
        if (!masterReady) {
            ArtworkCover(detail, page, masterModel, masterFailed)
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
                        val loaded = w.toFloat() / h
                        if (loaded != fallbackArtworkRatio(detail.width, detail.height)) pageRatios[page] = loaded
                    }
                    onArtworkLoaded()
                },
            )
        }
    }
}

@Composable
private fun ArtworkCover(
    detail: Illust,
    page: Int,
    masterModel: String,
    masterFailed: Boolean,
) {
    // 高清封面与主图同址时由主图直接复用列表缓存，加载失败再尝试小图。动图仍要保留封面。
    val useMaster = page == 0 && AppSettings.masterImage && !masterFailed
    val url = remember(masterModel, page, useMaster) {
        if (useMaster) masterModel else detail.pageUrl(page, thumb = true)
    }
    if (url.isBlank() || (!detail.isUgoira && url == masterModel)) return
    // 列表已显示过的预览无需再按详情页宽度加载一遍，直到主图就绪前直接用这张小图。
    val context = LocalContext.current
    val cover = remember(context, url) {
        context.imageLoader.memoryCache?.get(MemoryCache.Key(url))?.bitmap?.let {
            BitmapPainter(it.asImageBitmap())
        }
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

@Composable
private fun ArtworkPageBadge(
    pagerState: PagerState,
    pageCount: Int,
    modifier: Modifier = Modifier,
) {
    val current by remember(pagerState) { derivedStateOf { pagerState.currentPage } }
    NexioText(
        text = "${current + 1}/$pageCount",
        style = NexioTheme.textStyles.footnote2,
        color = NexioTheme.colorScheme.onSurface,
        modifier = modifier,
    )
}

/** 分 P 缩略条：每个缩略图只在选中状态变化时重组。 */
@Composable
private fun ArtworkThumbnailStrip(
    detail: Illust,
    pagerState: PagerState,
    contentReady: State<Boolean>,
) {
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(detail.pageCount, key = { it }) { index ->
            ArtworkThumbnail(
                detail = detail,
                index = index,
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
    pagerState: PagerState,
    contentReady: State<Boolean>,
) {
    val scope = rememberCoroutineScope()
    val selected by remember(pagerState, index) { derivedStateOf { pagerState.currentPage == index } }
    val ready = contentReady.value
    val thumbUrl = remember(detail.masterUrl, detail.coverUrl, detail.thumbUrl, index) {
        detail.pageUrl(index, thumb = true)
    }
    AsyncImage(
        model = if (ready) thumbUrl else null,
        contentDescription = t(R.string.page_number, index + 1),
        contentScale = ContentScale.Crop,
        modifier = Modifier
            .size(60.dp)
            .continuousClip(12.dp)
            .then(
                if (selected) {
                    Modifier.clip(RoundedCornerShape(12.dp))
                } else {
                    Modifier
                },
            )
            .pointerInput(index) {
                detectTapGestures {
                    scope.launch { pagerState.animateScrollToPage(index) }
                }
            },
    )
}

private fun fallbackArtworkRatio(width: Int, height: Int): Float =
    if (width > 0 && height > 0) width.toFloat() / height.toFloat() else 0.7f

/** 底部操作栏：独立节点读取滚动阈值与转场冻结状态，避免滚动时重组整页 overlay。 */
@Composable
private fun DetailBottomBar(
    detail: Illust,
    pagerState: PagerState,
    gridState: LazyStaggeredGridState,
    backdrop: GlassBackdrop,
    onNotice: (String) -> Unit,
    onOpenDownloads: () -> Unit,
    onOpenViewer: (Illust, Int, Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    // 主按钮粘滞：滚过首屏说明看过了，主按钮切成「回顶」
    val scrolled by remember(gridState) {
        derivedStateOf { gridState.firstVisibleItemIndex > 0 || gridState.firstVisibleItemScrollOffset > 240 }
    }
    // 转场期间把操作栏合成一次，按钮下方采样内容变化时仍正常重绘。
    val sliding = LocalContentFrozen.current
    Box(
        modifier = modifier
            .graphicsLayer {
                compositingStrategy = if (sliding) CompositingStrategy.Offscreen else CompositingStrategy.Auto
            }
            .fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            DetailDownloadButton(
                detail = detail,
                page = { pagerState.currentPage },
                backdrop = backdrop,
                onNotice = onNotice,
                onOpenDownloads = onOpenDownloads,
            )
            IconButton(
                onClick = {
                    // 没有浏览器可接管时不该崩，失败就静默
                    com.nexio.pixiv.data.ExternalOpen.open(context, detail.worksUrl())
                },
                backdrop = backdrop,
                icon = NexioIcons.Link,
                contentDescription = t(R.string.open_browser),
            )
            IconButton(
                onClick = {
                    try {
                        val send = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_TEXT, detail.shareText())
                        }
                        context.startActivity(Intent.createChooser(send, t(R.string.share_work)))
                    } catch (_: android.content.ActivityNotFoundException) {
                    }
                },
                backdrop = backdrop,
                icon = NexioIcons.Share,
                contentDescription = t(R.string.share),
            )
            if (detail.type == 1 || com.nexio.pixiv.data.MangaTags.anyManga(detail.tags)) {
                IconButton(
                    onClick = { onOpenViewer(detail, pagerState.currentPage, true) },
                    backdrop = backdrop,
                    icon = NexioIcons.Translate,
                    contentDescription = t(R.string.manga_translation),
                )
            }
            Box(modifier = Modifier.weight(1f)) {
                TextButton(
                    text = when {
                        scrolled -> t(R.string.back_top)
                        detail.isUgoira -> t(R.string.view_cover)
                        else -> t(R.string.view_full_image)
                    },
                    backdrop = backdrop,
                    primary = true,
                    onClick = {
                        if (scrolled) {
                            scope.launch { gridState.animateScrollToItem(0) }
                        } else {
                            onOpenViewer(detail, pagerState.currentPage, true)
                        }
                    },
                )
            }
        }
    }
}

/** 顶栏收藏按钮：标准 NexioUI IconButton，额外在长按时触发「编辑公开/私密与标签」。 */
@Composable
private fun BookmarkTopBarButton(
    detail: Illust,
    favorites: FavoritesStore,
    backdrop: GlassBackdrop,
    backdropAlpha: Float,
    shadowAlpha: Float,
) {
    val starred = favorites.contains(detail.id)
    val contentDescription = t(if (starred) R.string.remove_favorite else R.string.add_favorite)
    val haptics = LocalHapticFeedback.current
    var suppressClick by remember { mutableStateOf(false) }
    IconButton(
        onClick = {
            if (suppressClick) {
                suppressClick = false
            } else {
                haptics.performHapticFeedback(HapticFeedbackType.Confirm)
                favorites.quickBookmark(detail)
            }
        },
        backdrop = backdrop,
        icon = if (starred) NexioIcons.FavoritesFill else NexioIcons.Favorites,
        contentDescription = contentDescription,
        backdropAlpha = backdropAlpha,
        shadowAlpha = shadowAlpha,
        performHapticFeedback = false,
        modifier = Modifier.pointerInput(detail, favorites) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                val long = awaitLongPressOrCancellation(down.id)
                if (long != null) {
                    suppressClick = true
                    haptics.performHapticFeedback(HapticFeedbackType.Confirm)
                    favorites.edit(detail)
                    // 长按后吞掉本次抬手，等子节点点击处理完再恢复，避免同时触发「取消/加星标」。
                    do {
                        val event = awaitPointerEvent()
                        event.changes.forEach { it.consume() }
                    } while (event.changes.any { it.pressed })
                    suppressClick = false
                }
            }
        },
    )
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

/** 顶栏标题按字符数截断（折叠大标题 30sp，超过两行会顶出大片留白）。 */
private fun shortenForTopBar(title: String, maxChars: Int = 20): String =
    if (title.length <= maxChars) title else title.take(maxChars).trimEnd() + "…"

/** 相关推荐尾部：还有下一批就显示「加载更多」，当前在加载就转圈，到头就不显示。 */
@Composable
private fun RelatedTail(
    loadingMore: Boolean,
    endReached: Boolean,
    onLoadMore: () -> Unit,
) {
    when {
        loadingMore -> com.nexio.pixiv.ui.components.LoadingMoreNote()
        !endReached -> Box(modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
            FlatTextButton(text = t(R.string.load_more), onClick = onLoadMore)
        }
    }
}
