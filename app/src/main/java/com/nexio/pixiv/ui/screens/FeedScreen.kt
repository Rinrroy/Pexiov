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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.haooz.nexioui.button.FlatTextButton
import com.haooz.nexioui.card.Card
import com.haooz.nexioui.icon.NexioIcons
import com.haooz.nexioui.icon.extended.Favorites
import com.haooz.nexioui.icon.extended.FavoritesFill
import com.haooz.nexioui.progressindicator.CircularProgressIndicator
import com.haooz.nexioui.scrolledge.scrollEdge
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.nexioui.topappbar.SharedScrollBehavior
import com.haooz.nexioui.topappbar.topBarContentTopPadding
import com.nexio.pixiv.data.AppSettings
import com.nexio.pixiv.data.ContentFilter
import com.nexio.pixiv.data.FavoritesStore
import com.nexio.pixiv.data.FeedEntry
import com.nexio.pixiv.data.FollowFeed
import com.nexio.pixiv.data.I18n
import com.nexio.pixiv.data.Illust
import com.nexio.pixiv.ui.FeedViewModel
import com.nexio.pixiv.ui.components.bottomBarContentPadding
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import top.yukonga.miuix.kmp.basic.PullToRefresh
import top.yukonga.miuix.kmp.basic.rememberPullToRefreshState

