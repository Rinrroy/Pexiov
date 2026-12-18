package com.nexio.pixiv.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.unit.dp
import com.haooz.nexioui.card.Card
import com.haooz.nexioui.scrolledge.scrollEdge
import com.haooz.nexioui.smalltitle.SmallTitle
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.nexioui.topappbar.SharedScrollBehavior
import com.haooz.nexioui.topappbar.topBarContentTopPadding
import com.nexio.pixiv.data.AuthManager
import com.nexio.pixiv.data.FavoritesStore
import com.nexio.pixiv.data.Illust
import com.nexio.pixiv.ui.components.IllustCard
import com.nexio.pixiv.ui.components.bottomBarContentPadding

@Composable
fun FavoritesScreen(
    favorites: FavoritesStore,
    scrollBehavior: SharedScrollBehavior,
    onOpenDetail: (Illust) -> Unit,
    modifier: Modifier = Modifier,
) {
    val listState = rememberLazyListState()
    val bottomPadding = bottomBarContentPadding()
    LazyColumn(
        state = listState,
        modifier = modifier
            .fillMaxSize()
            .scrollEdge(listState, scrollBehavior)
            .nestedScroll(scrollBehavior.nestedScrollConnection),
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = topBarContentTopPadding(scrollBehavior),
            bottom = bottomPadding,
        ),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item(key = "title") {
            SmallTitle(
                text = if (AuthManager.isLoggedIn) "星标 · 已同步账号 ${AuthManager.userName}" else "星标 · 本地",
            )
        }
        if (favorites.items.isEmpty()) {
            item(key = "empty") {
                Card {
                    NexioText(
                        text = "还没有收藏，进作品详情页点右上角的星",
                        style = NexioTheme.textStyles.footnote1,
                        color = NexioTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(16.dp),
                    )
                }
            }
        } else {
            items(com.nexio.pixiv.data.ContentFilter.visible(favorites.items), key = { it.id }) { illust ->
                IllustCard(illust = illust, onClick = { onOpenDetail(illust) })
            }
        }
    }
}
