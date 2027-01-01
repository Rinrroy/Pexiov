package com.nexio.pixiv.ui.screens

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.nexio.pixiv.data.AppSettings
import com.nexio.pixiv.data.AuthManager
import com.nexio.pixiv.data.ContentFilter
import com.nexio.pixiv.data.FeedEntry
import com.nexio.pixiv.data.FollowedArtistsStore
import com.nexio.pixiv.data.Illust
import com.nexio.pixiv.data.MuteStore
import com.nexio.pixiv.data.Novel
import com.nexio.pixiv.data.WorkKind
import com.nexio.pixiv.ui.AutoRefillPolicy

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

/** 当前登录账号已同步的已关注画师 ID 集合；未登录或尚未同步时为 null。 */
@Composable
internal fun rememberFollowedIds(): Set<Long>? {
    val loggedIn = AuthManager.isLoggedIn
    val account = AuthManager.userId
    val owner = FollowedArtistsStore.owner
    val ids = FollowedArtistsStore.ids
    return remember(loggedIn, account, owner, ids) {
        if (loggedIn && account > 0L && owner == account) ids else null
    }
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

/**
 * 屏上条目被内容过滤（R-18 限制 / AI / 屏蔽 / 只看已关注）滤空或不足一页时，自动再往后补页。
 * 默认只在整页滤空时补；[fillPage] 为 true 时按首页原始条数补满一页。
 * 连续补页上限、同一条目数量不重复触发等规则见 [AutoRefillPolicy]。
 *
 * @param key 列表代次（切 tab / 换词 / 换账号）：变化时计数归零
 * @param rawCount 未过滤条目数（变化即表示新到一页，会重新判断）
 * @param shownCount 过滤后可见条目数
 * @param canLoadMore 当前还能不能翻页（已加载、未到底、不在加载中、没失败）
 * @param fillPage 是否补满一页（开启「只看已关注画师」时）
 */
@Composable
internal fun AutoRefillWhenHidden(
    key: Any?,
    rawCount: Int,
    shownCount: Int,
    canLoadMore: Boolean,
    fillPage: Boolean = false,
    onLoadMore: () -> Unit,
) {
    val policy = remember(key) { AutoRefillPolicy() }
    LaunchedEffect(key, rawCount, shownCount, canLoadMore, fillPage) {
        if (policy.shouldLoad(rawCount, shownCount, canLoadMore, fillPage)) onLoadMore()
    }
}

/**
 * 「含 R-18 的 app-api 请求口径」（[ContentFilter.r18Wanted]）或「R-18 限制」档位变化时
 * 回调一次，首次组合不触发。
 *
 * 口径决定 URL 里的 `filter=for_ios` / `for_android`，档位（全部 / 仅安全 / 仅 R-18）决定
 * 推荐页首屏是普通推荐还是 R-18 排行；已经拉下来的列表是旧口径的产物，需要页面重拉一次。
 */
@Composable
internal fun OnR18FeedModeChange(onChange: () -> Unit) {
    val key = ContentFilter.r18Wanted() to AppSettings.r18Scope
    var last by remember { mutableStateOf(key) }
    LaunchedEffect(key) {
        if (last == key) return@LaunchedEffect
        last = key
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
