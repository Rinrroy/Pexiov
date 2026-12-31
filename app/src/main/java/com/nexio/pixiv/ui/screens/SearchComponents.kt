package com.nexio.pixiv.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.gson.JsonParser
import com.haooz.nexioui.button.FlatTextButton
import com.haooz.nexioui.card.Card
import com.haooz.nexioui.dropdown.MorphDropdownMenu
import com.haooz.nexioui.dropdown.MorphDropdownMenuItem
import com.haooz.nexioui.dropdown.MorphDropdownShadowPadding
import com.haooz.nexioui.icon.NexioIcons
import com.haooz.nexioui.icon.basic.ArrowUpDown
import com.haooz.nexioui.icon.basic.Check
import com.haooz.nexioui.icon.basic.Search
import com.haooz.nexioui.icon.extended.ChevronForward
import com.haooz.nexioui.icon.extended.Filter
import com.haooz.nexioui.material.NexioGlassStyle
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.softglass.backdrop.GlassBackdrop
import com.haooz.softglass.shape.ContinuousCapsule
import com.nexio.pixiv.R
import com.nexio.pixiv.data.AppHttp
import com.nexio.pixiv.data.AppSettings
import com.nexio.pixiv.data.AuthManager
import com.nexio.pixiv.data.FollowedArtistsStore
import com.nexio.pixiv.data.I18n
import com.nexio.pixiv.data.I18n.t
import com.nexio.pixiv.data.MuteStore
import com.nexio.pixiv.data.R18Scope
import com.nexio.pixiv.data.SearchPeriod
import com.nexio.pixiv.data.SearchQuery
import com.nexio.pixiv.data.SearchRules
import com.nexio.pixiv.data.SearchTarget
import com.nexio.pixiv.ui.components.RetryNote
import com.nexio.pixiv.ui.components.followedOnlySummaryRes
import java.io.IOException
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.Call
import okhttp3.Callback
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.Request
import okhttp3.Response

/** 时间范围选项文案，菜单收起态也用它当摘要。 */
internal fun targetScopeLabel(target: Int): String = when (SearchTarget.fromId(target)) {
    SearchTarget.PARTIAL_TAG -> t(R.string.search_target_partial_tag)
    SearchTarget.EXACT_TAG -> t(R.string.search_target_exact_tag)
    SearchTarget.TITLE_CAPTION -> t(R.string.search_target_title_caption)
    SearchTarget.KEYWORD -> t(R.string.search_target_keyword)
}

internal fun periodLabel(period: Int): String = when (period) {
    SearchPeriod.WEEK -> t(R.string.last_week)
    SearchPeriod.MONTH -> t(R.string.last_month)
    SearchPeriod.YEAR -> t(R.string.last_year)
    else -> t(R.string.all_time)
}

/** 「R-18 限制」三档的菜单文案（[R18Scope] 的 id → 文案）。 */
internal fun r18ModeLabel(mode: Int): String = R18Scope.fromId(mode).label()

/**
 * 搜索筛选菜单：照更新页同一套 MorphDropdownMenu（按钮自己长成玻璃面板），
 * 点空白关闭；位置由调用方按顶栏右侧占位槽对齐。
 *
 * 选项都内联在父面板里，不再使用 [MorphDropdownMenuItem] 的二级子菜单：
 * NexioUI 0.2.4-pexiov6 的子菜单会向下越出父面板并被父级手势拦截。
 * 时间范围固定在面板内直接可点，其余分组以单开手风琴展开。
 */