@Composable
internal fun FeedScreen(
    viewModel: FeedViewModel,
    scrollBehavior: SharedScrollBehavior,
    favorites: FavoritesStore,
    onOpenDetail: (Illust) -> Unit,
    onOpenUser: (Long) -> Unit,
    onOpenLogin: () -> Unit,
) {
    val owner = FollowFeed.owner
    val color = NexioTheme.colorScheme.onSurfaceVariant
    val top = topBarContentTopPadding(scrollBehavior)
    val bottom = bottomBarContentPadding()
    if (owner <= 0L || owner != viewModel.owner) {
        Box(Modifier.fillMaxSize().padding(top = top, bottom = bottom), contentAlignment = Alignment.Center) {
            if (owner <= 0L) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    NexioText(
                        text = feedText(
                            "登录后查看关注作者的新作",
                            "登入後查看追蹤作者的新作",
                            "Sign in to see new works from artists you follow",
                            "ログインしてフォロー中の作者の新作を表示",
                        ),
                        style = NexioTheme.textStyles.body2,
                        color = color,
                    )
                    FlatTextButton(text = I18n.t("登录"), onClick = onOpenLogin)
                }
            } else {
                CircularProgressIndicator()
            }
        }
        return
    }
    key(owner) {
        LaunchedEffect(viewModel, owner) { viewModel.ensureLoaded() }
        val scroll = viewModel.scroll
        val page = viewModel.page
        val entries = remember(page, AppSettings.r18Enabled, AppSettings.r18gEnabled, AppSettings.showAi) {
            page?.entries.orEmpty().filter { ContentFilter.visible(it.work) }
        }
        val failure = viewModel.failedOffset
        val next = page?.nextOffset
        PullToRefresh(
            isRefreshing = viewModel.refreshing,
            onRefresh = viewModel::refresh,
            modifier = Modifier.fillMaxSize(),
            pullToRefreshState = rememberPullToRefreshState(),
            contentPadding = PaddingValues(top = top),
            color = color,
            refreshTexts = listOf(
                feedText("下拉刷新", "下拉重新整理", "Pull to refresh", "引いて更新"),
                feedText("松手刷新", "放開以重新整理", "Release to refresh", "離して更新"),
                feedText("刷新中…", "重新整理中…", "Refreshing…", "更新中…"),
                feedText("刷新完成", "重新整理完成", "Refreshed", "更新完了"),
            ),
            refreshTextStyle = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.Bold, color = color),
        ) {
            LazyColumn(
                state = scroll,
                modifier = Modifier.fillMaxSize().scrollEdge(scroll, scrollBehavior).nestedScroll(scrollBehavior.nestedScrollConnection),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = top, bottom = bottom),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                if (failure == 0) item(key = "retry-first") { FeedRetry(viewModel::retry) }
                items(entries, key = { it.work.id }) { entry ->
                    FeedCard(entry, favorites, onOpenDetail, onOpenUser)
                }
                if (failure != 0) {
                    item(key = "tail-$next") {
                        Box(Modifier.fillMaxWidth().padding(vertical = 18.dp), contentAlignment = Alignment.Center) {
                            when {
                                failure != null -> FeedRetry(viewModel::retry)
                                page == null || viewModel.loadingMore -> CircularProgressIndicator()
                                viewModel.refreshing -> Unit
                                next == null -> NexioText(
                                    text = if (entries.isEmpty()) {
                                        feedText("暂时没有可显示的新作", "暫時沒有可顯示的新作", "No new works to show yet", "表示できる新作はまだありません")
                                    } else {
                                        feedText("已看完关注动态", "已看完追蹤動態", "You’re all caught up", "すべての新作を表示しました")
                                    },
                                    style = NexioTheme.textStyles.footnote2,
                                    color = color,
                                )
                                viewModel.manualMore -> FlatTextButton(
                                    text = feedText("加载更多", "載入更多", "Load more", "もっと見る"),
                                    onClick = viewModel::loadMore,
                                )
                                else -> LaunchedEffect(next) { viewModel.loadMore() }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FeedRetry(onClick: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(vertical = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        NexioText(
            text = feedText("动态加载失败", "動態載入失敗", "Couldn’t load the feed", "新作を読み込めませんでした"),
            style = NexioTheme.textStyles.body2,
            color = NexioTheme.colorScheme.onSurfaceVariant,
        )
        FlatTextButton(text = I18n.t("重试"), onClick = onClick)
    }
}

@Composable
private fun FeedCard(entry: FeedEntry, favorites: FavoritesStore, onOpenDetail: (Illust) -> Unit, onOpenUser: (Long) -> Unit) {
    val work = entry.work
    val colors = NexioTheme.colorScheme
    val locale = I18n.locale
    val date = remember(work.createDate, locale) {
        runCatching {
            OffsetDateTime.parse(work.createDate).atZoneSameInstant(ZoneId.systemDefault())
                .format(DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT).withLocale(locale))
        }.getOrDefault(work.createDateLabel)
    }
    val starred = favorites.contains(work.id)
    val ratio = if (work.width > 0 && work.height > 0) (work.width.toFloat() / work.height).coerceIn(0.6f, 3f) else 1f
    Card(modifier = Modifier.widthIn(max = 600.dp).fillMaxWidth(), insideMargin = PaddingValues(0.dp)) {
        Column {
            Row(modifier = Modifier.fillMaxWidth().padding(end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Row(
                    modifier = Modifier.weight(1f).clickable { onOpenUser(work.userId) }.padding(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.size(40.dp).clip(CircleShape).background(colors.primaryContainer), contentAlignment = Alignment.Center) {
                        NexioText(
                            text = work.userName.take(work.userName.offsetByCodePoints(0, 1)),
                            style = NexioTheme.textStyles.body1,
                            color = colors.onPrimaryContainer,
                        )
                        if (entry.avatarUrl.isNotEmpty()) {
                            AsyncImage(entry.avatarUrl, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                        }
                    }
                    Column(Modifier.weight(1f)) {
                        NexioText(work.userName, style = NexioTheme.textStyles.body1, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (date.isNotEmpty()) {
                            NexioText(date, style = NexioTheme.textStyles.footnote2, color = colors.onSurfaceVariant, maxLines = 1)
                        }
                    }
                }
                Icon(
                    imageVector = if (starred) NexioIcons.FavoritesFill else NexioIcons.Favorites,
                    contentDescription = if (starred) {
                        feedText("取消星标", "取消星標", "Remove from favorites", "ブックマークを解除")
                    } else {
                        feedText("加星标", "加星標", "Add to favorites", "ブックマークに追加")
                    },
                    modifier = Modifier.size(48.dp).clip(CircleShape).clickable { favorites.toggle(work) }.padding(12.dp),
                    tint = if (starred) colors.primary else colors.onSurfaceVariant,
                )
            }
            Column(Modifier.fillMaxWidth().clickable { onOpenDetail(work) }) {
                Box(Modifier.fillMaxWidth().aspectRatio(ratio).background(colors.onSurfaceVariant.copy(alpha = 0.06f))) {
                    AsyncImage(
                        model = if (AppSettings.masterImage) work.masterUrl else work.coverUrl,
                        contentDescription = work.title,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Fit,
                    )
                    work.pageLabel?.let { label ->
                        NexioText(
                            text = label,
                            modifier = Modifier.align(Alignment.TopEnd).padding(10.dp).background(Color.Black.copy(0.5f), CircleShape)
                                .padding(horizontal = 8.dp, vertical = 3.dp),
                            style = NexioTheme.textStyles.footnote2,
                            color = Color.White,
                        )
                    }
                }
                NexioText(
                    text = work.title.ifBlank { "ID ${work.id}" },
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                    style = NexioTheme.textStyles.body1,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

private fun feedText(hans: String, hant: String, en: String, ja: String): String = when (I18n.locale.language) {
    "en" -> en
    "ja" -> ja
    "zh" -> if (I18n.locale.country in listOf("TW", "HK", "MO") || I18n.locale.script == "Hant") hant else hans
    else -> hans
}
