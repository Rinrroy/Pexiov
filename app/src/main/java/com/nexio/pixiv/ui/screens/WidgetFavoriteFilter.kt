package com.nexio.pixiv.ui.screens

import com.nexio.pixiv.data.BookmarkVisibility
import com.nexio.pixiv.data.Illust
import com.nexio.pixiv.data.WorkKind
import java.util.Locale

/** 小组件主图选择面板支持的作品类型：小说不是图片作品，不参与选择。 */
internal enum class WidgetFavoriteKind(val workKind: Int?) {
    ALL(null),
    ILLUSTRATION(WorkKind.ILLUSTRATION),
    MANGA(WorkKind.MANGA),
}

/** 小组件主图选择面板的三个来源页签：本地星标、账号公开收藏、账号私密收藏。 */
internal enum class WidgetFavoriteSource {
    LOCAL,
    PUBLIC,
    PRIVATE,
}

/** 恢复页面状态时越界下标回退到默认项，避免异常状态导致崩溃。 */
internal fun widgetFavoriteKind(index: Int): WidgetFavoriteKind =
    WidgetFavoriteKind.entries.getOrElse(index) { WidgetFavoriteKind.ALL }

internal fun widgetFavoriteSource(index: Int): WidgetFavoriteSource = when (index) {
    1 -> WidgetFavoriteSource.PUBLIC
    2 -> WidgetFavoriteSource.PRIVATE
    else -> WidgetFavoriteSource.LOCAL
}

/** 来源页签对应的账号收藏可见性；本地星标返回 null。 */
internal fun WidgetFavoriteSource.bookmarkVisibility(): BookmarkVisibility? = when (this) {
    WidgetFavoriteSource.LOCAL -> null
    WidgetFavoriteSource.PUBLIC -> BookmarkVisibility.PUBLIC
    WidgetFavoriteSource.PRIVATE -> BookmarkVisibility.PRIVATE
}

private val WidgetFavoriteWhitespace = Regex("\\s+")

/** 搜索词按空白拆成多个关键词，全部命中才保留；大小写不敏感。 */
internal fun widgetFavoriteQueryTokens(query: String): List<String> =
    query.trim().lowercase(Locale.ROOT).split(WidgetFavoriteWhitespace).filter { it.isNotEmpty() }

private fun searchableText(work: Illust): String {
    val builder = StringBuilder()
    fun add(value: String) {
        if (value.isNotEmpty()) builder.append(value.lowercase(Locale.ROOT)).append('\n')
    }
    add(work.title)
    add(work.titleTranslation)
    add(work.userName)
    add(work.seriesTitle)
    work.tags.forEach(::add)
    work.tagTranslations.forEach { (original, translated) ->
        add(original)
        add(translated)
    }
    return builder.toString()
}

private fun matchesTokens(work: Illust, tokens: List<String>): Boolean {
    val text = searchableText(work)
    val pid = work.id.toString()
    return tokens.all { token -> token == pid || text.contains(token) }
}

/** 标题、译名、画师、标签/译名、系列名或精确 PID 命中任一关键词即可（多关键词取交集）。 */
internal fun matchesWidgetFavoriteQuery(work: Illust, query: String): Boolean {
    val tokens = widgetFavoriteQueryTokens(query)
    return tokens.isEmpty() || matchesTokens(work, tokens)
}

/** 先按作品类型限制（插画含动图/漫画），再按搜索词筛选；不改变传入列表顺序。 */
internal fun filterWidgetFavoriteWorks(
    works: List<Illust>,
    query: String,
    kind: WidgetFavoriteKind,
): List<Illust> {
    val tokens = widgetFavoriteQueryTokens(query)
    return works.filter { work ->
        val kindAllowed = kind.workKind?.let { WorkKind.accepts(it, work) } ?: true
        kindAllowed && (tokens.isEmpty() || matchesTokens(work, tokens))
    }
}

internal enum class WidgetFavoriteListState {
    CONTENT,
    LOADING,
    FAILED,
    LOGIN_REQUIRED,
    EMPTY_SOURCE,
    EMPTY_FILTERED,
}

/**
 * 收藏选择列表的展示状态。
 * - 账号页签未登录先提示登录；首屏未返回时显示加载，首屏失败显示失败；
 * - 已加载但可见内容为空时，区分「来源本来没有收藏」与「搜索/类型筛选后没有匹配」；
 * - 已有可见内容时仍展示列表，续页失败由列表尾部单独重试，不清空已选列表。
 */
internal fun widgetFavoriteListState(
    source: WidgetFavoriteSource,
    loggedIn: Boolean,
    pageLoaded: Boolean,
    failed: Boolean,
    rawCount: Int,
    visibleCount: Int,
): WidgetFavoriteListState {
    if (source != WidgetFavoriteSource.LOCAL && !loggedIn) return WidgetFavoriteListState.LOGIN_REQUIRED
    if (source != WidgetFavoriteSource.LOCAL && !pageLoaded) {
        return if (failed) WidgetFavoriteListState.FAILED else WidgetFavoriteListState.LOADING
    }
    if (visibleCount > 0) return WidgetFavoriteListState.CONTENT
    if (failed) return WidgetFavoriteListState.FAILED
    return if (rawCount > 0) WidgetFavoriteListState.EMPTY_FILTERED else WidgetFavoriteListState.EMPTY_SOURCE
}

/** 账号收藏中已有可见内容、还有下一页且当前空闲未失败时，才允许滚动跟随自动续页。 */
internal fun canAutoLoadMoreWidgetFavorites(
    hasVisibleContent: Boolean,
    hasNext: Boolean,
    loading: Boolean,
    failed: Boolean,
): Boolean = hasVisibleContent && hasNext && !loading && !failed