@Composable
internal fun SearchFilterMenu(
    show: Boolean,
    backdrop: GlassBackdrop,
    fraction: Animatable<Float, *>,
    materialAlpha: Float,
    sortMode: Int,
    availableHeight: Dp,
    /** 小说分类：排序与时间范围照常生效，收藏筛选 / 浏览筛选只给插画用，不显示。 */
    novelMode: Boolean = false,
    /** 插画与小说搜索显示「检索范围」，用户搜索不显示。 */
    showTargetScope: Boolean = true,
    /** 插画与小说搜索显示「R-18 限制」三档，用户搜索不显示。 */
    showR18Mode: Boolean = true,
    onShowChange: (Boolean) -> Unit,
    onExpand: () -> Unit = {},
    onSort: (Int) -> Unit,
    onMinBookmarks: (Int) -> Unit,
    onMinViews: (Int) -> Unit,
    onPeriod: (Int) -> Unit,
    onTargetScope: (Int) -> Unit = {},
    onR18Mode: (Int) -> Unit = {},
    onFollowedOnly: (Boolean) -> Unit = {},
) {
    var expandedKey by rememberSaveable { mutableStateOf<String?>(null) }
    val visibleGroups = visibleSearchFilterGroups(
        showR18Mode = showR18Mode,
        loggedIn = AuthManager.isLoggedIn,
        novelMode = novelMode,
        showTargetScope = showTargetScope,
    )
    val expandedGroup = resolveExpandedFilterGroup(expandedKey, visibleGroups)
    val scroll = rememberScrollState()
    LaunchedEffect(show) {
        if (!show) {
            expandedKey = null
            scroll.scrollTo(0)
        }
    }
    LaunchedEffect(visibleGroups, expandedKey) {
        val resolved = resolveExpandedFilterGroup(expandedKey, visibleGroups)
        if (resolved?.name != expandedKey) expandedKey = resolved?.name
    }
    fun toggleGroup(group: SearchFilterGroup) {
        expandedKey = toggleExpandedFilterGroup(expandedGroup, group, visibleGroups)?.name
    }

    MorphDropdownMenu(
        show = show,
        backdrop = backdrop,
        fraction = fraction,
        onDismiss = { onShowChange(false) },
        onExpand = onExpand,
        triggerIcon = NexioIcons.Filter,
        triggerContentDescription = t(R.string.filters),
        materialAlpha = materialAlpha,
        baseStyle = NexioGlassStyle,
    ) {
        // MorphDropdownMenu 内部按无界高度测量，扣除上下阴影与面板内边距后再限制滚动视口。
        val limit = (availableHeight - MorphDropdownShadowPadding * 2 - 16.dp).coerceAtLeast(1.dp)
        Column(Modifier.heightIn(max = limit).verticalScroll(scroll)) {
            SearchFilterRow(
                text = "日期递减",
                selected = sortMode == 1,
                onClick = { onSort(1) },
            )
            SearchFilterRow(
                text = "日期递增",
                selected = sortMode == 2,
                onClick = { onSort(2) },
            )
            SearchFilterRow(
                text = t(R.string.popular),
                summary = t(R.string.local_ui_0079),
                selected = sortMode == 0,
                onClick = { onSort(0) },
            )
            val loggedIn = AuthManager.isLoggedIn
            val followed = AppSettings.followedOnly
            val followedControl = followedOnlyFilterControl(
                visibleGroups = visibleGroups,
                loggedIn = loggedIn,
                current = followed,
            )
            if (followedControl.visible) {
                val summaryRes = followedOnlySummaryRes(
                    enabled = followed,
                    loggedIn = loggedIn,
                    account = AuthManager.userId,
                    cacheOwner = FollowedArtistsStore.owner,
                    count = FollowedArtistsStore.ids.size,
                    syncing = FollowedArtistsStore.syncing,
                    failed = FollowedArtistsStore.failed,
                )
                SearchFilterRow(
                    text = t(R.string.followed_only_filter),
                    summary = when (summaryRes) {
                        R.string.followed_only_sync_failed_cached, R.string.followed_only_summary_count ->
                            t(summaryRes, FollowedArtistsStore.ids.size)
                        else -> t(summaryRes)
                    },
                    selected = followed,
                    onClick = { followedControl.toggleValue?.let(onFollowedOnly) },
                )
            }
            if (SearchFilterGroup.R18 in visibleGroups) {
                SearchFilterExpandableHeader(
                    title = t(R.string.r18_restriction),
                    summary = r18ModeLabel(AppSettings.r18Scope),
                    expanded = expandedGroup == SearchFilterGroup.R18,
                    onClick = { toggleGroup(SearchFilterGroup.R18) },
                )
                if (expandedGroup == SearchFilterGroup.R18) {
                    SearchFilterOptionGroup(
                        options = R18Scope.entries.map { mode ->
                            SearchFilterOption(
                                value = mode.id,
                                label = r18ModeLabel(mode.id),
                                selected = AppSettings.r18Scope == mode.id,
                            )
                        },
                        onSelect = onR18Mode,
                    )
                }
            }
            if (SearchFilterGroup.BOOKMARKS in visibleGroups) {
                SearchFilterExpandableHeader(
                    title = t(R.string.bookmark_filter),
                    summary = SearchRules.bookmarkLabel(AppSettings.minBookmarks),
                    expanded = expandedGroup == SearchFilterGroup.BOOKMARKS,
                    onClick = { toggleGroup(SearchFilterGroup.BOOKMARKS) },
                )
                if (expandedGroup == SearchFilterGroup.BOOKMARKS) {
                    SearchFilterOptionGroup(
                        options = SearchRules.BOOKMARK_LEVELS.map { value ->
                            SearchFilterOption(
                                value = value,
                                label = SearchRules.bookmarkLabel(value),
                                selected = AppSettings.minBookmarks == value,
                            )
                        },
                        onSelect = onMinBookmarks,
                    )
                }
                SearchFilterExpandableHeader(
                    title = t(R.string.views_filter),
                    summary = if (AppSettings.minViews > 0) "≥ ${AppSettings.minViews}" else t(R.string.any),
                    expanded = expandedGroup == SearchFilterGroup.VIEWS,
                    onClick = { toggleGroup(SearchFilterGroup.VIEWS) },
                )
                if (expandedGroup == SearchFilterGroup.VIEWS) {
                    SearchFilterOptionGroup(
                        options = SEARCH_VIEW_LEVELS.map { value ->
                            SearchFilterOption(
                                value = value,
                                label = if (value == 0) t(R.string.any) else "$value+",
                                selected = AppSettings.minViews == value,
                            )
                        },
                        onSelect = onMinViews,
                    )
                }
            }
            if (SearchFilterGroup.TARGET_SCOPE in visibleGroups) {
                SearchFilterExpandableHeader(
                    title = t(R.string.search_target_scope),
                    summary = targetScopeLabel(AppSettings.searchTarget),
                    expanded = expandedGroup == SearchFilterGroup.TARGET_SCOPE,
                    onClick = { toggleGroup(SearchFilterGroup.TARGET_SCOPE) },
                )
                if (expandedGroup == SearchFilterGroup.TARGET_SCOPE) {
                    SearchFilterOptionGroup(
                        options = SearchTarget.values().map { scope ->
                            SearchFilterOption(
                                value = scope.id,
                                label = targetScopeLabel(scope.id),
                                selected = AppSettings.searchTarget == scope.id,
                            )
                        },
                        onSelect = onTargetScope,
                    )
                }
            }
            SearchFilterSectionHeader(
                title = t(R.string.time_range),
                summary = periodLabel(AppSettings.searchPeriod),
            )
            SearchFilterOptionGroup(
                options = SEARCH_PERIOD_OPTIONS.map { period ->
                    SearchFilterOption(
                        value = period,
                        label = periodLabel(period),
                        selected = AppSettings.searchPeriod == period,
                    )
                },
                onSelect = onPeriod,
            )
        }
    }
}

