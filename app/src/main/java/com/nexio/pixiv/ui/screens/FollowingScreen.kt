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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.haooz.nexioui.card.Card
import com.haooz.nexioui.icon.NexioIcons
import com.haooz.nexioui.icon.extended.ChevronForward
import com.haooz.nexioui.icon.extended.Refresh
import com.haooz.nexioui.iconbutton.IconButton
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
import com.nexio.pixiv.ui.components.AuthorIdentity
import com.nexio.pixiv.ui.components.EmptyState
import com.nexio.pixiv.ui.components.LoadFailure
import com.nexio.pixiv.ui.components.LoadingNote
import com.nexio.pixiv.ui.components.NexioSubPage
import com.nexio.pixiv.ui.components.PageCountBadge
import com.nexio.pixiv.ui.components.RetryNote
import com.nexio.pixiv.ui.components.followLoadMore
import com.nexio.pixiv.ui.components.scrollEdge
import com.nexio.pixiv.ui.components.stateItem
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
            key(selected) {
                LazyColumn(
                    state = list.scroll,
                    modifier = Modifier.fillMaxSize()
                        .scrollEdge(list.scroll, behavior)
                        .collapsibleTopInset(behavior)
                        .nestedScroll(behavior.nestedScrollConnection)
                        .followLoadMore(
                            enabled = authors.isNotEmpty() && page.nextOffset != null,
                            loading = list.loading,
                            onLoadMore = { page.nextOffset?.let { request(it) } },
                            resetKey = selected,
                        ),
                    contentPadding = PaddingValues(
                        start = 16.dp,
                        end = 16.dp,
                        top = subPageTopPadding(hasSmallTitle = false, extra = with(density) { headerHeight.toDp() }),
                        bottom = SubPageBottomPadding,
                    ),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    val failure = list.failedOffset
                    val next = page.nextOffset
                    if (authors.isEmpty()) {
                        stateItem(list.scroll, "state-$next") {
                            when {
                                failure != null -> LoadFailure(title = t(R.string.local_ui_0017)) { request(failure) }
                                next != null -> {
                                    LaunchedEffect(list, next) { request(next) }
                                    LoadingNote()
                                }
                                list.loading -> LoadingNote()
                                page.authors.isEmpty() -> EmptyState(t(R.string.local_ui_0124))
                                else -> EmptyState(t(R.string.all_artists_follow_are_muted))
                            }
                        }
                        return@LazyColumn
                    }
                    if (failure == 0) item(key = "retry-first") { RetryNote { request(0) } }
                    items(authors, key = { it.user.userId }) { author ->
                        FollowingCard(author, onOpenUser, onOpenDetail)
                    }
                    item(key = "tail-$next") {
                        Box(Modifier.fillMaxWidth().padding(vertical = 12.dp), contentAlignment = Alignment.Center) {
                            when {
                                failure != null -> if (failure > 0) RetryNote { request(failure) }
                                next == null -> NexioText(
                                    text = t(R.string.local_ui_0031),
                                    fontSize = 14.sp,
                                    color = NexioTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        }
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
        com.nexio.pixiv.data.AppSettings.r18Scope,
        com.nexio.pixiv.data.AppSettings.showAi,
    ) {
        ContentFilter.visible(author.works).take(3)
    }
    Card(
        onClick = { onOpenUser(user.userId) },
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            AuthorIdentity(
                name = user.name,
                avatarUrl = user.avatarUrl,
                subtitle = if (author.account.isBlank()) "UID ${user.userId}" else "@${author.account}",
            ) {
                Icon(NexioIcons.ChevronForward, null, Modifier.size(18.dp), tint = NexioTheme.colorScheme.onSurfaceVariant)
            }
            if (works.isNotEmpty()) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    works.forEach { work ->
                        FollowingThumb(
                            work = work,
                            onOpenDetail = onOpenDetail,
                            modifier = Modifier.weight(1f).aspectRatio(3f / works.size),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FollowingThumb(work: Illust, onOpenDetail: (Illust) -> Unit, modifier: Modifier = Modifier) {
    val morphBounds = rememberMorphSourceBounds(12f)
    Box(
        modifier = modifier
            .hiddenWhileMorphSource(work.id)
            .morphSourceBounds(morphBounds)
            .continuousClip(12.dp)
            .background(NexioTheme.colorScheme.surfaceVariant)
            .clickable {
                morphBounds.register(work.id)
                onOpenDetail(work)
            },
    ) {
        AsyncImage(
            model = work.thumbUrl,
            contentDescription = work.title.ifBlank { "PID ${work.id}" },
            contentScale = ContentScale.Crop,
            modifier = Modifier.matchParentSize(),
        )
        PageCountBadge(
            pageCount = work.pageCount,
            modifier = Modifier.align(Alignment.BottomEnd).padding(4.dp),
            compact = true,
        )
    }
}
