package com.nexio.pixiv.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import com.haooz.nexioui.button.ButtonDefaults
import com.haooz.nexioui.button.FlatTextButton
import com.haooz.nexioui.card.Card
import com.haooz.nexioui.icon.NexioIcons
import com.haooz.nexioui.icon.extended.ChevronBackward
import com.haooz.nexioui.icon.extended.Link
import com.haooz.nexioui.iconbutton.IconButton
import com.haooz.nexioui.progressiveblurtopbar.ProgressiveBlurTopBar
import com.haooz.nexioui.scrolledge.scrollEdge
import com.haooz.nexioui.segmentedcontrol.SegmentedControl
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.nexioui.topappbar.CollapsibleTopAppBar
import com.haooz.nexioui.topappbar.collapsibleTopInset
import com.haooz.nexioui.topappbar.topBarContentTopPadding
import com.haooz.nexioui.topbarmaterial.rememberTopBarMaterialState
import com.nexio.pixiv.data.AuthManager
import com.nexio.pixiv.data.ContentFilter
import com.nexio.pixiv.data.Illust
import com.nexio.pixiv.data.MuteStore
import com.nexio.pixiv.data.Novel
import com.nexio.pixiv.data.UserProfile
import com.nexio.pixiv.ui.UserViewModel
import com.nexio.pixiv.ui.components.BioText
import com.nexio.pixiv.ui.components.DetailPageBackdrop
import com.nexio.pixiv.ui.components.FollowButton
import com.nexio.pixiv.ui.components.IllustTile
import com.nexio.pixiv.ui.components.LoadingMoreNote
import com.nexio.pixiv.ui.components.LoadingNote
import com.nexio.pixiv.ui.components.NovelCard
import com.nexio.pixiv.ui.components.ResampleOnChange
import com.nexio.pixiv.ui.components.TranslatePill
import com.nexio.pixiv.ui.components.documentTopBarBlurHeight
import com.nexio.pixiv.ui.components.rememberIsPhoneLandscape
import com.nexio.pixiv.ui.components.rememberTranslatedText
import com.nexio.pixiv.ui.glass.AppMaterialSettings
import com.haooz.softglass.melt.GlassMeltConfig
import com.haooz.softglass.melt.GlassMeltGroup
import kotlinx.coroutines.flow.distinctUntilChanged

/** 列表里给分段占的高度：分段 42dp + 上下各 6dp。 */
private val TabsAnchorHeight = 54.dp

/**
 * 画师主页：头像 / 名字 / UID / 简介 / 关注数 + 关注按钮，下面是 TA 的全部作品（一个页面）。
 * 结构与小说、详情页同构：DetailPageBackdrop + 固定高度顶栏（不显示折叠大标题）。
 * 作者发过小说（novelIds 非空）时，资料卡下面出现「插画 / 小说」分段：插画走两列瀑布流，小说用 NovelCard 单列；两边上滑触底都会续页。
 */
