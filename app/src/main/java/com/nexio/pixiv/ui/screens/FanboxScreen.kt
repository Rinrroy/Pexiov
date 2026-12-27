package com.nexio.pixiv.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.haooz.nexioui.button.ButtonDefaults
import com.haooz.nexioui.button.FlatTextButton
import com.haooz.nexioui.card.Card
import com.haooz.nexioui.icon.NexioIcons
import com.haooz.nexioui.icon.extended.Link
import com.haooz.nexioui.iconbutton.IconButton
import com.haooz.nexioui.scrolledge.scrollEdge
import com.haooz.nexioui.segmentedcontrol.SegmentedControl
import com.haooz.nexioui.smalltitle.SmallTitle
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.textfield.TextField
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.nexioui.topappbar.collapsibleTopInset
import com.haooz.softglass.backdrop.backdrops.rememberLayerBackdrop
import com.haooz.softglass.melt.GlassMeltConfig
import com.haooz.softglass.melt.GlassMeltGroup
import com.nexio.pixiv.R
import com.nexio.pixiv.data.AiSettings
import com.nexio.pixiv.data.AuthManager
import com.nexio.pixiv.data.FanboxApi
import com.nexio.pixiv.data.FanboxBlock
import com.nexio.pixiv.data.FanboxCreator
import com.nexio.pixiv.data.FanboxEmbed
import com.nexio.pixiv.data.FanboxErrors
import com.nexio.pixiv.data.FanboxFile
import com.nexio.pixiv.data.FanboxFollowing
import com.nexio.pixiv.data.FanboxImage as FanboxPostImage
import com.nexio.pixiv.data.FanboxPlan
import com.nexio.pixiv.data.FanboxPost
import com.nexio.pixiv.data.FanboxPostDetail
import com.nexio.pixiv.data.FanboxTag
import com.nexio.pixiv.data.FanboxTagCount
import com.nexio.pixiv.data.FanboxUrls
import com.nexio.pixiv.data.I18n.t
import com.nexio.pixiv.data.TagAbstractTranslation
import com.nexio.pixiv.ui.components.NexioSubPage
import com.nexio.pixiv.ui.components.StateCard
import com.nexio.pixiv.ui.components.rememberLoadingNote
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

/**
 * FANBOX 首页：搜索入口 + 「关注 / 推荐」两段（默认关注）。
 * - 关注：pixiv 关注里开了 FANBOX 的作者 + 他们的最新投稿；
 * - 推荐：官方推荐创作者（可查看更多）与来自 FANBOX 的最新消息。
 */
