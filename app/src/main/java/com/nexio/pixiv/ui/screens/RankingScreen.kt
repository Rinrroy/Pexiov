package com.nexio.pixiv.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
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
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.unit.dp
import com.haooz.nexioui.card.Card
import com.haooz.nexioui.card.PressFeedbackType
import com.haooz.nexioui.cardexpand.CardExpand
import com.haooz.nexioui.scrolledge.scrollEdge
import com.haooz.nexioui.segmentedcontrol.SegmentedControl
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.nexioui.topappbar.SharedScrollBehavior
import com.haooz.softglass.backdrop.GlassBackdrop
import com.haooz.softglass.backdrop.backdrops.rememberLayerBackdrop
import com.haooz.softglass.melt.GlassMeltConfig
import com.haooz.softglass.melt.GlassMeltGroup
import com.nexio.pixiv.data.AppSettings
import com.nexio.pixiv.data.AuthManager
import com.nexio.pixiv.data.Illust
import com.nexio.pixiv.data.MuteStore
import com.nexio.pixiv.data.PixivRepository
import com.nexio.pixiv.data.RankingMode
import com.nexio.pixiv.data.RecommendedTag
import com.nexio.pixiv.ui.RankingViewModel
import com.nexio.pixiv.ui.components.IllustCard
import com.nexio.pixiv.ui.components.IllustTile
import com.nexio.pixiv.ui.components.StateCard
import com.nexio.pixiv.ui.components.TileSkeleton
import com.nexio.pixiv.ui.components.TopBarDateRow
import com.nexio.pixiv.ui.components.bottomBarContentPadding
import com.nexio.pixiv.ui.glass.AppMaterialSettings

@Composable
fun RankingScreen(
    viewModel: RankingViewModel,
    listState: LazyListState,
    scrollBehavior: SharedScrollBehavior,
    onOpenDetail: (Illust) -> Unit,
    modifier: Modifier = Modifier,
    onDateSheetVisibilityChange: (Boolean) -> Unit = {},
    onOpenTag: (String) -> Unit = {},
    favorites: com.nexio.pixiv.data.FavoritesStore? = null,
) {
    // 页内的日期下拉 / 分段控件在主页采样层内，不能采 contentBackdrop
    // （录制层画进自己 → RenderNode 无限递归闪退）。给它们一个永不录制的空采样层：
    // 玻璃采到纯色 = 实色观感，与 Nexio 无壁纸时的 chrome 一致。
    val chromeBackdrop = rememberLayerBackdrop()
    val normalModes = listOf(
        RankingMode.DAILY,
        RankingMode.WEEKLY,
        RankingMode.MONTHLY,
        RankingMode.ORIGINAL,
    )
    val r18Modes = RankingMode.entries.filter { it.r18 }
    var lastNormalIndex by remember { mutableIntStateOf(0) }
    val directIndex = normalModes.indexOf(viewModel.mode)
    if (directIndex >= 0) lastNormalIndex = directIndex
    val selectedIndex = if (directIndex >= 0) directIndex else lastNormalIndex
    val columns = AppSettings.gridColumns
    val shown = remember(viewModel.items, MuteStore.version, AppSettings.r18Enabled, AppSettings.r18gEnabled, AppSettings.showAi) {
        com.nexio.pixiv.data.ContentFilter.visible(viewModel.items)
    }

    // 只在切模式 / 切日期后滚顶；切 tab 回来页面重新组合时不重置滚动位置
    LaunchedEffect(viewModel.pendingScrollReset) {
        if (viewModel.pendingScrollReset) {
            listState.scrollToItem(0)
            viewModel.consumeScrollReset()
        }
    }

    val header: @Composable () -> Unit = {
        RankingHeader(
            viewModel = viewModel,
            normalModes = normalModes,
            r18Modes = r18Modes,
            selectedIndex = selectedIndex,
            backdrop = chromeBackdrop,
            onDateSheetVisibilityChange = onDateSheetVisibilityChange,
            // 少传这个，热门标签点了就像没反应（RankingHeader 里的默认值是空实现）
            onOpenTag = onOpenTag,
        )
    }

    val bottomPadding = bottomBarContentPadding()

    when {
        viewModel.error != null && viewModel.items.isEmpty() -> {
            // 失败提示放页面正中间，下面给一个重试
            Box(
                modifier = modifier.fillMaxSize().padding(24.dp),
                contentAlignment = Alignment.Center,
            ) {
                androidx.compose.foundation.layout.Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    StateCard(text = viewModel.error ?: "加载失败")
                    com.haooz.nexioui.button.FlatTextButton(
                        text = "再试一次",
                        onClick = { viewModel.refresh() },
                    )
                }
            }
        }

        // 单列：沿用横向大卡
        columns <= 1 -> LazyColumn(
            state = listState,
            modifier = modifier
                .fillMaxSize()
                .scrollEdge(listState, scrollBehavior)
                .nestedScroll(scrollBehavior.nestedScrollConnection),
            contentPadding = homePadding(scrollBehavior, 16.dp, bottomPadding),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item(key = "header") { header() }
            if (viewModel.items.isEmpty()) {
                // 未加载：占位格（高 = 宽 × 2）+ 脉冲，与推荐页同款
                items(count = 4, key = { "sk-$it" }) { TileSkeleton() }
            } else if (shown.isEmpty()) {
                item { StateCard(text = "本页作品已被当前设置过滤") }
            } else {
                items(shown, key = { it.id }) { illust ->
                    IllustCard(illust = illust, onClick = { onOpenDetail(illust) })
                }
            }
        }

        // 多列：非对称瀑布流，格子高度跟原始宽高比走
        else -> {
            val gridState = rememberLazyStaggeredGridState()
            LazyVerticalStaggeredGrid(
                columns = StaggeredGridCells.Fixed(columns),
                state = gridState,
                modifier = modifier
                    .fillMaxSize()
                    .scrollEdge(gridState, scrollBehavior)
                    .nestedScroll(scrollBehavior.nestedScrollConnection),
                contentPadding = homePadding(scrollBehavior, 16.dp, bottomPadding),
                verticalItemSpacing = 10.dp,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                item(key = "header", span = StaggeredGridItemSpan.FullLine) { header() }
                if (viewModel.items.isEmpty()) {
                    // 未加载：占位格（高 = 宽 × 2）+ 脉冲，数据回来后卡片高度动画到位
                    items(count = columns * 4, key = { "sk-$it" }) { TileSkeleton() }
                } else if (shown.isEmpty()) {
                    item(span = StaggeredGridItemSpan.FullLine) { StateCard(text = "本页作品已被当前设置过滤") }
                } else {
                    items(shown, key = { it.id }) { illust ->
                        IllustTile(illust = illust, favorites = favorites, onClick = { onOpenDetail(illust) })
                    }
                }
            }
        }
    }
}

