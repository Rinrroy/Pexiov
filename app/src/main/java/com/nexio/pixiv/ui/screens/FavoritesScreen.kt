package com.nexio.pixiv.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.haooz.nexioui.button.FlatTextButton
import com.haooz.nexioui.card.Card
import com.haooz.nexioui.overlaydialog.OverlayDialog
import com.haooz.nexioui.progressindicator.CircularProgressIndicator
import com.haooz.nexioui.scrolledge.scrollEdge
import com.haooz.nexioui.smalltitle.SmallTitle
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.nexioui.topappbar.SharedScrollBehavior
import com.haooz.nexioui.topappbar.topBarContentTopPadding
import com.nexio.pixiv.data.AuthManager
import com.nexio.pixiv.data.BookmarkApi
import com.nexio.pixiv.data.BookmarkCursor
import com.nexio.pixiv.data.BookmarkPage
import com.nexio.pixiv.data.BookmarkQuery
import com.nexio.pixiv.data.BookmarkTag
import com.nexio.pixiv.data.BookmarkVisibility
import com.nexio.pixiv.data.ContentFilter
import com.nexio.pixiv.data.FavoritesStore
import com.nexio.pixiv.data.I18n.t
import com.nexio.pixiv.data.Illust
import com.nexio.pixiv.ui.components.IllustCard
import com.nexio.pixiv.ui.components.bottomBarContentPadding
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

private const val UNTAGGED = "未分類"

private val allTags get() = bookmarkText("所有标签", "全部標籤", "All tags", "すべてのタグ")
private val untagged get() = bookmarkText("未分类", "未分類", "Untagged", "未分類")

/** 首屏和翻页共用状态。失败保留已读页与游标，重试不重复追加。 */
private class BookmarkPages<T>(private val identity: (T) -> Any) {
    var page by mutableStateOf<BookmarkPage<T>?>(null)
        private set
    var loading by mutableStateOf(false)
        private set
    var failed by mutableStateOf(false)
        private set