@Composable
fun UserScreen(
    userId: Long,
    onBack: () -> Unit,
    onOpenDetail: (Illust) -> Unit,
    onOpenNovel: (Novel) -> Unit = {},
    onOpenLogin: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val viewModel: UserViewModel = viewModel(key = "user-$userId") { UserViewModel(userId) }
    val profile = viewModel.profile
    val works = viewModel.works
    val loading = viewModel.loading
    val loadingMore = viewModel.loadingMore
    val endReached = viewModel.endReached
    val error = viewModel.error
    val novels = viewModel.novels
    val novelsLoading = viewModel.novelsLoading
    val novelsLoadingMore = viewModel.novelsLoadingMore
    val novelsEndReached = viewModel.novelsEndReached
    val novelsLoaded = viewModel.novelsLoaded
    // 作者发过小说才显示「插画 / 小说」分段
    val hasNovels = viewModel.novelIds.isNotEmpty()
    val tab = if (hasNovels) viewModel.tab else 0

    // 「插画 / 小说」分段永远钉在资料卡下方的原位（同排行页顶栏那样不跟内容滚动）：位置只量一次
    var tabsAnchorTopPx by remember { mutableIntStateOf(0) }
    var tabsAnchorReady by remember { mutableStateOf(false) }
    val gridState = rememberLazyStaggeredGridState()
    val resampleEpoch = remember { mutableIntStateOf(0) }
    ResampleOnChange(
        resampleEpoch,
        { gridState.isScrollInProgress },
        { works.size },
        { novels.size },
        { tab },
        { MuteStore.version },
    )

    val muted = MuteStore.hiddenUser(userId)
    val shownWorks = if (muted) emptyList() else ContentFilter.visible(works)
    val shownNovels = if (muted) {
        emptyList()
    } else {
        novels.filterNot { MuteStore.hidden(it.id, userId, it.tags, novel = true) }
    }
    val anyLoading = if (tab == 1) novelsLoading else loading
    val anyMore = if (tab == 1) novelsLoadingMore else loadingMore
    val allEnd = if (tab == 1) novelsEndReached && novelsLoaded else endReached
    val itemCount = if (tab == 1) shownNovels.size else shownWorks.size

    // 切分页回到顶部
    LaunchedEffect(tab) {
        gridState.scrollToItem(0)
    }

    // 触底续页：当前分页自己按游标接着拉
    LaunchedEffect(gridState, viewModel, tab) {
        snapshotFlow {
            val info = gridState.layoutInfo
            (info.visibleItemsInfo.maxOfOrNull { it.index } ?: -1) to info.totalItemsCount
        }.distinctUntilChanged().collect { (last, total) ->
            if (total > 0 && last >= total - 5) {
                if (tab == 1) viewModel.loadMoreNovels() else viewModel.loadMore()
            }
        }
    }

    DetailPageBackdrop(
        modifier = modifier,
        recordKey = listOf(tab, shownWorks.size, shownNovels.size, loadingMore, novelsLoadingMore),
        content = { scrollBehavior, _ ->
            val topPadding = topBarContentTopPadding(scrollBehavior)
            // 手机横屏（参考 MGAide）：二级网格从 2 列提到 4 列
            val columns = if (rememberIsPhoneLandscape()) 4 else 2
            LazyVerticalStaggeredGrid(
                columns = StaggeredGridCells.Fixed(columns),
                state = gridState,
                modifier = Modifier
                    .fillMaxSize()
                    .scrollEdge(gridState, scrollBehavior)
                    .collapsibleTopInset(scrollBehavior)
                    .nestedScroll(scrollBehavior.nestedScrollConnection),
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = topPadding,
                    bottom = 24.dp,
                ),
                verticalItemSpacing = 10.dp,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                item(key = "author", span = StaggeredGridItemSpan.FullLine) {
                    UserProfileCard(
                        userId = userId,
                        profile = profile,
                        worksCount = works.size + novels.size,
                        onOpenLogin = onOpenLogin,
                    )
                }

                // 分段的位置锚：占位 42dp 分段 + 上下 6dp；记下它在窗口里的 y 给 overlay 用
                if (hasNovels) {
                    item(key = "tabs-anchor", span = StaggeredGridItemSpan.FullLine) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(TabsAnchorHeight)
                                .onGloballyPositioned { coords ->
                                    // 只记静止时的位置：之后列表滚动时不再更新，分段就固定在这个高度
                                    if (!tabsAnchorReady) {
                                        tabsAnchorTopPx = coords.boundsInWindow().top.toInt()
                                        tabsAnchorReady = true
                                    }
                                },
                        )
                    }
                }

                if (anyLoading && itemCount == 0) {
                    item(key = "loading", span = StaggeredGridItemSpan.FullLine) {
                        Box(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 48.dp),
                            contentAlignment = Alignment.Center,
                        ) { LoadingNote() }
                    }
                }

                error?.let { message ->
                    item(key = "error", span = StaggeredGridItemSpan.FullLine) {
                        NexioText(
                            text = message,
                            style = NexioTheme.textStyles.body2,
                            color = NexioTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                if (!anyLoading && itemCount == 0 && error == null) {
                    item(key = "empty", span = StaggeredGridItemSpan.FullLine) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            NexioText(
                                text = when {
                                    muted -> "已在本机屏蔽这位画师"
                                    (if (tab == 1) novels.isNotEmpty() else works.isNotEmpty()) -> "作品已被当前设置过滤"
                                    AuthManager.isLoggedIn -> if (tab == 1) "这位画师还没有公开的小说" else "这位画师还没有公开的插画作品"
                                    else -> "登录后才能拉取画师的作品列表"
                                },
                                style = NexioTheme.textStyles.footnote1,
                                color = NexioTheme.colorScheme.onSurfaceVariant,
                            )
                            if (!muted && !AuthManager.isLoggedIn) {
                                FlatTextButton(
                                    text = "去登录",
                                    onClick = onOpenLogin,
                                    colors = ButtonDefaults.textButtonColorsPrimary(),
                                )
                            }
                        }
                    }
                }

                if (tab == 1) {
                    // 小说：NovelCard 占满整行
                    items(
                        count = shownNovels.size,
                        key = { index -> "n-${shownNovels[index].id}" },
                        span = { StaggeredGridItemSpan.FullLine },
                    ) { index ->
                        val novel = shownNovels[index]
                        NovelCard(novel = novel, onClick = { onOpenNovel(novel) })
                    }
                } else {
                    // 插画 / 漫画：两列瀑布流
                    items(
                        count = shownWorks.size,
                        key = { index -> "i-${shownWorks[index].id}" },
                    ) { index ->
                        val illust = shownWorks[index]
                        IllustTile(
                            illust = illust,
                            onClick = { onOpenDetail(illust) },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }

                if (itemCount > 0) {
                    item(key = "works-tail-$tab", span = StaggeredGridItemSpan.FullLine) {
                        UserListTail(
                            loadingMore = anyMore,
                            endReached = allEnd,
                            endText = if (tab == 1) "小说都在这儿了喵" else "作品都在这儿了喵",
                            moreText = if (tab == 1) "继续上滑看更早的小说喵" else "继续上滑看更早的作品喵",
                        )
                    }
                }
            }
        },
        overlay = { scrollBehavior, backdrop ->
            val material = rememberTopBarMaterialState(scrollBehavior)
            val blurAlpha = material.alpha()
            ProgressiveBlurTopBar(
                backdrop = backdrop,
                height = documentTopBarBlurHeight(),
                tintIntensity = 0.12f,
                blurAlpha = blurAlpha,
                maskAlpha = { blurAlpha },
                resampleKey = resampleEpoch.intValue,
                sampleTrack = {
                    scrollBehavior.state.heightOffset + scrollBehavior.edge.scrolledPx +
                        scrollBehavior.edge.overScrollPx
                },
                modifier = Modifier.align(Alignment.TopCenter),
            ) {
                CollapsibleTopAppBar(
                    title = profile?.name ?: "画师",
                    largeTitle = profile?.name ?: "画师",
                    showLargeTitle = false,
                    titleModifier = Modifier.padding(horizontal = 56.dp),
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
                        IconButton(
                            onClick = {
                                com.nexio.pixiv.data.ExternalOpen.open(
                                    context,
                                    "https://www.pixiv.net/users/$userId",
                                )
                            },
                            backdrop = backdrop,
                            icon = NexioIcons.Link,
                            contentDescription = "在浏览器打开",
                            backdropAlpha = backdropAlpha,
                            shadowAlpha = shadowAlpha,
                        )
                    },
                )
            }

            // 「插画 / 小说」分段：静置时在资料卡下方，列表往上滑时停在顶栏下面（同排行顶栏固定）。
            // 画在 overlay 里、不进内容采样层，玻璃才采得到列表内容。
            if (hasNovels && tabsAnchorReady) {
                val density = LocalDensity.current
                val anchorTopPx = tabsAnchorTopPx
                Box(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .offset { IntOffset(0, anchorTopPx.toInt()) },
                ) {
                    // 分段背后一条渐进模糊带（同顶栏的糊带）：滚过去的内容从下面穿过不会糊成一片字
                    ProgressiveBlurTopBar(
                        backdrop = backdrop,
                        height = 60.dp,
                        tintIntensity = 0.12f,
                        blurAlpha = 1f,
                        resampleKey = resampleEpoch.intValue,
                        sampleTrack = {
                            scrollBehavior.state.heightOffset + scrollBehavior.edge.scrolledPx +
                                scrollBehavior.edge.overScrollPx
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) {}
                    Box(modifier = Modifier.padding(top = 6.dp, start = 16.dp, end = 16.dp)) {
                        GlassMeltGroup(
                            modifier = Modifier.fillMaxWidth(),
                            config = GlassMeltConfig(enabled = false),
                        ) {
                            SegmentedControl(
                                options = listOf("插画", "小说"),
                                selectedIndex = tab.coerceIn(0, 1),
                                onSelect = { viewModel.selectTab(it) },
                                backdrop = backdrop,
                                surfaceAlpha = AppMaterialSettings.segmentedGlassAlpha(),
                                selectOnPress = true,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                }
            }
        },
    )
}

/** 作者资料卡：头像 / 名字 / UID·关注·作品 / 关注按钮 / 屏蔽入口 / 简介（可翻译）。 */
@Composable
private fun UserProfileCard(
    userId: Long,
    profile: UserProfile?,
    worksCount: Int,
    onOpenLogin: () -> Unit,
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                AsyncImage(
                    model = profile?.avatarUrl.orEmpty(),
                    contentDescription = profile?.name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(56.dp)
                        .clip(CircleShape)
                        .background(NexioTheme.colorScheme.surfaceVariant),
                )
                Column(modifier = Modifier.weight(1f)) {
                    NexioText(
                        text = profile?.name ?: "画师 $userId",
                        style = NexioTheme.textStyles.headline2,
                        maxLines = 1,
                    )
                    NexioText(
                        text = buildString {
                            append("UID $userId")
                            profile?.let { append(" · 关注 ${it.following}") }
                            if (worksCount > 0) append(" · 作品 $worksCount")
                        },
                        style = NexioTheme.textStyles.footnote2,
                        color = NexioTheme.colorScheme.onSurfaceVariant,
                    )
                }
                FollowButton(userId = userId)
            }
            MuteActions(null, userId, profile?.name.orEmpty(), emptyList())
            profile?.comment?.takeIf { it.isNotBlank() }?.let { text ->
                val bio = rememberTranslatedText(text)
                BioText(text = bio.text)
                TranslatePill(state = bio)
            }
        }
    }
}

/** 列表尾部：加载中 / 到底了 / 还能继续上滑。 */
@Composable
private fun UserListTail(
    loadingMore: Boolean,
    endReached: Boolean,
    endText: String,
    moreText: String,
) {
    Box(
        modifier = Modifier.fillMaxWidth().padding(vertical = 14.dp),
        contentAlignment = Alignment.Center,
    ) {
        when {
            loadingMore -> LoadingMoreNote()
            endReached -> NexioText(
                text = endText,
                style = NexioTheme.textStyles.footnote1,
                color = NexioTheme.colorScheme.onSurfaceVariant,
            )
            else -> NexioText(
                text = moreText,
                style = NexioTheme.textStyles.footnote1,
                color = NexioTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
