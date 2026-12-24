package com.nexio.pixiv.ui.screens

import android.content.ClipData
import android.content.Intent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import com.haooz.nexioui.button.ButtonDefaults
import com.haooz.nexioui.button.FlatTextButton
import com.haooz.nexioui.card.Card
import com.haooz.nexioui.icon.NexioIcons
import com.haooz.nexioui.icon.extended.Translate
import com.haooz.nexioui.icon.extended.ChevronBackward
import com.haooz.nexioui.icon.extended.Favorites
import com.haooz.nexioui.icon.extended.FavoritesFill
import com.haooz.nexioui.icon.extended.Link
import com.haooz.nexioui.icon.extended.Share
import com.haooz.nexioui.iconbutton.IconButton
import com.haooz.nexioui.navstack.LocalContentFrozen
import com.haooz.nexioui.navstack.LocalPageVisible
import com.haooz.nexioui.navstack.NavTransitionState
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
import com.haooz.nexioui.topbarmaterial.rememberTopBarMaterialState
import com.haooz.softglass.shape.continuousClip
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
import com.nexio.pixiv.ui.components.BookmarkGlassButton
import com.nexio.pixiv.ui.components.CardCache
import com.nexio.pixiv.ui.components.DetailPageBackdrop
import com.nexio.pixiv.ui.components.ExpandToggle
import com.nexio.pixiv.ui.components.IllustTile
import com.nexio.pixiv.ui.components.StatPill
import com.nexio.pixiv.ui.components.TagFlow
import com.nexio.pixiv.ui.components.TranslatePill
import com.nexio.pixiv.ui.components.UgoiraPlayer
import com.nexio.pixiv.ui.components.bookmarkGesture
import com.nexio.pixiv.ui.components.documentTopBarBlurHeight
import com.nexio.pixiv.ui.components.formatCount
import com.nexio.pixiv.ui.components.rememberTranslatedText
import com.nexio.pixiv.ui.morph.hiddenWhileMorphSource
import com.nexio.pixiv.ui.morph.morphSourceBounds
import com.nexio.pixiv.ui.morph.rememberMorphSourceBounds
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
    if (userName.isNotBlank()) append("画师：").append(userName)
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

/** 去掉简介里的 HTML 标签（`illustComment` 是富文本，直接展示会看到 `<br />`）。 */
private fun stripHtml(html: String): String =
    html.replace(Regex("<br\\s*/?>", RegexOption.IGNORE_CASE), "\n")
        .replace(Regex("<[^>]+>"), "")
        .replace("&nbsp;", " ")
        .replace("&amp;", "&")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("&quot;", "\"")
        .replace(Regex("\n{3,}"), "\n\n")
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
    transition: NavTransitionState,
    favorites: FavoritesStore,
    onBack: () -> Unit,
    onOpenViewer: (Illust, Int, Boolean) -> Unit,
    onOpenSeries: (SeriesRef) -> Unit,
    onOpenDownloads: () -> Unit,
    onOpenDetail: (Illust) -> Unit = {},
    onOpenUser: (Long) -> Unit = {},
    onOpenTag: (String) -> Unit = {},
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
            transition = transition,
            favorites = favorites,
            onBack = onBack,
            onOpenViewer = onOpenViewer,
            onOpenSeries = onOpenSeries,
            onOpenDownloads = onOpenDownloads,
            onOpenDetail = onOpenDetail,
            onOpenUser = onOpenUser,
            onOpenTag = onOpenTag,
            recordHistory = recordHistory,
        )
    }
}

