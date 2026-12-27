package com.nexio.pixiv.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.haooz.nexioui.button.FlatTextButton
import com.haooz.nexioui.card.Card
import com.haooz.nexioui.card.PressFeedbackType
import com.haooz.nexioui.icon.NexioIcons
import com.haooz.nexioui.icon.extended.ChevronForward
import com.haooz.nexioui.icon.extended.Refresh
import com.haooz.nexioui.iconbutton.IconButton
import com.haooz.nexioui.scrolledge.scrollEdge
import com.haooz.nexioui.segmentedcontrol.SegmentedControl
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.nexioui.topappbar.collapsibleTopInset
import com.haooz.nexioui.topbarmaterial.LocalTopBarMaterial
import com.haooz.softglass.shape.continuousClip
import com.nexio.pixiv.R
import com.nexio.pixiv.data.AuthManager
import com.nexio.pixiv.data.ContentFilter
import com.nexio.pixiv.data.FollowVisibility
import com.nexio.pixiv.data.FollowedAuthor
import com.nexio.pixiv.data.FollowingPage
import com.nexio.pixiv.data.I18n.t
import com.nexio.pixiv.data.Illust
import com.nexio.pixiv.data.MuteStore
import com.nexio.pixiv.data.PixivRepository
import com.nexio.pixiv.ui.components.LoadingMoreNote
import com.nexio.pixiv.ui.components.NexioSubPage
import com.nexio.pixiv.ui.morph.hiddenWhileMorphSource
import com.nexio.pixiv.ui.morph.morphSourceBounds
import com.nexio.pixiv.ui.morph.rememberMorphSourceBounds
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/** Each visibility keeps its own cursor and scroll position for the lifetime of this page. */
private class FollowingList(val visibility: FollowVisibility) {
    val scroll = LazyListState()
    var page by mutableStateOf(FollowingPage(emptyList(), 0))
        private set
    var loading by mutableStateOf(false)
        private set
    var failedOffset by mutableStateOf<Int?>(null)
        private set