private data class SearchFilterOption(
    val value: Int,
    val label: String,
    val selected: Boolean,
)

/** 普通可点击行让纵向滚动接管拖动，避免手指抬起时误触父菜单的滑选。 */
@Composable
private fun SearchFilterRow(
    text: String,
    onClick: () -> Unit,
    summary: String? = null,
    selected: Boolean = false,
    icon: (@Composable () -> Unit)? = null,
) {
    val colors = NexioTheme.colorScheme
    val action = if (icon == null) {
        Modifier.selectable(selected, role = Role.RadioButton, onClick = onClick)
    } else {
        Modifier.clickable(role = Role.Button, onClick = onClick)
    }
    Row(
        Modifier.fillMaxWidth().heightIn(min = 44.dp)
            .then(action)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        icon?.invoke()
        Column(Modifier.weight(1f)) {
            NexioText(
                text = text,
                color = if (selected) colors.primary else colors.onSurface,
                style = NexioTheme.textStyles.body2,
            )
            if (summary != null) {
                NexioText(text = summary, color = colors.onSurfaceVariant, style = NexioTheme.textStyles.footnote2)
            }
        }
        if (selected) {
            Icon(NexioIcons.Basic.Check, null, Modifier.size(18.dp), tint = colors.primary)
        }
    }
}

