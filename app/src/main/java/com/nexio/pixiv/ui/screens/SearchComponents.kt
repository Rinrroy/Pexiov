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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.offset
import androidx.compose.ui.unit.sp
import com.google.gson.JsonParser
import com.haooz.nexioui.button.FlatTextButton
import com.haooz.nexioui.card.Card
import com.haooz.nexioui.dropdown.LocalDropdownPanelDragSelect
import com.haooz.nexioui.dropdown.MorphDropdownMenu
import com.haooz.nexioui.dropdown.MorphDropdownMenuItem
import com.haooz.nexioui.dropdown.MorphDropdownShadowPadding
import com.haooz.nexioui.icon.NexioIcons
import com.haooz.nexioui.icon.basic.ArrowUpDown
import com.haooz.nexioui.icon.basic.Search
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
import com.nexio.pixiv.data.I18n
import com.nexio.pixiv.data.I18n.t
import com.nexio.pixiv.data.MuteStore
import com.nexio.pixiv.data.R18Scope
import com.nexio.pixiv.data.SearchPeriod
import com.nexio.pixiv.data.SearchQuery
import com.nexio.pixiv.data.SearchRules
import com.nexio.pixiv.data.SearchTarget
import com.nexio.pixiv.ui.components.RetryNote
import com.nexio.pixiv.ui.components.followedOnlySummary
import java.io.IOException
import kotlin.coroutines.resumeWithException
import kotlin.math.roundToInt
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
 * 原生二级菜单固定从所点行往下展开。空间不足时让整层上移，
 * 同时扩展滑选手势的布局范围，避免最后几项看得见却点不到。
 */
private class SearchMenuViewport {
    private var host: LayoutCoordinates? = null
    private var overflow by mutableIntStateOf(0)

    val modifier = Modifier.layout { measurable, constraints ->
        val shift = overflow
        val menu = measurable.measure(constraints.offset(vertical = shift))
        layout(menu.width, (menu.height - shift).coerceAtLeast(constraints.minHeight)) {
            menu.place(0, -shift)
        }
    }.onGloballyPositioned { host = it }

    @Composable
    fun Options(availableHeight: Dp, content: @Composable () -> Unit) {
        DisposableEffect(Unit) { onDispose { overflow = 0 } }
        val height = availableHeight - MorphDropdownShadowPadding * 2
        val bottom = with(LocalDensity.current) { (height - 8.dp).roundToPx() }
        // 为二级菜单标题、分隔线和上下内边距预留空间，长列表单独滚动。
        Column(
            Modifier
                .heightIn(max = (height - 96.dp).coerceAtLeast(1.dp))
                .onGloballyPositioned { options ->
                    val menu = host?.takeIf { it.isAttached } ?: return@onGloballyPositioned
                    val top = menu.localPositionOf(options, Offset.Zero).y.roundToInt()
                    overflow = (top + options.size.height - bottom).coerceAtLeast(0)
                }
                .verticalScroll(rememberScrollState()),
        ) {
            // 使用原生菜单项自身的点击处理，避免子项越过一级面板后被父级滑选拦截。
            CompositionLocalProvider(LocalDropdownPanelDragSelect provides null) { content() }
        }
    }
}