@Composable
private fun RankingHeader(
    viewModel: RankingViewModel,
    normalModes: List<RankingMode>,
    r18Modes: List<RankingMode>,
    selectedIndex: Int,
    backdrop: GlassBackdrop,
    onDateSheetVisibilityChange: (Boolean) -> Unit,
    onOpenTag: (String) -> Unit,
) {
    Column {
        TopBarDateRow(
            date = viewModel.date,
            backdrop = backdrop,
            onSelectDate = viewModel::selectDate,
            onSheetVisibilityChange = onDateSheetVisibilityChange,
        )
        // 关掉融球：顶栏右侧的搜索玻璃按钮离分段很近，不关会跟分段粘成一块（推荐 / 动态同款处理）
        GlassMeltGroup(
            modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
            config = GlassMeltConfig(enabled = false),
        ) {
            SegmentedControl(
                options = normalModes.map { it.label },
                selectedIndex = selectedIndex,
                onSelect = { viewModel.selectMode(normalModes[it]) },
                backdrop = backdrop,
                surfaceAlpha = AppMaterialSettings.segmentedGlassAlpha(),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        HotTagRow(onOpenTag = onOpenTag)

        if (AuthManager.isLoggedIn && AppSettings.r18Enabled) {
            var r18Expanded by remember { mutableStateOf(viewModel.mode.r18) }
            val r18Body: @Composable () -> Unit = {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    NexioText(
                        text = "R-18 排行",
                        style = NexioTheme.textStyles.body2,
                        color = if (viewModel.mode.r18) NexioTheme.colorScheme.primary
                        else NexioTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f),
                    )
                    NexioText(
                        text = if (viewModel.mode.r18) viewModel.mode.label else "已折叠",
                        style = NexioTheme.textStyles.footnote1,
                        color = NexioTheme.colorScheme.onSurfaceVariant,
                    )
                }
                CardExpand(visible = r18Expanded || viewModel.mode.r18) {
                    val r18Index = r18Modes.indexOf(viewModel.mode).coerceAtLeast(0)
                    GlassMeltGroup(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                        config = GlassMeltConfig(enabled = false),
                    ) {
                        SegmentedControl(
                            options = r18Modes.map { it.label },
                            selectedIndex = r18Index,
                            onSelect = {
                                viewModel.selectMode(r18Modes[it])
                                r18Expanded = false
                            },
                            backdrop = backdrop,
                            surfaceAlpha = AppMaterialSettings.segmentedGlassAlpha(),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
            Card(
                onClick = { r18Expanded = !r18Expanded },
                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                pressFeedbackType = PressFeedbackType.Sink,
            ) { r18Body() }
        }
    }
}

/** 排行页顶部的热门标签横条：点一下按该标签 + 热度看高人气作品。 */
@Composable
private fun HotTagRow(onOpenTag: (String) -> Unit) {
    val repository = remember { PixivRepository() }
    var tags by remember { mutableStateOf<List<RecommendedTag>>(emptyList()) }
    LaunchedEffect(Unit) {
        tags = runCatching { repository.recommendedTags(10) }.getOrDefault(emptyList())
    }
    val visibleTags = tags.filterNot { MuteStore.hiddenTag(it.tag) }
    if (visibleTags.isEmpty()) return
    LazyRow(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = PaddingValues(vertical = 6.dp),
    ) {
        items(visibleTags.size) { index ->
            val tag = visibleTags[index]
            Card(
                onClick = { onOpenTag(tag.tag) },
                insideMargin = PaddingValues(0.dp),
            ) {
                NexioText(
                    text = "#${tag.tag}",
                    style = NexioTheme.textStyles.footnote2,
                    color = NexioTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                    maxLines = 1,
                )
            }
        }
    }
}
