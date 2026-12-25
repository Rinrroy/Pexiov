package com.nexio.pixiv.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.haooz.nexioui.button.ButtonDefaults
import com.haooz.nexioui.button.FlatTextButton
import com.haooz.nexioui.card.Card
import com.haooz.nexioui.icon.NexioIcons
import com.haooz.nexioui.icon.extended.Link
import com.haooz.nexioui.iconbutton.IconButton
import com.haooz.nexioui.scrolledge.scrollEdge
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.textfield.TextField
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.nexioui.topappbar.collapsibleTopInset
import com.nexio.pixiv.data.ExternalOpen
import com.nexio.pixiv.data.FanboxApi
import com.nexio.pixiv.data.FanboxBlock
import com.nexio.pixiv.data.FanboxCreator
import com.nexio.pixiv.data.FanboxErrors
import com.nexio.pixiv.data.FanboxLink
import com.nexio.pixiv.data.FanboxPost
import com.nexio.pixiv.data.FanboxPostDetail
import com.nexio.pixiv.data.FanboxUrls
import com.nexio.pixiv.data.I18n.t
import com.nexio.pixiv.ui.components.NexioSubPage
import com.nexio.pixiv.ui.components.StateCard
import com.nexio.pixiv.ui.components.rememberLoadingNote
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

/** FANBOX 图片必须带 fanbox.cc 的 Referer 才能加载。 */
@Composable
private fun FanboxImage(
    url: String,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop,
) {
    val context = LocalContext.current
    val request = remember(url, context) {
        ImageRequest.Builder(context)
            .data(url)
            .addHeader("Referer", "https://www.fanbox.cc/")
            .build()
    }
    AsyncImage(
        model = request,
        contentDescription = null,
        contentScale = contentScale,
        modifier = modifier,
    )
}

private fun fanboxDateLabel(raw: String): String {
    if (raw.isBlank()) return ""
    return runCatching {
        OffsetDateTime.parse(raw).atZoneSameInstant(ZoneId.systemDefault())
            .format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm"))
    }.getOrDefault(raw.take(10))
}

private fun fanboxFeeLabel(post: FanboxPost): String = when {
    post.feeRequired > 0 -> "¥${post.feeRequired} · " + t("会员限定")
    post.isRestricted -> t("会员限定")
    else -> t("免费")
}

/**
 * FANBOX 原生页面：输入创作者 ID（或整条 FANBOX 链接）查看该创作者的主页与投稿列表。
 * 这是原生页面，不是内嵌网页：数据走 api.fanbox.cc 公开接口，正文里的图片也按 FANBOX 要求带 Referer 加载。
 */
