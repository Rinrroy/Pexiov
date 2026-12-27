package com.nexio.pixiv.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.google.gson.JsonParser
import com.haooz.nexioui.button.FlatTextButton
import com.haooz.nexioui.card.Card
import com.haooz.nexioui.dropdown.DropdownDefaults
import com.haooz.nexioui.dropdown.DropdownEntry
import com.haooz.nexioui.dropdown.DropdownItem
import com.haooz.nexioui.dropdown.OverlayDropdownPopup
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.softglass.backdrop.GlassBackdrop
import com.nexio.pixiv.data.AppHttp
import com.nexio.pixiv.data.AppSettings
import com.nexio.pixiv.data.AuthManager
import com.nexio.pixiv.data.I18n
import com.nexio.pixiv.data.I18n.t
import com.nexio.pixiv.data.MuteStore
import com.nexio.pixiv.data.SearchPeriod
import com.nexio.pixiv.data.SearchQuery
import com.nexio.pixiv.ui.components.LoadingMoreNote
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
internal fun periodLabel(period: Int): String = when (period) {
    SearchPeriod.WEEK -> t("最近一周")
    SearchPeriod.MONTH -> t("最近一月")
    SearchPeriod.YEAR -> t("最近一年")
    else -> t("全部时间")
}

/**
 * 搜索筛选菜单：顶栏图标点开走 OverlayDropdownPopup 的窗口层弹层。
 *
 * 不用 MorphDropdownMenu —— 它是「按钮自己长成面板」，绘制能溢出 42dp 壳、点击却只落在壳里；
 * OverlayDropdownPopup 自带锚点定位、点空白关闭、限高滚动和二级子菜单。
 */
@Composable
internal fun SearchFilterMenu(
    show: Boolean,
    backdrop: GlassBackdrop,
    sortMode: Int,
    /** 小说分类：排序与时间范围照常生效，收藏筛选 / 浏览筛选只给插画用，不显示。 */
    novelMode: Boolean = false,
    onShowChange: (Boolean) -> Unit,
    onSort: (Int) -> Unit,
    onMinBookmarks: (Int) -> Unit,
    onMinViews: (Int) -> Unit,
    onPeriod: (Int) -> Unit,
    onRefresh: () -> Unit,
) {
    val density = LocalDensity.current
    val triggerPx = with(density) { 42.dp.roundToPx() }
    val entry = DropdownEntry(
        items = buildList {
            add(DropdownItem(text = "日期递减", selected = sortMode == 1, onClick = { onSort(1) }))
            add(DropdownItem(text = "日期递增", selected = sortMode == 2, onClick = { onSort(2) }))
            add(
                DropdownItem(
                    text = t("热门排序"),
                    summary = t("每台设备 5 小时 5 次"),
                    selected = sortMode == 0,
                    onClick = { onSort(0) },
                ),
            )
            if (AuthManager.isLoggedIn && !novelMode) {
                add(
                    DropdownItem(
                        text = t("收藏筛选"),
                        summary = com.nexio.pixiv.data.SearchRules.bookmarkLabel(AppSettings.minBookmarks),
                        children = com.nexio.pixiv.data.SearchRules.BOOKMARK_LEVELS.map { value ->
                            DropdownItem(
                                text = com.nexio.pixiv.data.SearchRules.bookmarkLabel(value),
                                selected = AppSettings.minBookmarks == value,
                                onClick = { onMinBookmarks(value) },
                            )
                        },
                    ),
                )
                add(
                    DropdownItem(
                        text = t("浏览筛选"),
                        summary = if (AppSettings.minViews > 0) "≥ ${AppSettings.minViews}" else t("不限"),
                        children = listOf(0, 1000, 5000, 10000).map { value ->
                            DropdownItem(
                                text = if (value == 0) t("不限") else "$value+",
                                selected = AppSettings.minViews == value,
                                onClick = { onMinViews(value) },
                            )
                        },
                    ),
                )
            }
            add(
                DropdownItem(
                    text = t("时间范围"),
                    summary = periodLabel(AppSettings.searchPeriod),
                    children = listOf(t("全部时间"), t("最近一周"), t("最近一月"), t("最近一年"))
                        .mapIndexed { index, label ->
                            DropdownItem(
                                text = label,
                                selected = AppSettings.searchPeriod == index,
                                onClick = { onPeriod(index) },
                            )
                        },
                ),
            )
            add(DropdownItem(text = t("刷新当前结果"), onClick = onRefresh))
        },
    )
    OverlayDropdownPopup(
        entry = entry,
        show = show,
        onDismiss = { onShowChange(false) },
        onDismissFinished = {},
        maxHeight = 460.dp,
        dropdownColors = DropdownDefaults.dropdownColors(),
        renderInRootScaffold = false,
        liquidGlassBackdrop = backdrop,
        collapseSize = IntSize(triggerPx, triggerPx),
    )
}

/** 搜索结果列表尾部：加载中 / 加载更多 / 到底文案，单列与多列共用。 */
@Composable
internal fun SearchResultTail(
    loadingMore: Boolean,
    endReached: Boolean,
    endText: String,
    failed: Boolean,
    onLoadMore: () -> Unit,
) {
    Box(
        modifier = Modifier.fillMaxWidth().padding(8.dp),
        contentAlignment = Alignment.Center,
    ) {
        when {
            loadingMore -> LoadingMoreNote()
            failed -> FlatTextButton(text = t("加载失败，点此重试"), onClick = onLoadMore)
            !endReached -> NexioText(
                text = t("继续上滑加载更多"),
                style = NexioTheme.textStyles.footnote2,
                color = NexioTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.fillMaxWidth().padding(16.dp),
            )
            else -> NexioText(
                text = endText,
                style = NexioTheme.textStyles.footnote2,
                color = NexioTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.fillMaxWidth().padding(16.dp),
            )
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
                    continuation.resumeWithException(e)
                }

                override fun onResponse(call: Call, response: Response) {
                    val result = runCatching {
                        response.use {
                            check(it.isSuccessful)
                            TagCompletion.parse(it.body?.string().orEmpty())
                        }
                    }
                    continuation.resumeWith(result)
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
                Card(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp), insideMargin = PaddingValues(0.dp)) {
                    LazyColumn(modifier = Modifier.fillMaxWidth().heightIn(max = 320.dp)) {
                        if (remote == null) {
                            item {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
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
                                    FlatTextButton(text = I18n.t("关闭"), onClick = onDismiss)
                                }
                            }
                        }
                        items(suggestions, key = { it.name }) { tag ->
                            Row(
                                modifier = Modifier.fillMaxWidth().clickable { onPick(tag.name, true) }
                                    .heightIn(min = 52.dp).padding(horizontal = 12.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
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
                                FlatTextButton(
                                    text = muteText("填入", "填入", "Insert", "入力"),
                                    onClick = { onPick(tag.name, false) },
                                )
                            }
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
        text = com.nexio.pixiv.data.I18n.t("热门搜索每台设备 5 小时可借 5 次，用完先显示热门预览（前 30 条）喵"),
        style = NexioTheme.textStyles.footnote2,
        color = NexioTheme.colorScheme.onSurfaceVariant,
    )
}
