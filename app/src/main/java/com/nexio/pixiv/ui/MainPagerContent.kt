package com.nexio.pixiv.ui

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.haooz.nexioui.topappbar.SharedScrollBehavior
import com.haooz.softglass.backdrop.GlassBackdrop
import com.nexio.pixiv.data.FavoritesStore
import com.nexio.pixiv.data.HomeTab
import com.nexio.pixiv.ui.components.EditBarHost
import com.nexio.pixiv.ui.screens.FavoritesScreen
import com.nexio.pixiv.ui.screens.FeedScreen
import com.nexio.pixiv.ui.screens.RankingScreen
import com.nexio.pixiv.ui.screens.RecommendScreen
import com.nexio.pixiv.ui.screens.SettingsScreen

@Composable
internal fun MainPagerContent(
    pageState: PageSwitchState,
    recommendScroll: LazyListState,
    recommendGrid: LazyStaggeredGridState,
    rankingScroll: LazyListState,
    feedViewModel: FeedViewModel,
    scrollBehaviors: Map<HomeTab, com.haooz.nexioui.topappbar.SharedScrollBehavior>,
    recommendViewModel: RecommendViewModel,
    rankingViewModel: RankingViewModel,
    favorites: FavoritesStore,
    favoritesSelected: Int,
    favoritesKind: Int = 0,
    onFavoritesSelectedChange: (Int) -> Unit = {},
    onFavoritesKindChange: (Int) -> Unit = {},
    /** 主页内容采样层：页内下拉 / 弹层采它，与顶栏 / 底栏 / 侧栏同源（Nexio 同构，三层分离）。 */
    contentBackdrop: GlassBackdrop,
    onPush: (Page) -> Unit,
    onDateSheetOpen: (Boolean) -> Unit,
    /** 星标页标签筛选弹层显隐：主界面底栏据此走回避动画。 */
    onFavoritesPickerOpen: (Boolean) -> Unit = {},
    onLogout: () -> Unit,
    syncing: Boolean,
    onSyncFavorites: () -> Unit,
    onOpenAiTranslate: () -> Unit,
    onOpenTag: (String) -> Unit,
    /** 手指开始横向拖页时回调：用来打断仍在进行的点选切页动画（对齐 NexioSchedule 导入导出页手势接管）。 */
    onUserDragStart: () -> Unit = {},
    onUserDragEnd: (Int) -> Unit = {},
    /** 收藏页编辑底栏宿主：收藏页上报显隐 / 动作，主界面底栏槽位负责绘制。 */
    favoritesEditBar: EditBarHost? = null,
    /** 排行页编辑底栏宿主：排行页长按多选同样上报这里，由主界面底栏槽位绘制。 */
    rankingEditBar: EditBarHost? = null,
    /** 推荐页编辑底栏宿主：推荐页长按多选上报这里，由主界面底栏槽位绘制。 */
    recommendEditBar: EditBarHost? = null,
    /** 动态页编辑底栏宿主：动态页长按多选上报这里，由主界面底栏槽位绘制。 */
    feedEditBar: EditBarHost? = null,
) {
    HorizontalPageSwitch(
        state = pageState,
        pageCount = HomeTab.entries.size,
        modifier = Modifier.fillMaxSize(),
        onGestureStart = onUserDragStart,
        onGestureEnd = onUserDragEnd,
    ) { current ->
        when (HomeTab.entries[current]) {
            HomeTab.RECOMMEND -> RecommendScreen(
                viewModel = recommendViewModel,
                listState = recommendScroll,
                gridState = recommendGrid,
                scrollBehavior = scrollBehaviors.getValue(HomeTab.RECOMMEND),
                onOpenDetail = { onPush(Page.Detail(it)) },
                onOpenLogin = { onPush(Page.Login) },
                onOpenPixivision = { item ->
                    onPush(Page.Pixivision(item.id, item.title, item.coverUrl, item.category))
                },
                favorites = favorites,
                onOpenNovel = { onPush(Page.Novel(it)) },
                editBar = recommendEditBar,
            )
            HomeTab.RANKING -> RankingScreen(
                viewModel = rankingViewModel,
                listState = rankingScroll,
                scrollBehavior = scrollBehaviors.getValue(HomeTab.RANKING),
                onOpenDetail = { onPush(Page.Detail(it)) },
                onDateSheetVisibilityChange = onDateSheetOpen,
                onOpenTag = onOpenTag,
                favorites = favorites,
                onOpenUser = { onPush(Page.User(it)) },
                onOpenBrowseSettings = { onPush(Page.BrowseSettings) },
                editBar = rankingEditBar,
            )
            HomeTab.FEED -> FeedScreen(
                viewModel = feedViewModel,
                scrollBehavior = scrollBehaviors.getValue(HomeTab.FEED),
                favorites = favorites,
                onOpenDetail = { onPush(Page.Detail(it)) },
                onOpenUser = { onPush(Page.User(it)) },
                onOpenLogin = { onPush(Page.Login) },
                onOpenNovel = { onPush(Page.Novel(it)) },
                onOpenSeries = { onPush(Page.Series(it)) },
                editBar = feedEditBar,
            )
            HomeTab.FAVORITES -> FavoritesScreen(
                onOpenPrivate = { onPush(Page.Detail(it, recordHistory = false)) },
                onOpenLogin = { onPush(Page.Login) },
                favorites = favorites,
                scrollBehavior = scrollBehaviors.getValue(HomeTab.FAVORITES),
                selected = favoritesSelected,
                onSelectVisibility = onFavoritesSelectedChange,
                kind = favoritesKind,
                onKindChange = onFavoritesKindChange,
                onOpenDetail = { onPush(Page.Detail(it)) },
                onOpenNovel = { onPush(Page.Novel(it)) },
                onPickerVisibilityChange = onFavoritesPickerOpen,
                editBar = favoritesEditBar,
            )
            HomeTab.PROFILE -> SettingsScreen(
                backdrop = contentBackdrop,
                scrollBehavior = scrollBehaviors.getValue(HomeTab.PROFILE),
                onLogin = { onPush(Page.Login) },
                onTokenLogin = { onPush(Page.TokenLogin) },
                onAccount = { onPush(Page.Account) },
                onOpenFollowing = { onPush(Page.Following) },
                onLogout = onLogout,
                syncing = syncing,
                onOpenSeriesShelf = { onPush(Page.SeriesShelf) },
                onOpenDownloads = { onPush(Page.Downloads) },
                onOpenMutes = { onPush(Page.Mutes) },
                onSyncFavorites = onSyncFavorites,
                onOpenSettings = { onPush(Page.Settings) },
                onOpenFeedback = { onPush(Page.FeedbackHub) },
                onOpenDonate = { onPush(Page.Donate) },
                onOpenAbout = { onPush(Page.About) },
                onOpenCollections = { onPush(Page.Collections) },
                onOpenHistory = { onPush(Page.History) },
                onOpenFanbox = { onPush(Page.FanboxHome) },
                onOpenDetail = { onPush(Page.Detail(it)) },
            )
        }
    }
}
