package com.nexio.pixiv.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.DpOffset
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
import com.haooz.nexioui.topbarmaterial.LocalTopBarMaterial
import com.haooz.softglass.backdrop.backdrops.rememberLayerBackdrop
import com.haooz.softglass.melt.GlassMeltConfig
import com.haooz.softglass.melt.GlassMeltGroup
import com.nexio.pixiv.R
import com.nexio.pixiv.data.AuthManager
import com.nexio.pixiv.data.I18n.t
import com.nexio.pixiv.data.Illust
import com.nexio.pixiv.data.MuteStore
import com.nexio.pixiv.data.Novel
import com.nexio.pixiv.data.UserProfile
import com.nexio.pixiv.ui.UserViewModel
import com.nexio.pixiv.ui.components.BioText
import com.nexio.pixiv.ui.components.DetailPageBackdrop
import com.nexio.pixiv.ui.components.FollowButton
import com.nexio.pixiv.ui.components.IllustEditBottomBar
import com.nexio.pixiv.ui.components.IllustEditHeader
import com.nexio.pixiv.ui.components.IllustTile
import com.nexio.pixiv.ui.components.LoadingMoreNote
import com.nexio.pixiv.ui.components.LoadingNote
import com.nexio.pixiv.ui.components.NovelCard
import com.nexio.pixiv.ui.components.ResampleOnChange
import com.nexio.pixiv.ui.components.TranslatePill
import com.nexio.pixiv.ui.components.bottomBarContentPadding
import com.nexio.pixiv.ui.components.documentTopBarBlurHeight
import com.nexio.pixiv.ui.components.rememberIllustEditActionSet
import com.nexio.pixiv.ui.components.rememberIllustMultiSelectState
import com.nexio.pixiv.ui.components.rememberIsPhoneLandscape
import com.nexio.pixiv.ui.components.rememberTranslatedText
import kotlinx.coroutines.flow.distinctUntilChanged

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
    /** 收藏仓库：长按多选编辑底栏的「收藏」动作用；null 时收藏置灰。 */
    favorites: com.nexio.pixiv.data.FavoritesStore? = null,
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

    val gridState = rememberLazyStaggeredGridState()
    // 分段在列表里（资料卡下面，随列表滚动）：用一条空采样层当背景，实色胶囊，不会采到自己
    val tabsBackdrop = rememberLayerBackdrop()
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
    val shownWorks = if (muted) emptyList() else rememberVisibleWorks(works)
    val shownNovels = if (muted) emptyList() else rememberUnmutedNovels(novels, userId)
    val anyLoading = if (tab == 1) novelsLoading else loading
    val anyMore = if (tab == 1) novelsLoadingMore else loadingMore
    val failed = if (tab == 1) viewModel.novelsMoreFailed else viewModel.moreFailed
    val allEnd = if (tab == 1) novelsEndReached && novelsLoaded else endReached
    val itemCount = if (tab == 1) shownNovels.size else shownWorks.size

    // 多选编辑态（与星标 / 排行同一套编辑底栏）：长按插画·漫画卡片进入，点按切换选中；页面内自绘编辑底栏。
    val selection = rememberIllustMultiSelectState()
    // 切「插画 / 小说」分段时退出编辑，避免选中集混到另一份列表里
    LaunchedEffect(tab) { if (selection.editing) selection.exit() }
    val selectedWorks = remember(selection.selectedIds, shownWorks) { selection.selectedFrom(shownWorks) }
    val actionSet = rememberIllustEditActionSet(selectedWorks, favorites, onFavorited = selection::exit)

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
                if (tab == 1) {
                    if (!viewModel.novelsMoreFailed) viewModel.loadMoreNovels()
                } else if (!viewModel.moreFailed) {
                    viewModel.loadMore()
                }
            }
        }
    }

    DetailPageBackdrop(
        modifier = modifier,
        recordKey = listOf(
            tab,
            shownWorks.size,
            shownNovels.size,
            loadingMore,
            novelsLoadingMore,
            selection.editing,
            selection.selectedIds.size,
        ),
        content = { scrollBehavior, _ ->
            val topPadding = subPageTopPadding(hasSmallTitle = false)
            // 手机横屏（参考 MGAide）：二级网格从 2 列提到 4 列
            val columns = if (rememberIsPhoneLandscape()) 4 else 2
            Column(modifier = Modifier.fillMaxSize()) {
                if (selection.editing) {
                    // 编辑态固定编辑头：与资料卡同一顶距口径（状态栏 + 折叠顶栏），替换资料卡 / 分段
                    Box(modifier = Modifier.fillMaxWidth().padding(top = topPadding)) {
                        IllustEditHeader(
                            count = selectedWorks.size,
                            allSelected = selection.allSelected(shownWorks),
                            onCancel = selection::exit,
                            onToggleAll = { selection.toggleAll(shownWorks) },
                            modifier = Modifier.padding(horizontal = 16.dp),
                        )
                    }
                }
                LazyVerticalStaggeredGrid(
                    columns = StaggeredGridCells.Fixed(columns),
                    state = gridState,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .scrollEdge(gridState, scrollBehavior)
                        .collapsibleTopInset(scrollBehavior)
                        .nestedScroll(scrollBehavior.nestedScrollConnection),
                    contentPadding = PaddingValues(
                        start = 16.dp,
                        end = 16.dp,
                        // 编辑态顶部固定编辑头已占位，列表只留 10dp 顶距；底部给编辑底栏让位
                        top = if (selection.editing) 10.dp else topPadding,
                        bottom = if (selection.editing) bottomBarContentPadding() else 24.dp,
                    ),
                    verticalItemSpacing = 10.dp,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    // 编辑态由顶部固定编辑头接管，资料卡让位，列表直接从作品开始
                    if (!selection.editing) item(key = "author", span = StaggeredGridItemSpan.FullLine) {
                        UserProfileCard(
                            userId = userId,
                            profile = profile,
                            worksCount = if (viewModel.totalWorks > 0) viewModel.totalWorks else works.size + novels.size,
                            onOpenLogin = onOpenLogin,
                        )
                    }

                    // 「插画 / 小说」分段：资料卡下面，跟着列表一起滚（同排行页日期行）
                    if (hasNovels && !selection.editing) {
                        item(key = "tabs", span = StaggeredGridItemSpan.FullLine) {
                            GlassMeltGroup(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                                config = GlassMeltConfig(enabled = false),
                            ) {
                                SegmentedControl(
                                    options = listOf(t(R.string.illustration), t(R.string.novel)),
                                    selectedIndex = tab.coerceIn(0, 1),
                                    onSelect = { viewModel.selectTab(it) },
                                    backdrop = tabsBackdrop,
                                    surfaceAlpha = 0f,
                                    selectOnPress = true,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        }
                    }

                    // 首批 ID 请求失败时尚无小说分段，重试入口放在资料卡下方。
                    if (!selection.editing && !novelsLoaded && viewModel.novelsMoreFailed) {
                        item(key = "novels-retry", span = StaggeredGridItemSpan.FullLine) {
                            FlatTextButton(
                                text = t(R.string.novel) + " · " + t(R.string.load_retry_message),
                                onClick = viewModel::ensureNovelsLoaded,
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

                    if (!anyLoading && !failed && itemCount == 0 && error == null) {
                        item(key = "empty", span = StaggeredGridItemSpan.FullLine) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                NexioText(
                                    text = when {
                                        muted -> t(R.string.this_artist_muted_this_device)
                                        (if (tab == 1) novels.isNotEmpty() else works.isNotEmpty()) -> t(R.string.settings_hide_these_works)
                                        AuthManager.isLoggedIn ->
                                            t(if (tab == 1) R.string.no_public_novels else R.string.no_public_illustrations)
                                        else -> t(R.string.sign_load_this_artists_works)
                                    },
                                    style = NexioTheme.textStyles.footnote1,
                                    color = NexioTheme.colorScheme.onSurfaceVariant,
                                )
                                if (!muted && !AuthManager.isLoggedIn) {
                                    FlatTextButton(
                                        text = t(R.string.go_to_login),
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
                                gridState = gridState,
                                onClick = { selection.onTap(illust) { onOpenDetail(illust) } },
                                selectionMode = selection.editing,
                                selected = illust.id in selection.selectedIds,
                                onLongClick = { selection.onLongPress(illust) },
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }

                    if (itemCount > 0 || failed) {
                        item(key = "works-tail-$tab", span = StaggeredGridItemSpan.FullLine) {
                            UserListTail(
                                loadingMore = anyMore,
                                failed = failed,
                                onRetry = if (tab == 1) viewModel::loadMoreNovels else viewModel::loadMore,
                                endReached = allEnd,
                                endText = if (tab == 1) t(R.string.thats_all_novels) else t(R.string.thats_all_their_works),
                                moreText = if (tab == 1) t(R.string.more_novels_hint) else t(R.string.more_works_hint),
                            )
                        }
                    }
                }
            }
        },
        overlay = { scrollBehavior, backdrop ->
            val material = checkNotNull(LocalTopBarMaterial.current)
            ProgressiveBlurTopBar(
                backdrop = backdrop,
                height = documentTopBarBlurHeight(),
                tintIntensity = 0.12f,
                resampleKey = resampleEpoch.intValue,
                sampleTrack = {
                    scrollBehavior.state.heightOffset + scrollBehavior.edge.scrolledPx +
                        scrollBehavior.edge.overScrollPx
                },
                modifier = Modifier.align(Alignment.TopCenter),
            ) {
                CollapsibleTopAppBar(
                    title = profile?.name ?: t(R.string.artist),
                    largeTitle = profile?.name ?: t(R.string.artist),
                    showLargeTitle = false,
                    titleModifier = Modifier.padding(horizontal = 56.dp),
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
                        IconButton(
                            onClick = {
                                com.nexio.pixiv.data.ExternalOpen.open(
                                    context,
                                    "https://www.pixiv.net/users/$userId",
                                )
                            },
                            backdrop = backdrop,
                            icon = NexioIcons.Link,
                            contentDescription = t(R.string.open_browser),
                            backdropAlpha = backdropAlpha,
                            shadowAlpha = shadowAlpha,
                        )
                    },
                )
            }
            // 多选编辑底栏：画在内容采样层之外，采页面内容层；返回键由 IllustEditBottomBar 接管先退出编辑
            IllustEditBottomBar(
                selection = selection,
                actionSet = actionSet,
                backdrop = backdrop,
                modifier = Modifier.align(Alignment.BottomCenter),
            )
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
                        text = profile?.name ?: t(R.string.artist_with_id, userId),
                        style = NexioTheme.textStyles.headline2,
                        maxLines = 1,
                    )
                    NexioText(
                        text = buildString {
                            append("UID $userId")
                            profile?.let { append(t(R.string.following_count, it.following)) }
                            if (worksCount > 0) append(t(R.string.works_count, worksCount))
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
    failed: Boolean,
    onRetry: () -> Unit,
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
            failed -> FlatTextButton(text = t(R.string.retry), onClick = onRetry)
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
