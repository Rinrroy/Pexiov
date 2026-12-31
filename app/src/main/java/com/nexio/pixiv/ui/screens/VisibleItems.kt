package com.nexio.pixiv.ui.screens

import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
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
