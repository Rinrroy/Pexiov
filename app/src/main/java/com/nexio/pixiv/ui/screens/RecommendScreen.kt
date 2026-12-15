package com.nexio.pixiv.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.haooz.nexioui.button.FlatTextButton
import com.haooz.nexioui.scrolledge.scrollEdge
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.nexioui.topappbar.SharedScrollBehavior
import com.haooz.nexioui.topappbar.topBarContentTopPadding
import com.nexio.pixiv.data.AppSettings
import com.nexio.pixiv.data.AuthManager
import com.nexio.pixiv.data.ErrorText
import com.nexio.pixiv.data.Illust
import com.nexio.pixiv.data.PixivRepository
import com.nexio.pixiv.ui.components.IllustCard
import com.nexio.pixiv.ui.components.IllustTile
import com.nexio.pixiv.ui.components.StateCard
import com.nexio.pixiv.ui.components.TileSkeleton
import com.nexio.pixiv.ui.components.bottomBarContentPadding
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.PullToRefresh
import top.yukonga.miuix.kmp.basic.rememberPullToRefreshState

private val PullRefreshTexts = listOf("下拉刷新", "松手刷新", "刷新中…", "刷新完成")

/**
 * 首页推荐：登录后取 v1/illust/recommended（按账号口味）。
 * 未登录时提示去登录，不请求接口。
 * 下拉刷新走 miuix PullToRefresh 标准动画；首屏未回来时先铺脉冲占位格（高 = 宽 × 2）。
 */
@Composable
fun RecommendScreen(
    listState: LazyListState,
    scrollBehavior: SharedScrollBehavior,
    onOpenDetail: (Illust) -> Unit,
    onOpenLogin: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    val repository = remember { PixivRepository() }
    var items by remember { mutableStateOf<List<Illust>>(emptyList()) }
    var loading by remember { mutableStateOf(false) }
    var refreshing by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var loaded by remember { mutableStateOf(false) }

    fun load(isRefresh: Boolean = false) {
        if (!AuthManager.isLoggedIn) return
        error = null
        if (isRefresh) refreshing = true else loading = true
        scope.launch {
            runCatching { repository.recommended() }
                .onSuccess {
                    items = it
                    loaded = true
                }
                .onFailure { if (items.isEmpty()) error = ErrorText.of(it) }
            loading = false
            refreshing = false
        }
    }

    LaunchedEffect(AuthManager.isLoggedIn) { if (AuthManager.isLoggedIn) load() }

    val columns = AppSettings.gridColumns
    val topPadding = topBarContentTopPadding(scrollBehavior)
    val bottomPadding = bottomBarContentPadding()

    when {
        !AuthManager.isLoggedIn -> Box(
            modifier = modifier.fillMaxSize().padding(20.dp),
            contentAlignment = Alignment.Center,
        ) {
            Column2(
                title = "登录后查看专属推荐",
                action = "去登录",
                onAction = onOpenLogin,
            )
        }

        error != null && items.isEmpty() -> Box(
            modifier = modifier.fillMaxSize().padding(24.dp),
            contentAlignment = Alignment.Center,
        ) {
            Column2(title = error ?: "加载失败", action = "重试", onAction = { load() })
        }

        else -> {
            val pullState = rememberPullToRefreshState()
            val refreshColor = NexioTheme.colorScheme.onSurfaceVariant
            PullToRefresh(
                isRefreshing = refreshing,
                onRefresh = { if (!loading && !refreshing) load(isRefresh = true) },
                modifier = modifier.fillMaxSize(),
                pullToRefreshState = pullState,
                // 刷新头落点只由 contentPadding.top 决定：落在折叠顶栏下方
                contentPadding = PaddingValues(top = topPadding),
                color = refreshColor,
                refreshTexts = PullRefreshTexts,
                refreshTextStyle = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.Bold, color = refreshColor),
            ) {
                when {
                    items.isEmpty() && loaded -> Box(
                        modifier = Modifier.fillMaxSize().padding(20.dp),
                    ) {
                        StateCard(text = "暂时没有推荐，待会儿再来看看")
                    }

                    columns <= 1 -> LazyColumn(
                        state = listState,
                        modifier = Modifier
                            .fillMaxSize()
                            .scrollEdge(listState, scrollBehavior)
                            .nestedScroll(scrollBehavior.nestedScrollConnection),
                        contentPadding = PaddingValues(
                            start = 16.dp,
                            end = 16.dp,
                            top = topPadding,
                            bottom = bottomPadding,
                        ),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        if (items.isEmpty()) {
                            items(count = 4, key = { "sk-$it" }) { TileSkeleton() }
                        } else {
                            items(items, key = { it.id }) { illust ->
                                IllustCard(illust = illust, onClick = { onOpenDetail(illust) })
                            }
                        }
                    }

                    else -> {
                        val gridState = rememberLazyStaggeredGridState()
                        LazyVerticalStaggeredGrid(
                            columns = StaggeredGridCells.Fixed(columns),
                            state = gridState,
                            modifier = Modifier
                                .fillMaxSize()
                                .scrollEdge(gridState, scrollBehavior)
                                .nestedScroll(scrollBehavior.nestedScrollConnection),
                            contentPadding = PaddingValues(
                                start = 16.dp,
                                end = 16.dp,
                                top = topPadding,
                                bottom = bottomPadding,
                            ),
                            verticalItemSpacing = 10.dp,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            if (items.isEmpty()) {
                                // 首屏未回来：直接铺占位格（高 = 宽 × 2）+ 脉冲
                                items(count = columns * 4, key = { "sk-$it" }) { TileSkeleton() }
                            } else {
                                items(items, key = { it.id }) { illust ->
                                    IllustTile(illust = illust, onClick = { onOpenDetail(illust) })
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Column2(
    title: String,
    action: String,
    onAction: () -> Unit,
) {
    androidx.compose.foundation.layout.Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        NexioText(
            text = title,
            style = NexioTheme.textStyles.body2,
            color = NexioTheme.colorScheme.onSurfaceVariant,
        )
        FlatTextButton(text = action, onClick = onAction)
    }
}
