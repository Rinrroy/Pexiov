package com.nexio.pixiv.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import ceui.pixiv.nana7mi.session.AcquireResult
import ceui.pixiv.nana7mi.session.BorrowTelemetryFlow
import ceui.pixiv.nana7mi.session.BorrowedSession
import ceui.pixiv.nana7mi.session.FallbackReason
import ceui.pixiv.nana7mi.session.PaginationEndReason
import ceui.pixiv.nana7mi.session.PixShaftAccountPayload
import ceui.pixiv.nana7mi.session.SearchCacheKind
import com.google.gson.JsonParser
import com.haooz.nexioui.button.FlatTextButton
import com.haooz.nexioui.card.Card
import com.haooz.nexioui.dropdown.DropdownDefaults
import com.haooz.nexioui.dropdown.DropdownEntry
import com.haooz.nexioui.dropdown.DropdownItem
import com.haooz.nexioui.dropdown.OverlayDropdownPopup
import com.haooz.nexioui.icon.NexioIcons
import com.haooz.nexioui.icon.basic.Close
import com.haooz.nexioui.icon.extended.ChevronBackward
import com.haooz.nexioui.icon.extended.Filter
import com.haooz.nexioui.iconbutton.IconButton
import com.haooz.nexioui.overlaydialog.NexioPopupHost
import com.haooz.nexioui.progressiveblurtopbar.ProgressiveBlurTopBar
import com.haooz.nexioui.scaffold.Scaffold
import com.haooz.nexioui.scrolledge.scrollEdge
import com.haooz.nexioui.searchbar.InputField
import com.haooz.nexioui.searchbar.SearchBar
import com.haooz.nexioui.segmentedcontrol.SegmentedControl
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.nexioui.topbarmaterial.TopBarMaterialThreshold
import com.haooz.nexioui.topbarmaterial.rememberTopBarMaterialState
import com.haooz.softglass.backdrop.GlassBackdrop
import com.haooz.softglass.melt.GlassMeltConfig
import com.haooz.softglass.melt.GlassMeltGroup
import com.nexio.pixiv.data.Analytics
import com.nexio.pixiv.data.AppHttp
import com.nexio.pixiv.data.AppSettings
import com.nexio.pixiv.data.AuthManager
import com.nexio.pixiv.data.ContentFilter
import com.nexio.pixiv.data.ErrorText
import com.nexio.pixiv.data.FeatureLog
import com.nexio.pixiv.data.I18n
import com.nexio.pixiv.data.Illust
import com.nexio.pixiv.data.MuteStore
import com.nexio.pixiv.data.Novel
import com.nexio.pixiv.data.PixShaftApi
import com.nexio.pixiv.data.PixShaftArtist
import com.nexio.pixiv.data.PixivRepository
import com.nexio.pixiv.data.PixivUrls
import com.nexio.pixiv.data.PixivUser
import com.nexio.pixiv.data.PremiumBorrowManager
import com.nexio.pixiv.data.RecommendedTag
import com.nexio.pixiv.data.SearchHistory
import com.nexio.pixiv.data.SearchPeriod
import com.nexio.pixiv.data.SearchQuery
import com.nexio.pixiv.data.UserPreviewThumb
import com.nexio.pixiv.ui.components.DetailPageBackdrop
import com.nexio.pixiv.ui.components.IllustCard
import com.nexio.pixiv.ui.components.IllustEditBottomBar
import com.nexio.pixiv.ui.components.IllustEditHeader
import com.nexio.pixiv.ui.components.IllustTile
import com.nexio.pixiv.ui.components.LoadingMoreNote
import com.nexio.pixiv.ui.components.LoadingNote
import com.nexio.pixiv.ui.components.NovelCard
import com.nexio.pixiv.ui.components.StateCard
import com.nexio.pixiv.ui.components.TagInfoCard
import com.nexio.pixiv.ui.components.TagTile
import com.nexio.pixiv.ui.components.UserPreviewCard
import com.nexio.pixiv.ui.components.bottomBarContentPadding
import com.nexio.pixiv.ui.components.landscapeColumns
import com.nexio.pixiv.ui.components.rememberIllustEditActionSet
import com.nexio.pixiv.ui.components.rememberIllustMultiSelectState
import com.nexio.pixiv.ui.components.rememberIsPhoneLandscape
import java.io.IOException
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.Call
import okhttp3.Callback
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.Request
import okhttp3.Response

private val FallbackTags = listOf(
    "初音ミク",
    "オリジナル",
    "ブルーアーカイブ",
    "原神",
    "Fate/GrandOrder",
    "女の子",
    "背景",
    "立ち絵",
)

/** 未登录时小说标签墙的固定热门标签。 */
private val FallbackNovelTags = listOf(
    "オリジナル小説",
    "短編",
    "恋愛",
    "異世界",
    "ファンタジー",
    "日常",
    "猫",
    "百合",
)

/**
 * 搜索页状态放在外面：详情页会把二级页盖住，回来时页面会重建，
 * 用 remember 存的话搜索词和结果都会丢。
 */
internal object SearchSession {
    var query by mutableStateOf("")

    /** 从其它页面带过来的待搜索词（如排行页点了热门标签），进页面后自动执行。 */
    var pendingQuery by mutableStateOf<String?>(null)
    var lastQuery by mutableStateOf("")
    var searched by mutableStateOf(false)
    var results by mutableStateOf<List<Illust>>(emptyList())
    var users by mutableStateOf<List<PixivUser>>(emptyList())
    /** 「画师」分类里按题材找的 PixShaft 代表画师。 */
    var topicArtists by mutableStateOf<List<PixShaftArtist>>(emptyList())
    /** 小说搜索结果（searchType == 2）。 */
    var novels by mutableStateOf<List<Novel>>(emptyList())
    var page by mutableIntStateOf(1)
    /** 会员热度分页游标（响应 next_url），为空时按页码翻。 */
    var nextUrl by mutableStateOf<String?>(null)
    var endReached by mutableStateOf(false)
    var error by mutableStateOf<String?>(null)
    /** 0 作品 / 1 画师。 */
    var searchType by mutableIntStateOf(0)

    /** 当前这次热度搜索绑定的借号会话；每次新搜索重建，翻页复用，取消 / 重置时清空。 */
    var borrowSession: BorrowedSession<PixShaftAccountPayload>? = null

    /** 当前这次热度搜索绑定的借号遥测流；与 borrowSession 同生命周期。 */
    var borrowTelemetry: BorrowTelemetryFlow? = null

    /** 本次热度搜索是否通过借号会话（实时借号或共享缓存）成功拉取。 */
    var usedBorrow by mutableStateOf(false)

    /** 借号翻页途中是否因会话失效 / 续期失败而提前收尾。 */
    var borrowPaginationEnded by mutableStateOf(false)

    /** 借号没成功（额度用完 / 没抢到号等）降级回热门预览时的轻提示。 */
    var borrowFallbackNotice by mutableStateOf<String?>(null)

    fun resetResults() {
        searched = false
        lastQuery = ""
        results = emptyList()
        users = emptyList()
        topicArtists = emptyList()
        novels = emptyList()
        error = null
        page = 1
        nextUrl = null
        endReached = false
        borrowSession = null
        borrowTelemetry = null
        usedBorrow = false
        borrowPaginationEnded = false
        borrowFallbackNotice = null
    }
}

/** 借号降级原因 → 一句轻提示（普通文字，不打扰搜索）。 */
private fun borrowFallbackText(reason: FallbackReason): String = when {
    reason is FallbackReason.AcquireFailed && reason.result is AcquireResult.RateLimited -> {
        val info = (reason.result as AcquireResult.RateLimited).info
        val seconds = info.retryAfterSeconds
        val minutes = if (seconds != null && seconds > 0L) ((seconds + 59L) / 60L).coerceAtLeast(1L) else 0L
        val retrySuffix = if (minutes > 0L) "，约 $minutes 分钟后再试喵" else "喵"
        when (info.scope) {
            "device_5h" ->
                "这台设备 5 小时内的借号次数用完了，先显示热门预览（前 30 条）$retrySuffix"
            "uid_5h" ->
                "当前账号 5 小时内的借号次数用完了，先显示热门预览（前 30 条）$retrySuffix"
            "device_weekly", "uid_weekly" ->
                "本周热度搜索借号额度已用完，先显示热门预览（前 30 条）$retrySuffix"
            "app_daily" ->
                "今天应用的热度借号总额度已用完，先显示热门预览（前 30 条）$retrySuffix"
            else ->
                "热度搜索额度已用完，先显示热门预览（前 30 条）$retrySuffix"
        }
    }
    reason is FallbackReason.AcquireFailed && reason.result is AcquireResult.NoAccount ->
        "当前暂无可用会员号，先显示热门预览（前 30 条）喵"
    reason is FallbackReason.AcquireFailed ->
        "热度借号服务暂不可用，先显示热门预览（前 30 条）喵"
    else -> "会员账号续期失败，先显示热门预览（前 30 条）喵"
}

