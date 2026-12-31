package com.nexio.pixiv.ui.screens

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.nexio.pixiv.data.AppSettings
import com.nexio.pixiv.data.ContentFilter
import com.nexio.pixiv.data.FeedEntry
import com.nexio.pixiv.data.Illust
import com.nexio.pixiv.data.MuteStore
import com.nexio.pixiv.data.Novel
import com.nexio.pixiv.data.WorkKind

/** 仅复用已提交且前缀逐项相同的快照。刷新、重排或过滤条件变化时全量计算。 */
private class FilterSnapshot<T> {
    var source = emptyList<T>()
    var visible = emptyList<T>()
}

@Composable
private fun <T> FilterSnapshot<T>.filterPage(items: List<T>, filter: (List<T>) -> List<T>): List<T> {
    val result = remember(this, items) {
        val prefix = source
        if (prefix !== visible && items.size > prefix.size && prefix.indices.all { prefix[it] === items[it] }) {
            visible + filter(items.subList(prefix.size, items.size))
        } else {
            filter(items)
        }
    }
    SideEffect {
        source = items
        visible = result
    }
    return result
}

@Composable
internal fun rememberVisibleWorks(works: List<Illust>, kind: Int? = null): List<Illust> {
    val cache = remember(
        kind,
        MuteStore.version,
        AppSettings.r18Enabled,
        AppSettings.r18gEnabled,
        AppSettings.r18Scope,
        AppSettings.showAi,
    ) {
        FilterSnapshot<Illust>()
    }
    return cache.filterPage(works) { page ->
        val visible = ContentFilter.visible(page)
        if (kind == null) visible else visible.filter { WorkKind.accepts(kind, it) }
    }
}

/** 推荐、动态、作者页的小说也走完整内容过滤（分级 \/ AI \/ 屏蔽）；作者页按主页 ID 判屏蔽。 */
@Composable
internal fun rememberVisibleNovels(novels: List<Novel>, authorId: Long? = null): List<Novel> {
    val cache = remember(
        MuteStore.version,
        authorId,
        AppSettings.r18Enabled,
        AppSettings.r18gEnabled,
        AppSettings.r18Scope,
        AppSettings.showAi,
    ) {
        FilterSnapshot<Novel>()
    }
    return cache.filterPage(novels) { page ->
        if (authorId == null) ContentFilter.visibleNovels(page) else ContentFilter.visibleNovels(page, authorId)
    }
}

/** 过滤后整页为空时最多自动再补几页，防止全被过滤时无限翻页；到上限交还页面自己的「继续加载」入口。 */
private const val MAX_AUTO_REFILL_PAGES = 5

/**
 * 屏上条目被内容过滤（R-18 限制 / AI / 屏蔽）整页滤空时，自动再往后补页，
 * 直到出现可见条目或补满 [MAX_AUTO_REFILL_PAGES] 页。
 *
 * @param key 列表代次（切 tab / 换词 / 换账号）：变化时计数归零
 * @param rawCount 未过滤条目数（变化即表示新到一页，会重新判断）
 * @param shownCount 过滤后可见条目数
 * @param canLoadMore 当前还能不能翻页（已加载、未到底、不在加载中、没失败）
 */
@Composable
internal fun AutoRefillWhenHidden(
    key: Any?,
    rawCount: Int,
    shownCount: Int,
    canLoadMore: Boolean,
    onLoadMore: () -> Unit,
) {
    var hops by remember(key) { mutableIntStateOf(0) }
    var lastRaw by remember(key) { mutableIntStateOf(0) }
    LaunchedEffect(key, rawCount, shownCount, canLoadMore) {
        // 刷新 / 换页后 rawCount 变小（回到第一页）视为新一轮
        if (rawCount < lastRaw) hops = 0
        lastRaw = rawCount
        if (shownCount > 0) {
            hops = 0
            return@LaunchedEffect
        }
        if (rawCount == 0 || !canLoadMore || hops >= MAX_AUTO_REFILL_PAGES) return@LaunchedEffect
        hops += 1
        onLoadMore()
    }
}

/**
 * 「含 R-18 的 app-api 请求口径」（[ContentFilter.r18Wanted]）变化时回调一次，首次组合不触发。
 *
 * 口径决定 URL 里的 `filter=for_ios` / `for_android`，已经拉下来的列表是旧口径的产物，
 * 需要页面重拉一次才能真的拿到（或去掉）R-18 内容。
 */
@Composable
internal fun OnR18FeedModeChange(onChange: () -> Unit) {
    val wanted = ContentFilter.r18Wanted()
    var last by remember { mutableStateOf(wanted) }
    LaunchedEffect(wanted) {
        if (last == wanted) return@LaunchedEffect
        last = wanted
        onChange()
    }
}

/** 动态页关注者条目：翻页只增量过滤新追加的一段，避免触底加载时把累计条目全量重算。 */
@Composable
internal fun rememberVisibleEntries(entries: List<FeedEntry>, kind: Int): List<FeedEntry> {
    val cache = remember(
        kind,
        MuteStore.version,
        AppSettings.r18Enabled,
        AppSettings.r18gEnabled,
        AppSettings.r18Scope,
        AppSettings.showAi,
    ) {
        FilterSnapshot<FeedEntry>()
    }
    return cache.filterPage(entries) { page ->
        ContentFilter.visibleEntries(page).filter { WorkKind.accepts(kind, it.work) }
    }
}
