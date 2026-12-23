package com.nexio.pixiv.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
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
import com.haooz.nexioui.topappbar.topBarContentTopPadding
import com.haooz.softglass.shape.continuousClip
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
import com.nexio.pixiv.ui.components.NexioSubPage
import com.nexio.pixiv.ui.components.rememberLoadingNote
import com.nexio.pixiv.ui.morph.hiddenWhileMorphSource
import com.nexio.pixiv.ui.morph.morphSourceBounds
import com.nexio.pixiv.ui.morph.rememberMorphSourceBounds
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
        SeriesList(t(title), onBack, listOf(rows.size, loading, problem, entry)) {
            if (owner <= 0) return@SeriesList
            item(key = "intro") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    NexioText(text = (data?.ref ?: ref).title.ifBlank { "${t(title)} #${ref.id}" })
                    if (data != null) {
                        val count = if (data.total > 0) "${rows.size} / ${data.total}" else rows.size.toString()
                        SeriesCaption("${t("已显示")} $count  ·  ${t("未读")} ${rows.count { it.summary.id !in read }}  ·  ${t("仅本机追更")}")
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
            items(rows, key = { it.summary.id }) { chapter ->
                SeriesChapterRow(chapter, chapter.summary.id in read) { open(chapter) }
            }
            item(key = "footer") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    when {
                        loading -> SeriesCaption(rememberLoadingNote())
                        problem != null -> {
                            SeriesCaption(t(problem.orEmpty()))
                            FlatTextButton(text = t("重试"), onClick = { more() }, modifier = Modifier.fillMaxWidth())
                        }
                        data?.next != null -> {
                            if (rows.isEmpty()) SeriesCaption(t("当前页没有可显示的作品"))
                            FlatTextButton(text = t("加载更多"), onClick = { more() }, modifier = Modifier.fillMaxWidth())
                        }
                        rows.isEmpty() -> SeriesCaption(t("暂无可显示的作品，请检查内容过滤设置"))
                        else -> SeriesCaption(t("目录翻到底了喵"))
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
        SeriesList(t("追更架"), onBack, listOf(rows, busy, issues)) {
            if (owner <= 0) return@SeriesList
            if (rows.isEmpty()) {
                item { SeriesCaption(t("架子还空着喵。在漫画或小说的系列目录点「追更」，就能放到这里啦")) }
                return@SeriesList
            }
            item(key = "summary") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SeriesCaption("${t("最新篇未读")} ${rows.count { it.unread }} / ${rows.size}  ·  ${t("未读排前面，再按更新排喵")}")
                    when {
                        busy -> SeriesCaption(t("看看有没有新篇喵…"))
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
                        row.latest == null -> t("暂无可显示的最新篇")
                        row.unread -> t("最新篇未读")
                        else -> t("最新篇已读")
                    }
                    SeriesCaption("$kind  ·  $status  ${row.latest?.date.orEmpty().take(10)}", row.unread)
                    SeriesTitle(row.ref.title.ifBlank { "$kind #${row.ref.id}" })
                    row.latest?.let { SeriesCaption(it.title.ifBlank { "#${it.id}" }) }
                    issues[row.key]?.let { reason ->
                        SeriesCaption(t("这次没刷新成功，先看看上次的记录吧"))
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
    val morphBounds = rememberMorphSourceBounds(16f)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .hiddenWhileMorphSource(illust?.id ?: 0L)
            .morphSourceBounds(morphBounds)
            .continuousClip(16.dp)
            .background(NexioTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f))
            .clickable {
                // 漫画章节进图片详情：登记整行矩形给形变；小说章节不需要
                illust?.let { morphBounds.register(it.id) }
                onClick()
            }
            .padding(14.dp),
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
private fun SeriesList(title: String, onBack: () -> Unit, record: Any, content: LazyListScope.() -> Unit) {
    val context = LocalContext.current.applicationContext
    val diskError by SeriesStore.storageFailed.collectAsState()
    val list = rememberLazyListState()
    val loggedIn = SeriesApi.owner > 0
    NexioSubPage(title = title, onBack = onBack, recordKey = record) { behavior, _ ->
        LazyColumn(
            state = list,
            modifier = Modifier.fillMaxSize().navigationBarsPadding().scrollEdge(list, behavior)
                .collapsibleTopInset(behavior).nestedScroll(behavior.nestedScrollConnection),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = topBarContentTopPadding(behavior), bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (!loggedIn) {
                item { SeriesCaption(t("先到「我的」登录 pixiv，再来追更喵")) }
            } else {
                if (diskError) {
                    item {
                        SeriesCaption(t("无法读写本机追更记录"))
                        FlatTextButton(text = t("重试"), onClick = { SeriesStore.retryStorage(context) })
                    }
                }
                content()
            }
        }
    }
}
