package com.nexio.pixiv.ui

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.haooz.nexioui.topappbar.SharedScrollBehavior
import com.haooz.softglass.backdrop.GlassBackdrop
import com.nexio.pixiv.data.FavoritesStore
import com.nexio.pixiv.data.HomeTab
import com.nexio.pixiv.ui.screens.FavoritesScreen
import com.nexio.pixiv.ui.screens.FeedScreen
import com.nexio.pixiv.ui.screens.RankingScreen
import com.nexio.pixiv.ui.screens.RecommendScreen
import com.nexio.pixiv.ui.screens.SettingsScreen

@Composable
internal fun MainPagerContent(
    pagerState: PagerState,
    recommendScroll: LazyListState,
    rankingScroll: LazyListState,
    feedViewModel: FeedViewModel,
    scrollBehavior: com.haooz.nexioui.topappbar.SharedScrollBehavior,
    recommendViewModel: RecommendViewModel,
    rankingViewModel: RankingViewModel,
    favorites: FavoritesStore,
    /** 主页内容采样层：页内下拉 / 弹层采它，与顶栏 / 底栏 / 侧栏同源（Nexio 同构，三层分离）。 */
    contentBackdrop: GlassBackdrop,
    onPush: (Page) -> Unit,
    onDateSheetOpen: (Boolean) -> Unit,
    onLogout: () -> Unit,
    onSyncFavorites: () -> Unit,
    onOpenAiTranslate: () -> Unit,
    onOpenTag: (String) -> Unit,
) {
    HorizontalPager(
        state = pagerState,
        modifier = Modifier.fillMaxSize(),
        beyondViewportPageCount = 0,
    ) { current ->
        when (HomeTab.entries[current]) {
            HomeTab.RECOMMEND -> RecommendScreen(
                viewModel = recommendViewModel,
                listState = recommendScroll,
                scrollBehavior = scrollBehavior,
                onOpenDetail = { onPush(Page.Detail(it)) },
                onOpenLogin = { onPush(Page.Login) },
                onOpenPixivision = { item ->
                    onPush(Page.Pixivision(item.id, item.title, item.coverUrl))
                },
                favorites = favorites,
            )
            HomeTab.RANKING -> RankingScreen(
                viewModel = rankingViewModel,
                listState = rankingScroll,
                scrollBehavior = scrollBehavior,
                onOpenDetail = { onPush(Page.Detail(it)) },
                onDateSheetVisibilityChange = onDateSheetOpen,
                onOpenTag = onOpenTag,
                favorites = favorites,
            )
            HomeTab.FEED -> FeedScreen(
                viewModel = feedViewModel,
                scrollBehavior = scrollBehavior,
                favorites = favorites,
                onOpenDetail = { onPush(Page.Detail(it)) },
                onOpenUser = { onPush(Page.User(it)) },
                onOpenLogin = { onPush(Page.Login) },
            )
            HomeTab.FAVORITES -> FavoritesScreen(
                favorites = favorites,
                scrollBehavior = scrollBehavior,
                onOpenDetail = { onPush(Page.Detail(it)) },
            )
            HomeTab.PROFILE -> SettingsScreen(
                backdrop = contentBackdrop,
                scrollBehavior = scrollBehavior,
                onLogin = { onPush(Page.Login) },
                onTokenLogin = { onPush(Page.TokenLogin) },
                onAccount = { onPush(Page.Account) },
                onOpenFollowing = { onPush(Page.Following) },
                onLogout = onLogout,
                onSyncFavorites = onSyncFavorites,
                onOpenSettings = { onPush(Page.Settings) },
                onOpenAbout = { onPush(Page.About) },
                onOpenCollections = { onPush(Page.Collections) },
                onOpenHistory = { onPush(Page.History) },
                onOpenDetail = { onPush(Page.Detail(it)) },
            )
        }
    }
}
