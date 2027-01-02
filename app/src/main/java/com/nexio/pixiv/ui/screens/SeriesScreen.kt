package com.nexio.pixiv.ui.screens

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.haooz.nexioui.button.ButtonDefaults
import com.haooz.nexioui.button.FlatTextButton
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.nexioui.topappbar.collapsibleTopInset
import com.haooz.softglass.shape.continuousClip
import com.nexio.pixiv.R
import com.nexio.pixiv.data.AppSettings
import com.nexio.pixiv.data.CloudWatchStore
import com.nexio.pixiv.data.I18n.t
import com.nexio.pixiv.data.Illust
import com.nexio.pixiv.data.Novel
import com.nexio.pixiv.data.SeriesApi
import com.nexio.pixiv.data.SeriesChapter
import com.nexio.pixiv.data.SeriesFilter
import com.nexio.pixiv.data.SeriesLibrary
import com.nexio.pixiv.data.SeriesOrder
import com.nexio.pixiv.data.SeriesPage
import com.nexio.pixiv.data.SeriesRef
import com.nexio.pixiv.data.SeriesStore
import com.nexio.pixiv.data.SeriesSync
import com.nexio.pixiv.data.seriesError
import com.nexio.pixiv.ui.components.EmptyState
import com.nexio.pixiv.ui.components.KindSegmentedControl
import com.nexio.pixiv.ui.components.LoadFailure
import com.nexio.pixiv.ui.components.LoadingNote
import com.nexio.pixiv.ui.components.NexioSubPage
import com.nexio.pixiv.ui.components.PageCountBadge
import com.nexio.pixiv.ui.components.RetryNote
import com.nexio.pixiv.ui.components.SkeletonBlock
import com.nexio.pixiv.ui.components.SkeletonParagraph
import com.nexio.pixiv.ui.components.followLoadMore
import com.nexio.pixiv.ui.components.scrollEdge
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
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    // 关闭本地追更后，追更状态来自 pixiv 云端追更，不再读写本地追更架。
    val localSeries = AppSettings.effectiveLocalSeries
    key(owner, ref.key, filter) {
        val entries by SeriesStore.state.collectAsState()
        val entry = entries["$owner/${ref.key}"]
        LaunchedEffect(owner, ref.key, localSeries) {
            if (localSeries || owner <= 0) return@LaunchedEffect
            try {
                CloudWatchStore.ensureLoaded(owner)
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (_: Exception) {
                // 拉不到云端追更 id 时按未追更显示；点追更仍会走云端接口并给出提示。
            }
        }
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
        val ascending = AppSettings.seriesAscending
        val rows = remember(data, ascending) { SeriesOrder.pageChapters(data, ascending) }
        val read = entry?.read.orEmpty()
        val latest = data?.latest
        val followed = if (localSeries) entry?.followed == true else CloudWatchStore.contains(owner, ref)
        val title = if (ref.novel) R.string.novel_series else R.string.manga_series
        SeriesList(
            title = t(title),
            onBack = onBack,
            record = listOf(rows.size, loading, problem, entry),
            followEnabled = rows.isNotEmpty() && data?.next != null,
            followLoading = loading,
            onMore = ::more,
            followKey = listOf(ref.id, ref.novel),
        ) { list ->
            if (owner <= 0) return@SeriesList
            item(key = "intro") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    NexioText(
                        text = (data?.ref ?: ref).title.ifBlank { "${t(title)} #${ref.id}" },
                        color = NexioTheme.colorScheme.onSurface,
                    )
                    if (data != null) {
                        val count = if (data.total > 0) "${rows.size} / ${data.total}" else rows.size.toString()
                        SeriesCaption(
                            "${t(R.string.local_ui_0033)} $count  ·  ${t(R.string.unread)} ${data.chapters.count {
                                it.summary.id !in read
                            }}",
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        listOf(true to R.string.forward_matches_app_page_order, false to R.string.reverse_last_page_first)
                            .forEach { (value, labelRes) ->
                                val selected = ascending == value
                                FlatTextButton(
                                    text = t(labelRes),
                                    onClick = { AppSettings.updateSeriesAscending(value) },
                                    modifier = Modifier.weight(1f),
                                    colors = if (selected) {
                                        ButtonDefaults.textButtonColorsPrimary()
                                    } else {
                                        ButtonDefaults.textButtonColors()
                                    },
                                )
                            }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (followed || data != null) {
                            FlatTextButton(
                                text = t(if (followed) R.string.unfollow_series else R.string.follow_series),
                                onClick = {
                                    val watched = !followed
                                    if (localSeries) {
                                        if (followed) {
                                            SeriesStore.unfollow(owner, ref)
                                        } else if (data != null) {
                                            SeriesStore.follow(owner, data)
                                        } else {
                                            return@FlatTextButton
                                        }
                                    } else if (!followed && data == null) {
                                        return@FlatTextButton
                                    }
                                    scope.launch {
                                        val outcome = SeriesSync.push(ref, watched)
                                        if (!localSeries && outcome == SeriesSync.PushOutcome.SYNCED) {
                                            CloudWatchStore.mark(owner, ref, watched)
                                        }
                                        Toast.makeText(
                                            context.applicationContext,
                                            SeriesSync.pushMessage(outcome, watched),
                                            Toast.LENGTH_SHORT,
                                        ).show()
                                    }
                                },
                                modifier = Modifier.weight(1f),
                            )
                        }
                        if (latest != null) {
                            FlatTextButton(
                                text = t(if (latest.summary.id in read) R.string.reread_latest_chapter else R.string.read_latest_chapter),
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
                        problem != null -> LoadFailure(problem.orEmpty(), onRetry = ::more)
                        data?.next != null -> {
                            LaunchedEffect(data.next) { more() }
                            LoadingNote()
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
                        problem != null -> RetryNote(problem.orEmpty(), ::more)
                        data?.next == null -> NexioText(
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

/** 追更架按漫画 / 小说分开看的两段切换。 */
@Composable
internal fun SeriesShelfKindTabs(novel: Boolean, onSelect: (Boolean) -> Unit, modifier: Modifier = Modifier) {
    KindSegmentedControl(
        selectedIndex = if (novel) 1 else 0,
        onSelect = { onSelect(it == 1) },
        options = listOf(t(R.string.manga), t(R.string.novel)),
        modifier = modifier,
    )
}

@Composable
internal fun SeriesShelfScreen(onBack: () -> Unit, onOpenSeries: (SeriesRef) -> Unit) {
    val owner = SeriesApi.owner
    val filter = SeriesFilter.current()
    val entries by SeriesStore.state.collectAsState()
    val busy by SeriesStore.busy.collectAsState()
    val issues by SeriesStore.issues.collectAsState()
    val syncing by SeriesSync.syncing.collectAsState()
    val localSeries = AppSettings.effectiveLocalSeries
    val rows = remember(owner, filter, entries, localSeries) {
        if (localSeries) SeriesLibrary.shelf(entries.values, owner, filter) else emptyList()
    }
    var shelfNovel by remember { mutableStateOf(false) }
    val kindRows = remember(rows, shelfNovel) { rows.filter { it.ref.novel == shelfNovel } }
    // 仅在进入追更架或切换账号、过滤规则时检查，避免新快照触发重复请求。
    LaunchedEffect(owner, filter, localSeries) {
        if (localSeries && owner > 0 && rows.isNotEmpty()) SeriesStore.checkUpdates()
    }
    val context = LocalContext.current
    key(owner, filter) {
        val scope = rememberCoroutineScope()
        val syncCloud: () -> Unit = {
            scope.launch {
                SeriesSync.sync(owner)
                val message = SeriesSync.status.value ?: t(R.string.series_sync_failed)
                Toast.makeText(context.applicationContext, message, Toast.LENGTH_SHORT).show()
            }
        }
        SeriesList(t(R.string.series_tracking), onBack, listOf(rows, busy, issues, shelfNovel, localSeries)) { list ->
            if (owner <= 0) return@SeriesList
            if (!localSeries) {
                stateItem(list) { EmptyState(t(R.string.local_series_enabled_summary)) }
                return@SeriesList
            }
            if (rows.isEmpty() && (busy || syncing)) {
                item(key = "shelf-skeleton") {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        SeriesCaption(t(R.string.let_me_check_new_chapters))
                        repeat(3) { SeriesSkeletonRow() }
                    }
                }
                return@SeriesList
            }
            if (rows.isEmpty()) {
                stateItem(list) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        EmptyState(t(R.string.local_ui_0131), detail = t(R.string.local_ui_0029))
                        FlatTextButton(
                            text = t(R.string.series_sync_cloud),
                            onClick = syncCloud,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
                return@SeriesList
            }
            item(key = "kind-tabs") {
                SeriesShelfKindTabs(
                    novel = shelfNovel,
                    onSelect = { shelfNovel = it },
                    modifier = Modifier.padding(bottom = 4.dp),
                )
            }
            if (kindRows.isEmpty()) {
                stateItem(list, key = "kind-empty") { EmptyState(t(R.string.local_ui_0072)) }
                return@SeriesList
            }
            item(key = "summary") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SeriesCaption(t(R.string.series_unread_total, kindRows.count { it.unread }, kindRows.size))
                    when {
                        busy -> SeriesCaption(t(R.string.let_me_check_new_chapters))
                        else -> FlatTextButton(
                            text = t(if (rows.any { it.key in issues }) R.string.check_again else R.string.check_updates),
                            onClick = { scope.launch { SeriesStore.checkUpdates() } },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    when {
                        syncing -> SeriesCaption(t(R.string.series_syncing))
                        else -> FlatTextButton(
                            text = t(R.string.series_sync_cloud),
                            onClick = syncCloud,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
            items(kindRows, key = { it.key }) { row ->
                val kind = t(if (row.ref.novel) R.string.novel else R.string.manga)
                val issue = issues[row.key]
                val failed = row.latest == null && issue != null
                val status = when {
                    row.latest != null -> t(if (row.unread) R.string.latest_chapter_unread else R.string.latest_chapter_read)
                    failed -> t(R.string.series_unavailable)
                    else -> t(R.string.latest_chapter_unavailable)
                }
                Row(
                    modifier = Modifier.seriesShelfTile { onOpenSeries(row.ref) },
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    SeriesCoverThumb(
                        url = row.latest?.coverUrl.orEmpty(),
                        modifier = Modifier.width(58.dp).height(76.dp),
                    )
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        SeriesCaption(
                            "$kind  ·  $status  ${row.latest?.date.orEmpty().take(10)}",
                            row.unread,
                            maxLines = 1,
                        )
                        SeriesTitle(row.ref.title.ifBlank { "$kind #${row.ref.id}" }, maxLines = 1)
                        SeriesCaption(
                            when {
                                issue != null && row.latest == null ->
                                    "${t(R.string.i_couldnt_refresh_this_time)} · $issue"
                                row.latest != null -> row.latest.title.ifBlank { "#${row.latest.id}" }
                                else -> t(R.string.latest_chapter_unavailable)
                            },
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SeriesSkeletonRow() {
    Column(
        modifier = Modifier.fillMaxWidth()
            .continuousClip(20.dp)
            .background(NexioTheme.colorScheme.surfaceContainer)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        SkeletonBlock(width = 190.dp, height = 16.dp)
        SkeletonParagraph(lines = 2, lineHeight = 12.dp)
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
            Box(Modifier.width(58.dp).height(76.dp).continuousClip(9.dp)) {
                AsyncImage(
                    model = cover,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
                if (novel == null && illust != null) {
                    PageCountBadge(
                        pageCount = illust.pageCount,
                        modifier = Modifier.align(Alignment.BottomEnd).padding(2.dp),
                        compact = true,
                    )
                }
            }
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            val size = novel?.charLabel.orEmpty()
            val label = t(if (read) R.string.read else R.string.unread)
            val order = novel?.seriesOrder ?: illust?.seriesOrder ?: 0
            val episode = if (order > 0) t(R.string.episode_number, order) else ""
            val meta = listOf(episode, label, chapter.summary.date.take(10), size).filter { it.isNotBlank() }
            SeriesCaption(meta.joinToString("  ·  "), !read)
            SeriesTitle(chapter.summary.title.ifBlank { "#${chapter.summary.id}" })
            val author = novel?.userName ?: illust?.userName.orEmpty()
            if (author.isNotBlank()) SeriesCaption(author)
        }
    }
}

@Composable
private fun Modifier.seriesTile(onClick: () -> Unit) = fillMaxWidth()
    .continuousClip(20.dp)
    .background(NexioTheme.colorScheme.surfaceContainer)
    .clickable(onClick = onClick)
    .padding(14.dp)

/** 追更列表的紧凑卡片：上下内边距收紧，仍保留封面缩略图。 */
@Composable
private fun Modifier.seriesShelfTile(onClick: () -> Unit) = fillMaxWidth()
    .continuousClip(20.dp)
    .background(NexioTheme.colorScheme.surfaceContainer)
    .clickable(onClick = onClick)
    .padding(horizontal = 14.dp, vertical = 10.dp)

@Composable
private fun SeriesTitle(text: String, maxLines: Int = 2) {
    // 显式取主题 onSurface：卡片是自绘底色块、不在 Material Surface 里，默认文字色会是黑色。
    NexioText(
        text = text,
        style = NexioTheme.textStyles.body1,
        color = NexioTheme.colorScheme.onSurface,
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis,
    )
}

@Composable
private fun SeriesCaption(text: String, highlight: Boolean = false, maxLines: Int = 3) {
    NexioText(
        text = text,
        color = if (highlight) NexioTheme.colorScheme.primary else NexioTheme.colorScheme.onSurface.copy(alpha = 0.64f),
        style = NexioTheme.textStyles.footnote1,
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis,
    )
}

@Composable
private fun SeriesList(
    title: String,
    onBack: () -> Unit,
    record: Any,
    followEnabled: Boolean = false,
    followLoading: Boolean = false,
    onMore: () -> Unit = {},
    followKey: Any? = Unit,
    content: LazyListScope.(LazyListState) -> Unit,
) {
    val context = LocalContext.current.applicationContext
    val diskError by SeriesStore.storageFailed.collectAsState()
    val list = rememberLazyListState()
    val loggedIn = SeriesApi.owner > 0
    NexioSubPage(title = title, onBack = onBack, recordKey = record) { behavior, _, _ ->
        LazyColumn(
            state = list,
            modifier = Modifier.fillMaxSize().scrollEdge(list, behavior)
                .collapsibleTopInset(behavior).nestedScroll(behavior.nestedScrollConnection)
                .followLoadMore(
                    enabled = followEnabled,
                    loading = followLoading,
                    onLoadMore = onMore,
                    resetKey = followKey,
                ),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = subPageTopPadding(hasSmallTitle = false),
                bottom = SubPageBottomPadding,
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
