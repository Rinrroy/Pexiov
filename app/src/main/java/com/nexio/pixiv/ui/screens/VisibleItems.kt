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
internal fun rememberVisibleWorks(works: List<Illust>, kind: Int? = null, searchR18Mode: Int? = null): List<Illust> {
    val cache = remember(kind, searchR18Mode, MuteStore.version, AppSettings.r18Enabled, AppSettings.r18gEnabled, AppSettings.showAi) {
        FilterSnapshot<Illust>()
    }
    return cache.filterPage(works) { page ->
        val visible = if (searchR18Mode == null) ContentFilter.visible(page) else ContentFilter.searchVisible(page, searchR18Mode)
        if (kind == null) visible else visible.filter { WorkKind.accepts(kind, it) }
    }
}

/** 推荐、动态、作者页的小说只按本地屏蔽过滤。作者页按主页 ID 判断，搜索仍走完整的内容过滤。 */
@Composable
internal fun rememberUnmutedNovels(novels: List<Novel>, authorId: Long? = null): List<Novel> {
    val rules = MuteStore.activeRules ?: return novels
    val cache = remember(MuteStore.version, authorId) { FilterSnapshot<Novel>() }
    return cache.filterPage(novels) { page ->
        page.filterNot { rules.hidden(it.id, authorId ?: it.userId, it.tags, novel = true) }
    }
}

/** 动态页关注者条目：翻页只增量过滤新追加的一段，避免触底加载时把累计条目全量重算。 */
@Composable
internal fun rememberVisibleEntries(entries: List<FeedEntry>, kind: Int): List<FeedEntry> {
    val cache = remember(kind, MuteStore.version, AppSettings.r18Enabled, AppSettings.r18gEnabled, AppSettings.showAi) {
        FilterSnapshot<FeedEntry>()
    }
    return cache.filterPage(entries) { page ->
        ContentFilter.visibleEntries(page).filter { WorkKind.accepts(kind, it.work) }
    }
}
