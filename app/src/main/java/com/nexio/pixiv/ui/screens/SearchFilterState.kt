package com.nexio.pixiv.ui.screens

import com.nexio.pixiv.data.SearchPeriod

/** 筛选面板内可展开的选项组；时间范围固定直接展示，不在此列。 */
internal enum class SearchFilterGroup {
    R18,
    BOOKMARKS,
    VIEWS,
    TARGET_SCOPE,
}

/** 时间范围选项，顺序与 [SearchPeriod] 的 id 一致。 */
internal val SEARCH_PERIOD_OPTIONS: List<Int> = listOf(
    SearchPeriod.ALL,
    SearchPeriod.WEEK,
    SearchPeriod.MONTH,
    SearchPeriod.YEAR,
)

/** 浏览筛选档位，保持原有选项。 */
internal val SEARCH_VIEW_LEVELS: List<Int> = listOf(0, 1000, 5000, 10000)

/** 按面板顺序返回当前搜索类型/登录态下可见的展开组。 */
internal fun visibleSearchFilterGroups(
    showR18Mode: Boolean,
    loggedIn: Boolean,
    novelMode: Boolean,
    showTargetScope: Boolean,
): List<SearchFilterGroup> = buildList {
    if (showR18Mode) add(SearchFilterGroup.R18)
    if (loggedIn && !novelMode) {
        add(SearchFilterGroup.BOOKMARKS)
        add(SearchFilterGroup.VIEWS)
    }
    if (showTargetScope) add(SearchFilterGroup.TARGET_SCOPE)
}

/** 把 rememberSaveable 保存的 key 还原为当前仍可见的组。 */
internal fun resolveExpandedFilterGroup(
    savedKey: String?,
    visibleGroups: List<SearchFilterGroup>,
): SearchFilterGroup? = visibleGroups.firstOrNull { it.name == savedKey }

/** 手风琴切换：同组再点收起，点其他组只展开该组；隐藏组不响应并清掉残留展开态。 */
internal fun toggleExpandedFilterGroup(
    current: SearchFilterGroup?,
    clicked: SearchFilterGroup,
    visibleGroups: List<SearchFilterGroup>,
): SearchFilterGroup? {
    if (clicked !in visibleGroups) return current?.takeIf { it in visibleGroups }
    return if (current == clicked) null else clicked
}
