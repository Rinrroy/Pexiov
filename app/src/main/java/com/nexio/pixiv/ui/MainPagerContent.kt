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
import com.nexio.pixiv.ui.screens.FavoritesScreen
import com.nexio.pixiv.ui.screens.RankingScreen
import com.nexio.pixiv.ui.screens.RecommendScreen
import com.nexio.pixiv.ui.screens.SettingsScreen

@Composable
internal fun MainPagerContent(
    pagerState: PagerState,
    listState: androidx.compose.foundation.lazy.LazyListState,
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
        when (current) {
            0 -> RecommendScreen(
                viewModel = recommendViewModel,
                listState = listState,
                scrollBehavior = scrollBehavior,
                onOpenDetail = { onPush(Page.Detail(it)) },
                onOpenLogin = { onPush(Page.Login) },
                onOpenPixivision = { item ->
                    onPush(Page.Pixivision(item.id, item.title, item.coverUrl))
                },
                favorites = favorites,
            )
            1 -> RankingScreen(
                viewModel = rankingViewModel,
                listState = listState,
                scrollBehavior = scrollBehavior,
                onOpenDetail = { onPush(Page.Detail(it)) },
                onDateSheetVisibilityChange = onDateSheetOpen,
                onOpenTag = onOpenTag,
                favorites = favorites,
            )
            2 -> FavoritesScreen(
                favorites = favorites,
                scrollBehavior = scrollBehavior,
                onOpenDetail = { onPush(Page.Detail(it)) },
            )
            else -> SettingsScreen(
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