@Composable
internal fun FanboxScreen(
    onBack: () -> Unit,
    initialCreatorId: String = "",
    onOpenPost: (String, String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    var input by remember { mutableStateOf(initialCreatorId) }
    var creatorId by remember { mutableStateOf(initialCreatorId.trim().removePrefix("@")) }
    var creator by remember { mutableStateOf<FanboxCreator?>(null) }
    val posts = remember { mutableStateListOf<FanboxPost>() }
    var nextUrl by remember { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(false) }
    var loadingMore by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var endReached by remember { mutableStateOf(false) }
    var job by remember { mutableStateOf<Job?>(null) }
    val listState = rememberLazyListState()
    val loadingNote = rememberLoadingNote()

    fun load(id: String) {
        val clean = id.trim().removePrefix("@").substringBefore('/').substringBefore('?').trim()
        if (clean.isEmpty()) return
        job?.cancel()
        creatorId = clean
        input = clean
        creator = null
        posts.clear()
        nextUrl = null
        endReached = false
        error = null
        loading = true
        job = scope.launch {
            // 创作者资料和投稿列表没有依赖，并行发，断网时少等一轮超时
            val creatorJob = async { FanboxApi.creator(clean) }
            val page = FanboxApi.posts(clean)
            val c = creatorJob.await()
            loading = false
            c.onSuccess { creator = it }
            page.onSuccess { p ->
                posts.addAll(p.items)
                nextUrl = p.nextUrl
                if (p.items.isEmpty() || p.nextUrl.isNullOrBlank()) endReached = true
            }.onFailure {
                error = FanboxErrors.of(it)
            }
        }
    }

    fun loadMore() {
        val cursor = nextUrl ?: return
        if (loading || loadingMore || endReached) return
        loadingMore = true
        scope.launch {
            FanboxApi.posts(creatorId, cursor).fold(
                onSuccess = { p ->
                    val seen = posts.map { it.id }.toHashSet()
                    posts.addAll(p.items.filter { seen.add(it.id) })
                    nextUrl = p.nextUrl
                    if (p.items.isEmpty() || p.nextUrl.isNullOrBlank()) endReached = true
                },
                onFailure = { endReached = true },
            )
            loadingMore = false
        }
    }

    LaunchedEffect(Unit) {
        if (creatorId.isNotEmpty()) load(creatorId)
    }
    // 滑到底自动续页
    LaunchedEffect(listState) {
        snapshotFlow { listState.canScrollForward to posts.size }
            .distinctUntilChanged()
            .collect { (canScroll, _) -> if (posts.isNotEmpty() && !canScroll) loadMore() }
    }

    NexioSubPage(
        title = t("FANBOX"),
        onBack = onBack,
        modifier = modifier,
        recordKey = listOf(loading, error, posts.size, endReached, creator?.name),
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
            item(key = "lookup") {
                Card(modifier = Modifier.fillMaxWidth(), insideMargin = PaddingValues(14.dp)) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        NexioText(
                            text = t("输入 FANBOX 创作者 ID 或粘贴主页链接"),
                            style = NexioTheme.textStyles.footnote1,
                            color = NexioTheme.colorScheme.onSurfaceVariant,
                        )
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            TextField(
                                value = input,
                                onValueChange = { input = it },
                                label = t("例如 fanbox"),
                                useLabelAsPlaceholder = true,
                                singleLine = true,
                                modifier = Modifier.weight(1f),
                            )
                            FlatTextButton(
                                text = t("打开"),
                                onClick = {
                                    when (val parsed = FanboxLink.parse(input)) {
                                        is FanboxLink.Post -> onOpenPost(parsed.postId, "")
                                        is FanboxLink.Creator -> load(parsed.creatorId)
                                        null -> load(input.trim().removePrefix("@"))
                                    }
                                },
                                colors = ButtonDefaults.textButtonColorsPrimary(),
                            )
                        }
                    }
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
                    StateCard(text = error.orEmpty())
                }
            }

            creator?.let { c ->
                item(key = "creator") {
                    FanboxCreatorCard(c)
                }
            }

            items(posts, key = { it.id }) { post ->
                FanboxPostCard(post = post, onClick = { onOpenPost(post.id, post.title) })
            }

            if (posts.isNotEmpty()) {
                item(key = "tail") {
                    Box(modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp), contentAlignment = Alignment.Center) {
                        when {
                            loadingMore -> NexioText(
                                text = loadingNote,
                                style = NexioTheme.textStyles.footnote2,
                                color = NexioTheme.colorScheme.onSurfaceVariant,
                            )
                            !endReached -> FlatTextButton(text = t("加载更多"), onClick = { loadMore() })
                            else -> NexioText(
                                text = t("没有更多投稿了"),
                                style = NexioTheme.textStyles.footnote2,
                                color = NexioTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FanboxCreatorCard(c: FanboxCreator) {
    val theme = NexioTheme.colorScheme
    Card(modifier = Modifier.fillMaxWidth(), insideMargin = PaddingValues(14.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (c.iconUrl.isNotBlank()) {
                    FanboxImage(c.iconUrl, Modifier.size(44.dp).clip(CircleShape))
                }
                Column(modifier = Modifier.weight(1f)) {
                    NexioText(text = c.name, style = NexioTheme.textStyles.headline2, color = theme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    NexioText(text = "@${c.creatorId}", style = NexioTheme.textStyles.footnote2, color = theme.onSurfaceVariant, maxLines = 1)
                }
            }
            if (c.description.isNotBlank()) {
                NexioText(
                    text = c.description,
                    style = NexioTheme.textStyles.footnote1,
                    color = theme.onSurfaceVariant,
                    maxLines = 4,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun FanboxPostCard(post: FanboxPost, onClick: () -> Unit) {
    val theme = NexioTheme.colorScheme
    Card(modifier = Modifier.fillMaxWidth(), insideMargin = PaddingValues(0.dp), onClick = onClick) {
        Column {
            if (post.coverImageUrl.isNotBlank()) {
                FanboxImage(
                    url = post.coverImageUrl,
                    modifier = Modifier.fillMaxWidth().aspectRatio(16f / 9f).heightIn(max = 260.dp),
                )
            }
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                NexioText(
                    text = post.title,
                    style = NexioTheme.textStyles.body1,
                    fontWeight = FontWeight.Medium,
                    color = theme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (post.excerpt.isNotBlank()) {
                    NexioText(
                        text = post.excerpt,
                        style = NexioTheme.textStyles.footnote1,
                        color = theme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                val meta = listOfNotNull(
                    fanboxDateLabel(post.publishedAt).takeIf { it.isNotBlank() },
                    fanboxFeeLabel(post),
                ).joinToString(" · ")
                NexioText(text = meta, style = NexioTheme.textStyles.footnote2, color = theme.onSurfaceVariant)
                if (post.tags.isNotEmpty()) {
                    NexioText(
                        text = post.tags.joinToString("  ") { "#$it" },
                        style = NexioTheme.textStyles.footnote2,
                        color = theme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

/**
 * FANBOX 投稿详情（原生页）：标题 / 作者 / 日期 / 标签 + 正文块（段落、图片、文件、外链）。
 * 付费限定内容 api 只给简介：给出去浏览器打开全文的入口。
 */
@Composable
internal fun FanboxPostScreen(
    postId: String,
    initialTitle: String = "",
    onBack: () -> Unit,
    onOpenCreator: (String) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var detail by remember { mutableStateOf<FanboxPostDetail?>(null) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var attempt by remember { mutableStateOf(0) }
    val listState = rememberLazyListState()
    val loadingNote = rememberLoadingNote()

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
        title = detail?.title?.takeIf { it.isNotBlank() } ?: initialTitle.ifBlank { t("FANBOX 投稿") },
        onBack = onBack,
        modifier = modifier,
        recordKey = listOf(loading, error, detail?.id),
        endAction = { backdrop, backdropAlpha, shadowAlpha ->
            IconButton(
                onClick = { ExternalOpen.open(context, FanboxUrls.postWebUrl(postId)) },
                backdrop = backdrop,
                icon = NexioIcons.Link,
                contentDescription = t("在浏览器打开"),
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
                        FlatTextButton(text = t("重试"), onClick = { attempt += 1 })
                    }
                }
                detail != null -> {
                    val d = detail!!
                    item(key = "head") {
                        Card(modifier = Modifier.fillMaxWidth(), insideMargin = PaddingValues(14.dp)) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                NexioText(
                                    text = d.title,
                                    style = NexioTheme.textStyles.title2,
                                    fontWeight = FontWeight.Medium,
                                    color = NexioTheme.colorScheme.onSurface,
                                )
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    if (d.authorIconUrl.isNotBlank()) {
                                        FanboxImage(d.authorIconUrl, Modifier.size(32.dp).clip(CircleShape))
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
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
                                                when {
                                                    d.feeRequired > 0 -> "¥${d.feeRequired} · " + t("会员限定")
                                                    d.isRestricted -> t("会员限定")
                                                    else -> t("免费")
                                                },
                                            ).joinToString(" · "),
                                            style = NexioTheme.textStyles.footnote2,
                                            color = NexioTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    if (d.creatorId.isNotBlank()) {
                                        FlatTextButton(
                                            text = t("看主页"),
                                            onClick = { onOpenCreator(d.creatorId) },
                                            colors = ButtonDefaults.textButtonColorsPrimary(),
                                        )
                                    }
                                }
                                if (d.tags.isNotEmpty()) {
                                    NexioText(
                                        text = d.tags.joinToString("  ") { "#$it" },
                                        style = NexioTheme.textStyles.footnote2,
                                        color = NexioTheme.colorScheme.primary,
                                    )
                                }
                            }
                        }
                    }
                    if (d.isRestricted || d.feeRequired > 0) {
                        item(key = "fee") {
                            NexioText(
                                text = t("这条投稿是会员限定内容，应用内只显示公开简介；要看全文请点右上角在浏览器打开并登录 FANBOX 喵"),
                                style = NexioTheme.textStyles.footnote2,
                                color = NexioTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    if (d.blocks.isNotEmpty()) {
                        items(d.blocks.size, key = { "b-$it" }) { index ->
                            FanboxBlockView(
                                block = d.blocks[index],
                                images = d.images,
                                files = d.files,
                                onClickUrl = { url -> ExternalOpen.open(context, url) },
                            )
                        }
                    } else {
                        if (d.excerpt.isNotBlank()) {
                            item(key = "excerpt") {
                                NexioText(text = d.excerpt, style = NexioTheme.textStyles.body2, color = NexioTheme.colorScheme.onSurface)
                            }
                        }
                        if (!d.isRestricted && d.feeRequired == 0) {
                            item(key = "empty") {
                                NexioText(
                                    text = t("这条投稿没有可显示的正文喵"),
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
                }
            }
        }
    }
}

@Composable
private fun FanboxBlockView(
    block: FanboxBlock,
    images: Map<String, com.nexio.pixiv.data.FanboxImage>,
    files: Map<String, com.nexio.pixiv.data.FanboxFile>,
    onClickUrl: (String) -> Unit,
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
                        NexioText(text = t("打开"), style = NexioTheme.textStyles.footnote1, color = theme.primary)
                    }
                }
            }
        }
        "url-embed" -> {
            if (block.url.isNotBlank()) {
                NexioText(
                    text = "🔗 ${block.url}",
                    style = NexioTheme.textStyles.footnote1,
                    color = theme.primary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .padding(vertical = 2.dp)
                        .clickable { onClickUrl(block.url) },
                )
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