@Composable
internal fun FanboxHomeScreen(
    onBack: () -> Unit,
    onOpenSearch: () -> Unit,
    onOpenFollowing: () -> Unit,
    onOpenCreator: (String) -> Unit,
    onOpenPost: (String, String) -> Unit,
    onOpenLogin: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val listState = rememberLazyListState()
    val loadingNote = rememberLoadingNote()
    val scope = rememberCoroutineScope()
    // 列表内分段的采样层：永不录制的空层 → 实色玻璃观感，不会采到自己（同排行 / 推荐页）。
    val tabsBackdrop = rememberLayerBackdrop()
    var tab by remember { mutableIntStateOf(0) }
    val loggedIn = AuthManager.isLoggedIn && AuthManager.userId > 0L
    // 推荐
    var limit by remember { mutableIntStateOf(12) }
    var creators by remember { mutableStateOf<List<FanboxCreator>>(emptyList()) }
    var official by remember { mutableStateOf<List<FanboxPost>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var loadingMore by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var endReached by remember { mutableStateOf(false) }
    var attempt by remember { mutableIntStateOf(0) }
    // 关注
    var followCreators by remember { mutableStateOf<List<FanboxCreator>>(emptyList()) }
    var followPosts by remember { mutableStateOf<List<FanboxPost>>(emptyList()) }
    var followLoading by remember { mutableStateOf(false) }
    var followError by remember { mutableStateOf<String?>(null) }
    var followAttempt by remember { mutableIntStateOf(0) }

    LaunchedEffect(limit, attempt) {
        if (creators.isEmpty()) loading = true
        error = null
        FanboxApi.recommendedCreators(limit).fold(
            onSuccess = { list ->
                creators = list
                if (list.size < limit || list.size >= 60) endReached = true
            },
            onFailure = {
                if (creators.isEmpty()) error = FanboxErrors.of(it)
            },
        )
        loading = false
        loadingMore = false
    }
    LaunchedEffect(attempt) {
        FanboxApi.officialPosts(5).onSuccess { if (official.isEmpty()) official = it }
    }
    LaunchedEffect(tab, loggedIn, followAttempt) {
        if (tab != 0 || !loggedIn) return@LaunchedEffect
        followLoading = true
        followError = null
        runCatching {
            val force = followAttempt > 0
            FanboxFollowing.creators(force) to FanboxFollowing.feed(force)
        }.fold(
            onSuccess = { (people, posts) ->
                followCreators = people
                followPosts = posts
            },
            onFailure = { followError = FanboxErrors.of(it) },
        )
        followLoading = false
    }

    fun loadMore() {
        if (loading || loadingMore || endReached) return
        loadingMore = true
        limit = (limit * 2).coerceAtMost(60)
    }

    NexioSubPage(
        title = "FANBOX",
        onBack = onBack,
        modifier = modifier,
        recordKey = listOf(tab, limit, loading, error, creators.size, official.size, endReached, followLoading, followError, followCreators.size, followPosts.size),
    ) { behavior, _, _ ->
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .scrollEdge(listState, behavior)
                .collapsibleTopInset(behavior)
                .nestedScroll(behavior.nestedScrollConnection),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = subPageTopPadding(hasSmallTitle = false),
                bottom = 32.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // 「关注 / 推荐」放回列表首项：随内容一起滚动、滚出屏幕上缘（同排行页日期行）
            item(key = "tabs") {
                GlassMeltGroup(
                    modifier = Modifier.fillMaxWidth(),
                    config = GlassMeltConfig(enabled = false),
                ) {
                    SegmentedControl(
                        options = listOf(t(R.string.follow), t(R.string.recommendations)),
                        selectedIndex = tab,
                        onSelect = { index ->
                            if (index != tab) {
                                tab = index
                                scope.launch { listState.scrollToItem(0) }
                            }
                        },
                        backdrop = tabsBackdrop,
                        surfaceAlpha = 0f,
                        selectOnPress = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
            item(key = "search") {
                FanboxEntryCard(
                    text = "🔍 " + t(R.string.search_creators_tags),
                    modifier = Modifier.fillMaxWidth(),
                    onClick = onOpenSearch,
                )
            }

            if (tab == 0) {
                when {
                    !loggedIn -> item(key = "follow-login") {
                        Card(modifier = Modifier.fillMaxWidth(), insideMargin = PaddingValues(14.dp)) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                NexioText(
                                    text = t(R.string.login_recommendations),
                                    style = NexioTheme.textStyles.footnote1,
                                    color = NexioTheme.colorScheme.onSurfaceVariant,
                                )
                                FlatTextButton(text = t(R.string.sign_in), onClick = onOpenLogin)
                            }
                        }
                    }
                    followLoading && followCreators.isEmpty() -> item(key = "follow-loading") {
                        Box(modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp), contentAlignment = Alignment.Center) {
                            NexioText(
                                text = loadingNote,
                                style = NexioTheme.textStyles.footnote1,
                                color = NexioTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    followError != null && followCreators.isEmpty() -> item(key = "follow-error") {
                        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            StateCard(text = followError.orEmpty())
                            FlatTextButton(text = t(R.string.retry), onClick = { followAttempt += 1 })
                        }
                    }
                    followCreators.isEmpty() && !followLoading -> item(key = "follow-empty") {
                        StateCard(text = t(R.string.none_artists_follow_have_fanbox))
                    }
                    else -> {
                        item(key = "follow-head") {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                SmallTitle(
                                    text = t(R.string.artists_followed) + " · ${followCreators.size}",
                                    modifier = Modifier.weight(1f),
                                )
                                FlatTextButton(text = t(R.string.view_all), onClick = onOpenFollowing)
                            }
                        }
                        item(key = "follow-row") {
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                items(followCreators, key = { "fc-${it.creatorId}" }) { c ->
                                    Column(
                                        modifier = Modifier.width(68.dp).clickable { onOpenCreator(c.creatorId) },
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        if (c.iconUrl.isNotBlank()) {
                                            FanboxImage(c.iconUrl, Modifier.size(52.dp).clip(CircleShape))
                                        }
                                        NexioText(
                                            text = c.name,
                                            style = NexioTheme.textStyles.footnote2,
                                            color = NexioTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }
                        }
                        if (followPosts.isNotEmpty()) {
                            item(key = "follow-posts-head") { SmallTitle(text = t(R.string.latest_posts_from_artists_follow)) }
                            items(followPosts, key = { "fp-${it.id}" }) { post ->
                                FanboxPostCard(post = post, onClick = { onOpenPost(post.id, post.title) })
                            }
                        } else if (!followLoading) {
                            item(key = "follow-posts-empty") {
                                NexioText(
                                    text = t(R.string.following_feed_empty),
                                    style = NexioTheme.textStyles.footnote1,
                                    color = NexioTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            } else {
                if (loading && creators.isEmpty()) {
                    item(key = "loading") {
                        Box(modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp), contentAlignment = Alignment.Center) {
                            NexioText(
                                text = loadingNote,
                                style = NexioTheme.textStyles.footnote1,
                                color = NexioTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
                if (error != null && creators.isEmpty()) {
                    item(key = "error") {
                        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            StateCard(text = error.orEmpty())
                            FlatTextButton(text = t(R.string.retry), onClick = { attempt += 1 })
                        }
                    }
                }
                if (creators.isNotEmpty()) {
                    item(key = "rec-head") { SmallTitle(text = t(R.string.creators_picked)) }
                    items(creators, key = { "c-${it.creatorId}" }) { c ->
                        FanboxCreatorTile(c = c, onClick = { onOpenCreator(c.creatorId) })
                    }
                    if (loadingMore || !endReached) {
                        item(key = "rec-tail") {
                            Box(modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp), contentAlignment = Alignment.Center) {
                                if (loadingMore) {
                                    NexioText(
                                        text = loadingNote,
                                        style = NexioTheme.textStyles.footnote2,
                                        color = NexioTheme.colorScheme.onSurfaceVariant,
                                    )
                                } else {
                                    FlatTextButton(text = t(R.string.view_more), onClick = { loadMore() })
                                }
                            }
                        }
                    }
                }
                if (official.isNotEmpty()) {
                    item(key = "official-head") { SmallTitle(text = t(R.string.latest_from_fanbox)) }
                    items(official, key = { "o-${it.id}" }) { post ->
                        FanboxPostCard(post = post, onClick = { onOpenPost(post.id, post.title) })
                    }
                }
            }
        }
    }
}

/** FANBOX 搜索（官网的「搜索创作者・标签」）：上面是标签命中，下面是创作者列表（可翻页）。 */
@Composable
internal fun FanboxSearchScreen(
    onBack: () -> Unit,
    onOpenCreator: (String) -> Unit,
    onOpenTag: (String) -> Unit,
    onOpenPost: (String, String) -> Unit,
    initialQuery: String = "",
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    val loadingNote = rememberLoadingNote()
    val focus = LocalFocusManager.current
    var input by remember { mutableStateOf(initialQuery) }
    var query by remember { mutableStateOf("") }
    var searched by remember { mutableStateOf(false) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var tags by remember { mutableStateOf<List<FanboxTagCount>>(emptyList()) }
    val creators = remember { mutableStateListOf<FanboxCreator>() }
    var totalCount by remember { mutableIntStateOf(0) }
    var nextPage by remember { mutableStateOf<Int?>(null) }
    var loadingMore by remember { mutableStateOf(false) }
    var loadMoreError by remember { mutableStateOf<String?>(null) }
    var endReached by remember { mutableStateOf(false) }
    var job by remember { mutableStateOf<Job?>(null) }

    fun doSearch(word: String) {
        val q = word.trim()
        if (q.isEmpty()) return
        job?.cancel()
        focus.clearFocus()
        query = q
        searched = true
        loading = true
        error = null
        loadMoreError = null
        tags = emptyList()
        creators.clear()
        totalCount = 0
        nextPage = null
        endReached = false
        job = scope.launch {
            val creatorsDeferred = async { FanboxApi.searchCreators(q, 1) }
            val tagsDeferred = async { FanboxApi.searchTags(q) }
            val c = creatorsDeferred.await()
            tags = tagsDeferred.await().getOrDefault(emptyList())
            c.fold(
                onSuccess = { page ->
                    creators.addAll(page.items)
                    totalCount = page.count
                    nextPage = page.nextPage
                    if (page.nextPage == null || page.items.isEmpty()) endReached = true
                },
                onFailure = { error = FanboxErrors.of(it) },
            )
            loading = false
        }
    }

    fun loadMore() {
        val page = nextPage ?: return
        if (loading || loadingMore || endReached) return
        loadingMore = true
        loadMoreError = null
        scope.launch {
            FanboxApi.searchCreators(query, page).fold(
                onSuccess = { p ->
                    val seen = creators.mapTo(HashSet()) { it.creatorId }
                    creators.addAll(p.items.filter { seen.add(it.creatorId) })
                    totalCount = p.count
                    nextPage = p.nextPage
                    if (p.nextPage == null || p.items.isEmpty()) endReached = true
                },
                onFailure = {
                    loadMoreError = FanboxErrors.of(it)
                },
            )
            loadingMore = false
        }
    }

    LaunchedEffect(Unit) {
        if (initialQuery.isNotBlank()) doSearch(initialQuery)
    }

    NexioSubPage(
        title = t(R.string.search_fanbox),
        onBack = onBack,
        modifier = modifier,
        recordKey = listOf(searched, loading, error, tags.size, creators.size, totalCount, endReached, loadMoreError),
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
            item(key = "box") {
                Card(modifier = Modifier.fillMaxWidth(), insideMargin = PaddingValues(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextField(
                            value = input,
                            onValueChange = { input = it },
                            label = t(R.string.search_creators_or_tags_e),
                            useLabelAsPlaceholder = true,
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                        )
                        FlatTextButton(
                            text = t(R.string.search),
                            onClick = { doSearch(input) },
                            colors = ButtonDefaults.textButtonColorsPrimary(),
                        )
                    }
                }
            }

            if (!searched) {
                item(key = "hint") {
                    NexioText(
                        text = t(R.string.search_fanbox_creators_tags_just),
                        style = NexioTheme.textStyles.footnote1,
                        color = NexioTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (loading) {
                item(key = "loading") {
                    Box(modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp), contentAlignment = Alignment.Center) {
                        NexioText(
                            text = loadingNote,
                            style = NexioTheme.textStyles.footnote1,
                            color = NexioTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            if (error != null && !loading) {
                item(key = "error") {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        StateCard(text = error.orEmpty())
                        FlatTextButton(text = t(R.string.retry), onClick = { doSearch(query) })
                    }
                }
            }
            if (!loading && error == null && tags.isNotEmpty()) {
                item(key = "tags-head") { SmallTitle(text = t(R.string.tags)) }
                item(key = "tags") {
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        tags.take(20).forEach { tag ->
                            FanboxChip(text = "#${tag.value} ${tag.count}", onClick = { onOpenTag(tag.value) })
                        }
                    }
                }
            }
            if (!loading && error == null && creators.isNotEmpty()) {
                item(key = "creators-head") {
                    SmallTitle(text = t(R.string.creators) + " · $totalCount")
                }
                items(creators, key = { "cr-${it.creatorId}" }) { c ->
                    FanboxCreatorRow(c = c, onClick = { onOpenCreator(c.creatorId) })
                }
                item(key = "creators-tail") {
                    FanboxListTail(
                        loadingMore = loadingMore,
                        endReached = endReached,
                        endText = t(R.string.no_more_creators),
                        error = loadMoreError,
                        onMore = { loadMore() },
                        loadingNote = loadingNote,
                    )
                }
            }
            if (searched && !loading && error == null && tags.isEmpty() && creators.isEmpty()) {
                item(key = "empty") { StateCard(text = t(R.string.no_matching_creators_or_tags)) }
            }
        }
    }
}

/** FANBOX 创作者主页（官网同款）：主页封面 / 简介 / 外链 / 方案 / 推荐标签 / 投稿（最新·最早，分页）。 */
@Composable
internal fun FanboxCreatorScreen(
    creatorId: String,
    onBack: () -> Unit,
    onOpenPost: (String, String) -> Unit,
    onOpenTag: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    val loadingNote = rememberLoadingNote()
    var creator by remember { mutableStateOf<FanboxCreator?>(null) }
    var plans by remember { mutableStateOf<List<FanboxPlan>>(emptyList()) }
    var featuredTags by remember { mutableStateOf<List<FanboxTag>>(emptyList()) }
    var sort by remember { mutableIntStateOf(0) }
    val posts = remember { mutableStateListOf<FanboxPost>() }
    var pageUrls by remember { mutableStateOf<List<String>>(emptyList()) }
    var pageIndex by remember { mutableIntStateOf(0) }
    var loading by remember { mutableStateOf(true) }
    var loadingMore by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var tailError by remember { mutableStateOf<String?>(null) }
    var endReached by remember { mutableStateOf(false) }
    var attempt by remember { mutableIntStateOf(0) }
    val sortName = if (sort == 0) "newest" else "oldest"

    LaunchedEffect(creatorId, sort, attempt) {
        loading = true
        error = null
        tailError = null
        posts.clear()
        pageUrls = emptyList()
        pageIndex = 0
        endReached = false
        val cDeferred = async { FanboxApi.creator(creatorId) }
        val plansDeferred = async { FanboxApi.plans(creatorId) }
        val tagsDeferred = async { FanboxApi.featuredTags(creatorId) }
        val pagesDeferred = async { FanboxApi.creatorPostPages(creatorId, sortName) }
        val c = cDeferred.await()
        if (c.isFailure) {
            creator = null
            error = FanboxErrors.of(c.exceptionOrNull())
            loading = false
            return@LaunchedEffect
        }
        creator = c.getOrNull()
        plans = plansDeferred.await().getOrDefault(emptyList())
        featuredTags = tagsDeferred.await().getOrDefault(emptyList())
        val urls = pagesDeferred.await().getOrDefault(emptyList())
        loading = false
        if (urls.isNotEmpty()) {
            pageUrls = urls
            FanboxApi.postsByUrl(urls[0]).fold(
                onSuccess = { page ->
                    posts.addAll(page.items)
                    pageIndex = 1
                    if (page.items.isEmpty() || urls.size <= 1) endReached = true
                },
                onFailure = {
                    tailError = FanboxErrors.of(it)
                    endReached = true
                },
            )
        } else {
            FanboxApi.creatorPosts(creatorId, limit = 10, sort = sortName, withPinned = true).fold(
                onSuccess = { page ->
                    posts.addAll(page.items)
                    pageIndex = 1
                    endReached = true
                },
                onFailure = {
                    tailError = FanboxErrors.of(it)
                    endReached = true
                },
            )
        }
    }

    fun loadMore() {
        if (loading || loadingMore || endReached) return
        val urls = pageUrls
        if (pageIndex >= urls.size) {
            endReached = true
            return
        }
        loadingMore = true
        tailError = null
        scope.launch {
            FanboxApi.postsByUrl(urls[pageIndex]).fold(
                onSuccess = { page ->
                    val seen = posts.mapTo(HashSet()) { it.id }
                    posts.addAll(page.items.filter { seen.add(it.id) })
                    pageIndex += 1
                    if (page.items.isEmpty() || pageIndex >= urls.size) endReached = true
                },
                onFailure = {
                    tailError = FanboxErrors.of(it)
                },
            )
            loadingMore = false
        }
    }

    NexioSubPage(
        title = creator?.name?.takeIf { it.isNotBlank() } ?: "FANBOX",
        onBack = onBack,
        modifier = modifier,
        recordKey = listOf(creatorId, sort, loading, error, posts.size, endReached, plans.size, featuredTags.size, tailError),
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
            if (loading && creator == null) {
                item(key = "loading") {
                    Box(modifier = Modifier.fillMaxWidth().padding(vertical = 32.dp), contentAlignment = Alignment.Center) {
                        NexioText(
                            text = loadingNote,
                            style = NexioTheme.textStyles.footnote1,
                            color = NexioTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            if (error != null && creator == null) {
                item(key = "error") {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        StateCard(text = error.orEmpty())
                        FlatTextButton(text = t(R.string.retry), onClick = { attempt += 1 })
                    }
                }
            }
            creator?.let { c ->
                item(key = "creator") { FanboxCreatorHeader(c = c, onOpenLink = { link -> openFanboxBrowser(context, link) }) }
                if (c.isStopped) {
                    item(key = "stopped") {
                        NexioText(
                            text = t(R.string.this_creators_page_no_longer),
                            style = NexioTheme.textStyles.footnote2,
                            color = NexioTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                if (plans.isNotEmpty()) {
                    item(key = "plans-head") {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            SmallTitle(text = t(R.string.plans), modifier = Modifier.weight(1f))
                            FlatTextButton(
                                text = t(R.string.join_subscribe),
                                onClick = { openFanboxBrowser(context, FanboxUrls.plansWebUrl(creatorId)) },
                                colors = ButtonDefaults.textButtonColorsPrimary(),
                            )
                        }
                    }
                    items(plans, key = { "plan-${it.id}" }) { plan ->
                        FanboxPlanCard(plan = plan, onClick = {
                            openFanboxBrowser(context, FanboxUrls.planWebUrl(creatorId, plan.id))
                        })
                    }
                }
                if (featuredTags.isNotEmpty()) {
                    item(key = "tags-head") { SmallTitle(text = t(R.string.suggested_tags)) }
                    item(key = "tags") {
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            featuredTags.forEach { tag ->
                                FanboxChip(text = "#${tag.tag} ${tag.count}", onClick = { onOpenTag(tag.tag) })
                            }
                        }
                    }
                }
                item(key = "posts-head") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        SmallTitle(text = t(R.string.posts), modifier = Modifier.weight(1f))
                        FanboxChip(text = t(R.string.label_new), selected = sort == 0, onClick = { if (sort != 0) sort = 0 })
                        FanboxChip(text = t(R.string.oldest), selected = sort == 1, onClick = { if (sort != 1) sort = 1 })
                    }
                }
                items(posts, key = { "p-${it.id}" }) { post ->
                    FanboxPostCard(post = post, onClick = { onOpenPost(post.id, post.title) })
                }
                if (loading || posts.isNotEmpty() || tailError != null) {
                    item(key = "tail") {
                        FanboxListTail(
                            loadingMore = loadingMore,
                            endReached = endReached,
                            endText = if (posts.isEmpty()) t(R.string.no_posts_yet) else t(R.string.no_more_posts),
                            error = tailError,
                            onMore = { loadMore() },
                            loadingNote = loadingNote,
                        )
                    }
                }
            }
        }
    }
}

/** 创作者主页头部：封面 + 头像 / 名字 / 分类 + 简介 + 外链。 */
@Composable
private fun FanboxCreatorHeader(c: FanboxCreator, onOpenLink: (String) -> Unit) {
    val theme = NexioTheme.colorScheme
    val category = fanboxCategoryLabel(c.category)
    Card(modifier = Modifier.fillMaxWidth(), insideMargin = PaddingValues(0.dp)) {
        Column {
            if (c.coverImageUrl.isNotBlank()) {
                FanboxImage(
                    url = c.coverImageUrl,
                    modifier = Modifier.fillMaxWidth().aspectRatio(1620f / 580f).heightIn(max = 220.dp),
                )
            }
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (c.iconUrl.isNotBlank()) {
                        FanboxImage(c.iconUrl, Modifier.size(56.dp).clip(CircleShape))
                    }
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        NexioText(
                            text = c.name,
                            style = NexioTheme.textStyles.title2,
                            fontWeight = FontWeight.Medium,
                            color = theme.onSurface,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        NexioText(
                            text = listOfNotNull("@${c.creatorId}", category.takeIf { it.isNotBlank() }).joinToString(" · "),
                            style = NexioTheme.textStyles.footnote2,
                            color = theme.onSurfaceVariant,
                            maxLines = 1,
                        )
                    }
                }
                if (c.description.isNotBlank()) {
                    NexioText(
                        text = c.description.trim(),
                        style = NexioTheme.textStyles.footnote1,
                        color = theme.onSurfaceVariant,
                    )
                }
                if (c.profileLinks.isNotEmpty()) {
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        c.profileLinks.forEach { link ->
                            FanboxChip(text = "🔗 ${fanboxHostLabel(link)}", onClick = { onOpenLink(link) })
                        }
                    }
                }
            }
        }
    }
}

/** FANBOX 标签页：某个标签下的投稿（官网 /tags/{tag} 同款）。 */
@Composable
internal fun FanboxTagScreen(
    tag: String,
    onBack: () -> Unit,
    onOpenPost: (String, String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    val loadingNote = rememberLoadingNote()
    val posts = remember { mutableStateListOf<FanboxPost>() }
    var nextUrl by remember { mutableStateOf<String?>(null) }
    var totalCount by remember { mutableIntStateOf(0) }
    var loading by remember { mutableStateOf(true) }
    var loadingMore by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var tailError by remember { mutableStateOf<String?>(null) }
    var endReached by remember { mutableStateOf(false) }
    var attempt by remember { mutableIntStateOf(0) }

    LaunchedEffect(tag, attempt) {
        loading = true
        error = null
        tailError = null
        posts.clear()
        nextUrl = null
        endReached = false
        FanboxApi.taggedPosts(tag).fold(
            onSuccess = { page ->
                posts.addAll(page.items)
                nextUrl = page.nextUrl?.takeIf { FanboxUrls.nextTagged(it) != null }
                totalCount = page.count
                if (page.nextUrl.isNullOrBlank() || page.items.isEmpty()) endReached = true
            },
            onFailure = { error = FanboxErrors.of(it) },
        )
        loading = false
    }

    fun loadMore() {
        val cursor = nextUrl ?: return
        if (loading || loadingMore || endReached) return
        loadingMore = true
        tailError = null
        scope.launch {
            FanboxApi.taggedNext(cursor).fold(
                onSuccess = { page ->
                    val seen = posts.mapTo(HashSet()) { it.id }
                    posts.addAll(page.items.filter { seen.add(it.id) })
                    nextUrl = page.nextUrl?.takeIf { FanboxUrls.nextTagged(it) != null }
                    if (page.nextUrl.isNullOrBlank() || page.items.isEmpty()) endReached = true
                },
                onFailure = {
                    tailError = FanboxErrors.of(it)
                },
            )
            loadingMore = false
        }
    }

    NexioSubPage(
        title = "#$tag",
        onBack = onBack,
        modifier = modifier,
        recordKey = listOf(tag, loading, error, posts.size, totalCount, endReached, tailError),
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
            }
            if (error != null && !loading) {
                item(key = "error") {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        StateCard(text = error.orEmpty())
                        FlatTextButton(text = t(R.string.retry), onClick = { attempt += 1 })
                    }
                }
            }
            if (!loading && error == null) {
                item(key = "summary") {
                    NexioText(
                        text = t(R.string.found) + " $totalCount " +
                            t(R.string.posts_tagged, tag),
                        style = NexioTheme.textStyles.footnote1,
                        color = NexioTheme.colorScheme.onSurfaceVariant,
                    )
                }
                items(posts, key = { "tp-${it.id}" }) { post ->
                    FanboxPostCard(post = post, onClick = { onOpenPost(post.id, post.title) })
                }
                if (posts.isNotEmpty() || tailError != null) {
                    item(key = "tail") {
                        FanboxListTail(
                            loadingMore = loadingMore,
                            endReached = endReached,
                            endText = t(R.string.no_more_posts),
                            error = tailError,
                            onMore = { loadMore() },
                            loadingNote = loadingNote,
                        )
                    }
                } else if (posts.isEmpty()) {
                    item(key = "empty") { StateCard(text = t(R.string.no_posts_under_this_tag)) }
                }
            }
        }
    }
}

/**
 * FANBOX 投稿详情（原生页）：标题 / 作者 / 日期 / 标签 + 正文块（段落、图片、文件、外链、站内引用），
 * 底部可切上一篇 / 下一篇。付费限定内容 api 只给简介：给出去浏览器打开全文的入口。
 */
@Composable
internal fun FanboxPostScreen(
    postId: String,
    initialTitle: String = "",
    onBack: () -> Unit,
    onOpenCreator: (String) -> Unit = {},
    onOpenTag: (String) -> Unit = {},
    onOpenPost: (String, String) -> Unit = { _, _ -> },
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    val loadingNote = rememberLoadingNote()
    val language = AiSettings.resolvedTargetLang
    var detail by remember { mutableStateOf<FanboxPostDetail?>(null) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var attempt by remember { mutableIntStateOf(0) }
    // 正文翻译：点「翻译」后把标题、正文文字块、简介一并翻成目标语言（谷歌翻译优先，失败退 AI）
    var showTranslated by remember(postId) { mutableStateOf(false) }
    var translating by remember(postId) { mutableStateOf(false) }
    var translatedTitle by remember(postId) { mutableStateOf<String?>(null) }
    var translatedExcerpt by remember(postId) { mutableStateOf<String?>(null) }
    var translatedBlocks by remember(postId) { mutableStateOf<Map<Int, String>>(emptyMap()) }

    fun translatePost(d: FanboxPostDetail) {
        if (translating) return
        if (translatedTitle != null || translatedBlocks.isNotEmpty()) {
            showTranslated = !showTranslated
            return
        }
        translating = true
        scope.launch {
            val result = runCatching {
                val title = TagAbstractTranslation.translate(context, d.title, language).orEmpty()
                val excerpt = d.excerpt.trim().takeIf { fanboxTranslatable(it) }?.let {
                    TagAbstractTranslation.translate(context, it, language)
                }
                val targets = d.blocks.mapIndexedNotNull { index, block ->
                    block.text.takeIf { fanboxTranslatable(it) }?.let { index to it }
                }
                val map = java.util.concurrent.ConcurrentHashMap<Int, String>()
                for (chunk in targets.chunked(4)) {
                    coroutineScope {
                        chunk.forEach { (index, text) ->
                            launch {
                                TagAbstractTranslation.translate(context, text, language)?.let { map[index] = it }
                            }
                        }
                    }
                }
                Triple(title, excerpt, map.toMap())
            }
            translating = false
            result.fold(
                onSuccess = { (title, excerpt, blocks) ->
                    if (title.isBlank() && blocks.isEmpty()) {
                        android.widget.Toast.makeText(context, t(R.string.translation_failed), android.widget.Toast.LENGTH_SHORT).show()
                    } else {
                        translatedTitle = title.takeIf { it.isNotBlank() }
                        translatedExcerpt = excerpt
                        translatedBlocks = blocks
                        showTranslated = true
                    }
                },
                onFailure = {
                    android.widget.Toast.makeText(context, t(R.string.translation_failed), android.widget.Toast.LENGTH_SHORT).show()
                },
            )
        }
    }

    LaunchedEffect(postId, attempt) {
        loading = true
        error = null
        FanboxApi.post(postId).fold(
            onSuccess = { detail = it },
            onFailure = { error = FanboxErrors.of(it) },
        )
        loading = false
    }

    NexioSubPage(
        title = detail?.title?.takeIf { it.isNotBlank() } ?: initialTitle.ifBlank { t(R.string.fanbox_posts) },
        onBack = onBack,
        modifier = modifier,
        recordKey = listOf(postId, loading, error, detail?.id),
        endAction = { backdrop, backdropAlpha, shadowAlpha ->
            IconButton(
                onClick = { openFanboxBrowser(context, FanboxUrls.postWebUrl(postId)) },
                backdrop = backdrop,
                icon = NexioIcons.Link,
                contentDescription = t(R.string.open_browser),
                performHapticFeedback = false,
                backdropAlpha = backdropAlpha,
                shadowAlpha = shadowAlpha,
            )
        },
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
            when {
                loading -> item(key = "loading") {
                    Box(modifier = Modifier.fillMaxWidth().padding(vertical = 32.dp), contentAlignment = Alignment.Center) {
                        NexioText(text = loadingNote, style = NexioTheme.textStyles.footnote1, color = NexioTheme.colorScheme.onSurfaceVariant)
                    }
                }
                error != null -> item(key = "error") {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        StateCard(text = error.orEmpty())
                        FlatTextButton(text = t(R.string.retry), onClick = { attempt += 1 })
                    }
                }
                detail != null -> {
                    val d = detail!!
                    item(key = "head") {
                        Card(modifier = Modifier.fillMaxWidth(), insideMargin = PaddingValues(14.dp)) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                val titleShown = if (showTranslated) translatedTitle?.takeIf { it.isNotBlank() } ?: d.title else d.title
                                val canTranslate = !d.isRestricted && (
                                    fanboxTranslatable(d.title) || fanboxTranslatable(d.excerpt) ||
                                        d.blocks.any { fanboxTranslatable(it.text) }
                                    )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.Top,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    NexioText(
                                        text = titleShown,
                                        style = NexioTheme.textStyles.title2,
                                        fontWeight = FontWeight.Medium,
                                        color = NexioTheme.colorScheme.onSurface,
                                        modifier = Modifier.weight(1f),
                                    )
                                    if (canTranslate) {
                                        val translatedOnce = translatedTitle != null || translatedBlocks.isNotEmpty()
                                        FanboxChip(
                                            text = when {
                                                translating -> t(R.string.translating) + "…"
                                                translatedOnce && showTranslated -> t(R.string.view_original_text)
                                                translatedOnce -> t(R.string.translation)
                                                else -> t(R.string.translate)
                                            },
                                            selected = showTranslated,
                                            onClick = { translatePost(d) },
                                        )
                                    }
                                }
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    if (d.authorIconUrl.isNotBlank()) {
                                        FanboxImage(d.authorIconUrl, Modifier.size(32.dp).clip(CircleShape))
                                    }
                                    Column(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clickable(enabled = d.creatorId.isNotBlank()) { onOpenCreator(d.creatorId) },
                                    ) {
                                        NexioText(
                                            text = d.authorName.ifBlank { "@${d.creatorId}" },
                                            style = NexioTheme.textStyles.body2,
                                            color = NexioTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        NexioText(
                                            text = listOfNotNull(
                                                fanboxDateLabel(d.publishedAt).takeIf { it.isNotBlank() },
                                                fanboxFeeLabel(d.feeRequired, d.isRestricted),
                                                "♥ ${d.likeCount}",
                                                "💬 ${d.commentCount}",
                                                if (d.isPinned) t(R.string.pinned) else null,
                                            ).joinToString(" · "),
                                            style = NexioTheme.textStyles.footnote2,
                                            color = NexioTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    if (d.creatorId.isNotBlank()) {
                                        FlatTextButton(
                                            text = t(R.string.view_profile),
                                            onClick = { onOpenCreator(d.creatorId) },
                                            colors = ButtonDefaults.textButtonColorsPrimary(),
                                        )
                                    }
                                }
                                if (d.tags.isNotEmpty()) {
                                    FlowRow(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        d.tags.forEach { tag ->
                                            FanboxChip(text = "#$tag", onClick = { onOpenTag(tag) })
                                        }
                                    }
                                }
                            }
                        }
                    }
                    if (d.isRestricted || d.feeRequired > 0) {
                        item(key = "fee") {
                            Card(modifier = Modifier.fillMaxWidth(), insideMargin = PaddingValues(12.dp)) {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    NexioText(
                                        text = t(R.string.this_post_members_only_app),
                                        style = NexioTheme.textStyles.footnote2,
                                        color = NexioTheme.colorScheme.onSurfaceVariant,
                                    )
                                    FlatTextButton(
                                        text = t(R.string.join_view),
                                        onClick = {
                                            val url = if (d.creatorId.isNotBlank()) {
                                                FanboxUrls.plansWebUrl(d.creatorId)
                                            } else {
                                                FanboxUrls.postWebUrl(d.id)
                                            }
                                            openFanboxBrowser(context, url)
                                        },
                                        colors = ButtonDefaults.textButtonColorsPrimary(),
                                    )
                                }
                            }
                        }
                    }
                    if (d.blocks.isNotEmpty()) {
                        items(d.blocks.size, key = { "b-$it" }) { index ->
                            val source = d.blocks[index]
                            val block = if (showTranslated) {
                                translatedBlocks[index]?.takeIf { it.isNotBlank() }?.let { source.copy(text = it) } ?: source
                            } else {
                                source
                            }
                            FanboxBlockView(
                                block = block,
                                images = d.images,
                                files = d.files,
                                embeds = d.embeds,
                                onClickUrl = { url -> openFanboxBrowser(context, url) },
                                onOpenPost = onOpenPost,
                            )
                        }
                    } else {
                        if (d.excerpt.isNotBlank()) {
                            item(key = "excerpt") {
                                val excerptShown = if (showTranslated) {
                                    translatedExcerpt?.takeIf { it.isNotBlank() } ?: d.excerpt
                                } else {
                                    d.excerpt
                                }
                                NexioText(text = excerptShown, style = NexioTheme.textStyles.body2, color = NexioTheme.colorScheme.onSurface)
                            }
                        }
                        if (!d.isRestricted && d.feeRequired == 0) {
                            item(key = "empty") {
                                NexioText(
                                    text = t(R.string.this_post_has_no_body),
                                    style = NexioTheme.textStyles.footnote1,
                                    color = NexioTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                    if (d.coverImageUrl.isNotBlank() && d.blocks.none { it.type == "image" }) {
                        item(key = "cover") {
                            FanboxImage(
                                url = d.coverImageUrl,
                                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)),
                                contentScale = ContentScale.Fit,
                            )
                        }
                    }
                    d.prevPost?.let { prev ->
                        item(key = "prev") {
                            FlatTextButton(
                                text = t(R.string.previous) + " · " + prev.title.take(28),
                                onClick = { onOpenPost(prev.id, prev.title) },
                            )
                        }
                    }
                    d.nextPost?.let { next ->
                        item(key = "next") {
                            FlatTextButton(
                                text = t(R.string.next) + " · " + next.title.take(28),
                                onClick = { onOpenPost(next.id, next.title) },
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FanboxBlockView(
    block: FanboxBlock,
    images: Map<String, FanboxPostImage>,
    files: Map<String, FanboxFile>,
    embeds: Map<String, FanboxEmbed>,
    onClickUrl: (String) -> Unit,
    onOpenPost: (String, String) -> Unit,
) {
    val theme = NexioTheme.colorScheme
    when (block.type) {
        "image" -> {
            val img = images[block.imageId] ?: images.values.firstOrNull()
            if (img != null) {
                val ratio = if (img.width > 0 && img.height > 0) img.width.toFloat() / img.height else 1f
                FanboxImage(
                    url = img.url,
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).aspectRatio(ratio.coerceIn(0.4f, 2.5f)),
                    contentScale = ContentScale.Fit,
                )
            }
        }
        "file" -> {
            val f = files[block.fileId]
            if (f != null) {
                Card(modifier = Modifier.fillMaxWidth(), insideMargin = PaddingValues(12.dp), onClick = { onClickUrl(f.url) }) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Column(modifier = Modifier.weight(1f)) {
                            NexioText(text = "📎 ${f.name}", style = NexioTheme.textStyles.body2, color = theme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            if (f.size > 0) {
                                NexioText(
                                    text = "%.1f MB".format(java.util.Locale.ROOT, f.size / (1024f * 1024f)),
                                    style = NexioTheme.textStyles.footnote2,
                                    color = theme.onSurfaceVariant,
                                )
                            }
                        }
                        NexioText(text = t(R.string.open), style = NexioTheme.textStyles.footnote1, color = theme.primary)
                    }
                }
            }
        }
        "url_embed", "url-embed" -> {
            val embed = embeds[block.urlEmbedId] ?: embeds[block.url]
            when {
                embed != null && embed.postId.isNotBlank() -> {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        insideMargin = PaddingValues(12.dp),
                        onClick = { onOpenPost(embed.postId, embed.postTitle) },
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            NexioText(text = t(R.string.quoted_post), style = NexioTheme.textStyles.footnote2, color = theme.primary)
                            NexioText(
                                text = embed.postTitle.ifBlank { "#${embed.postId}" },
                                style = NexioTheme.textStyles.body2,
                                color = theme.onSurface,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
                embed != null && embed.url.isNotBlank() -> {
                    NexioText(
                        text = "🔗 ${fanboxHostLabel(embed.url)}",
                        style = NexioTheme.textStyles.footnote1,
                        color = theme.primary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(vertical = 2.dp).clickable { onClickUrl(embed.url) },
                    )
                }
                block.url.isNotBlank() -> {
                    NexioText(
                        text = "🔗 ${block.url}",
                        style = NexioTheme.textStyles.footnote1,
                        color = theme.primary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(vertical = 2.dp).clickable { onClickUrl(block.url) },
                    )
                }
            }
        }
        "header", "h", "heading" -> {
            if (block.text.isNotBlank()) {
                NexioText(text = block.text, style = NexioTheme.textStyles.headline2, fontWeight = FontWeight.Bold, color = theme.onSurface)
            }
        }
        else -> {
            if (block.text.isNotBlank()) {
                NexioText(text = block.text, style = NexioTheme.textStyles.body2, color = theme.onSurface)
            }
        }
    }
}