@Composable
private fun DetailContent(
    illust: Illust,
    transition: NavTransitionState,
    favorites: FavoritesStore,
    onBack: () -> Unit,
    onOpenViewer: (Illust, Int, Boolean) -> Unit,
    onOpenSeries: (SeriesRef) -> Unit,
    onOpenDownloads: () -> Unit,
    onOpenDetail: (Illust) -> Unit,
    onOpenUser: (Long) -> Unit,
    onOpenTag: (String) -> Unit,
    recordHistory: Boolean,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboard.current
    val repository = remember { PixivRepository() }
    // 详情补齐、相关推荐、作者其他作品都在 ViewModel 里拉，页面出栈随 ViewModel 一起清掉
    val viewModel: DetailViewModel = viewModel(key = "detail-${illust.id}") { DetailViewModel(illust) }
    // 详情先到就画；相关推荐 / 作者其他作品等进入动画到终点再拉，快速返回时不发这两组请求
    LaunchedEffect(viewModel, transition) {
        snapshotFlow { transition.value >= 1f }.first { it }
        viewModel.loadExtras()
    }
    val detail = viewModel.detail
    var saveNotice by remember(illust.id) { mutableStateOf<String?>(null) }
    var noticeJob by remember { mutableStateOf<Job?>(null) }
    val starred = favorites.contains(illust.id)
    val bookmarkLabel = t(if (starred) "取消星标" else "加星标")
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
            NexioText(text = t("此作品已被屏蔽"))
            MuteActions(detail)
            FlatTextButton(text = t("返回"), onClick = onBack)
        }
        return
    }
    // 只记作品类型，不记作品 id、标题与作者
    LaunchedEffect(detail.id) {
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
    LaunchedEffect(detail, recordHistory) {
        if (recordHistory && detail.title.isNotBlank()) {
            HistoryStore.record(HistoryKind.Artwork, detail.id.toString(), detail.title, detail.thumbUrl, detail.userId, detail.tags)
        }
    }
    val series = detail.seriesId.takeIf { it > 0 }?.let { SeriesRef(it, detail.seriesTitle, novel = false) }
    val owner = SeriesApi.owner
    // 私密收藏入口同时跳过系列阅读足迹，避免从追更页反推出浏览记录。
    val visible = LocalPageVisible.current && !LocalContentFrozen.current
    LaunchedEffect(owner, series, detail.id, visible, recordHistory) {
        if (recordHistory && visible && series != null && owner > 0 && owner == SeriesApi.owner) {
            SeriesStore.markRead(series, detail.id)
        }
    }

    val recommendations = viewModel.recommendations
    val relatedLoadingMore = viewModel.relatedLoadingMore
    val relatedEndReached = viewModel.relatedEndReached
    val otherWorks = viewModel.otherWorks
    val related = ContentFilter.visible(recommendations).distinctBy { it.id }
    val authorWorks = ContentFilter.visible(otherWorks).distinctBy { it.id }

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
    // 主按钮粘滞：滚过首屏说明看过了，主按钮切成「回顶」
    val scrolled by remember {
        derivedStateOf { gridState.firstVisibleItemIndex > 0 || gridState.firstVisibleItemScrollOffset > 240 }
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

    DetailPageBackdrop(
        recordKey = listOf(related.size, authorWorks.size, detail, MuteStore.version, pagerState.currentPage),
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
                contentPadding = homePadding(scrollBehavior, bottom = 200.dp),
                verticalItemSpacing = 10.dp,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                // ── 主图：多 P 可左右滑，点击进全屏 ─────────────────────────
                item(span = StaggeredGridItemSpan.FullLine) {
                    Box {
                        Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                            HorizontalPager(
                                state = pagerState,
                                modifier = Modifier.fillMaxWidth(),
                            ) { page ->
                                val fallbackRatio = remember(detail.width, detail.height) {
                                    if (detail.width > 0 && detail.height > 0) {
                                        detail.width.toFloat() / detail.height.toFloat()
                                    } else {
                                        0.7f
                                    }
                                }
                                val ratio = pageRatios[page] ?: fallbackRatio
                                // 横屏：限高后按原比例缩放（主图宽度 = 限高 × 原比例，居中），竖屏保持铺满宽度
                                val artwork = if (maxArtworkHeight != Dp.Unspecified) {
                                    Modifier
                                        .heightIn(max = maxArtworkHeight)
                                        .aspectRatio(ratio)
                                        .continuousClip(20.dp)
                                } else {
                                    Modifier.fillMaxWidth().aspectRatio(ratio).continuousClip(20.dp)
                                }
                                if (detail.isUgoira) {
                                    UgoiraPlayer(illust = detail, modifier = artwork)
                                } else {
                                    // 首图用刚点过的封面填充，原尺寸请求照常进行。翻到其他页不复用首页图。
                                    val cover = remember(detail.thumbUrl, page) {
                                        if (page == 0 && detail.thumbUrl.isNotBlank()) {
                                            val cached = CardCache.peek(detail.masterUrl) ?: CardCache.peek(detail.coverUrl)
                                            cached?.let { BitmapPainter(it.bitmap.asImageBitmap()) }
                                        } else null
                                    }
                                    AsyncImage(
                                        model = remember(detail.thumbUrl, page) { detail.pageUrl(page) },
                                        placeholder = cover,
                                        error = cover,
                                        contentDescription = detail.title,
                                        contentScale = ContentScale.Fit,
                                        modifier = artwork.pointerInput(detail, page) {
                                            detectTapGestures { onOpenViewer(detail, page, false) }
                                        },
                                        onSuccess = { state ->
                                            val drawable = state.result.drawable
                                            val w = drawable.intrinsicWidth
                                            val h = drawable.intrinsicHeight
                                            if (w > 0 && h > 0) {
                                                val loaded = w.toFloat() / h
                                                if (loaded != fallbackRatio) pageRatios[page] = loaded
                                            }
                                        },
                                    )
                                }
                            }
                        }
                        if (detail.pageCount > 1) {
                            NexioText(
                                text = "${pagerState.currentPage + 1}/${detail.pageCount}",
                                style = NexioTheme.textStyles.footnote2,
                                color = NexioTheme.colorScheme.onSurface,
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

                // 分 P 缩略条（多 P 才有），点一下跳对应页
                if (detail.pageCount > 1) {
                    item(span = StaggeredGridItemSpan.FullLine) {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(detail.pageCount) { index ->
                                val selected = index == pagerState.currentPage
                                AsyncImage(
                                    model = remember(detail.thumbUrl, index) { detail.pageUrl(index, thumb = true) },
                                    contentDescription = "第 ${index + 1} 页",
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
                        }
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
                                StatPill(value = formatCount(detail.viewCount), label = "浏览")
                                StatPill(value = formatCount(detail.bookmarkCount), label = "收藏")
                                if (detail.likeCount > 0) {
                                    StatPill(value = formatCount(detail.likeCount), label = "点赞")
                                }
                            }
                            val meta = buildList {
                                add(detail.typeLabel)
                                add("${detail.width}×${detail.height}")
                                detail.createDateLabel.takeIf { it.isNotEmpty() }?.let { add(it) }
                                detail.ratingLabel?.let { add(it) }
                                if (detail.aiType == 2) add("AI 生成")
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
                                meta = if (detail.userId > 0) "" else "UID 未知",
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
                            text = "开始阅读 · 共 ${detail.pageCount} 页",
                            onClick = { onOpenViewer(detail, pagerState.currentPage, false) },
                            colors = ButtonDefaults.textButtonColorsPrimary(),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }

                if (detail.type == 1 || com.nexio.pixiv.data.MangaTags.anyManga(detail.tags)) {
                    item(key = "manga-translate-hint", span = StaggeredGridItemSpan.FullLine) {
                        NexioText(
                            text = t("漫画翻译：点右下角「翻译」按钮，打开阅读页并自动翻译文字；阅读页右上角也能随时开关喵"),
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
                            SmallTitle(text = "作者的其他作品", modifier = Modifier.weight(1f))
                            FlatTextButton(
                                text = "全部",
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

                // ── 相关推荐 ───────────────────────────────────────────────
                if (related.isNotEmpty()) {
                    item(key = "related-title", span = StaggeredGridItemSpan.FullLine) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(end = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            SmallTitle(text = "相关推荐")
                            if (!relatedLoadingMore && viewModel.relatedEndReached) {
                                FlatTextButton(
                                    text = t("换一批"),
                                    onClick = { viewModel.refreshRelated() },
                                    textColor = NexioTheme.colorScheme.primary,
                                )
                            }
                        }
                    }
                    items(count = related.size, key = { index -> "rel-${related[index].id}" }) { index ->
                        val item = related[index]
                        IllustTile(
                            illust = item.copy(rank = 0),
                            showRank = false,
                            favorites = favorites,
                            morphFromImage = true,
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
                }
            }
        },
        overlay = { scrollBehavior, backdrop ->
            val material = rememberTopBarMaterialState(scrollBehavior)
            ProgressiveBlurTopBar(
                backdrop = backdrop,
                height = documentTopBarBlurHeight(),
                tintIntensity = 0.12f,
                // 只在结构和滚动状态改变时换采样键，首次挂载不再重建两次。
                resampleKey = (related.size * 31 + authorWorks.size) * 2 + if (gridState.isScrollInProgress) 1 else 0,
                sampleTrack = {
                    scrollBehavior.state.heightOffset + scrollBehavior.edge.scrolledPx +
                        scrollBehavior.edge.overScrollPx
                },
                modifier = Modifier.align(Alignment.TopCenter),
            ) {
                CollapsibleTopAppBar(
                    title = barTitle,
                    largeTitle = barTitle,
                    titleModifier = Modifier.padding(horizontal = 14.dp),
                    scrollBehavior = scrollBehavior,
                    materialState = material,
                    startAction = { backdropAlpha, shadowAlpha ->
                        IconButton(
                            onClick = onBack,
                            backdrop = backdrop,
                            icon = NexioIcons.ChevronBackward,
                            contentDescription = "返回",
                            performHapticFeedback = false,
                            iconSize = 25.dp,
                            iconOffset = DpOffset(x = (-2).dp, y = 0.dp),
                            backdropAlpha = backdropAlpha,
                            shadowAlpha = shadowAlpha,
                        )
                    },
                    endAction = { backdropAlpha, shadowAlpha ->
                        BookmarkGlassButton(
                            icon = if (starred) NexioIcons.FavoritesFill else NexioIcons.Favorites,
                            contentDescription = bookmarkLabel,
                            onClickLabel = bookmarkLabel,
                            onClick = { favorites.toggle(detail) },
                            onLongClickLabel = t("选择公开或私密，编辑收藏标签"),
                            onLongClick = { favorites.edit(detail) },
                            backdrop = backdrop,
                            backdropAlpha = backdropAlpha,
                            shadowAlpha = shadowAlpha,
                        )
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
            // 转场期间把操作栏合成一次，按钮下方采样内容变化时仍正常重绘。
            val sliding = LocalContentFrozen.current
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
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
                        page = pagerState.currentPage,
                        backdrop = backdrop,
                        onNotice = ::showSaveNotice,
                        onOpenDownloads = onOpenDownloads,
                    )
                    IconButton(
                        onClick = {
                            // 没有浏览器可接管时不该崩，失败就静默
                            com.nexio.pixiv.data.ExternalOpen.open(context, detail.worksUrl())
                        },
                        backdrop = backdrop,
                        icon = NexioIcons.Link,
                        contentDescription = "在浏览器打开",
                    )
                    IconButton(
                        onClick = {
                            try {
                                val send = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_TEXT, detail.shareText())
                                }
                                context.startActivity(Intent.createChooser(send, "分享作品"))
                            } catch (_: android.content.ActivityNotFoundException) {
                            }
                        },
                        backdrop = backdrop,
                        icon = NexioIcons.Share,
                        contentDescription = "分享",
                    )
                    if (detail.type == 1 || com.nexio.pixiv.data.MangaTags.anyManga(detail.tags)) {
                        IconButton(
                            onClick = { onOpenViewer(detail, pagerState.currentPage, true) },
                            backdrop = backdrop,
                            icon = NexioIcons.Translate,
                            contentDescription = t("漫画翻译"),
                        )
                    }
                    Box(modifier = Modifier.weight(1f)) {
                        TextButton(
                            text = when {
                                scrolled -> t("回到顶部")
                                detail.isUgoira -> t("查看封面")
                                else -> t("查看大图")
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
        },
    )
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
            FlatTextButton(text = t("加载更多"), onClick = onLoadMore)
        }
    }
}
