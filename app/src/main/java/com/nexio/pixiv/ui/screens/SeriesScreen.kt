package com.nexio.pixiv.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.haooz.nexioui.button.FlatTextButton
import com.haooz.nexioui.scrolledge.scrollEdge
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.nexioui.topappbar.collapsibleTopInset
import com.haooz.softglass.shape.continuousClip
import com.nexio.pixiv.R
import com.nexio.pixiv.data.I18n.t
import com.nexio.pixiv.data.Illust
import com.nexio.pixiv.data.Novel
import com.nexio.pixiv.data.SeriesApi
import com.nexio.pixiv.data.SeriesChapter
import com.nexio.pixiv.data.SeriesFilter
import com.nexio.pixiv.data.SeriesLibrary
import com.nexio.pixiv.data.SeriesPage
import com.nexio.pixiv.data.SeriesRef
import com.nexio.pixiv.data.SeriesStore
import com.nexio.pixiv.data.seriesError
import com.nexio.pixiv.ui.components.EmptyState
import com.nexio.pixiv.ui.components.LoadFailure
import com.nexio.pixiv.ui.components.LoadingMoreNote
import com.nexio.pixiv.ui.components.LoadingNote
import com.nexio.pixiv.ui.components.NexioSubPage
import com.nexio.pixiv.ui.components.RetryNote
import com.nexio.pixiv.ui.components.stateItem
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@Composable
internal fun SeriesScreen(
    ref: SeriesRef,
    onBack: () -> Unit,
    onOpenDetail: (Illust) -> Unit,
    onOpenNovel: (Novel) -> Unit,
) {
    val owner = SeriesApi.owner
    val filter = SeriesFilter.current()
    key(owner, ref.key, filter) {
        val entries by SeriesStore.state.collectAsState()
        val entry = entries["$owner/${ref.key}"]
        var page by remember { mutableStateOf<SeriesPage?>(null) }
        var loading by remember { mutableStateOf(true) }
        var problem by remember { mutableStateOf<String?>(null) }
        var request by remember { mutableIntStateOf(0) }
        fun more() {
            if (loading) return
            loading = true
            problem = null
            request++
        }
        LaunchedEffect(request) {
            if (owner <= 0) return@LaunchedEffect
            val previous = page
            try {
                val result = SeriesApi.load(owner, previous?.ref ?: ref, filter, previous?.next)
                if (owner != SeriesApi.owner || filter != SeriesFilter.current()) return@LaunchedEffect
                val merged = previous?.append(result) ?: result
                page = merged
                SeriesStore.refresh(owner, merged)
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                problem = seriesError(error)
            } finally {
                loading = false
            }
        }
        // 由详情页在成功展示作品后记录已读，打开失败时仍能在追更架上看到提示。
        fun open(work: SeriesChapter) {
            if (owner != SeriesApi.owner || filter != SeriesFilter.current()) return
            work.illust?.let(onOpenDetail)
            work.novel?.let(onOpenNovel)
        }
        val data = page
        val rows = data?.chapters.orEmpty()
        val read = entry?.read.orEmpty()
        val latest = data?.latest
        val followed = entry?.followed == true
        val title = if (ref.novel) "小说系列" else "漫画系列"
        SeriesList(t(title), onBack, listOf(rows.size, loading, problem, entry)) { list ->
            if (owner <= 0) return@SeriesList
            item(key = "intro") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    NexioText(text = (data?.ref ?: ref).title.ifBlank { "${t(title)} #${ref.id}" })
                    if (data != null) {
                        val count = if (data.total > 0) "${rows.size} / ${data.total}" else rows.size.toString()
                        SeriesCaption(
                            "${t(R.string.local_ui_0033)} $count  ·  ${t(R.string.unread)} ${rows.count {
                                it.summary.id !in read
                            }}  ·  ${t(R.string.local_ui_0013)}",
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (followed || data != null) {
                            FlatTextButton(
                                text = t(if (followed) "取消追更" else "追更"),
                                onClick = {
                                    if (followed) SeriesStore.unfollow(owner, ref)
                                    else if (data != null) SeriesStore.follow(owner, data)
                                },
                                modifier = Modifier.weight(1f),
                            )
                        }
                        if (latest != null) {
                            FlatTextButton(
                                text = t(if (latest.summary.id in read) "重读最新篇" else "读最新篇"),
                                onClick = { open(latest) },
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }
            if (rows.isEmpty()) {
                stateItem(list) {
                    when {
                        loading -> LoadingNote()
                        problem != null -> LoadFailure(t(problem.orEmpty()), onRetry = ::more)
                        data?.next != null -> EmptyState(t(R.string.local_ui_0136)) {
                            FlatTextButton(text = t(R.string.load_more), onClick = ::more)
                        }
                        else -> EmptyState(t(R.string.local_ui_0057), detail = t(R.string.local_ui_0023))
                    }
                }
                return@SeriesList
            }
            items(rows, key = { it.summary.id }) { chapter ->
                SeriesChapterRow(chapter, chapter.summary.id in read) { open(chapter) }
            }
            item(key = "footer") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    when {
                        loading -> LoadingMoreNote()
                        problem != null -> RetryNote(t(problem.orEmpty()), ::more)
                        data?.next != null -> {
                            FlatTextButton(text = t(R.string.load_more), onClick = { more() }, modifier = Modifier.fillMaxWidth())
                        }
                        else -> SeriesCaption(t(R.string.local_ui_0031))
                    }
                }
            }
        }
    }
}