    suspend fun load(repository: PixivRepository, owner: Long, offset: Int) {
        if (loading || (offset != 0 && offset != page.nextOffset)) return
        loading = true
        failedOffset = null
        try {
            val result = repository.following(owner, visibility, offset)
            if (owner != AuthManager.userId || !AuthManager.isLoggedIn) return
            if (offset == 0) {
                page = result
                scroll.requestScrollToItem(0)
            } else {
                page = page.append(result)
            }
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (_: Exception) {
            failedOffset = offset
        } finally {
            loading = false
        }
    }
}

@Composable
internal fun FollowingScreen(onBack: () -> Unit, onOpenUser: (Long) -> Unit, onOpenDetail: (Illust) -> Unit) {
    val owner = AuthManager.userId
    if (!AuthManager.isLoggedIn || owner <= 0L) {
        LaunchedEffect(Unit) { onBack() }
        return
    }
    key(owner) {
        val repository = remember { PixivRepository() }
        val scope = rememberCoroutineScope()
        val lists = remember { FollowVisibility.entries.map { FollowingList(it) } }
        var selected by remember { mutableIntStateOf(0) }
        val list = lists[selected]
        val page = list.page
        val authors = remember(page, MuteStore.version) {
            page.authors.filterNot { MuteStore.hiddenUser(it.user.userId) }
        }
        val density = LocalDensity.current
        var headerHeight by remember { mutableIntStateOf(0) }
        fun request(offset: Int) {
            scope.launch { list.load(repository, owner, offset) }
        }
        NexioSubPage(
            title = t(R.string.followed_artists),
            onBack = onBack,
            recordKey = listOf(selected, authors.size, MuteStore.version, list.failedOffset, list.loading, headerHeight),
            endAction = { backdrop, alpha, shadow ->
                IconButton(
                    onClick = { request(0) },
                    enabled = !list.loading,
                    backdrop = backdrop,
                    icon = NexioIcons.Refresh,
                    contentDescription = t(R.string.refresh_following_list),
                    backdropAlpha = alpha,
                    shadowAlpha = shadow,
                )
            },
            headerOverlay = { _, backdrop ->
                Box(Modifier.fillMaxWidth().onSizeChanged { headerHeight = it.height }) {
                    SegmentedControl(
                        options = listOf(t(R.string.label_public), t(R.string.visibility_private)),
                        selectedIndex = selected,
                        onSelect = { selected = it },
                        backdrop = backdrop,
                        surfaceAlpha = LocalTopBarMaterial.current?.alpha?.invoke() ?: 1f,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
                    )
                }
            },
        ) { behavior, _, _ ->
            val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
            key(selected) {
                LazyColumn(
                    state = list.scroll,
                    modifier = Modifier.fillMaxSize()
                        .scrollEdge(list.scroll, behavior)
                        .collapsibleTopInset(behavior)
                        .nestedScroll(behavior.nestedScrollConnection),
                    contentPadding = PaddingValues(
                        start = 16.dp,
                        end = 16.dp,
                        top = subPageTopPadding(hasSmallTitle = false, extra = with(density) { headerHeight.toDp() }),
                        bottom = bottom + 20.dp,
                    ),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    val failure = list.failedOffset
                    if (failure == 0) item(key = "retry-first") { RetryFollowing { request(0) } }
                    items(authors, key = { it.user.userId }) { author ->
                        FollowingCard(author, onOpenUser, onOpenDetail)
                    }
                    val next = page.nextOffset
                    item(key = "tail-$next") {
                        Box(Modifier.fillMaxWidth().padding(vertical = 12.dp), contentAlignment = Alignment.Center) {
                            when {
                                failure != null -> if (failure > 0) RetryFollowing { request(failure) }
                                next != null -> {
                                    // 由尾项进入视口触发。请求由页面持有，滚离尾项时不会丢掉这一页。
                                    LaunchedEffect(list, next) { request(next) }
                                    LoadingMoreNote()
                                }
                                page.authors.isEmpty() -> Hint(t(R.string.no_authors_followed_here_yet))
                                authors.isEmpty() -> Hint(t(R.string.all_artists_follow_are_muted))
                                else -> Hint(t(R.string.youve_reached_end_this_list))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RetryFollowing(retry: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(vertical = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Hint(t(R.string.couldnt_load_list_try_again))
        FlatTextButton(text = t(R.string.retry), onClick = retry)
    }
}

@Composable
private fun FollowingCard(author: FollowedAuthor, onOpenUser: (Long) -> Unit, onOpenDetail: (Illust) -> Unit) {
    val user = author.user
    val works = remember(
        author.works,
        MuteStore.version,
        com.nexio.pixiv.data.AppSettings.r18Enabled,
        com.nexio.pixiv.data.AppSettings.r18gEnabled,
        com.nexio.pixiv.data.AppSettings.showAi,
    ) {
        ContentFilter.visible(author.works).take(3)
    }
    Card(
        onClick = { onOpenUser(user.userId) },
        modifier = Modifier.fillMaxWidth(),
        pressFeedbackType = PressFeedbackType.Sink,
    ) {
        Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(
                    Modifier.size(44.dp).clip(CircleShape).background(NexioTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    NexioText(
                        text = user.name.take(user.name.offsetByCodePoints(0, 1)),
                        style = NexioTheme.textStyles.body1,
                        color = NexioTheme.colorScheme.onPrimaryContainer,
                    )
                    if (user.avatarUrl.isNotBlank()) {
                        AsyncImage(user.avatarUrl, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                    }
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    NexioText(user.name, style = NexioTheme.textStyles.body1, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    NexioText(
                        text = if (author.account.isBlank()) "UID ${user.userId}" else "@${author.account}",
                        style = NexioTheme.textStyles.footnote2,
                        color = NexioTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Icon(NexioIcons.ChevronForward, null, Modifier.size(18.dp), tint = NexioTheme.colorScheme.onSurfaceVariant)
            }
            if (works.isNotEmpty()) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    works.forEach { work ->
                        FollowingThumb(work = work, onOpenDetail = onOpenDetail, modifier = Modifier.weight(1f))
                    }
                    repeat(3 - works.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

@Composable
private fun FollowingThumb(work: Illust, onOpenDetail: (Illust) -> Unit, modifier: Modifier = Modifier) {
    val morphBounds = rememberMorphSourceBounds(10f)
    AsyncImage(
        model = work.thumbUrl,
        contentDescription = work.title.ifBlank { "PID ${work.id}" },
        contentScale = ContentScale.Crop,
        modifier = modifier
            .aspectRatio(1f)
            .hiddenWhileMorphSource(work.id)
            .morphSourceBounds(morphBounds)
            .continuousClip(10.dp)
            .background(NexioTheme.colorScheme.surfaceVariant)
            .clickable {
                morphBounds.register(work.id)
                onOpenDetail(work)
            },
    )
}
