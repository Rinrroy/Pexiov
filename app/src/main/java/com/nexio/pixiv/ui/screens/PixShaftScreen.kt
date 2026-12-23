package com.nexio.pixiv.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridScope
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import com.haooz.nexioui.button.FlatTextButton
import com.haooz.nexioui.card.Card
import com.haooz.nexioui.progressindicator.CircularProgressIndicator
import com.haooz.nexioui.scrolledge.scrollEdge
import com.haooz.nexioui.segmentedcontrol.SegmentedControl
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.textfield.TextField
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.nexioui.topappbar.collapsibleTopInset
import com.haooz.nexioui.topappbar.topBarContentTopPadding
import com.haooz.softglass.shape.continuousClip
import com.nexio.pixiv.data.AppSettings
import com.nexio.pixiv.data.ContentFilter
import com.nexio.pixiv.data.I18n.t
import com.nexio.pixiv.data.Illust
import com.nexio.pixiv.data.MuteStore
import com.nexio.pixiv.data.PixShaftApi
import com.nexio.pixiv.data.PixShaftArtist
import com.nexio.pixiv.ui.PixShaftViewModel
import com.nexio.pixiv.ui.components.IllustTile
import com.nexio.pixiv.ui.components.NexioSubPage
import com.nexio.pixiv.ui.components.TileSkeleton
import com.nexio.pixiv.ui.glass.AppMaterialSettings
import kotlinx.coroutines.flow.distinctUntilChanged

/**
 * PixShaft 发现：一眼沦陷 / 题材画师 / 混搭推荐，三个分段分别对应 PixShaft 数据接口。
 *
 * 和反馈表单同款结构：分段控件放 [NexioSubPage] 的 headerOverlay（不能进采样层），
 * 内容区只有一个瀑布流列表，切分段回顶。
 */
@Composable
internal fun PixShaftScreen(
    onBack: () -> Unit,
    onOpenDetail: (Illust) -> Unit,
    onOpenUser: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val vm: PixShaftViewModel = viewModel { PixShaftViewModel() }
    var headerHeightPx by remember { mutableIntStateOf(0) }
    val density = LocalDensity.current
    val focus = LocalFocusManager.current
    val gridState = rememberLazyStaggeredGridState()
    val columns = AppSettings.gridColumns.coerceIn(1, 5)
    // 切分段 / 离开页面之前先收掉输入框焦点：列表里的 AndroidView 输入框带焦点被移除时，
    // 系统会触发焦点搜索 → 列表被迫重新测量 → Compose 运行时崩溃（pending composition）。
    val clearInputFocus = { focus.clearFocus(force = true) }

    LaunchedEffect(Unit) {
        if (!vm.worksLoaded && !vm.worksLoading) vm.loadWorks(reset = true)
    }
    LaunchedEffect(vm.tab) {
        gridState.scrollToItem(0)
    }
    LaunchedEffect(gridState, vm.tab) {
        snapshotFlow {
            val info = gridState.layoutInfo
            (info.visibleItemsInfo.maxOfOrNull { it.index } ?: -1) to info.totalItemsCount
        }.distinctUntilChanged().collect { (last, total) ->
            if (vm.tab == 0 && total > 0 && last >= total - 4) vm.loadWorks(reset = false)
        }
    }

    NexioSubPage(
        title = t("PixShaft 发现"),
        onBack = {
            clearInputFocus()
            onBack()
        },
        modifier = modifier,
        recordKey = vm.tab,
        headerOverlay = { _, backdrop ->
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .onSizeChanged { headerHeightPx = it.height },
            ) {
                SegmentedControl(
                    options = listOf(t("一眼沦陷"), t("题材画师"), t("混搭推荐")),
                    selectedIndex = vm.tab,
                    selectOnPress = true,
                    onSelect = {
                        clearInputFocus()
                        vm.selectTab(it)
                    },
                    backdrop = backdrop,
                    surfaceAlpha = AppMaterialSettings.segmentedGlassAlpha(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }
        },
    ) { behavior, _ ->
        val topPad = topBarContentTopPadding(behavior) + with(density) { headerHeightPx.toDp() }
        val shownWorks = remember(
            vm.works,
            MuteStore.version,
            AppSettings.r18Enabled,
            AppSettings.r18gEnabled,
            AppSettings.showAi,
        ) {
            ContentFilter.visible(vm.works)
        }
        val shownRec = remember(
            vm.recWorks,
            MuteStore.version,
            AppSettings.r18Enabled,
            AppSettings.r18gEnabled,
            AppSettings.showAi,
        ) {
            ContentFilter.visible(vm.recWorks)
        }
        LazyVerticalStaggeredGrid(
            columns = StaggeredGridCells.Fixed(columns),
            state = gridState,
            modifier = Modifier
                .fillMaxSize()
                .imePadding()
                .scrollEdge(gridState, behavior)
                .collapsibleTopInset(behavior)
                .nestedScroll(behavior.nestedScrollConnection),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = topPad, bottom = 40.dp),
            verticalItemSpacing = 10.dp,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            when (vm.tab) {
                0 -> conversionSection(vm, shownWorks, columns, onOpenDetail)
                1 -> artistSection(vm, clearInputFocus, onOpenDetail, onOpenUser)
                else -> recommendSection(vm, shownRec, columns, clearInputFocus, onOpenDetail)
            }
        }
    }
}

