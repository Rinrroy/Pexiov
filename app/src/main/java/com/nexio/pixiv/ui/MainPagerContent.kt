package com.nexio.pixiv.ui

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import com.haooz.nexioui.topappbar.SharedScrollBehavior
import com.haooz.softglass.backdrop.GlassBackdrop
import com.nexio.pixiv.data.FavoritesStore
import com.nexio.pixiv.data.HomeTab
import com.nexio.pixiv.data.Illust
import com.nexio.pixiv.data.Novel
import com.nexio.pixiv.data.PixivisionItem
import com.nexio.pixiv.data.SeriesRef
import com.nexio.pixiv.ui.components.EditBarHost
import com.nexio.pixiv.ui.components.LocalScrollToTopController
import com.nexio.pixiv.ui.components.ScrollToTopController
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
    updates: com.nexio.pixiv.ui.UpdateViewModel,
    scrollBehaviors: Map<HomeTab, com.haooz.nexioui.topappbar.SharedScrollBehavior>,
    recommendViewModel: RecommendViewModel,
    rankingViewModel: RankingViewModel,
    favorites: FavoritesStore,
    /** 主页内容采样层：页内下拉 / 弹层采它，与顶栏 / 底栏 / 侧栏同源（Nexio 同构，三层分离）。 */
    contentBackdrop: GlassBackdrop,
    onPush: (Page) -> Unit,
    rankingControls: RankingControlsState,
    onLogout: () -> Unit,
    syncing: Boolean,
    onSyncFavorites: () -> Unit,
    /** 手指开始横向拖页时回调：用来打断仍在进行的点选切页动画（对齐 NexioSchedule 导入导出页手势接管）。 */
    onUserDragStart: () -> Unit = {},
    onUserDragEnd: (Int) -> Unit = {},
    /** 排行页编辑底栏宿主：排行页长按多选同样上报这里，由主界面底栏槽位绘制。 */
    rankingEditBar: EditBarHost? = null,
    /** 推荐页编辑底栏宿主：推荐页长按多选上报这里，由主界面底栏槽位绘制。 */
    recommendEditBar: EditBarHost? = null,
    /** 动态页编辑底栏宿主：动态页长按多选上报这里，由主界面底栏槽位绘制。 */
    feedEditBar: EditBarHost? = null,
    /** 退出登录确认弹窗是否打开（状态在主界面，打开时主页底栏让位收起）。 */
    confirmLogout: Boolean = false,
    onConfirmLogoutChange: (Boolean) -> Unit = {},
    /** 每个主页签自己的回顶控制器：顶栏点击只回顶当前页签，不影响预挂的相邻页。 */
    scrollTopControllers: Map<HomeTab, ScrollToTopController>,
) {
    // 四个页面常驻后，父层任何重组都会重跑这里：固定跳转回调实例，避免页面参数每帧变化导致整页重组。
    val pushLatest = rememberUpdatedState(onPush)
    val openDetail: (Illust) -> Unit = remember { { pushLatest.value(Page.Detail(it)) } }
    val openLogin: () -> Unit = remember { { pushLatest.value(Page.Login) } }
    val openNovel: (Novel) -> Unit = remember { { pushLatest.value(Page.Novel(it)) } }
    val openPixivision: (PixivisionItem) -> Unit = remember {
        { item ->
            pushLatest.value(Page.Pixivision(item.id, item.title, item.coverUrl, item.category))
        }
    }
    val openPixivisionArchive: () -> Unit = remember { { pushLatest.value(Page.PixivisionArchive) } }
    val openUser: (Long) -> Unit = remember { { pushLatest.value(Page.User(it)) } }
    val openBrowseSettings: () -> Unit = remember { { pushLatest.value(Page.BrowseSettings) } }
    val openSeries: (SeriesRef) -> Unit = remember { { pushLatest.value(Page.Series(it)) } }
    val openUpdate: () -> Unit = remember { { pushLatest.value(Page.Update) } }
    val openTokenLogin: () -> Unit = remember { { pushLatest.value(Page.TokenLogin) } }
    val openAccount: () -> Unit = remember { { pushLatest.value(Page.Account) } }
    val openFavorites: () -> Unit = remember { { pushLatest.value(Page.Favorites) } }
    val openFollowing: () -> Unit = remember { { pushLatest.value(Page.Following) } }
    val openMutes: () -> Unit = remember { { pushLatest.value(Page.Mutes) } }
    val openCache: () -> Unit = remember { { pushLatest.value(Page.Cache) } }
    val openSeriesShelf: () -> Unit = remember { { pushLatest.value(Page.SeriesShelf) } }
    val openDownloads: () -> Unit = remember { { pushLatest.value(Page.Downloads) } }
    val openFeedback: () -> Unit = remember { { pushLatest.value(Page.FeedbackHub) } }
    val openDonate: () -> Unit = remember { { pushLatest.value(Page.Donate) } }
    val openCollections: () -> Unit = remember { { pushLatest.value(Page.Collections) } }
    val openHistory: () -> Unit = remember { { pushLatest.value(Page.History) } }
    val openFanbox: () -> Unit = remember { { pushLatest.value(Page.FanboxHome()) } }
    HorizontalPageSwitch(
        state = pageState,
        pageCount = HomeTab.entries.size,
        modifier = Modifier.fillMaxSize(),
        preloadAllPages = true,
        onGestureStart = onUserDragStart,
        onGestureEnd = onUserDragEnd,
    ) { current ->
        val tab = HomeTab.entries[current]
        CompositionLocalProvider(LocalScrollToTopController provides scrollTopControllers.getValue(tab)) {
            when (tab) {
                HomeTab.RECOMMEND -> RecommendScreen(
                    viewModel = recommendViewModel,
                    listState = recommendScroll,
                    gridState = recommendGrid,
                    scrollBehavior = scrollBehaviors.getValue(HomeTab.RECOMMEND),
                    onOpenDetail = openDetail,
                    onOpenLogin = openLogin,
                    onOpenPixivision = openPixivision,
                    onOpenPixivisionArchive = openPixivisionArchive,
                    favorites = favorites,
                    onOpenNovel = openNovel,
                    editBar = recommendEditBar,
                )
                HomeTab.RANKING -> RankingScreen(
                    viewModel = rankingViewModel,
                    listState = rankingScroll,
                    scrollBehavior = scrollBehaviors.getValue(HomeTab.RANKING),
                    onOpenDetail = openDetail,
                    rankingControls = rankingControls,
                    favorites = favorites,
                    onOpenUser = openUser,
                    onOpenBrowseSettings = openBrowseSettings,
                    onOpenNovel = openNovel,
                    editBar = rankingEditBar,
                )
                HomeTab.FEED -> FeedScreen(
                    viewModel = feedViewModel,
                    scrollBehavior = scrollBehaviors.getValue(HomeTab.FEED),
                    favorites = favorites,
                    onOpenDetail = openDetail,
                    onOpenUser = openUser,
                    onOpenLogin = openLogin,
                    onOpenNovel = openNovel,
                    onOpenSeries = openSeries,
                    editBar = feedEditBar,
                )
                HomeTab.PROFILE -> SettingsScreen(
                    backdrop = contentBackdrop,
                    scrollBehavior = scrollBehaviors.getValue(HomeTab.PROFILE),
                    updates = updates,
                    onOpenUpdate = openUpdate,
                    onLogin = openLogin,
                    onTokenLogin = openTokenLogin,
                    onAccount = openAccount,
                    favorites = favorites,
                    onOpenFavorites = openFavorites,
                    onOpenProfile = openUser,
                    onOpenFollowing = openFollowing,
                    onOpenMutes = openMutes,
                    onOpenCache = openCache,
                    onLogout = onLogout,
                    syncing = syncing,
                    onOpenSeriesShelf = openSeriesShelf,
                    onOpenDownloads = openDownloads,
                    onSyncFavorites = onSyncFavorites,
                    onOpenFeedback = openFeedback,
                    onOpenDonate = openDonate,
                    onOpenCollections = openCollections,
                    onOpenHistory = openHistory,
                    onOpenFanbox = openFanbox,
                    onOpenDetail = openDetail,
                    confirmLogout = confirmLogout,
                    onConfirmLogoutChange = onConfirmLogoutChange,
                )
            }
        }
    }
}