    suspend fun more(owner: Long, load: suspend (BookmarkCursor?) -> BookmarkPage<T>) {
        if (loading || (page != null && page?.next == null)) return
        loading = true
        failed = false
        try {
            val result = load(page?.next)
            BookmarkApi.checkOwner(owner)
            page = BookmarkPage((page?.items.orEmpty() + result.items).distinctBy(identity), result.next)
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (_: Exception) {
            failed = true
        } finally {
            loading = false
        }
    }
}

@Composable
fun FavoritesScreen(
    favorites: FavoritesStore,
    scrollBehavior: SharedScrollBehavior,
    onOpenDetail: (Illust) -> Unit,
    onOpenPrivate: (Illust) -> Unit,
    modifier: Modifier = Modifier,
    onOpenLogin: (() -> Unit)? = null,
) {
    val owner = BookmarkApi.owner
    key(owner) {
        var selected by remember { mutableIntStateOf(0) }
        var tag by remember(selected) { mutableStateOf<String?>(null) }
        var picker by remember(selected) { mutableStateOf(false) }
        var refresh by remember { mutableIntStateOf(0) }
        val visibility = BookmarkVisibility.entries.getOrNull(selected - 1)
        val version = if (visibility != null) favorites.revision else 0L
        val options = listOf(bookmarkText("本地", "本機", "Local", "端末")) + BookmarkVisibility.entries.map { it.label }
        if (owner > 0 && picker && visibility != null) {
            BookmarkTagPicker(owner, visibility, filtering = true, onDismiss = { picker = false }) {
                tag = it
                picker = false
            }
        }
        key(selected, tag, refresh, version) {
            val scope = rememberCoroutineScope()
            val listState = rememberLazyListState()
            val pages = remember { BookmarkPages<Illust> { it.id } }
            val query = remember { if (owner > 0 && visibility != null) BookmarkQuery(owner, visibility, tag) else null }
            fun load() {
                if (query == null) return
                scope.launch {
                    pages.more(owner) { cursor ->
                        BookmarkApi.works(query, cursor)
                    }
                }
            }
            val raw = if (visibility == null) favorites.items else pages.page?.items.orEmpty()
            val visible = ContentFilter.visible(raw)
            LazyColumn(
                state = listState,
                modifier = modifier.fillMaxSize().scrollEdge(listState, scrollBehavior).nestedScroll(scrollBehavior.nestedScrollConnection),
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = topBarContentTopPadding(scrollBehavior),
                    bottom = bottomBarContentPadding(),
                ),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                item(key = "visibility") {
                    BookmarkOptions(options, selected) { selected = it }
                }
                if (visibility == null) {
                    item(key = "quick-hint") { BookmarkNote(t("轻点存本地，已登录时同步到 pixiv，新建默认私密。长按改公开范围和标签喵")) }
                }
                if (visibility != null && owner <= 0) {
                    item(key = "login") {
                        Card(modifier = Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                BookmarkNote(
                                    bookmarkText(
                                        "登录后就能给收藏分标签，找起来更快喵",
                                        "登入後就能幫收藏分標籤，找起來更快喵",
                                        "Sign in to manage your bookmarks by tag.",
                                        "ログインするとタグ別に管理できます。",
                                    ),
                                )
                                if (onOpenLogin != null) FlatTextButton(text = t("登录"), onClick = onOpenLogin)
                            }
                        }
                    }
                    return@LazyColumn
                }
                if (visibility != null) {
                    item(key = "filter") {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            SmallTitle(text = "${AuthManager.userName} · ${visibility.label}")
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                FlatTextButton(
                                    text = when (tag) {
                                        null -> allTags
                                        UNTAGGED -> untagged
                                        else -> "#${tag.orEmpty()}"
                                    },
                                    modifier = Modifier.weight(1f),
                                    onClick = { picker = true },
                                )
                                FlatTextButton(
                                    text = bookmarkText("刷新", "重新整理", "Refresh", "更新"),
                                    onClick = { refresh++ },
                                    enabled = !pages.loading,
                                )
                            }
                        }
                    }
                }
                items(visible, key = { it.id }) { work ->
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        IllustCard(
                            illust = work,
                            favorites = if (visibility == null) favorites else null,
                            showRank = false,
                            modifier = Modifier.weight(1f),
                            onClick = {
                                if (owner == BookmarkApi.owner) {
                                    if (visibility == BookmarkVisibility.PRIVATE) onOpenPrivate(work) else onOpenDetail(work)
                                }
                            },
                        )
                        if (visibility == null) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                if (favorites.needsRetry(work.id)) {
                                    FlatTextButton(text = t("重试同步"), onClick = { favorites.retry(owner, work.id) })
                                }
                                val busy = favorites.syncing(work.id)
                                FlatTextButton(
                                    text = if (busy) t("同步中…") else bookmarkText("移除", "移除", "Remove", "外す"),
                                    enabled = !busy,
                                    onClick = { favorites.removeLocal(owner, work.id) },
                                )
                            }
                        } else {
                            FlatTextButton(
                                text = bookmarkText("编辑", "編輯", "Edit", "編集"),
                                onClick = { if (owner == BookmarkApi.owner) favorites.edit(work) },
                            )
                        }
                    }
                }
                item(key = "tail-${pages.page?.next}") {
                    Box(Modifier.fillMaxWidth().padding(vertical = 14.dp), contentAlignment = Alignment.Center) {
                        when {
                            pages.failed -> BookmarkRetry(::load)
                            visibility != null && (pages.page == null || pages.page?.next != null) -> {
                                LaunchedEffect(pages, pages.page?.next) { load() }
                                CircularProgressIndicator()
                            }
                            visible.isEmpty() -> BookmarkNote(
                                when {
                                    raw.isNotEmpty() -> bookmarkText(
                                        "按你的偏好，这些作品先藏起来了喵",
                                        "依照你的偏好，這些作品先藏起來了喵",
                                        "Hidden by your content filters",
                                        "表示設定により非表示です",
                                    )
                                    visibility == null -> bookmarkText(
                                        "本地还没有小星星喵",
                                        "本機還沒有小星星喵",
                                        "No local favorites yet",
                                        "端末のお気に入りはありません",
                                    )
                                    else -> bookmarkText("猫猫翻了一遍，没找到匹配的收藏", "貓貓翻了一遍，沒找到符合的收藏", "No matching bookmarks", "該当するブックマークはありません")
                                },
                            )
                            visibility == null -> BookmarkNote(
                                bookmarkText(
                                    "移除本地星标不会删除 pixiv 收藏。",
                                    "移除本機星標不會刪除 pixiv 收藏。",
                                    "Removing a local favorite keeps the pixiv bookmark.",
                                    "端末から外しても pixiv のブックマークは残ります。",
                                ),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BookmarkRetry(retry: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        BookmarkNote(bookmarkText("加载失败，请重试。", "載入失敗，請重試。", "Couldn’t load. Try again.", "読み込みに失敗しました。"))
        FlatTextButton(text = t("重试"), onClick = retry)
    }
}

@Composable
internal fun BookmarkTagPicker(
    owner: Long,
    visibility: BookmarkVisibility,
    filtering: Boolean,
    onDismiss: () -> Unit,
    onPick: (String?) -> Unit,
) {
    val query = remember(owner, visibility) { BookmarkQuery(owner, visibility, listTags = true) }
    val pages = remember(query) { BookmarkPages<BookmarkTag> { it.name } }
    val scope = rememberCoroutineScope()
    fun more() {
        scope.launch { pages.more(owner) { BookmarkApi.tags(query, it) } }
    }
    var showing by remember(query) { mutableStateOf(true) }
    var selection by remember(query) { mutableStateOf<String?>(null) }
    var picked by remember(query) { mutableStateOf(false) }
    fun choose(tag: String?) {
        if (!showing) return
        selection = tag
        picked = true
        showing = false
    }
    OverlayDialog(
        show = showing,
        onDismissRequest = { showing = false },
        onDismissFinished = {
            if (picked && owner == BookmarkApi.owner) onPick(selection) else onDismiss()
        },
        renderInRootScaffold = false,
    ) {
        Column(Modifier.fillMaxWidth()) {
            SmallTitle(text = "${visibility.label} · ${bookmarkText("收藏标签", "收藏標籤", "Bookmark tags", "ブックマークタグ")}")
            LazyColumn(Modifier.fillMaxWidth().heightIn(max = 420.dp).weight(1f, fill = false)) {
                if (filtering) {
                    item { TagChoice(allTags) { choose(null) } }
                    item { TagChoice(untagged) { choose(UNTAGGED) } }
                }
                items(pages.page?.items.orEmpty().filter { it.name != UNTAGGED }, key = { it.name }) { item ->
                    TagChoice(item.name, item.count) { choose(item.name) }
                }
                item {
                    Box(Modifier.fillMaxWidth().padding(10.dp), contentAlignment = Alignment.Center) {
                        when {
                            pages.failed -> BookmarkRetry(::more)
                            pages.page == null || pages.page?.next != null -> {
                                LaunchedEffect(pages, pages.page?.next) { more() }
                                CircularProgressIndicator()
                            }
                            pages.page?.items.isNullOrEmpty() -> BookmarkNote(
                                bookmarkText("还没贴标签喵，编辑收藏时就能加", "還沒貼標籤，編輯收藏時就能加喵", "No bookmark tags yet", "タグはありません"),
                            )
                        }
                    }
                }
            }
            FlatTextButton(text = t("取消"), onClick = { showing = false }, modifier = Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun TagChoice(name: String, count: Int? = null, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 10.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        NexioText(
            name,
            style = NexioTheme.textStyles.body2,
            modifier = Modifier.weight(1f),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        if (count != null) BookmarkNote(count.toString())
    }
}