@Composable
internal fun SeriesShelfScreen(onBack: () -> Unit, onOpenSeries: (SeriesRef) -> Unit) {
    val owner = SeriesApi.owner
    val filter = SeriesFilter.current()
    val entries by SeriesStore.state.collectAsState()
    val busy by SeriesStore.busy.collectAsState()
    val issues by SeriesStore.issues.collectAsState()
    val rows = remember(owner, filter, entries) { SeriesLibrary.shelf(entries.values, owner, filter) }
    // 仅在进入追更架或切换账号、过滤规则时检查，避免新快照触发重复请求。
    LaunchedEffect(owner, filter) {
        if (owner > 0 && rows.isNotEmpty()) SeriesStore.checkUpdates()
    }
    key(owner, filter) {
        val scope = rememberCoroutineScope()
        SeriesList(t(R.string.series_shelf), onBack, listOf(rows, busy, issues)) { list ->
            if (owner <= 0) return@SeriesList
            if (rows.isEmpty()) {
                stateItem(list) { EmptyState(t(R.string.local_ui_0131), detail = t(R.string.local_ui_0029)) }
                return@SeriesList
            }
            item(key = "summary") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SeriesCaption(
                        "${t(R.string.latest_chapter_unread)} ${rows.count {
                            it.unread
                        }} / ${rows.size}  ·  ${t(R.string.local_ui_0071)}",
                    )
                    when {
                        busy -> SeriesCaption(t(R.string.let_me_check_new_chapters))
                        else -> FlatTextButton(
                            text = t(if (rows.any { it.key in issues }) "重试检查更新" else "检查更新"),
                            onClick = { scope.launch { SeriesStore.checkUpdates() } },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
            items(rows, key = { it.key }) { row ->
                Column(
                    modifier = Modifier.seriesTile { onOpenSeries(row.ref) },
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    val kind = t(if (row.ref.novel) "小说" else "漫画")
                    val status = when {
                        row.latest == null -> t(R.string.latest_chapter_unavailable)
                        row.unread -> t(R.string.latest_chapter_unread)
                        else -> t(R.string.latest_chapter_read)
                    }
                    SeriesCaption("$kind  ·  $status  ${row.latest?.date.orEmpty().take(10)}", row.unread)
                    SeriesTitle(row.ref.title.ifBlank { "$kind #${row.ref.id}" })
                    row.latest?.let { SeriesCaption(it.title.ifBlank { "#${it.id}" }) }
                    issues[row.key]?.let { reason ->
                        SeriesCaption(t(R.string.i_couldnt_refresh_this_time))
                        SeriesCaption(t(reason))
                    }
                }
            }
        }
    }
}

@Composable
private fun SeriesChapterRow(chapter: SeriesChapter, read: Boolean, onClick: () -> Unit) {
    val illust = chapter.illust
    val novel = chapter.novel
    val cover = novel?.coverUrl ?: illust?.coverUrl.orEmpty()
    Row(
        modifier = Modifier.seriesTile(onClick),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (cover.isNotBlank()) {
            AsyncImage(
                model = cover,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.width(58.dp).height(76.dp).continuousClip(9.dp),
            )
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            val size = novel?.charLabel ?: illust?.pageLabel.orEmpty()
            val label = t(if (read) "已读" else "未读")
            val meta = listOf(label, chapter.summary.date.take(10), size).filter { it.isNotBlank() }
            SeriesCaption(meta.joinToString("  ·  "), !read)
            SeriesTitle(chapter.summary.title.ifBlank { "#${chapter.summary.id}" })
            val author = novel?.userName ?: illust?.userName.orEmpty()
            if (author.isNotBlank()) SeriesCaption(author)
        }
    }
}

@Composable
private fun Modifier.seriesTile(onClick: () -> Unit) = fillMaxWidth()
    .continuousClip(16.dp)
    .background(NexioTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f))
    .clickable(onClick = onClick)
    .padding(14.dp)

@Composable
private fun SeriesTitle(text: String) {
    NexioText(text = text, style = NexioTheme.textStyles.body1, maxLines = 2, overflow = TextOverflow.Ellipsis)
}

@Composable
private fun SeriesCaption(text: String, highlight: Boolean = false) {
    NexioText(
        text = text,
        color = if (highlight) NexioTheme.colorScheme.primary else NexioTheme.colorScheme.onSurfaceVariant,
        style = NexioTheme.textStyles.footnote2,
        maxLines = 3,
        overflow = TextOverflow.Ellipsis,
    )
}

@Composable
private fun SeriesList(title: String, onBack: () -> Unit, record: Any, content: LazyListScope.(LazyListState) -> Unit) {
    val context = LocalContext.current.applicationContext
    val diskError by SeriesStore.storageFailed.collectAsState()
    val list = rememberLazyListState()
    val loggedIn = SeriesApi.owner > 0
    NexioSubPage(title = title, onBack = onBack, recordKey = record) { behavior, _, _ ->
        val navigationBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
        LazyColumn(
            state = list,
            modifier = Modifier.fillMaxSize().scrollEdge(list, behavior)
                .collapsibleTopInset(behavior).nestedScroll(behavior.nestedScrollConnection),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = subPageTopPadding(hasSmallTitle = false),
                bottom = 32.dp + navigationBottom,
            ),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (!loggedIn) {
                stateItem(list) { EmptyState(t(R.string.local_ui_0027)) }
            } else {
                if (diskError) {
                    item {
                        RetryNote(t(R.string.series_storage_error)) { SeriesStore.retryStorage(context) }
                    }
                }
                content(list)
            }
        }
    }
}
