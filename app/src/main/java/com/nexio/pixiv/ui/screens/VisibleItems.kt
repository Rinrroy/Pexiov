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
import com.nexio.pixiv.data.followedIdsFor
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

/** 当前生效的已关注画师 ID 集合；未开启开关、未登录或尚未同步当前账号时为 null（不过滤）。 */
@Composable
internal fun rememberFollowedIds(): Set<Long>? = followedIdsFor(
    enabled = AppSettings.followedOnly,
    loggedIn = AuthManager.isLoggedIn,
    accountId = AuthManager.userId,
    cacheOwner = FollowedArtistsStore.owner,
    cacheIds = FollowedArtistsStore.ids,
)

@Composable
internal fun rememberVisibleWorks(works: List<Illust>, kind: Int? = null, followed: Boolean = false): List<Illust> {
    val followedIds = rememberFollowedIds().takeIf { followed }
    val cache = remember(
        kind,
        MuteStore.version,
        AppSettings.r18Enabled,
        AppSettings.r18gEnabled,
        AppSettings.r18Scope,
        AppSettings.showAi,
        followedIds,
    ) {
        FilterSnapshot<Illust>()
    }
    return cache.filterPage(works) { page ->
        val visible = ContentFilter.visible(page)
        val byKind = if (kind == null) visible else visible.filter { WorkKind.accepts(kind, it) }
        if (followedIds == null) byKind else byKind.filter { it.userId in followedIds }
    }
}

/** 推荐、动态、作者页的小说也走完整内容过滤（分级 \/ AI \/ 屏蔽）；作者页按主页 ID 判屏蔽。 */
@Composable
internal fun rememberVisibleNovels(novels: List<Novel>, authorId: Long? = null, followed: Boolean = false): List<Novel> {
    val followedIds = rememberFollowedIds().takeIf { followed }
    val cache = remember(
        MuteStore.version,
        authorId,
        AppSettings.r18Enabled,
        AppSettings.r18gEnabled,
        AppSettings.r18Scope,
        AppSettings.showAi,
        followedIds,
    ) {
        FilterSnapshot<Novel>()
    }
    return cache.filterPage(novels) { page ->
        val visible = if (authorId == null) ContentFilter.visibleNovels(page) else ContentFilter.visibleNovels(page, authorId)
        if (followedIds == null) visible else visible.filter { it.userId in followedIds }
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
internal fun rememberVisibleEntries(entries: List<FeedEntry>, kind: Int, followed: Boolean = false): List<FeedEntry> {
    val followedIds = rememberFollowedIds().takeIf { followed }
    val cache = remember(
        kind,
        MuteStore.version,
        AppSettings.r18Enabled,
        AppSettings.r18gEnabled,
        AppSettings.r18Scope,
        AppSettings.showAi,
        followedIds,
    ) {
        FilterSnapshot<FeedEntry>()
    }
    return cache.filterPage(entries) { page ->
        val visible = ContentFilter.visibleEntries(page).filter { WorkKind.accepts(kind, it.work) }
        if (followedIds == null) visible else visible.filter { it.work.userId in followedIds }
    }
}