/** 一眼沦陷榜（conversion-works）：全部 / 小众佳作两档，触底用 cursor 续页。 */
private fun LazyStaggeredGridScope.conversionSection(
    vm: PixShaftViewModel,
    works: List<Illust>,
    columns: Int,
    onOpenDetail: (Illust) -> Unit,
) {
    item(key = "scope", span = StaggeredGridItemSpan.FullLine) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            listOf(false to t("全部"), true to t("小众佳作")).forEach { (gem, label) ->
                val active = gem == vm.gemOnly
                NexioText(
                    text = label,
                    style = NexioTheme.textStyles.footnote2,
                    color = if (active) NexioTheme.colorScheme.onPrimaryContainer
                    else NexioTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    modifier = Modifier
                        .continuousClip(12.dp)
                        .background(
                            if (active) NexioTheme.colorScheme.primaryContainer
                            else NexioTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                        )
                        .clickable { vm.selectGem(gem) }
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                )
            }
        }
    }
    when {
        vm.worksLoading && works.isEmpty() -> {
            items(count = columns * 4, key = { "sk-$it" }) { TileSkeleton() }
        }
        vm.worksError != null && works.isEmpty() -> {
            item(key = "error", span = StaggeredGridItemSpan.FullLine) {
                HintRow(
                    text = vm.worksError.orEmpty(),
                    action = t("重试"),
                    onAction = { vm.loadWorks(reset = true) },
                )
            }
        }
        works.isEmpty() && vm.worksLoaded -> {
            item(key = "empty", span = StaggeredGridItemSpan.FullLine) {
                HintRow(text = t("这里暂时没有作品喵"))
            }
        }
        else -> {
            items(works, key = { "w-${it.id}" }) { work ->
                IllustTile(illust = work, showRank = true, onClick = { onOpenDetail(work) })
            }
            item(key = "footer", span = StaggeredGridItemSpan.FullLine) {
                FeedFooter(
                    loadingMore = vm.worksLoadingMore,
                    error = vm.worksError,
                    hasMore = vm.worksHasMore,
                    loaded = vm.worksLoaded,
                    onRetry = { vm.loadWorks(reset = false) },
                )
            }
        }
    }
}

