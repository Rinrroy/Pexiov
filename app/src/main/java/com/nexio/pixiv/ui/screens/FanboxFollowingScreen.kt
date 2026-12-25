package com.nexio.pixiv.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.haooz.nexioui.button.FlatTextButton
import com.haooz.nexioui.card.Card
import com.haooz.nexioui.scrolledge.scrollEdge
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.nexioui.topappbar.collapsibleTopInset
import com.nexio.pixiv.data.AuthManager
import com.nexio.pixiv.data.FanboxApi
import com.nexio.pixiv.data.FanboxCreator
import com.nexio.pixiv.data.FanboxErrors
import com.nexio.pixiv.data.FollowVisibility
import com.nexio.pixiv.data.I18n.t
import com.nexio.pixiv.data.PixivRepository
import com.nexio.pixiv.ui.components.NexioSubPage
import com.nexio.pixiv.ui.components.StateCard
import com.nexio.pixiv.ui.components.rememberLoadingNote
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * FANBOX「我关注的作者」：像官网的「从 pixiv 的已关注用户中搜索」一样，
 * 先拿自己 pixiv 的公开 / 私密关注列表，再用 `creator.listByIds` 查出其中开了 FANBOX 的作者。
 */
@Composable
internal fun FanboxFollowingScreen(
    onBack: () -> Unit,
    onOpenCreator: (String) -> Unit,
    onOpenLogin: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val listState = rememberLazyListState()
    val loadingNote = rememberLoadingNote()
    var creators by remember { mutableStateOf<List<FanboxCreator>>(emptyList()) }
    var scanned by remember { mutableIntStateOf(0) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var attempt by remember { mutableIntStateOf(0) }
    val loggedIn = AuthManager.isLoggedIn && AuthManager.userId > 0L

    LaunchedEffect(attempt, loggedIn) {
        creators = emptyList()
        scanned = 0
        error = null
        if (!loggedIn) {
            loading = false
            return@LaunchedEffect
        }
        loading = true
        runCatching {
            withContext(Dispatchers.IO) {
                val repository = PixivRepository()
                val ids = LinkedHashSet<Long>()
                for (visibility in listOf(FollowVisibility.PUBLIC, FollowVisibility.PRIVATE)) {
                    var offset: Int? = 0
                    var pages = 0
                    while (offset != null && pages < 4) {
                        val page = repository.following(AuthManager.userId, visibility, offset)
                        page.authors.forEach { ids.add(it.user.userId) }
                        offset = page.nextOffset
                        pages += 1
                    }
                }
                val found = LinkedHashMap<String, FanboxCreator>()
                ids.toList().chunked(50).forEach { chunk ->
                    FanboxApi.creatorsByIds(chunk).getOrThrow().forEach { c -> found.putIfAbsent(c.creatorId, c) }
                }
                ids.size to found.values.toList()
            }
        }.fold(
            onSuccess = { (count, list) ->
                scanned = count
                creators = list
            },
            onFailure = { error = FanboxErrors.of(it) },
        )
        loading = false
    }

    NexioSubPage(
        title = t("我关注的作者"),
        onBack = onBack,
        modifier = modifier,
        recordKey = listOf(loggedIn, loading, error, scanned, creators.size),
    ) { behavior, _, _ ->
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .scrollEdge(listState, behavior)
                .collapsibleTopInset(behavior)
                .nestedScroll(behavior.nestedScrollConnection),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = subPageTopPadding(hasSmallTitle = false), bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (!loggedIn) {
                item(key = "login") {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        StateCard(text = t("登录 pixiv 后，这里会列出你在 pixiv 关注的、开了 FANBOX 的作者喵"))
                        FlatTextButton(text = t("登录"), onClick = onOpenLogin)
                    }
                }
                return@LazyColumn
            }
            if (loading) {
                item(key = "loading") {
                    Box(modifier = Modifier.fillMaxWidth().padding(vertical = 32.dp), contentAlignment = Alignment.Center) {
                        NexioText(
                            text = loadingNote,
                            style = NexioTheme.textStyles.footnote1,
                            color = NexioTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                return@LazyColumn
            }
            if (error != null) {
                item(key = "error") {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        StateCard(text = error.orEmpty())
                        FlatTextButton(text = t("重试"), onClick = { attempt += 1 })
                    }
                }
                return@LazyColumn
            }
            item(key = "summary") {
                NexioText(
                    text = t("pixiv 关注") + " $scanned · " + t("其中") + " ${creators.size} " + t("位开了 FANBOX"),
                    style = NexioTheme.textStyles.footnote2,
                    color = NexioTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (creators.isEmpty()) {
                item(key = "empty") { StateCard(text = t("你关注的作者里还没有开 FANBOX 的喵")) }
            } else {
                items(creators, key = { "fc-${it.creatorId}" }) { c ->
                    FanboxFollowedCreatorRow(c = c, onClick = { onOpenCreator(c.creatorId) })
                }
            }
        }
    }
}

@Composable
private fun FanboxFollowedCreatorRow(c: FanboxCreator, onClick: () -> Unit) {
    val theme = NexioTheme.colorScheme
    val category = fanboxCategoryLabel(c.category)
    Card(modifier = Modifier.fillMaxWidth(), insideMargin = PaddingValues(12.dp), onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (c.iconUrl.isNotBlank()) {
                FanboxImage(c.iconUrl, Modifier.size(42.dp).clip(CircleShape))
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    NexioText(
                        text = c.name,
                        style = NexioTheme.textStyles.body2,
                        fontWeight = FontWeight.Medium,
                        color = theme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (category.isNotBlank()) {
                        NexioText(text = category, style = NexioTheme.textStyles.footnote2, color = theme.primary, maxLines = 1)
                    }
                }
                NexioText(
                    text = "@${c.creatorId}",
                    style = NexioTheme.textStyles.footnote2,
                    color = theme.onSurfaceVariant,
                    maxLines = 1,
                )
                if (c.description.isNotBlank()) {
                    NexioText(
                        text = c.description.trim(),
                        style = NexioTheme.textStyles.footnote1,
                        color = theme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}