/** 借号翻页途中会话失效的轻提示。 */
private fun borrowPaginationEndedText(reason: PaginationEndReason): String = when (reason) {
    PaginationEndReason.RENEWAL_FAILED -> "借号会话续期或额度受限，已保留当前结果，重新搜索可再试喵"
    PaginationEndReason.ALREADY_LOST -> "借号会话已失效，已保留当前结果，重新搜索可继续查看完整热度喵"
}

/**
 * 搜索页：类型 + 排序 + 筛选面板 + 标签墙 + 滚动加载。
 *
 * 框架与详情页同构（DetailPageBackdrop）：
 * - 内容（结果列表 / 标签墙 / 空态）画在采样层内，页底色也在层内，顶部玻璃控件才糊得到下方内容；
 * - 搜索框 / 分段控件 / 筛选弹层是玻璃控件，画在采样层之外（headerOverlay）采内容层，
 *   不会采到录制层自己（RenderNode 递归闪退）；
 * - 内容列表按 headerOverlay 的实测高度留出顶部内边距，滚动时内容从玻璃控件下面穿过。
 */
@Composable
fun SearchScreen(
    onBack: () -> Unit,
    onOpenDetail: (Illust) -> Unit,
    onOpenNovel: (Novel) -> Unit = {},
    /** 点画师行进应用内画师主页（不再甩到浏览器）。 */
    onOpenUser: (Long) -> Unit = {},
    /** 结果卡片左上角的收藏按钮；null 时不显示。 */
    favorites: com.nexio.pixiv.data.FavoritesStore? = null,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val repository = remember { PixivRepository() }
    val history = remember { SearchHistory(context.applicationContext) }
    val tagFavorites = remember { com.nexio.pixiv.data.TagFavorites(context.applicationContext) }
    val focus = LocalFocusManager.current
    val density = LocalDensity.current

    var editing by remember { mutableStateOf(false) }
    val jobs = remember { SearchJobs() }
    var loading by remember { mutableStateOf(false) }
    var loadingMore by remember { mutableStateOf(false) }
    var loadMoreFailed by remember { mutableStateOf(false) }
    var expanded by remember { mutableStateOf(false) }
    var showFilter by remember { mutableStateOf(false) }
    var tags by remember { mutableStateOf<List<RecommendedTag>>(emptyList()) }
    // 小说分类自己的热门标签墙（和插画分开拉，切到小说才加载）
    var novelTags by remember { mutableStateOf<List<RecommendedTag>>(emptyList()) }
    // 标签墙一屏放 8 个，「显示更多」再拉一批
    var tagLimit by remember { mutableIntStateOf(8) }
    /** 当前搜索词的标签信息（pixpedia 词条），没有词条为 null。 */
    var tagInfo by remember { mutableStateOf<com.nexio.pixiv.data.TagInfo?>(null) }
    var headerHeightPx by remember { mutableIntStateOf(0) }
    // 「用户」分类还没搜过时展示官方同款「推荐用户」（按账号口味，v1/user/recommended）
    var recUsers by remember { mutableStateOf<List<PixivUser>>(emptyList()) }
    var recUsersLoading by remember { mutableStateOf(false) }
    var recUsersNext by remember { mutableStateOf<String?>(null) }
    var recUsersEnd by remember { mutableStateOf(false) }
    var recUsersLoaded by remember { mutableStateOf(false) }
    val recUsersState = rememberLazyListState()
    // 手机横屏（参考 MGAide）：宽度变大后沿用竖屏列数会显得稀疏，至少 3 列
    val isPhoneLandscape = rememberIsPhoneLandscape()
    fun searchGridColumns(user: Int, landscape: Boolean): Int =
        if (landscape) landscapeColumns(user, 3) else user
    val listState = rememberLazyListState()
    val tagListState = rememberLazyListState()
    val userListState = rememberLazyListState()
    val novelListState = rememberLazyListState()
    val gridState = key(
        SearchSession.searched,
        SearchSession.lastQuery,
        SearchSession.searchType,
        AppSettings.searchSort,
        AppSettings.gridColumns,
        isPhoneLandscape,
        AppSettings.minBookmarks,
        AppSettings.minViews,
        AppSettings.searchPeriod,
    ) { rememberLazyStaggeredGridState() }

    // 退出搜索页就清空，回主页面后不需要保留搜索词
    DisposableEffect(Unit) {
        onDispose {
            SearchSession.query = ""
            SearchSession.resetResults()
        }
    }

    val sortMode = AppSettings.searchSort

    val novelCategory = SearchSession.searchType == 2

    LaunchedEffect(AuthManager.isLoggedIn, novelCategory) {
        if (novelCategory) {
            if (novelTags.isNotEmpty()) return@LaunchedEffect
            novelTags = if (AuthManager.isLoggedIn) {
                runCatching { repository.recommendedTags(tagLimit, novel = true) }.getOrDefault(emptyList())
            } else {
                runCatching { repository.fallbackTags(tagLimit, novel = true) }.getOrElse {
                    FallbackNovelTags.map { RecommendedTag(it, "", 0) }
                }
            }
        } else {
            if (tags.isNotEmpty()) return@LaunchedEffect
            tags = if (AuthManager.isLoggedIn) {
                runCatching { repository.recommendedTags(tagLimit) }.getOrDefault(emptyList())
            } else {
                // 未登录没有官方标签接口，用固定标签各取一张搜索结果首图当缩略图
                runCatching { repository.fallbackTags(tagLimit) }.getOrElse {
                    FallbackTags.map { RecommendedTag(it, "", 0) }
                }
            }
        }
    }

    // 推荐用户：切到「用户」分类且还没搜过时拉一次；登录后才有
    LaunchedEffect(SearchSession.searchType, SearchSession.searched, AuthManager.isLoggedIn) {
        if (SearchSession.searchType != 1 || SearchSession.searched || !AuthManager.isLoggedIn) return@LaunchedEffect
        if (recUsersLoaded || recUsersLoading) return@LaunchedEffect
        recUsersLoading = true
        val batch = runCatching { repository.recommendedUsers() }.getOrDefault(com.nexio.pixiv.data.UserBatch(emptyList(), null))
        recUsers = batch.users
        recUsersNext = batch.nextUrl
        recUsersEnd = batch.nextUrl == null
        recUsersLoaded = true
        recUsersLoading = false
    }
    // 推荐用户触底续页
    LaunchedEffect(recUsersState, SearchSession.searchType) {
        snapshotFlow {
            val info = recUsersState.layoutInfo
            (info.visibleItemsInfo.lastOrNull()?.index ?: -1) to info.totalItemsCount
        }.distinctUntilChanged().collect { (last, total) ->
            if (SearchSession.searchType == 1 && !SearchSession.searched && total > 0 && last >= total - 3) {
                val cursor = recUsersNext ?: return@collect
                if (recUsersLoading || recUsersEnd) return@collect
                recUsersLoading = true
                val batch = runCatching { repository.recommendedUsers(cursor) }
                    .getOrDefault(com.nexio.pixiv.data.UserBatch(emptyList(), null))
                if (batch.users.isNotEmpty()) {
                    val seen = recUsers.mapTo(HashSet()) { it.userId }
                    recUsers = recUsers + batch.users.filter { seen.add(it.userId) }
                }
                recUsersNext = batch.nextUrl?.takeIf { it != cursor }
                if (recUsersNext == null) recUsersEnd = true
                recUsersLoading = false
            }
        }
    }

    // 首屏封面偶发被限流拉空：停几秒后只对空的那几格低并发补一轮
    LaunchedEffect(tags) {
        if (tags.isEmpty() || tags.none { it.thumbUrl.isEmpty() }) return@LaunchedEffect
        delay(3500)
        val filled = runCatching { repository.fillTagCovers(tags) }.getOrDefault(tags)
        if (filled.any { it.thumbUrl.isNotEmpty() }) tags = filled
    }
    LaunchedEffect(novelTags) {
        if (novelTags.isEmpty() || novelTags.none { it.thumbUrl.isEmpty() }) return@LaunchedEffect
        delay(3500)
        val filled = runCatching { repository.fillTagCovers(novelTags, novel = true) }.getOrDefault(novelTags)
        if (filled.any { it.thumbUrl.isNotEmpty() }) novelTags = filled
    }

    fun doSearch(word: String, bypassCache: Boolean = false) {
        val w = word.trim()
        if (w.isEmpty()) return
        val parsed = SearchQuery.parse(w)
        if (parsed.isEmpty) {
            jobs.cancel()
            editing = false
            loading = false
            loadingMore = false
            focus.clearFocus()
            SearchSession.error = "请输入关键词，或用 #标签 搜索"
            SearchSession.searched = true
            SearchSession.results = emptyList()
            SearchSession.users = emptyList()
            SearchSession.novels = emptyList()
            SearchSession.endReached = true
            return
        }
        editing = false
        expanded = false
        jobs.cancel()
        loadingMore = false
        loadMoreFailed = false
        focus.clearFocus()
        SearchSession.query = word
        SearchSession.error = null
        // 新搜索一律重建借号会话；降级与收尾提示也清掉
        SearchSession.borrowSession = null
        SearchSession.borrowTelemetry = null
        SearchSession.usedBorrow = false
        SearchSession.borrowPaginationEnded = false
        SearchSession.borrowFallbackNotice = null
        // 单个 #标签 时顺手拉一下标签词条；关键词或多标签没有对应词条
        tagInfo = null
        val wantUser = SearchSession.searchType == 1 && AuthManager.isLoggedIn
        val wantNovel = SearchSession.searchType == 2
        // 纯数字关键词且够长：当作作品 PID，直接开详情页（画师模式不拦）
        if (!wantUser && !wantNovel && parsed.isKeywordOnly && parsed.keywords.size == 1 &&
            parsed.keywordWord.length >= 6 && parsed.keywordWord.all { it.isDigit() }
        ) {
            loading = true
            SearchSession.resetResults()
            jobs.search = scope.launch {
                val illust = repository.illustDetail(parsed.keywordWord.toLongOrNull() ?: 0L)
                ensureActive()
                loading = false
                when {
                    illust == null -> SearchSession.error = "没找到 PID $w 的作品"
                    MuteStore.hidden(illust.id, illust.userId, illust.tags) -> SearchSession.error = "此作品已被本地屏蔽"
                    else -> onOpenDetail(illust)
                }
            }
            return
        }
        if (!wantUser && !wantNovel && parsed.isTagOnly && parsed.tags.size == 1) {
            jobs.info = scope.launch {
                val info = runCatching { repository.tagInfo(parsed.tags[0]) }.getOrNull()
                ensureActive()
                tagInfo = info
            }
        }
        history.add(w)
        SearchSession.lastQuery = w
        // 只记分类属性：搜索类型 / 排序 / 时间范围，不记搜索词本身
        Analytics.log(
            "search",
            mapOf(
                "kind" to when {
                    wantNovel -> "novel"
                    wantUser -> "user"
                    else -> "illust"
                },
                "type" to when {
                    parsed.isTagOnly -> "tag"
                    parsed.isMixed -> "mixed"
                    else -> "keyword"
                },
                "sort" to AppSettings.searchSort,
                "range" to AppSettings.searchPeriod,
            ),
        )
        FeatureLog.trace(
            "搜索",
            "submit",
            "kind=${when {
                wantNovel -> "novel"
                wantUser -> "user"
                else -> "illust"
            }} type=${when {
                parsed.isTagOnly -> "tag"
                parsed.isMixed -> "mixed"
                else -> "keyword"
            }} sort=${AppSettings.searchSort} range=${AppSettings.searchPeriod}",
        )
        loading = true
        SearchSession.searched = true
        SearchSession.page = 1
        SearchSession.nextUrl = null
        SearchSession.endReached = false
        SearchSession.users = emptyList()
        SearchSession.topicArtists = emptyList()
        SearchSession.results = emptyList()
        SearchSession.novels = emptyList()
        jobs.search = scope.launch {
            // 小说走独立接口：支持排序 / 时间范围 / 借号热度，但还没有收藏数、浏览量筛选
            if (wantNovel) {
                val sort = AppSettings.searchSort
                val range = SearchPeriod.range(AppSettings.searchPeriod)
                // 只要是已登录的热门排序就准备隔离会话，实际是否借号由仓库在刷新最新会员状态后再决定，
                // 避免会员刚过期时因旧缓存仍为 true 而错过借号。
                val activeBorrowSession = if (sort == 0 && AuthManager.isLoggedIn && AuthManager.userId > 0L) {
                    PremiumBorrowManager.newSession()
                } else {
                    null
                }
                val activeBorrowTelemetry = if (activeBorrowSession != null) {
                    PremiumBorrowManager.beginTelemetryFlow(
                        requesterUid = AuthManager.userId,
                        contentType = SearchCacheKind.NOVEL,
                        query = PixivUrls.novelSearchParams(w).first,
                    )
                } else {
                    null
                }
                SearchSession.borrowSession = activeBorrowSession
                SearchSession.borrowTelemetry = activeBorrowTelemetry
                runCatching {
                    repository.searchNovelPage(
                        query = w,
                        page = 1,
                        sort = sort,
                        startDate = range?.first,
                        endDate = range?.second,
                        borrowSession = activeBorrowSession,
                        borrowTelemetry = activeBorrowTelemetry,
                        onBorrowFallback = { reason ->
                            val notice = borrowFallbackText(reason)
                            scope.launch { SearchSession.borrowFallbackNotice = notice }
                        },
                        onBorrowPaginationEnded = { reason ->
                            val notice = borrowPaginationEndedText(reason)
                            scope.launch {
                                SearchSession.borrowPaginationEnded = true
                                SearchSession.borrowFallbackNotice = notice
                            }
                        },
                        bypassCache = bypassCache,
                    )
                }.onSuccess { batch ->
                    ensureActive()
                    SearchSession.novels = batch.items.distinctBy { novel -> novel.id }
                    SearchSession.page = batch.nextPage
                    SearchSession.nextUrl = batch.nextUrl
                    SearchSession.usedBorrow = batch.borrowed
                    SearchSession.endReached = batch.endReached
                }.onFailure {
                    ensureActive()
                    SearchSession.error = ErrorText.of(it)
                }
                loading = false
                return@launch
            }
            // 现读设置：刚点完排序时组合还没重组，读旧值会导致要点两下
            val sort = AppSettings.searchSort
            val range = SearchPeriod.range(AppSettings.searchPeriod)
            val minBookmarks = if (AuthManager.isLoggedIn) AppSettings.minBookmarks else 0
            val minViews = if (AuthManager.isLoggedIn) AppSettings.minViews else 0
            if (wantUser) {
                val found = runCatching { repository.searchUsers(w) }
                    .onFailure {
                        ensureActive()
                        SearchSession.error = ErrorText.of(it)
                    }
                    .getOrDefault(emptyList())
                ensureActive()
                SearchSession.users = found
                if (found.isNotEmpty()) {
                    val filled = repository.fillUserAvatars(found)
                    ensureActive()
                    SearchSession.users = filled
                }
                // 画师页顺手按题材找：PixShaft 的题材代表画师（标签名或关键词）
                val topicTag = (parsed.tags.firstOrNull() ?: parsed.keywords.firstOrNull())
                    ?.trim()
                    ?.take(PixShaftApi.MAX_TAG_LENGTH)
                    .orEmpty()
                val artists = if (topicTag.isEmpty()) {
                    emptyList()
                } else {
                    runCatching { PixShaftApi.topicAuthors(topicTag).artists }
                        .getOrDefault(emptyList())
                        .filter { it.id > 0L }
                }
                SearchSession.topicArtists = artists
                // PixShaft 不带头像：拿画师 ID 去 pixiv 网页补头像（并发、失败留空走首字兜底）
                if (artists.isNotEmpty()) {
                    val withAvatars = coroutineScope {
                        artists.map { artist ->
                            async { artist.copy(avatarUrl = repository.userAvatar(artist.id)) }
                        }.awaitAll()
                    }
                    ensureActive()
                    SearchSession.topicArtists = withAvatars
                }
            } else {
                // 只要是已登录的热门排序就准备隔离会话，实际是否借号由仓库在刷新最新会员状态后再决定，
                // 避免会员刚过期时因旧缓存仍为 true 而错过借号。
                val activeBorrowSession = if (sort == 0 && AuthManager.isLoggedIn && AuthManager.userId > 0L) {
                    PremiumBorrowManager.newSession()
                } else {
                    null
                }
                val activeBorrowTelemetry = if (activeBorrowSession != null) {
                    PremiumBorrowManager.beginTelemetryFlow(
                        requesterUid = AuthManager.userId,
                        contentType = SearchCacheKind.ILLUST,
                        query = PixivUrls.illustSearchParams(w).first,
                    )
                } else {
                    null
                }
                SearchSession.borrowSession = activeBorrowSession
                SearchSession.borrowTelemetry = activeBorrowTelemetry
                runCatching {
                    repository.searchFiltered(
                        query = w,
                        startPage = 1,
                        sort = sort,
                        minBookmarks = minBookmarks,
                        minViews = minViews,
                        startDate = range?.first,
                        endDate = range?.second,
                        borrowSession = activeBorrowSession,
                        borrowTelemetry = activeBorrowTelemetry,
                        onBorrowFallback = { reason ->
                            val notice = borrowFallbackText(reason)
                            scope.launch { SearchSession.borrowFallbackNotice = notice }
                        },
                        onBorrowPaginationEnded = { reason ->
                            val notice = borrowPaginationEndedText(reason)
                            scope.launch {
                                SearchSession.borrowPaginationEnded = true
                                SearchSession.borrowFallbackNotice = notice
                            }
                        },
                        bypassCache = bypassCache,
                    )
                }.onSuccess { batch ->
                    ensureActive()
                    SearchSession.results = batch.items
                    SearchSession.page = batch.nextPage
                    SearchSession.nextUrl = batch.nextUrl
                    SearchSession.usedBorrow = batch.borrowed
                    SearchSession.endReached = batch.endReached
                }.onFailure {
                    ensureActive()
                    SearchSession.error = ErrorText.of(it)
                }
            }
            loading = false
        }
    }

    /** 把标签拼进当前搜索词：标签写成 #标签，多个标签空格分隔即同时满足。 */
    fun searchWithTag(tag: String) {
        val token = SearchQuery.tagToken(tag)
        if (token.isEmpty()) return
        val parts = SearchSession.query.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
        val next = if (parts.any { it.equals(token, ignoreCase = true) }) {
            SearchSession.query
        } else {
            (parts + token).joinToString(" ")
        }
        SearchSession.query = next
        doSearch(next)
    }

    // 从排行页点热门标签进来：自动按这个标签搜（热度已在跳转前切好）
    LaunchedEffect(Unit) {
        SearchSession.pendingQuery?.let { pending ->
            SearchSession.pendingQuery = null
            SearchSession.query = pending
            doSearch(pending)
        }
    }

    // 搜完就把光标收掉，文字保留；搜索栏收起，右侧取消键跟着缩回
    LaunchedEffect(SearchSession.searched, SearchSession.lastQuery) {
        if (SearchSession.searched) {
            expanded = false
            focus.clearFocus()
        }
    }

    /** 搜索栏右侧取消键：退出输入、清掉当前搜索词并回到标签墙。 */
    fun cancelSearchInput() {
        jobs.cancel()
        editing = false
        expanded = false
        showFilter = false
        loading = false
        loadingMore = false
        loadMoreFailed = false
        tagInfo = null
        focus.clearFocus()
        if (SearchSession.query.isNotEmpty()) SearchSession.query = ""
        SearchSession.resetResults()
    }

    /** 排序 / 时间 / 筛选变了就重跑同一次搜索；现读设置，避免拿到旧值。 */
    fun rerunSearch() {
        val word = SearchSession.lastQuery.ifBlank { SearchSession.query }
        if (SearchSession.searched && word.isNotBlank()) doSearch(word)
    }

    /** 菜单里的「刷新当前结果」：搜过就重搜，没搜过就重拉一遍标签墙。 */
    fun refreshResults() {
        if (SearchSession.searched && SearchSession.lastQuery.isNotBlank()) {
            // 用户主动点击「刷新当前结果」时跳过共享搜索缓存，拉取最新一页
            doSearch(SearchSession.lastQuery, bypassCache = true)
        } else {
            scope.launch {
                if (novelCategory) {
                    novelTags = if (AuthManager.isLoggedIn) {
                        runCatching { repository.recommendedTags(tagLimit, novel = true) }.getOrDefault(emptyList())
                    } else {
                        runCatching { repository.fallbackTags(tagLimit, novel = true) }.getOrElse {
                            FallbackNovelTags.map { RecommendedTag(it, "", 0) }
                        }
                    }
                } else {
                    tags = if (AuthManager.isLoggedIn) {
                        runCatching { repository.recommendedTags(tagLimit) }.getOrDefault(emptyList())
                    } else {
                        runCatching { repository.fallbackTags(tagLimit) }.getOrElse {
                            FallbackTags.map { RecommendedTag(it, "", 0) }
                        }
                    }
                }
            }
        }
    }

    fun loadMore() {
        if (loading || loadingMore || !SearchSession.searched ||
            SearchSession.endReached || SearchSession.error != null || SearchSession.searchType == 1
        ) return
        loadingMore = true
        loadMoreFailed = false
        val wantNovel = SearchSession.searchType == 2
        val page = SearchSession.page
        jobs.more = scope.launch {
            try {
                if (wantNovel) {
                    val range = SearchPeriod.range(AppSettings.searchPeriod)
                    val sort = AppSettings.searchSort
                    val batch = repository.searchNovelPage(
                        query = SearchSession.lastQuery,
                        page = page,
                        sort = sort,
                        startDate = range?.first,
                        endDate = range?.second,
                        startNextUrl = SearchSession.nextUrl,
                        // 翻页复用同一次搜索的借号会话与遥测流
                        borrowSession = if (sort == 0) SearchSession.borrowSession else null,
                        borrowTelemetry = if (sort == 0) SearchSession.borrowTelemetry else null,
                        onBorrowPaginationEnded = { reason ->
                            val notice = borrowPaginationEndedText(reason)
                            scope.launch {
                                SearchSession.borrowPaginationEnded = true
                                SearchSession.borrowFallbackNotice = notice
                            }
                        },
                    )
                    ensureActive()
                    val seen = SearchSession.novels.map { it.id }.toHashSet()
                    SearchSession.novels = SearchSession.novels + batch.items.filter { seen.add(it.id) }
                    SearchSession.page = batch.nextPage
                    SearchSession.nextUrl = batch.nextUrl
                    SearchSession.usedBorrow = SearchSession.usedBorrow || batch.borrowed
                    if (batch.endReached) SearchSession.endReached = true
                } else {
                    val range = SearchPeriod.range(AppSettings.searchPeriod)
                    val sort = AppSettings.searchSort
                    val batch = repository.searchFiltered(
                        query = SearchSession.lastQuery,
                        startPage = page,
                        sort = sort,
                        minBookmarks = if (AuthManager.isLoggedIn) AppSettings.minBookmarks else 0,
                        minViews = if (AuthManager.isLoggedIn) AppSettings.minViews else 0,
                        startDate = range?.first,
                        endDate = range?.second,
                        startNextUrl = SearchSession.nextUrl,
                        // 翻页复用同一次搜索的借号会话与遥测流
                        borrowSession = if (sort == 0) SearchSession.borrowSession else null,
                        borrowTelemetry = if (sort == 0) SearchSession.borrowTelemetry else null,
                        onBorrowPaginationEnded = { reason ->
                            val notice = borrowPaginationEndedText(reason)
                            scope.launch {
                                SearchSession.borrowPaginationEnded = true
                                SearchSession.borrowFallbackNotice = notice
                            }
                        },
                    )
                    ensureActive()
                    val seen = SearchSession.results.map { it.id }.toHashSet()
                    val base = SearchSession.results.size
                    // 序号接着已有结果续编，不按每页从 1 重排
                    val appended = batch.items.filter { seen.add(it.id) }
                        .mapIndexed { index, illust -> illust.copy(rank = base + index + 1) }
                    SearchSession.results = SearchSession.results + appended
                    SearchSession.page = batch.nextPage
                    SearchSession.nextUrl = batch.nextUrl
                    SearchSession.usedBorrow = SearchSession.usedBorrow || batch.borrowed
                    if (batch.endReached) SearchSession.endReached = true
                }
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (_: Exception) {
                loadMoreFailed = true
            } finally {
                loadingMore = false
            }
        }
    }

    // 筛选可能把整页都滤掉，结果条数与列表下标都不变，靠下标变化不会再触发；
    // 这里接住用户在列表底部的上滑手势，只有真的上滑才取下一页，不自动反复刷新。
    val swipeLoadMore = remember {
        var lastAt = 0L
        object : androidx.compose.ui.input.nestedscroll.NestedScrollConnection {
            override fun onPostScroll(
                consumed: androidx.compose.ui.geometry.Offset,
                available: androidx.compose.ui.geometry.Offset,
                source: androidx.compose.ui.input.nestedscroll.NestedScrollSource,
            ): androidx.compose.ui.geometry.Offset {
                if (source != androidx.compose.ui.input.nestedscroll.NestedScrollSource.UserInput) return androidx.compose.ui.geometry.Offset.Zero
                if (available.y > -0.5f) return androidx.compose.ui.geometry.Offset.Zero
                val now = android.os.SystemClock.uptimeMillis()
                if (now - lastAt < 600L) return androidx.compose.ui.geometry.Offset.Zero
                if (loading || loadingMore || loadMoreFailed || !SearchSession.searched ||
                    SearchSession.endReached || SearchSession.error != null || SearchSession.searchType == 1
                ) return androidx.compose.ui.geometry.Offset.Zero
                lastAt = now
                loadMore()
                return androidx.compose.ui.geometry.Offset.Zero
            }
        }
    }

    val muteVersion = MuteStore.version
    val shown = remember(SearchSession.results, muteVersion, AppSettings.r18Enabled, AppSettings.r18gEnabled, AppSettings.r18Only, AppSettings.showAi) {
        ContentFilter.visible(SearchSession.results)
    }
    val users = remember(SearchSession.users, muteVersion) { SearchSession.users.filterNot { MuteStore.hiddenUser(it.userId) } }
    val novels = remember(
        SearchSession.novels,
        muteVersion,
        AppSettings.r18Enabled,
        AppSettings.r18gEnabled,
        AppSettings.r18Only,
        AppSettings.showAi,
    ) {
        ContentFilter.visibleNovels(SearchSession.novels)
    }
    val wallSource = if (novelCategory) novelTags else tags
    val wallTags = remember(wallSource, muteVersion) { wallSource.filterNot { MuteStore.hiddenTag(it.tag) } }

    // 多选编辑态（与星标 / 排行同一套编辑底栏）：长按插画·漫画搜索结果进入，点按切换选中；页面内自绘编辑底栏。
    val selection = rememberIllustMultiSelectState()
    // 换搜索词 / 切类型 / 重搜（结果整份换掉）时退出编辑，避免选中集混到另一份结果里
    LaunchedEffect(SearchSession.lastQuery, SearchSession.searchType, SearchSession.searched) {
        if (selection.editing) selection.exit()
    }
    val selectedWorks = remember(selection.selectedIds, shown) { selection.selectedFrom(shown) }
    val actionSet = rememberIllustEditActionSet(selectedWorks, favorites, onFavorited = selection::exit)

    // 首批结果被过滤时再尝试一批，避免屏蔽了搜索词本身时无限翻页。
    LaunchedEffect(SearchSession.lastQuery, shown.isEmpty(), SearchSession.results.isEmpty(), muteVersion, loadMoreFailed) {
        if (SearchSession.searchType == 0 && shown.isEmpty() && SearchSession.results.isNotEmpty() &&
            !SearchSession.endReached && !loadMoreFailed
        ) {
            loadMore()
        }
    }
    LaunchedEffect(SearchSession.lastQuery, novels.isEmpty(), SearchSession.novels.isEmpty(), muteVersion, loadMoreFailed) {
        if (SearchSession.searchType == 2 && novels.isEmpty() && SearchSession.novels.isNotEmpty() &&
            !SearchSession.endReached && !loadMoreFailed
        ) {
            loadMore()
        }
    }

    // 单列：接近底部自动续页，不再需要点列表尾部的按钮。
    LaunchedEffect(listState, SearchSession.searched, SearchSession.lastQuery) {
        snapshotFlow {
            val info = listState.layoutInfo
            (info.visibleItemsInfo.lastOrNull()?.index ?: 0) to info.totalItemsCount
        }.distinctUntilChanged().collect { (last, total) ->
            if (SearchSession.searchType == 0 && !loadMoreFailed && total > 0 && last >= total - 3) loadMore()
        }
    }
    // 多列瀑布流同样按可见最大下标触发；列数越少门槛越靠近底部。
    LaunchedEffect(gridState, SearchSession.searched, SearchSession.lastQuery, AppSettings.gridColumns, isPhoneLandscape) {
        snapshotFlow {
            val info = gridState.layoutInfo
            (info.visibleItemsInfo.maxOfOrNull { it.index } ?: -1) to info.totalItemsCount
        }.distinctUntilChanged().collect { (last, total) ->
            val columns = searchGridColumns(AppSettings.gridColumns, isPhoneLandscape).coerceIn(1, 5)
            if (SearchSession.searchType == 0 && !loadMoreFailed && total > 0 && last >= total - maxOf(3, columns * 2)) loadMore()
        }
    }
    // 小说结果按页续接，滑到尾部自动取下一页。
    LaunchedEffect(novelListState, SearchSession.searched, SearchSession.lastQuery) {
        snapshotFlow {
            val info = novelListState.layoutInfo
            (info.visibleItemsInfo.lastOrNull()?.index ?: -1) to info.totalItemsCount
        }.distinctUntilChanged().collect { (last, total) ->
            if (SearchSession.searchType == 2 && !loadMoreFailed && total > 0 && last >= total - 3) loadMore()
        }
    }

    val statusBar = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val headerHeight = with(density) { headerHeightPx.toDp() }
    val topInset = statusBar + headerHeight

    // 采样层结构指纹：搜索态 / 结果 / 标签 / 登录态 / 搜索类型变化时补录一帧
    val recordKey = remember(
        muteVersion,
        SearchSession.searched,
        SearchSession.lastQuery,
        SearchSession.results.size,
        SearchSession.users.size,
        SearchSession.novels.size,
        SearchSession.error,
        SearchSession.searchType,
        SearchSession.usedBorrow,
        SearchSession.borrowPaginationEnded,
        SearchSession.borrowFallbackNotice,
        tags.size,
        AuthManager.isLoggedIn,
        tagFavorites.items.size,
        selection.editing,
        selection.selectedIds.size,
    ) {
        listOf(
            muteVersion,
            SearchSession.searched,
            SearchSession.lastQuery,
            SearchSession.results.size,
            SearchSession.users.size,
            SearchSession.novels.size,
            SearchSession.error,
            SearchSession.searchType,
            SearchSession.usedBorrow,
            SearchSession.borrowPaginationEnded,
            SearchSession.borrowFallbackNotice,
            tags.size,
            AuthManager.isLoggedIn,
            selection.editing,
            selection.selectedIds.size,
        )
    }
    // 顶栏渐进模糊补录指纹：滚动开始/结束或结果变化时自增，糊层才会重建采样
    val resampleEpoch = remember { mutableIntStateOf(0) }
    com.nexio.pixiv.ui.components.ResampleOnChange(
        resampleEpoch,
        { muteVersion },
        { listState.isScrollInProgress },
        { tagListState.isScrollInProgress },
        { userListState.isScrollInProgress },
        { novelListState.isScrollInProgress },
        { gridState.isScrollInProgress },
        { SearchSession.novels.size },
        { SearchSession.searched },
        { SearchSession.results.size },
        { SearchSession.users.size },
        { SearchSession.searchType },
        { SearchSession.error },
        { tags.size },
    )

    // 弹层宿主提到页面最外层全屏 Scaffold：头部原先套在状态栏内边距里，
    // 宿主随之偏移/裁切，弹层才出现错位、残影与透底。
    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = Color.Transparent,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        popupHost = { NexioPopupHost() },
    ) {
        DetailPageBackdrop(
            modifier = Modifier.fillMaxSize(),
            recordKey = recordKey,
            overlayTopBar = false,
            // 联想层在采样层外，位置独立于头部实测高度，不挤动筛选锚点和结果列表。
            overlay = { _, backdrop ->
                if (editing && expanded && !showFilter && !selection.editing && SearchSession.searchType != 1 && headerHeightPx > 0) {
                    val query = SearchSession.query
                    val word = TagCompletion.lastWord(query)
                    if (word.isNotBlank()) {
                        TagSuggestions(
                            query = query,
                            word = word,
                            localTags = tagFavorites.items + wallTags.map { it.tag } + FallbackTags,
                            modifier = Modifier.fillMaxSize().padding(top = topInset).imePadding(),
                            onDismiss = { editing = false },
                            onPick = { name, submit ->
                                if (query == SearchSession.query && !MuteStore.hiddenTag(name)) {
                                    editing = false
                                    val next = TagCompletion.replaceLastTag(query, name)
                                    if (submit) doSearch(next) else SearchSession.query = "$next "
                                }
                            },
                        )
                    }
                }
                // 多选编辑底栏：画在内容采样层之外，采页面内容层；返回键由 IllustEditBottomBar 接管先退出编辑
                IllustEditBottomBar(
                    selection = selection,
                    actionSet = actionSet,
                    backdrop = backdrop,
                    modifier = Modifier.align(Alignment.BottomCenter),
                )
            },
            headerBlur = { scrollBehavior, backdrop ->
                // 顶栏渐进模糊：采搜索页内容层，位于头部玻璃控件之下，只糊穿过的列表内容
                ProgressiveBlurTopBar(
                    backdrop = backdrop,
                    height = statusBar + headerHeight + 4.dp,
                    tintIntensity = 0.10f,
                    resampleKey = resampleEpoch.intValue,
                    sampleTrack = {
                        scrollBehavior.edge.scrolledPx + scrollBehavior.edge.overScrollPx
                    },
                    edgeFadeStart = 0.86f,
                    modifier = Modifier.fillMaxWidth().align(Alignment.TopCenter),
                ) {}
            },
            content = { scrollBehavior, _ ->
                when {
                    loading -> Box(
                        modifier = Modifier.fillMaxSize().padding(top = topInset),
                        contentAlignment = Alignment.Center,
                    ) { LoadingNote() }

                    SearchSession.error != null -> Box(
                        modifier = Modifier.fillMaxSize().padding(top = topInset).padding(24.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            StateCard(text = SearchSession.error ?: "搜索失败")
                            FlatTextButton(
                                text = "再试一次",
                                onClick = {
                                    val retry = SearchSession.lastQuery.ifBlank { SearchSession.query }
                                    if (retry.isNotBlank()) doSearch(retry)
                                },
                            )
                        }
                    }

                    SearchSession.searchType == 1 && !SearchSession.searched && AuthManager.isLoggedIn -> {
                        // 官方同款：还没输入关键词时，先给当前账号的「推荐用户」
                        val shownRecUsers = remember(recUsers, muteVersion) {
                            recUsers.filterNot { MuteStore.hiddenUser(it.userId) }
                        }
                        LazyColumn(
                            state = recUsersState,
                            modifier = Modifier
                                .fillMaxSize()
                                .scrollEdge(recUsersState, scrollBehavior)
                                .nestedScroll(scrollBehavior.nestedScrollConnection),
                            contentPadding = PaddingValues(
                                start = 16.dp,
                                end = 16.dp,
                                top = topInset + 8.dp,
                                bottom = 24.dp,
                            ),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            item(key = "rec-users-head") {
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    NexioText(
                                        text = "推荐用户",
                                        style = NexioTheme.textStyles.headline2,
                                        color = NexioTheme.colorScheme.onSurface,
                                    )
                                    NexioText(
                                        text = "按你的口味挑的，点进去逛逛吧喵",
                                        style = NexioTheme.textStyles.footnote1,
                                        color = NexioTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                            when {
                                recUsersLoading && shownRecUsers.isEmpty() -> item(key = "rec-users-loading") {
                                    Box(
                                        modifier = Modifier.fillMaxWidth().padding(vertical = 48.dp),
                                        contentAlignment = Alignment.Center,
                                    ) { LoadingNote() }
                                }
                                shownRecUsers.isEmpty() -> item(key = "rec-users-empty") {
                                    StateCard(text = "暂时没有推荐用户，待会儿再来看看")
                                }
                                else -> {
                                    items(shownRecUsers, key = { "ru-${it.userId}" }) { user ->
                                        UserPreviewCard(
                                            name = user.name,
                                            userId = user.userId,
                                            avatarUrl = user.avatarUrl,
                                            previews = user.previews,
                                            isFollowed = user.isFollowed,
                                            onClick = { onOpenUser(user.userId) },
                                        )
                                    }
                                    item(key = "rec-users-tail") {
                                        Box(
                                            modifier = Modifier.fillMaxWidth().padding(vertical = 14.dp),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            when {
                                                recUsersLoading -> LoadingMoreNote()
                                                recUsersEnd -> NexioText(
                                                    text = "推荐用户都在这儿了喵",
                                                    style = NexioTheme.textStyles.footnote1,
                                                    color = NexioTheme.colorScheme.onSurfaceVariant,
                                                )
                                                else -> NexioText(
                                                    text = "继续上滑看更多推荐用户喵",
                                                    style = NexioTheme.textStyles.footnote1,
                                                    color = NexioTheme.colorScheme.onSurfaceVariant,
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    !SearchSession.searched -> TagWall(
                        tags = wallTags,
                        history = history,
                        favorites = tagFavorites,
                        onToggleFavorite = { tagFavorites.toggle(it) },
                        onPickFavorite = { searchWithTag(it) },
                        onPickTag = { tag ->
                            SearchSession.query = tag
                            // 沿用上次选择的排序与时间范围，不因点标签回到默认热门。
                            doSearch(tag)
                        },
                        state = tagListState,
                        modifier = Modifier
                            .fillMaxSize()
                            .scrollEdge(tagListState, scrollBehavior)
                            .nestedScroll(scrollBehavior.nestedScrollConnection),
                        contentPadding = PaddingValues(
                            start = 12.dp,
                            end = 12.dp,
                            top = topInset + 8.dp,
                            bottom = 24.dp,
                        ),
                    )

                    SearchSession.searchType == 1 && AuthManager.isLoggedIn -> {
                        val topicArtists = remember(SearchSession.topicArtists, muteVersion) {
                            SearchSession.topicArtists.filterNot { MuteStore.hiddenUser(it.id) }
                        }
                        if (users.isEmpty() && topicArtists.isEmpty()) {
                            Box(modifier = Modifier.fillMaxSize().padding(top = topInset).padding(16.dp)) {
                                StateCard(text = "没有找到相关画师")
                            }
                        } else {
                            LazyColumn(
                                state = userListState,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .scrollEdge(userListState, scrollBehavior)
                                    .nestedScroll(scrollBehavior.nestedScrollConnection),
                                contentPadding = PaddingValues(
                                    start = 16.dp,
                                    end = 16.dp,
                                    top = topInset + 8.dp,
                                    bottom = 24.dp,
                                ),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                if (topicArtists.isNotEmpty()) {
                                    item(key = "topic-artists-head") {
                                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                            NexioText(
                                                text = "题材画师",
                                                style = NexioTheme.textStyles.headline2,
                                                color = NexioTheme.colorScheme.onSurface,
                                            )
                                            NexioText(
                                                text = "按题材标签从 PixShaft 挑的代表画师，点进去逛逛喵",
                                                style = NexioTheme.textStyles.footnote1,
                                                color = NexioTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                    }
                                    items(topicArtists, key = { "ta-${it.id}" }) { artist ->
                                        UserPreviewCard(
                                            name = artist.name,
                                            userId = artist.id,
                                            avatarUrl = artist.avatar,
                                            previews = artist.samples.mapNotNull { work ->
                                                val url = work.url?.takeIf { it.isNotBlank() }
                                                    ?: work.originalUrl?.takeIf { it.isNotBlank() }
                                                url?.let { UserPreviewThumb(url = it) }
                                            },
                                            isFollowed = null,
                                            onClick = { onOpenUser(artist.id) },
                                        )
                                    }
                                }
                                if (users.isNotEmpty() && topicArtists.isNotEmpty()) {
                                    item(key = "users-head") {
                                        NexioText(
                                            text = "画师",
                                            style = NexioTheme.textStyles.headline2,
                                            color = NexioTheme.colorScheme.onSurface,
                                        )
                                    }
                                }
                                items(users, key = { "u-${it.userId}" }) { user ->
                                    // 照「关注的作者」页：头像 + 名字 + UID + 最多 3 张作品预览，整卡进画师主页
                                    UserPreviewCard(
                                        name = user.name,
                                        userId = user.userId,
                                        avatarUrl = user.avatarUrl,
                                        previews = user.previews,
                                        isFollowed = user.isFollowed,
                                        onClick = { onOpenUser(user.userId) },
                                    )
                                }
                            }
                        }
                    }

                    SearchSession.searchType == 2 -> {
                        val novelEndText = when {
                            sortMode == 0 && AuthManager.isLoggedIn -> when {
                                SearchSession.borrowPaginationEnded -> "借号会话已失效 · 重新搜索可继续查看完整热度"
                                AuthManager.isPremium || SearchSession.usedBorrow -> "已加载全部热度结果"
                                !AuthManager.premiumKnown -> "会员状态未确认 · 已显示热门小说前 30 条"
                                else -> "热门小说前 30 条已加载完 · 会员可看全部"
                            }
                            sortMode == 1 -> "已按最新排序加载到底"
                            sortMode == 2 -> "已按最早排序加载到底"
                            else -> "没有更多小说了"
                        }
                        if (novels.isEmpty()) {
                            Column(
                                modifier = Modifier.fillMaxSize().padding(top = topInset).padding(16.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                StateCard(
                                    text = if (SearchSession.novels.isNotEmpty()) {
                                        "本页作品已被当前设置过滤"
                                    } else {
                                        "没有找到相关小说"
                                    },
                                )
                                if (!SearchSession.endReached) {
                                    FlatTextButton(
                                        text = if (loadingMore) {
                                            "继续查找中…"
                                        } else if (loadMoreFailed) {
                                            "加载失败，点此重试"
                                        } else {
                                            "继续往后找"
                                        },
                                        onClick = { loadMore() },
                                    )
                                }
                            }
                        } else {
                            LazyColumn(
                                state = novelListState,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .scrollEdge(novelListState, scrollBehavior)
                                    .nestedScroll(scrollBehavior.nestedScrollConnection)
                                    .nestedScroll(swipeLoadMore),
                                contentPadding = PaddingValues(
                                    start = 16.dp,
                                    end = 16.dp,
                                    top = topInset + 8.dp,
                                    bottom = 24.dp,
                                ),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                if (sortMode == 0 && AuthManager.isLoggedIn && !AuthManager.isPremium) {
                                    item(key = "novel-borrow-limit") { BorrowLimitNote() }
                                }
                                SearchSession.borrowFallbackNotice?.let { notice ->
                                    item(key = "novel-borrow-notice") { BorrowFallbackNotice(notice) }
                                }
                                items(novels, key = { "n-${it.id}" }) { novel ->
                                    NovelCard(novel = novel, onClick = { onOpenNovel(novel) })
                                }
                                item(key = "novel-tail") {
                                    SearchResultTail(
                                        loadingMore = loadingMore,
                                        endReached = SearchSession.endReached,
                                        endText = novelEndText,
                                        failed = loadMoreFailed,
                                        onLoadMore = { loadMore() },
                                    )
                                }
                            }
                        }
                    }

                    shown.isEmpty() -> Column(
                        modifier = Modifier.fillMaxSize().padding(top = topInset).padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        StateCard(
                            text = when {
                                SearchSession.results.isNotEmpty() -> "本页作品已被当前设置过滤"
                                AppSettings.minBookmarks > 0 || AppSettings.minViews > 0 -> {
                                    if (AppSettings.searchSort != 0) {
                                        "按最新/最早里很少有这么高门槛的作品，换热门或放宽筛选试试"
                                    } else {
                                        "没有满足筛选条件的作品，试试放宽门槛"
                                    }
                                }
                                else -> "没有找到相关作品"
                            },
                        )
                        if (AppSettings.r18Only) {
                            NexioText(
                                text = "当前开着「仅显示 R-18」，点右上角筛选可关掉喵",
                                style = NexioTheme.textStyles.footnote2,
                                color = NexioTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(top = 8.dp),
                            )
                        }
                        if (!SearchSession.endReached) {
                            FlatTextButton(
                                text = if (loadingMore) "继续查找中…" else if (loadMoreFailed) "加载失败，点此重试" else "继续往后找",
                                onClick = { loadMore() },
                            )
                        }
                    }

                    else -> {
                        val columns = searchGridColumns(AppSettings.gridColumns, isPhoneLandscape)
                        val endText = when {
                            !AuthManager.isLoggedIn -> "到底啦"
                            AppSettings.r18Only && sortMode == 1 -> "已按 R-18 · 最新排序加载到底"
                            AppSettings.r18Only && sortMode == 2 -> "已按 R-18 · 最早排序加载到底"
                            AppSettings.r18Only -> "已按网页端 R-18 筛选加载到底"
                            sortMode == 1 -> "已按最新排序加载到底"
                            sortMode == 2 -> "已按最早排序加载到底"
                            SearchSession.borrowPaginationEnded -> "借号会话已失效 · 重新搜索可继续查看完整热度"
                            AuthManager.isPremium || SearchSession.usedBorrow -> "已加载全部热度结果"
                            !AuthManager.premiumKnown -> "会员状态未确认 · 已显示热度前 30 条"
                            else -> "热度前 30 条已加载完 · 会员可看全部"
                        }
                        if (columns <= 1) {
                            LazyColumn(
                                state = listState,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .scrollEdge(listState, scrollBehavior)
                                    .nestedScroll(scrollBehavior.nestedScrollConnection)
                                    .nestedScroll(swipeLoadMore),
                                contentPadding = PaddingValues(
                                    start = 16.dp,
                                    end = 16.dp,
                                    top = topInset + 8.dp,
                                    // 编辑态底部给编辑底栏让位，避免压住最后一排
                                    bottom = if (selection.editing) bottomBarContentPadding() else 24.dp,
                                ),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                if (sortMode == 0 && AuthManager.isLoggedIn && !AuthManager.isPremium) {
                                    item(key = "borrow-limit") { BorrowLimitNote() }
                                }
                                SearchSession.borrowFallbackNotice?.let { notice ->
                                    item(key = "borrow-notice") { BorrowFallbackNotice(notice) }
                                }
                                tagInfo?.takeIf { it.hasPixpedia && !MuteStore.hiddenTag(it.tag) }?.let { info ->
                                    item(key = "tag-info") {
                                        TagInfoCard(
                                            info = info,
                                            favorite = tagFavorites.contains(info.tag),
                                            onToggleFavorite = { tagFavorites.toggle(info.tag) },
                                            onPickTag = { tag ->
                                                val token = SearchQuery.tagToken(tag)
                                                SearchSession.query = token
                                                doSearch(token)
                                            },
                                        )
                                    }
                                }
                                items(shown, key = { it.id }) { illust ->
                                    IllustCard(
                                        illust = illust,
                                        showRank = false,
                                        showBookmarks = true,
                                        favorites = favorites,
                                        onClick = { selection.onTap(illust) { onOpenDetail(illust) } },
                                        selectionMode = selection.editing,
                                        selected = illust.id in selection.selectedIds,
                                        onLongClick = { selection.onLongPress(illust) },
                                    )
                                }
                                item(key = "tail") {
                                    SearchResultTail(
                                        loadingMore = loadingMore,
                                        endReached = SearchSession.endReached,
                                        endText = endText,
                                        failed = loadMoreFailed,
                                        onLoadMore = { loadMore() },
                                    )
                                }
                            }
                        } else {
                            // 多列：跟排行页同一套瀑布流，格子高度按作品原始比例
                            LazyVerticalStaggeredGrid(
                                columns = StaggeredGridCells.Fixed(columns),
                                state = gridState,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .scrollEdge(gridState, scrollBehavior)
                                    .nestedScroll(scrollBehavior.nestedScrollConnection)
                                    .nestedScroll(swipeLoadMore),
                                contentPadding = PaddingValues(
                                    start = 16.dp,
                                    end = 16.dp,
                                    top = topInset + 8.dp,
                                    // 编辑态底部给编辑底栏让位，避免压住最后一排
                                    bottom = if (selection.editing) bottomBarContentPadding() else 24.dp,
                                ),
                                verticalItemSpacing = 10.dp,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                if (sortMode == 0 && AuthManager.isLoggedIn && !AuthManager.isPremium) {
                                    item(key = "borrow-limit", span = StaggeredGridItemSpan.FullLine) { BorrowLimitNote() }
                                }
                                SearchSession.borrowFallbackNotice?.let { notice ->
                                    item(key = "borrow-notice", span = StaggeredGridItemSpan.FullLine) {
                                        BorrowFallbackNotice(notice)
                                    }
                                }
                                tagInfo?.takeIf { it.hasPixpedia && !MuteStore.hiddenTag(it.tag) }?.let { info ->
                                    item(key = "tag-info", span = StaggeredGridItemSpan.FullLine) {
                                        TagInfoCard(
                                            info = info,
                                            favorite = tagFavorites.contains(info.tag),
                                            onToggleFavorite = { tagFavorites.toggle(info.tag) },
                                            onPickTag = { tag ->
                                                val token = SearchQuery.tagToken(tag)
                                                SearchSession.query = token
                                                doSearch(token)
                                            },
                                        )
                                    }
                                }
                                items(shown, key = { it.id }) { illust ->
                                    IllustTile(
                                        illust = illust,
                                        favorites = favorites,
                                        onClick = { selection.onTap(illust) { onOpenDetail(illust) } },
                                        selectionMode = selection.editing,
                                        selected = illust.id in selection.selectedIds,
                                        onLongClick = { selection.onLongPress(illust) },
                                    )
                                }
                                item(key = "tail", span = StaggeredGridItemSpan.FullLine) {
                                    SearchResultTail(
                                        loadingMore = loadingMore,
                                        endReached = SearchSession.endReached,
                                        endText = endText,
                                        failed = loadMoreFailed,
                                        onLoadMore = { loadMore() },
                                    )
                                }
                            }
                        }
                    }
                }
            },
            headerOverlay = { _, backdrop ->
                // 共用二级页的滚动阈值与弹簧，只读取当前显示的列表，避免切类型后沿用上一页的状态。
                val threshold = with(density) { TopBarMaterialThreshold.toPx() }
                val material = rememberTopBarMaterialState {
                    val activeList = when {
                        loading || SearchSession.error != null -> return@rememberTopBarMaterialState false
                        !SearchSession.searched -> tagListState
                        SearchSession.searchType == 1 && AuthManager.isLoggedIn -> {
                            if (users.isEmpty()) return@rememberTopBarMaterialState false
                            userListState
                        }
                        SearchSession.searchType == 2 -> {
                            if (novels.isEmpty()) return@rememberTopBarMaterialState false
                            novelListState
                        }
                        shown.isEmpty() ->
                            return@rememberTopBarMaterialState false
                        searchGridColumns(AppSettings.gridColumns, isPhoneLandscape) <= 1 -> listState
                        else ->
                            return@rememberTopBarMaterialState gridState.firstVisibleItemIndex > 0 ||
                                gridState.firstVisibleItemScrollOffset > threshold
                    }
                    activeList.firstVisibleItemIndex > 0 || activeList.firstVisibleItemScrollOffset > threshold
                }
                val actionAlpha = material.alpha().coerceIn(0f, 1f)
                // 顶栏两行：搜索 / 类型。模糊只由 DetailPageBackdrop 的 headerBlur 出一层，
                // 这里不再叠第二条渐进模糊，否则两层叠色会发灰发脏。
                // NexioUI 0.1.13 起，间距 8dp 内的玻璃控件会融球粘连；搜索页头部这几个控件刚好都挨着 8dp，
                // 这里单独分组关掉融球，保持搜索框 / 返回 / 筛选 / 类型切换各自独立的胶囊。
                if (selection.editing) {
                    // 编辑态头部：取消 / 已选计数 / 全选，替换搜索框与类型分段（避免编辑中途改搜索词 / 筛选）
                    IllustEditHeader(
                        count = selectedWorks.size,
                        allSelected = selection.allSelected(shown),
                        onCancel = selection::exit,
                        onToggleAll = { selection.toggleAll(shown) },
                        modifier = Modifier
                            .fillMaxWidth()
                            // 编辑头替换原搜索头部后要重新量高度：topInset 与顶栏渐进模糊都读它
                            .onSizeChanged { headerHeightPx = it.height }
                            .padding(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 8.dp),
                    )
                } else {
                    GlassMeltGroup(
                        modifier = Modifier.fillMaxWidth(),
                        config = GlassMeltConfig(enabled = false),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .onSizeChanged { headerHeightPx = it.height },
                        ) {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 16.dp, top = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    IconButton(
                                        onClick = {
                                            showFilter = false
                                            onBack()
                                        },
                                        backdrop = backdrop,
                                        icon = NexioIcons.ChevronBackward,
                                        contentDescription = "返回",
                                        performHapticFeedback = false,
                                        buttonHeight = 40.dp,
                                        iconSize = (24f - 3f * actionAlpha).dp,
                                        iconOffset = DpOffset((-1).dp, 0.dp),
                                        backdropAlpha = actionAlpha,
                                        shadowAlpha = actionAlpha,
                                    )
                                    SearchBar(
                                        inputField = {
                                            InputField(
                                                query = SearchSession.query,
                                                onQueryChange = { text ->
                                                    // SearchBar 收起时会主动清空输入，别让它把保存的词也抹掉
                                                    if (!(text.isEmpty() && !expanded)) {
                                                        editing = text.isNotBlank()
                                                        SearchSession.query = text
                                                        // 点输入框里的清除叉＝回到标签墙
                                                        if (text.isBlank()) {
                                                            jobs.cancel()
                                                            loading = false
                                                            loadingMore = false
                                                            tagInfo = null
                                                            SearchSession.resetResults()
                                                        }
                                                    }
                                                },
                                                onSearch = { doSearch(it) },
                                                expanded = expanded,
                                                onExpandedChange = {
                                                    expanded = it
                                                    showFilter = false
                                                },
                                                label = "关键词 / #标签 / PID",
                                                // 输入框自带的清除叉已经由右侧水滴取消键代替，这里不再重复显示
                                                trailingIcon = {},
                                                backdrop = backdrop,
                                                backdropAlpha = 1f,
                                                shadowAlpha = 1f,
                                            )
                                        },
                                        onExpandedChange = {
                                            expanded = it
                                            showFilter = false
                                        },
                                        expanded = expanded,
                                        actionIcon = NexioIcons.Basic.Close,
                                        onActionClick = { cancelSearchInput() },
                                        backdrop = backdrop,
                                        // 与输入框同一份材质透明度，玻璃水滴与投影随材质一起生效
                                        backdropAlpha = 1f,
                                        // 右侧给筛选圆留位，搜索框不会钻到它下面
                                        modifier = Modifier.weight(1f).padding(end = 62.dp),
                                    )
                                }
                                // 类型切换：照 pixiv 官方 App 的顺序 —— 插画·漫画 / 小说 / 用户
                                SegmentedControl(
                                    options = listOf("插画·漫画", "小说", "用户"),
                                    selectedIndex = when (SearchSession.searchType) {
                                        2 -> 1
                                        1 -> 2
                                        else -> 0
                                    },
                                    selectOnPress = true,
                                    onSelect = { index ->
                                        val type = when (index) {
                                            0 -> 0
                                            1 -> 2
                                            else -> 1
                                        }
                                        showFilter = false
                                        editing = false
                                        if (type != SearchSession.searchType) {
                                            SearchSession.searchType = type
                                            if (SearchSession.searched && SearchSession.lastQuery.isNotBlank()) {
                                                doSearch(SearchSession.lastQuery)
                                            }
                                        }
                                    },
                                    backdrop = backdrop,
                                    surfaceAlpha = actionAlpha,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 4.dp),
                                )
                            }
                            // 保留原筛选浮层锚点，圆底和图标缩放跟随返回键。
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(top = 8.dp, end = 12.dp)
                                    .size(42.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                IconButton(
                                    onClick = {
                                        editing = false
                                        showFilter = true
                                    },
                                    backdrop = backdrop,
                                    icon = NexioIcons.Filter,
                                    contentDescription = "筛选",
                                    buttonHeight = 40.dp,
                                    iconSize = (24f - 3f * actionAlpha).dp,
                                    backdropAlpha = actionAlpha,
                                    shadowAlpha = actionAlpha,
                                )
                                SearchFilterMenu(
                                    show = showFilter,
                                    backdrop = backdrop,
                                    sortMode = sortMode,
                                    novelMode = novelCategory,
                                    r18Only = AppSettings.r18Only,
                                    onR18Only = { value ->
                                        showFilter = false
                                        if (!AuthManager.isLoggedIn) {
                                            android.widget.Toast.makeText(
                                                context,
                                                I18n.t("登录后才能只看 R-18 喵"),
                                                android.widget.Toast.LENGTH_SHORT,
                                            ).show()
                                        } else {
                                            AppSettings.updateR18Only(value)
                                            rerunSearch()
                                        }
                                    },
                                    onShowChange = { showFilter = it },
                                    onSort = { value ->
                                        showFilter = false
                                        AppSettings.updateSearchSort(value)
                                        rerunSearch()
                                    },
                                    onMinBookmarks = { value ->
                                        showFilter = false
                                        AppSettings.updateMinBookmarks(value)
                                        rerunSearch()
                                    },
                                    onMinViews = { value ->
                                        showFilter = false
                                        AppSettings.updateMinViews(value)
                                        rerunSearch()
                                    },
                                    onPeriod = { value ->
                                        showFilter = false
                                        AppSettings.updateSearchPeriod(value)
                                        rerunSearch()
                                    },
                                    onRefresh = {
                                        showFilter = false
                                        refreshResults()
                                    },
                                )
                            }
                        }
                    }
                }
            },
        )
    }
}

/** 时间范围选项文案，菜单收起态也用它当摘要。 */
private fun periodLabel(period: Int): String = when (period) {
    SearchPeriod.WEEK -> "最近一周"
    SearchPeriod.MONTH -> "最近一月"
    SearchPeriod.YEAR -> "最近一年"
    else -> "全部时间"
}

/**
 * 搜索筛选菜单：顶栏图标点开走 OverlayDropdownPopup 的窗口层弹层。
 *
 * 不用 MorphDropdownMenu —— 它是「按钮自己长成面板」，绘制能溢出 42dp 壳、点击却只落在壳里；
 * OverlayDropdownPopup 自带锚点定位、点空白关闭、限高滚动和二级子菜单。
 */
@Composable
private fun SearchFilterMenu(
    show: Boolean,
    backdrop: GlassBackdrop,
    sortMode: Int,
    /** 小说分类：排序与时间范围照常生效，收藏筛选 / 浏览筛选只给插画用，不显示。 */
    novelMode: Boolean = false,
    /** 仅显示 R-18 快捷开关（全局记住，列表和搜索里只留下 R-18）。 */
    r18Only: Boolean = false,
    onR18Only: (Boolean) -> Unit = {},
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
                    text = "热门排序",
                    summary = "每台设备 5 小时 5 次",
                    selected = sortMode == 0,
                    onClick = { onSort(0) },
                ),
            )
            add(
                DropdownItem(
                    text = "仅显示 R-18",
                    summary = when {
                        !AuthManager.isLoggedIn -> "登录后才能用"
                        r18Only -> "已开启 · 只留下 R-18"
                        else -> "关"
                    },
                    selected = r18Only,
                    onClick = { onR18Only(!r18Only) },
                ),
            )
            if (AuthManager.isLoggedIn && !novelMode) {
                add(
                    DropdownItem(
                        text = "收藏筛选",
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
                        text = "浏览筛选",
                        summary = if (AppSettings.minViews > 0) "≥ ${AppSettings.minViews}" else "不限",
                        children = listOf(0, 1000, 5000, 10000).map { value ->
                            DropdownItem(
                                text = if (value == 0) "不限" else "$value+",
                                selected = AppSettings.minViews == value,
                                onClick = { onMinViews(value) },
                            )
                        },
                    ),
                )
            }
            add(
                DropdownItem(
                    text = "时间范围",
                    summary = periodLabel(AppSettings.searchPeriod),
                    children = listOf("全部时间", "最近一周", "最近一月", "最近一年")
                        .mapIndexed { index, label ->
                            DropdownItem(
                                text = label,
                                selected = AppSettings.searchPeriod == index,
                                onClick = { onPeriod(index) },
                            )
                        },
                ),
            )
            add(DropdownItem(text = "刷新当前结果", onClick = onRefresh))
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
private fun SearchResultTail(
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
            failed -> FlatTextButton(text = "加载失败，点此重试", onClick = onLoadMore)
            !endReached -> NexioText(
                text = "继续上滑加载更多",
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

private class SearchJobs {
    var search: Job? = null
    var more: Job? = null
    var info: Job? = null

    fun cancel() {
        search?.cancel()
        more?.cancel()
        info?.cancel()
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
private fun TagSuggestions(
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
private fun BorrowFallbackNotice(text: String) {
    NexioText(
        text = text,
        style = NexioTheme.textStyles.footnote2,
        color = NexioTheme.colorScheme.onSurfaceVariant,
    )
}

/** 热门排序的借号上限提示：每台设备 5 小时 5 次，用完自动退回热门预览。 */
@Composable
private fun BorrowLimitNote() {
    NexioText(
        text = com.nexio.pixiv.data.I18n.t("热门搜索每台设备 5 小时可借 5 次，用完先显示热门预览（前 30 条）喵"),
        style = NexioTheme.textStyles.footnote2,
        color = NexioTheme.colorScheme.onSurfaceVariant,
    )
}
