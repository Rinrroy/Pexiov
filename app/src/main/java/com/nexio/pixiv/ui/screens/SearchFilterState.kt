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

/**
 * 搜索面板「只看已关注」开关的展示与触发决策。
 *
 * 开关与 R-18 组一起内联在父面板中，但不属于 [SearchFilterGroup] 手风琴：
 * 展开/收起其他组不会影响它的可见性或点击结果。
 */
internal data class FollowedOnlyFilterControl(
    val visible: Boolean,
    /** 点击后应写回的新值；隐藏或未登录时为 null，不触发回调。 */
    val toggleValue: Boolean?,
)

/** 仅在 [SearchFilterGroup.R18] 可见（插画/小说搜索）时展示；未登录时可见但点击不触发。 */
internal fun followedOnlyFilterControl(
    visibleGroups: List<SearchFilterGroup>,
    loggedIn: Boolean,
    current: Boolean,
): FollowedOnlyFilterControl {
    val visible = SearchFilterGroup.R18 in visibleGroups
    return FollowedOnlyFilterControl(
        visible = visible,
        toggleValue = if (visible && loggedIn) !current else null,
    )
}