/**
 * 搜索筛选菜单：照更新页同一套 MorphDropdownMenu（按钮自己长成玻璃面板），
 * 支持二级子菜单、点空白关闭；位置由调用方按顶栏右侧占位槽对齐。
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
    val loggedIn = AuthManager.isLoggedIn
    val visibleGroups = visibleSearchFilterGroups(showR18Mode, loggedIn, novelMode, showTargetScope)
    val viewport = remember { SearchMenuViewport() }
    val scroll = rememberScrollState()
    LaunchedEffect(show) {
        if (!show) scroll.scrollTo(0)
    }
    MorphDropdownMenu(
        show = show,
        modifier = viewport.modifier,
        backdrop = backdrop,
        fraction = fraction,
        onDismiss = { onShowChange(false) },
        onExpand = onExpand,
        triggerIcon = NexioIcons.Filter,
        triggerContentDescription = t(R.string.filters),
        materialAlpha = materialAlpha,
        baseStyle = NexioGlassStyle,
    ) {
        val limit = (availableHeight - MorphDropdownShadowPadding * 2 - 16.dp).coerceAtLeast(1.dp)
        Column(Modifier.heightIn(max = limit).verticalScroll(scroll)) {
            MorphDropdownMenuItem(
                text = "日期递减",
                selected = sortMode == 1,
                onClick = { onSort(1) },
            )
            MorphDropdownMenuItem(
                text = "日期递增",
                selected = sortMode == 2,
                onClick = { onSort(2) },
            )
            MorphDropdownMenuItem(
                text = t(R.string.popular),
                summary = t(R.string.local_ui_0079),
                selected = sortMode == 0,
                onClick = { onSort(0) },
            )
            val followed = AppSettings.followedOnly
            val control = followedOnlyFilterControl(visibleGroups, loggedIn, followed)
            if (control.visible) {
                MorphDropdownMenuItem(
                    text = t(R.string.followed_only_filter),
                    summary = followedOnlySummary(),
                    selected = followed,
                    onClick = { control.toggleValue?.let(onFollowedOnly) },
                )
            }
            if (SearchFilterGroup.R18 in visibleGroups) {
                MorphDropdownMenuItem(
                    text = t(R.string.r18_restriction),
                    summary = r18ModeLabel(AppSettings.r18Scope),
                    children = {
                        viewport.Options(availableHeight) {
                            R18Scope.entries.forEach { mode ->
                                MorphDropdownMenuItem(
                                    text = r18ModeLabel(mode.id),
                                    selected = AppSettings.r18Scope == mode.id,
                                    onClick = { onR18Mode(mode.id) },
                                )
                            }
                        }
                    },
                )
            }
            if (SearchFilterGroup.BOOKMARKS in visibleGroups) {
                MorphDropdownMenuItem(
                    text = t(R.string.bookmark_filter),
                    summary = SearchRules.bookmarkLabel(AppSettings.minBookmarks),
                    children = {
                        viewport.Options(availableHeight) {
                            SearchRules.BOOKMARK_LEVELS.forEach { value ->
                                MorphDropdownMenuItem(
                                    text = SearchRules.bookmarkLabel(value),
                                    selected = AppSettings.minBookmarks == value,
                                    onClick = { onMinBookmarks(value) },
                                )
                            }
                        }
                    },
                )
            }
            if (SearchFilterGroup.VIEWS in visibleGroups) {
                MorphDropdownMenuItem(
                    text = t(R.string.views_filter),
                    summary = if (AppSettings.minViews > 0) "≥ ${AppSettings.minViews}" else t(R.string.any),
                    children = {
                        viewport.Options(availableHeight) {
                            SEARCH_VIEW_LEVELS.forEach { value ->
                                MorphDropdownMenuItem(
                                    text = if (value == 0) t(R.string.any) else "$value+",
                                    selected = AppSettings.minViews == value,
                                    onClick = { onMinViews(value) },
                                )
                            }
                        }
                    },
                )
            }
            if (SearchFilterGroup.TARGET_SCOPE in visibleGroups) {
                MorphDropdownMenuItem(
                    text = t(R.string.search_target_scope),
                    summary = targetScopeLabel(AppSettings.searchTarget),
                    children = {
                        viewport.Options(availableHeight) {
                            SearchTarget.values().forEach { scope ->
                                MorphDropdownMenuItem(
                                    text = targetScopeLabel(scope.id),
                                    selected = AppSettings.searchTarget == scope.id,
                                    onClick = { onTargetScope(scope.id) },
                                )
                            }
                        }
                    },
                )
            }
            MorphDropdownMenuItem(
                text = t(R.string.time_range),
                summary = periodLabel(AppSettings.searchPeriod),
                children = {
                    viewport.Options(availableHeight) {
                        SEARCH_PERIOD_OPTIONS.forEach { period ->
                            MorphDropdownMenuItem(
                                text = periodLabel(period),
                                selected = AppSettings.searchPeriod == period,
                                onClick = { onPeriod(period) },
                            )
                        }
                    }
                },
            )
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

    fun local(word: String, names: List<String>, limit: Int = Int.MAX_VALUE): List<SuggestedTag> {
        if (limit <= 0) return emptyList()
        val result = ArrayList<SuggestedTag>()
        val seen = HashSet<String>()
        for (raw in names) {
            val name = raw.trim()
            if (!name.contains(word, ignoreCase = true)) continue
            if (!seen.add(name.lowercase())) continue
            result.add(SuggestedTag(name))
            if (result.size >= limit) break
        }
        return result
    }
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
            (remote ?: TagCompletion.local(word, localTags)).asSequence()
                .filterNot { MuteStore.hiddenTag(it.name) }
                .take(10)
                .toList()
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