/** 题材代表画师（topic-authors）：输入一个题材，列出画师和每人最多三件代表作。 */
private fun LazyStaggeredGridScope.artistSection(
    vm: PixShaftViewModel,
    clearFocus: () -> Unit,
    onOpenDetail: (Illust) -> Unit,
    onOpenUser: (Long) -> Unit,
) {
    item(key = "artist-input", span = StaggeredGridItemSpan.FullLine) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            TextField(
                value = vm.artistQuery,
                onValueChange = { vm.artistQuery = it },
                label = t("题材标签，比如 初音ミク"),
                useLabelAsPlaceholder = true,
                singleLine = true,
                maxLength = PixShaftApi.MAX_TAG_LENGTH,
                modifier = Modifier.fillMaxWidth(),
            )
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                FlatTextButton(
                    text = if (vm.artistsLoading) t("查找中…") else t("查找画师"),
                    onClick = {
                        clearFocus()
                        vm.searchArtists()
                    },
                    enabled = !vm.artistsLoading,
                )
            }
        }
    }
    when {
        vm.artistsLoading && vm.artists.isEmpty() -> {
            item(key = "artist-loading", span = StaggeredGridItemSpan.FullLine) {
                Box(modifier = Modifier.fillMaxWidth().padding(vertical = 20.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            }
        }
        vm.artistsError != null && vm.artists.isEmpty() -> {
            item(key = "artist-error", span = StaggeredGridItemSpan.FullLine) {
                HintRow(
                    text = vm.artistsError.orEmpty(),
                    action = if (vm.artistsTag.isNotEmpty()) t("重试") else null,
                    onAction = {
                        clearFocus()
                        vm.searchArtists()
                    },
                )
            }
        }
        vm.artistsLoaded && vm.artists.isEmpty() -> {
            item(key = "artist-empty", span = StaggeredGridItemSpan.FullLine) {
                HintRow(
                    text = if (vm.artistsGenerating) t("题材还在生成，稍后再试试喵") else t("换个标签试试喵"),
                    action = t("重试"),
                    onAction = {
                        clearFocus()
                        vm.searchArtists()
                    },
                )
            }
        }
        vm.artists.isNotEmpty() -> {
            items(vm.artists) { artist ->
                ArtistCard(artist = artist, onOpenDetail = onOpenDetail, onOpenUser = onOpenUser)
            }
            if (vm.artistsGenerating) {
                item(key = "artist-generating", span = StaggeredGridItemSpan.FullLine) {
                    HintRow(text = t("结果还在生成，稍后可以再看看喵"), action = t("重试"), onAction = {
                        clearFocus()
                        vm.searchArtists()
                    })
                }
            }
        }
        !vm.artistsLoaded && vm.artistsError == null && !vm.artistsLoading -> {
            item(key = "artist-tip", span = StaggeredGridItemSpan.FullLine) {
                HintRow(text = t("输入题材标签，看看擅长它的画师喵"))
            }
        }
    }
}

/** 多标签推荐（topic-updates）：空格隔开 1–12 个标签，换一页去重混合推荐。 */
private fun LazyStaggeredGridScope.recommendSection(
    vm: PixShaftViewModel,
    works: List<Illust>,
    columns: Int,
    clearFocus: () -> Unit,
    onOpenDetail: (Illust) -> Unit,
) {
    item(key = "rec-input", span = StaggeredGridItemSpan.FullLine) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            TextField(
                value = vm.tagsInput,
                onValueChange = { vm.tagsInput = it },
                label = t("标签，用空格隔开，最多 12 个"),
                useLabelAsPlaceholder = true,
                singleLine = true,
                maxLength = 800,
                modifier = Modifier.fillMaxWidth(),
            )
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                FlatTextButton(
                    text = if (vm.recLoading) t("推荐中…") else t("推荐一下"),
                    onClick = {
                        clearFocus()
                        vm.recommend()
                    },
                    enabled = !vm.recLoading,
                )
            }
        }
    }
    when {
        vm.recLoading && works.isEmpty() -> {
            items(count = columns * 4, key = { "rk-$it" }) { TileSkeleton() }
        }
        vm.recError != null && works.isEmpty() -> {
            item(key = "rec-error", span = StaggeredGridItemSpan.FullLine) {
                HintRow(
                    text = vm.recError.orEmpty(),
                    action = if (vm.recTags.isNotEmpty()) t("重试") else null,
                    onAction = {
                        clearFocus()
                        vm.recommend()
                    },
                )
            }
        }
        vm.recLoaded && works.isEmpty() -> {
            item(key = "rec-empty", span = StaggeredGridItemSpan.FullLine) {
                HintRow(
                    text = if (vm.recGenerating) t("推荐还在生成，稍后再试试喵") else t("这里暂时没有作品喵"),
                    action = t("重试"),
                    onAction = {
                        clearFocus()
                        vm.recommend()
                    },
                )
            }
        }
        works.isNotEmpty() -> {
            items(works, key = { "r-${it.id}" }) { work ->
                IllustTile(illust = work, showRank = false, onClick = { onOpenDetail(work) })
            }
            if (vm.recGenerating) {
                item(key = "rec-generating", span = StaggeredGridItemSpan.FullLine) {
                    HintRow(text = t("结果还在生成，稍后可以再看看喵"), action = t("重试"), onAction = {
                        clearFocus()
                        vm.recommend()
                    })
                }
            }
        }
        !vm.recLoaded && vm.recError == null && !vm.recLoading -> {
            item(key = "rec-tip", span = StaggeredGridItemSpan.FullLine) {
                HintRow(text = t("写几个喜欢的标签，混着推荐新作喵"))
            }
        }
    }
}

@Composable
private fun ArtistCard(
    artist: PixShaftArtist,
    onOpenDetail: (Illust) -> Unit,
    onOpenUser: (Long) -> Unit,
) {
    Card(modifier = Modifier.fillMaxWidth(), insideMargin = PaddingValues(12.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(enabled = artist.id > 0) { onOpenUser(artist.id) }
                    .padding(vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                NexioText(
                    text = artist.name.ifBlank { t("（无标题）") },
                    style = NexioTheme.textStyles.body2,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                NexioText(
                    text = t("画师主页") + " ›",
                    style = NexioTheme.textStyles.footnote2,
                    color = NexioTheme.colorScheme.primary,
                )
            }
            val samples = artist.samples.take(3)
            if (samples.isNotEmpty()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    samples.forEachIndexed { index, work ->
                        val illust = remember(work) { work.toIllust(index + 1) }
                        AsyncImage(
                            model = illust.coverUrl,
                            contentDescription = illust.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .weight(1f)
                                .aspectRatio(0.75f)
                                .continuousClip(10.dp)
                                .background(NexioTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f))
                                .clickable { onOpenDetail(illust) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HintRow(text: String, action: String? = null, onAction: (() -> Unit)? = null) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        NexioText(
            text = text,
            style = NexioTheme.textStyles.footnote1,
            color = NexioTheme.colorScheme.onSurfaceVariant,
        )
        if (action != null && onAction != null) {
            FlatTextButton(text = action, onClick = onAction)
        }
    }
}

@Composable
private fun FeedFooter(
    loadingMore: Boolean,
    error: String?,
    hasMore: Boolean,
    loaded: Boolean,
    onRetry: () -> Unit,
) {
    Box(
        modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp),
        contentAlignment = Alignment.Center,
    ) {
        when {
            loadingMore -> CircularProgressIndicator()
            error != null -> FlatTextButton(text = t("重试"), onClick = onRetry)
            loaded && !hasMore -> NexioText(
                text = t("到底了"),
                style = NexioTheme.textStyles.footnote2,
                color = NexioTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