@Composable
private fun SearchFilterExpandableHeader(
    title: String,
    summary: String,
    expanded: Boolean,
    onClick: () -> Unit,
) {
    SearchFilterRow(
        text = title,
        summary = summary,
        icon = {
            Icon(
                imageVector = NexioIcons.ChevronForward,
                contentDescription = null,
                modifier = Modifier
                    .size(14.dp)
                    .rotate(if (expanded) 90f else 0f),
            )
        },
        onClick = onClick,
    )
}

@Composable
private fun SearchFilterSectionHeader(
    title: String,
    summary: String,
) {
    val colors = NexioTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        NexioText(
            text = title,
            style = NexioTheme.textStyles.body2,
            color = colors.onSurface,
            modifier = Modifier.weight(1f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        NexioText(
            text = summary,
            style = NexioTheme.textStyles.footnote2,
            color = colors.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SearchFilterOptionGroup(
    options: List<SearchFilterOption>,
    onSelect: (Int) -> Unit,
) {
    val colors = NexioTheme.colorScheme
    FlowRow(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 12.dp, end = 12.dp, top = 2.dp, bottom = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        options.forEach { option ->
            Box(
                modifier = Modifier
                    .clip(ContinuousCapsule())
                    .background(
                        if (option.selected) {
                            colors.primary.copy(alpha = 0.16f)
                        } else {
                            colors.onSurface.copy(alpha = 0.07f)
                        },
                    )
                    .selectable(
                        selected = option.selected,
                        role = Role.RadioButton,
                        onClick = { onSelect(option.value) },
                    )
                    .padding(horizontal = 14.dp, vertical = 8.dp),
            ) {
                NexioText(
                    text = option.label,
                    style = NexioTheme.textStyles.footnote1,
                    color = if (option.selected) colors.primary else colors.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/**
 * 搜索框内右部的类型胶囊：显示当前类型（插画 / 小说 / 用户），点开浮层里的 [SearchTypeMenu]。
 * 胶囊本身画在 InputField 的 trailingIcon 槽里，不自己弹层；菜单由浮层复用
 * MorphDropdownMenu 面板，并按这里上报的占位槽定位到胶囊下方。
 */
@Composable
internal fun SearchTypeCapsule(
    label: String,
    enabled: Boolean,
    onMeasure: (bottomPx: Float, rightPx: Float) -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .padding(start = 6.dp, end = 7.dp)
            .onGloballyPositioned { coordinates ->
                val pos = coordinates.positionInRoot()
                onMeasure(pos.y + coordinates.size.height, pos.x + coordinates.size.width)
            },
    ) {
        Row(
            modifier = Modifier
                .height(33.dp)
                .clip(ContinuousCapsule())
                .background(
                    if (NexioTheme.isDark) Color.White.copy(alpha = 0.1f) else Color.Black.copy(alpha = 0.06f),
                )
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    enabled = enabled,
                    onClick = onClick,
                )
                .padding(start = 12.dp, end = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            NexioText(
                text = label,
                style = NexioTheme.textStyles.footnote1,
                color = NexioTheme.colorScheme.onSurface,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
            )
            Icon(
                imageVector = NexioIcons.Basic.ArrowUpDown,
                contentDescription = null,
                tint = NexioTheme.colorScheme.onSurface,
                modifier = Modifier.size(width = 10.dp, height = 14.dp),
            )
        }
    }
}

/**
 * 搜索类型下拉（插画 / 小说 / 用户）：复用 [MorphDropdownMenu] 的玻璃形变面板与跟手滑选。
 *
 * 收起态那颗 42dp 圆钮不在这里出现（triggerIcon = null，materialAlpha 收起时为 0），
 * 可见的触发器就是搜索框内的 [SearchTypeCapsule]；浮层按胶囊占位槽定位，面板从胶囊下方展开。
 */
@Composable
internal fun SearchTypeMenu(
    show: Boolean,
    backdrop: GlassBackdrop,
    fraction: Animatable<Float, *>,
    selectedIndex: Int,
    onShowChange: (Boolean) -> Unit,
    onSelect: (Int) -> Unit,
) {
    MorphDropdownMenu(
        show = show,
        backdrop = backdrop,
        fraction = fraction,
        onDismiss = { onShowChange(false) },
        // 没有内置圆钮：收起态不画任何玻璃，展开后材质由形变进度接管
        materialAlpha = 0f,
        baseStyle = NexioGlassStyle,
    ) {
        listOf(t(R.string.illustration), t(R.string.novel), t(R.string.users)).forEachIndexed { index, label ->
            MorphDropdownMenuItem(
                text = label,
                selected = selectedIndex == index,
                onClick = { onSelect(index) },
            )
        }
    }
}

/** 搜索结果列表尾部：加载中 / 加载更多 / 到底文案，单列与多列共用。 */
@Composable
internal fun SearchResultTail(
    loadingMore: Boolean,
    endReached: Boolean,
    endText: String,
    failed: Boolean,
    manualMore: Boolean = false,
    onLoadMore: () -> Unit,
) {
    Box(
        modifier = Modifier.fillMaxWidth().padding(8.dp),
        contentAlignment = Alignment.Center,
    ) {
        when {
            failed -> RetryNote(onRetry = onLoadMore)
            endReached -> NexioText(
                text = endText,
                style = NexioTheme.textStyles.footnote2,
                fontSize = 14.sp,
                color = NexioTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.fillMaxWidth().padding(16.dp),
            )
            manualMore && !loadingMore -> FlatTextButton(text = t(R.string.load_more), onClick = onLoadMore)
        }
    }
}

internal data class SuggestedTag(val name: String, val translation: String = "")

internal object TagCompletion {
    private fun start(query: String): Int {
        var index = query.indexOfLast(Char::isWhitespace) + 1
        if (query.getOrNull(index) == '-') index += 1
        // 跳过 # / ＃ 前缀：联想词只查标签名，替换时前缀仍保留在 query.take(start) 里。
        while (query.getOrNull(index) == '#' || query.getOrNull(index) == '＃') index += 1
        return index
    }

    fun lastWord(query: String): String {
        val word = query.substring(start(query))
        if (word.length > 100 || word.all(Char::isDigit)) return ""
        return word
    }

    fun replaceLast(query: String, name: String): String = query.take(start(query)) + name

    /** 联想词都是标签：填入时自动写成 #标签，已有 # 前缀就不再重复加。 */
    fun replaceLastTag(query: String, name: String): String {
        val prefix = query.take(start(query))
        val hasHash = prefix.endsWith("#") || prefix.endsWith("＃")
        return prefix + if (hasHash) name else SearchQuery.tagToken(name)
    }

    fun parse(body: String): List<SuggestedTag> {
        val root = JsonParser.parseString(body).asJsonObject
        val tags = checkNotNull(root.get("tags")?.takeIf { it.isJsonArray }?.asJsonArray)
        return tags.mapNotNull { item ->
            if (!item.isJsonObject) return@mapNotNull null
            fun text(key: String) = item.asJsonObject.get(key)?.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isString }
                ?.asString.orEmpty().trim()
            val name = text("name").takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val translation = text("translated_name").takeUnless { it.equals(name, ignoreCase = true) }.orEmpty()
            SuggestedTag(name, translation)
        }.distinctBy { it.name.lowercase() }
    }

    fun local(word: String, names: List<String>) = names.asSequence()
        .map { it.trim() }
        .filter { it.contains(word, ignoreCase = true) }
        .distinctBy { it.lowercase() }
        .map { SuggestedTag(it) }
        .toList()
}

private suspend fun fetchTagSuggestions(word: String, language: String, owner: Long): List<SuggestedTag> {
    val token = checkNotNull(AuthManager.accessToken())
    check(AuthManager.isLoggedIn && AuthManager.userId == owner)
    val url = "https://app-api.pixiv.net/v2/search/autocomplete".toHttpUrl().newBuilder()
        .addQueryParameter("merge_plain_keyword_results", "true")
        .addQueryParameter("word", word)
        .build()
    val request = Request.Builder().url(url)
        .header("User-Agent", "PixivAndroidApp/5.0.234 (Android 14; Pixel 8)")
        .header("Accept-Language", language)
        .header("Authorization", "Bearer $token")
        .build()
    return suspendCancellableCoroutine { continuation ->
        val call = AppHttp.client.newCall(request)
        continuation.invokeOnCancellation { call.cancel() }
        call.enqueue(
            object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    // 输入变化会取消旧请求；取消后的回调不再恢复 continuation。
                    if (continuation.isActive) continuation.resumeWithException(e)
                }

                override fun onResponse(call: Call, response: Response) {
                    if (!continuation.isActive) {
                        response.close()
                        return
                    }
                    val result = runCatching {
                        response.use {
                            check(it.isSuccessful)
                            TagCompletion.parse(it.body?.string().orEmpty())
                        }
                    }
                    if (continuation.isActive) continuation.resumeWith(result)
                }
            },
        )
    }
}

@Composable
internal fun TagSuggestions(
    query: String,
    word: String,
    localTags: List<String>,
    modifier: Modifier,
    onDismiss: () -> Unit,
    onPick: (String, Boolean) -> Unit,
) {
    val loggedIn = AuthManager.isLoggedIn
    val owner = AuthManager.userId
    val language = I18n.locale.toLanguageTag()
    // 每次编辑切换状态槽。旧请求即使晚返回，也无法写入当前词的候选列表。
    key(query, loggedIn, owner, language) {
        var remote by remember { mutableStateOf<List<SuggestedTag>?>(null) }
        var ready by remember { mutableStateOf(false) }
        LaunchedEffect(Unit) {
            delay(260)
            if (loggedIn) {
                remote = try {
                    fetchTagSuggestions(word, language, owner)
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    null
                }
            }
            ensureActive()
            ready = true
        }
        val suggestions = if (ready) {
            (remote ?: TagCompletion.local(word, localTags)).filterNot { MuteStore.hiddenTag(it.name) }.take(10)
        } else {
            emptyList()
        }
        if (ready && (remote == null || suggestions.isNotEmpty())) {
            BackHandler(onBack = onDismiss)
            Box(modifier = modifier) {
                Box(
                    Modifier.matchParentSize().clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onDismiss,
                    ),
                )
                // 推荐直接铺在页面背景上，不用卡片；每条之间用细分隔线隔开
                LazyColumn(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
                    contentPadding = PaddingValues(bottom = 24.dp),
                ) {
                    if (remote == null) {
                        item(key = "offline-note") {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                NexioText(
                                    text = if (loggedIn) {
                                        muteText("在线联想暂时用不了，先找本地标签喵", "線上聯想暫時用不了，先找本機標籤喵", "Offline suggestions only", "ローカル候補のみ表示中")
                                    } else {
                                        muteText(
                                            "登录后就能用在线标签联想啦",
                                            "登入後就能用線上標籤聯想啦",
                                            "Sign in for online tag suggestions",
                                            "ログインでオンライン候補を表示",
                                        )
                                    },
                                    modifier = Modifier.weight(1f),
                                    style = NexioTheme.textStyles.footnote2,
                                    color = NexioTheme.colorScheme.onSurfaceVariant,
                                )
                                FlatTextButton(text = I18n.t(R.string.close), onClick = onDismiss)
                            }
                        }
                    }
                    itemsIndexed(suggestions, key = { _, tag -> tag.name }) { index, tag ->
                        Row(
                            modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            // 左侧：搜索按钮（点按直接搜索这个标签）
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable { onPick(tag.name, true) }
                                    .padding(start = 0.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Icon(
                                    imageVector = NexioIcons.Basic.Search,
                                    contentDescription = null,
                                    tint = NexioTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp),
                                )
                                Column(Modifier.weight(1f)) {
                                    NexioText(text = tag.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    if (tag.translation.isNotBlank()) {
                                        NexioText(
                                            text = tag.translation,
                                            style = NexioTheme.textStyles.footnote2,
                                            color = NexioTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }
                            // 右侧：往左上角指的箭头，填入搜索框（不直接搜索）
                            Box(
                                modifier = Modifier
                                    .size(32.dp)
                                    .clickable(
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = null,
                                    ) { onPick(tag.name, false) },
                                contentAlignment = Alignment.Center,
                            ) {
                                val arrowColor = NexioTheme.colorScheme.onSurfaceVariant
                                Canvas(modifier = Modifier.size(width = 16.dp, height = 16.dp)) {
                                    val stroke = 1.5.dp.toPx()
                                    val tip = Offset(size.width * 0.18f, size.height * 0.18f)
                                    val tail = Offset(size.width * 0.72f, size.height * 0.72f)
                                    drawLine(arrowColor, tip, tail, stroke, StrokeCap.Round)
                                    drawLine(
                                        arrowColor,
                                        tip,
                                        Offset(tip.x, tip.y + size.height * 0.42f),
                                        stroke,
                                        StrokeCap.Round,
                                    )
                                    drawLine(
                                        arrowColor,
                                        tip,
                                        Offset(tip.x + size.width * 0.42f, tip.y),
                                        stroke,
                                        StrokeCap.Round,
                                    )
                                }
                            }
                        }
                        if (index != suggestions.lastIndex) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(1.dp)
                                    .background(NexioTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.16f)),
                            )
                        }
                    }
                }
            }
        }
    }
}

/** 借号降级提示：普通文字行（不是玻璃控件，放在采样内容层里安全）。 */
@Composable
internal fun BorrowFallbackNotice(text: String) {
    NexioText(
        text = text,
        style = NexioTheme.textStyles.footnote2,
        color = NexioTheme.colorScheme.onSurfaceVariant,
    )
}

/** 热门排序的借号上限提示：每台设备 5 小时 5 次，用完自动退回热门预览。 */
@Composable
internal fun BorrowLimitNote() {
    NexioText(
        text = com.nexio.pixiv.data.I18n.t(R.string.popular_search_borrows_5_times),
        style = NexioTheme.textStyles.footnote2,
        color = NexioTheme.colorScheme.onSurfaceVariant,
    )
}
