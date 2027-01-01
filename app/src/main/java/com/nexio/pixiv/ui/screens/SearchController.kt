package com.nexio.pixiv.ui.screens

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import ceui.pixiv.nana7mi.session.AcquireResult
import ceui.pixiv.nana7mi.session.FallbackReason
import ceui.pixiv.nana7mi.session.PaginationEndReason
import ceui.pixiv.nana7mi.session.SearchCacheKind
import com.nexio.pixiv.R
import com.nexio.pixiv.data.Analytics
import com.nexio.pixiv.data.AppSettings
import com.nexio.pixiv.data.AuthManager
import com.nexio.pixiv.data.ContentFilter
import com.nexio.pixiv.data.ErrorText
import com.nexio.pixiv.data.FeatureLog
import com.nexio.pixiv.data.I18n.t
import com.nexio.pixiv.data.Illust
import com.nexio.pixiv.data.MuteStore
import com.nexio.pixiv.data.PixShaftApi
import com.nexio.pixiv.data.PixivRepository
import com.nexio.pixiv.data.PixivUrls
import com.nexio.pixiv.data.PixivUser
import com.nexio.pixiv.data.PremiumBorrowManager
import com.nexio.pixiv.data.RecommendedTag
import com.nexio.pixiv.data.SearchHistory
import com.nexio.pixiv.data.SearchInputPolicy
import com.nexio.pixiv.data.SearchPeriod
import com.nexio.pixiv.data.SearchQuery
import com.nexio.pixiv.data.SearchTarget
import com.nexio.pixiv.data.TagInfo
import com.nexio.pixiv.data.UserBatch
import com.nexio.pixiv.ui.PagedItems
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

/** 未登录时标签墙的固定热门标签。 */
internal val FallbackTags = listOf(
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
internal val FallbackNovelTags = listOf(
    "オリジナル小説",
    "短編",
    "恋愛",
    "異世界",
    "ファンタジー",
    "日常",
    "猫",
    "百合",
)

/** 标签墙一次拉多少个（一屏 8 个）。 */
private const val TAG_WALL_SIZE = 8

/** 借号降级原因 → 一句轻提示（普通文字，不打扰搜索）。 */
internal fun borrowFallbackText(reason: FallbackReason): String = when {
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
internal fun borrowPaginationEndedText(reason: PaginationEndReason): String = when (reason) {
    PaginationEndReason.RENEWAL_FAILED -> "借号会话续期或额度受限，已保留当前结果，重新搜索可再试喵"
    PaginationEndReason.ALREADY_LOST -> "借号会话已失效，已保留当前结果，重新搜索可继续查看完整热度喵"
}

/** 搜索在途协程：首屏 / 翻页 / 词条查询，换词或取消时一起停掉。 */
internal class SearchJobs {
    var search: Job? = null
    var more: Job? = null
    var info: Job? = null

    fun cancel() {
        search?.cancel()
        more?.cancel()
        info?.cancel()
    }
}

/**
 * 搜索流程：执行搜索、翻页、借号会话 / 遥测、标签墙与推荐用户加载。
 *
 * 从界面代码里独立出来：界面只读这里暴露的 Compose 状态、调方法；
 * 网络请求、结果去重、借号降级提示都在这里完成。
 *
 * @param onOpenDetail 纯数字关键词（PID）直接开详情页
 * @param onStartSearch 界面收起输入框、清掉焦点
 */
internal class SearchController(
    private val scope: CoroutineScope,
    private val repository: PixivRepository,
    private val history: SearchHistory,
    private val onOpenDetail: (Illust) -> Unit,
    private val onStartSearch: () -> Unit,
) {
    private val jobs = SearchJobs()
    private var coverFillJob: Job? = null
    private var novelCoverFillJob: Job? = null

    var loading by mutableStateOf(false)
        private set
    var loadingMore by mutableStateOf(false)
        private set
    var loadMoreFailed by mutableStateOf(false)
        private set

    /** 插画 / 漫画标签墙。 */
    var tags by mutableStateOf<List<RecommendedTag>>(emptyList())
        private set

    /** 小说分类自己的热门标签墙（和插画分开拉，切到小说才加载）。 */
    var novelTags by mutableStateOf<List<RecommendedTag>>(emptyList())
        private set

    /** 当前搜索词的标签信息（pixpedia 词条），没有词条为 null。 */
    var tagInfo by mutableStateOf<TagInfo?>(null)
        private set

    /** 「用户」分类还没搜过时展示官方同款「推荐用户」（按账号口味，v1/user/recommended）。 */
    private val recUserPages = PagedItems(PixivUser::userId)
    val recUsers: List<PixivUser> get() = recUserPages.items
    var recUsersLoading by mutableStateOf(false)
        private set
    var recUsersEnd by mutableStateOf(false)
        private set
    private var recUsersNext: String? = null
    var recUsersLoaded by mutableStateOf(false)
        private set
    var tagsPending by mutableStateOf(true)
        private set
    var novelTagsPending by mutableStateOf(true)
        private set

    /** 标签墙：没拉过才拉；登录走官方推荐标签，未登录用固定标签。 */
    fun ensureTagWall(novel: Boolean) {
        if (novel) {
            if (novelTags.isNotEmpty()) return
            novelTagsPending = true
            scope.launch {
                novelTags = if (AuthManager.isLoggedIn) {
                    runCatching { repository.recommendedTags(TAG_WALL_SIZE, novel = true) }.getOrDefault(emptyList())
                } else {
                    runCatching { repository.fallbackTags(TAG_WALL_SIZE, novel = true) }.getOrElse {
                        FallbackNovelTags.map { RecommendedTag(it, "", 0) }
                    }
                }
                novelTagsPending = false
                scheduleCoverFill(novel)
            }
        } else {
            if (tags.isNotEmpty()) return
            tagsPending = true
            scope.launch {
                tags = if (AuthManager.isLoggedIn) {
                    runCatching { repository.recommendedTags(TAG_WALL_SIZE) }.getOrDefault(emptyList())
                } else {
                    // 未登录没有官方标签接口，用固定标签各取一张搜索结果首图当缩略图
                    runCatching { repository.fallbackTags(TAG_WALL_SIZE) }.getOrElse {
                        FallbackTags.map { RecommendedTag(it, "", 0) }
                    }
                }
                tagsPending = false
                scheduleCoverFill(novel = false)
            }
        }
    }

    /** 首屏封面偶发被限流拉空：停几秒后只对空的那几格低并发补一轮。 */
    private fun scheduleCoverFill(novel: Boolean) {
        val current = if (novel) novelTags else tags
        if (current.isEmpty() || current.none { it.thumbUrl.isEmpty() }) return
        val previous = if (novel) novelCoverFillJob else coverFillJob
        previous?.cancel()
        val launched = scope.launch {
            delay(3500)
            val source = if (novel) novelTags else tags
            if (source.isEmpty() || source.none { it.thumbUrl.isEmpty() }) return@launch
            val filled = runCatching { repository.fillTagCovers(source, novel = novel) }.getOrDefault(source)
            if (filled.any { it.thumbUrl.isNotEmpty() }) {
                if (novel) novelTags = filled else tags = filled
            }
        }
        if (novel) novelCoverFillJob = launched else coverFillJob = launched
    }

    /** 推荐用户：切到「用户」分类且还没搜过时拉一次；登录后才有。 */
    fun ensureRecommendedUsers() {
        if (SearchSession.searchType != 1 || SearchSession.searched || !AuthManager.isLoggedIn) return
        if (recUsersLoaded || recUsersLoading) return
        recUsersLoading = true
        scope.launch {
            val batch = runCatching { repository.recommendedUsers() }.getOrDefault(UserBatch(emptyList(), null))
            recUserPages.replace(batch.users, keepAsIs = true)
            recUsersNext = batch.nextUrl
            recUsersEnd = batch.nextUrl == null
            recUsersLoaded = true
            recUsersLoading = false
        }
    }

    /** 推荐用户触底续页。 */
    fun loadMoreRecommendedUsers() {
        if (SearchSession.searchType != 1 || SearchSession.searched) return
        val cursor = recUsersNext ?: return
        if (recUsersLoading || recUsersEnd) return
        recUsersLoading = true
        scope.launch {
            val batch = runCatching { repository.recommendedUsers(cursor) }.getOrDefault(UserBatch(emptyList(), null))
            recUserPages.append(batch.users)
            recUsersNext = batch.nextUrl?.takeIf { it != cursor }
            if (recUsersNext == null) recUsersEnd = true
            recUsersLoading = false
        }
    }

    fun doSearch(word: String, bypassCache: Boolean = false) {
        val w = word.trim()
        if (w.isEmpty()) return
        val parsed = SearchQuery.parse(w)
        if (parsed.isEmpty) {
            jobs.cancel()
            coverFillJob?.cancel()
            novelCoverFillJob?.cancel()
            onStartSearch()
            loading = false
            loadingMore = false
            SearchSession.error = t(R.string.local_ui_0116)
            SearchSession.searched = true
            SearchSession.resultPages.clear()
            SearchSession.users = emptyList()
            SearchSession.novelPages.clear()
            SearchSession.endReached = true
            return
        }
        jobs.cancel()
        coverFillJob?.cancel()
        novelCoverFillJob?.cancel()
        loadingMore = false
        loadMoreFailed = false
        onStartSearch()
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
        // 纯数字关键词且够长：当作作品 PID，直接开详情页（画师 / 小说模式除外，与检索范围无关）。
        val pid = SearchInputPolicy.pidSearchId(parsed)
        if (!wantUser && !wantNovel && pid != null) {
            loading = true
            SearchSession.resetResults()
            jobs.search = scope.launch {
                val illust = try {
                    repository.illustDetail(pid)
                } catch (cancel: CancellationException) {
                    throw cancel
                } catch (_: Exception) {
                    null
                }
                ensureActive()
                loading = false
                when {
                    illust == null -> SearchSession.error = t(R.string.local_ui_0080).format(w)
                    MuteStore.hidden(illust.id, illust.userId, illust.tags) -> SearchSession.error = t(R.string.this_work_muted_this_device)
                    else -> onOpenDetail(illust)
                }
            }
            return
        }
        val tagScope = SearchTarget.fromId(AppSettings.searchTarget) == SearchTarget.PARTIAL_TAG ||
            SearchTarget.fromId(AppSettings.searchTarget) == SearchTarget.EXACT_TAG
        val infoTag = when {
            wantUser || wantNovel -> null
            parsed.isTagOnly && parsed.tags.size == 1 -> parsed.tags.first()
            tagScope && parsed.isKeywordOnly && parsed.keywords.size == 1 -> parsed.keywords.first()
            else -> null
        }
        if (infoTag != null) {
            jobs.info = scope.launch {
                val info = runCatching { repository.tagInfo(infoTag) }.getOrNull()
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
        SearchSession.resultPages.clear()
        SearchSession.novelPages.clear()
        jobs.search = scope.launch {
            // 小说走独立接口：支持排序 / 时间范围 / 借号热度，但还没有收藏数、浏览量筛选
            if (wantNovel) {
                val sort = AppSettings.searchSort
                val range = SearchPeriod.range(AppSettings.searchPeriod)
                // 只要是已登录的热门排序就准备隔离会话，实际是否借号由仓库在刷新最新会员状态后再决定，
                // 避免会员刚过期时因旧缓存仍为 true 而错过借号；R-18 口径不借号（共享缓存和借来账号都不受本机设置控制）。
                val r18Wanted = ContentFilter.r18Wanted()
                val activeBorrowSession = if (sort == 0 && AuthManager.isLoggedIn && AuthManager.userId > 0L && !r18Wanted) {
                    PremiumBorrowManager.newSession()
                } else {
                    null
                }
                val activeBorrowTelemetry = if (activeBorrowSession != null) {
                    PremiumBorrowManager.beginTelemetryFlow(
                        requesterUid = AuthManager.userId,
                        contentType = SearchCacheKind.NOVEL,
                        query = PixivUrls.novelSearchParams(w, SearchTarget.fromId(AppSettings.searchTarget)).first,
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
                        searchTarget = SearchTarget.fromId(AppSettings.searchTarget),
                        borrowSession = activeBorrowSession,
                        borrowTelemetry = activeBorrowTelemetry,
                        onBorrowFallback = { reason ->
                            val notice = borrowFallbackText(reason)
                            launch { SearchSession.borrowFallbackNotice = notice }
                        },
                        onBorrowPaginationEnded = { reason ->
                            val notice = borrowPaginationEndedText(reason)
                            launch {
                                SearchSession.borrowPaginationEnded = true
                                SearchSession.borrowFallbackNotice = notice
                            }
                        },
                        bypassCache = bypassCache,
                    )
                }.onSuccess { batch ->
                    ensureActive()
                    SearchSession.novelPages.replace(batch.items)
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
                    val avatarSlots = Semaphore(4)
                    val withAvatars = coroutineScope {
                        artists.map { artist ->
                            async {
                                avatarSlots.withPermit { artist.copy(avatarUrl = repository.userAvatar(artist.id)) }
                            }
                        }.awaitAll()
                    }
                    ensureActive()
                    SearchSession.topicArtists = withAvatars
                }
            } else {
                // 只要是已登录的热门排序就准备隔离会话，实际是否借号由仓库在刷新最新会员状态后再决定，
                // 避免会员刚过期时因旧缓存仍为 true 而错过借号；R-18 口径不借号（共享缓存和借来账号都不受本机设置控制）。
                val r18Wanted = ContentFilter.r18Wanted()
                val activeBorrowSession = if (sort == 0 && AuthManager.isLoggedIn && AuthManager.userId > 0L && !r18Wanted) {
                    PremiumBorrowManager.newSession()
                } else {
                    null
                }
                val activeBorrowTelemetry = if (activeBorrowSession != null) {
                    PremiumBorrowManager.beginTelemetryFlow(
                        requesterUid = AuthManager.userId,
                        contentType = SearchCacheKind.ILLUST,
                        query = PixivUrls.illustSearchParams(w, SearchTarget.fromId(AppSettings.searchTarget)).first,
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
                        searchTarget = SearchTarget.fromId(AppSettings.searchTarget),
                        borrowSession = activeBorrowSession,
                        borrowTelemetry = activeBorrowTelemetry,
                        onBorrowFallback = { reason ->
                            val notice = borrowFallbackText(reason)
                            launch { SearchSession.borrowFallbackNotice = notice }
                        },
                        onBorrowPaginationEnded = { reason ->
                            val notice = borrowPaginationEndedText(reason)
                            launch {
                                SearchSession.borrowPaginationEnded = true
                                SearchSession.borrowFallbackNotice = notice
                            }
                        },
                        bypassCache = bypassCache,
                    )
                }.onSuccess { batch ->
                    ensureActive()
                    SearchSession.resultPages.replace(batch.items, keepAsIs = true)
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

    /** 搜索栏右侧取消键：退出输入、清掉当前搜索词并回到标签墙。 */
    fun cancelSearchInput() {
        jobs.cancel()
        coverFillJob?.cancel()
        novelCoverFillJob?.cancel()
        loading = false
        loadingMore = false
        loadMoreFailed = false
        tagInfo = null
        if (SearchSession.query.isNotEmpty()) SearchSession.query = ""
        SearchSession.resetResults()
    }

    /** 输入框里的清除叉：停止在途请求并回到标签墙。 */
    fun clearInput() {
        jobs.cancel()
        coverFillJob?.cancel()
        novelCoverFillJob?.cancel()
        loading = false
        loadingMore = false
        tagInfo = null
        SearchSession.resetResults()
    }

    /** 排序 / 时间 / 筛选变了就重跑同一次搜索；现读设置，避免拿到旧值。 */
    fun rerunSearch() {
        val word = SearchSession.lastQuery.ifBlank { SearchSession.query }
        if (SearchSession.searched && word.isNotBlank()) doSearch(word)
    }

    /** 菜单里的「刷新当前结果」：搜过就重搜，没搜过就重拉一遍标签墙。 */
    fun refreshResults(novelCategory: Boolean) {
        if (SearchSession.searched && SearchSession.lastQuery.isNotBlank()) {
            // 用户主动点击「刷新当前结果」时跳过共享搜索缓存，拉取最新一页
            doSearch(SearchSession.lastQuery, bypassCache = true)
        } else {
            scope.launch {
                if (novelCategory) {
                    novelTags = if (AuthManager.isLoggedIn) {
                        runCatching { repository.recommendedTags(TAG_WALL_SIZE, novel = true) }.getOrDefault(emptyList())
                    } else {
                        runCatching { repository.fallbackTags(TAG_WALL_SIZE, novel = true) }.getOrElse {
                            FallbackNovelTags.map { RecommendedTag(it, "", 0) }
                        }
                    }
                } else {
                    tags = if (AuthManager.isLoggedIn) {
                        runCatching { repository.recommendedTags(TAG_WALL_SIZE) }.getOrDefault(emptyList())
                    } else {
                        runCatching { repository.fallbackTags(TAG_WALL_SIZE) }.getOrElse {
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
                        searchTarget = SearchTarget.fromId(AppSettings.searchTarget),
                        startNextUrl = SearchSession.nextUrl,
                        // 翻页复用同一次搜索的借号会话与遥测流
                        borrowSession = if (sort == 0) SearchSession.borrowSession else null,
                        borrowTelemetry = if (sort == 0) SearchSession.borrowTelemetry else null,
                        onBorrowPaginationEnded = { reason ->
                            val notice = borrowPaginationEndedText(reason)
                            launch {
                                SearchSession.borrowPaginationEnded = true
                                SearchSession.borrowFallbackNotice = notice
                            }
                        },
                    )
                    ensureActive()
                    SearchSession.novelPages.append(batch.items)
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
                        searchTarget = SearchTarget.fromId(AppSettings.searchTarget),
                        startNextUrl = SearchSession.nextUrl,
                        // 翻页复用同一次搜索的借号会话与遥测流
                        borrowSession = if (sort == 0) SearchSession.borrowSession else null,
                        borrowTelemetry = if (sort == 0) SearchSession.borrowTelemetry else null,
                        onBorrowPaginationEnded = { reason ->
                            val notice = borrowPaginationEndedText(reason)
                            launch {
                                SearchSession.borrowPaginationEnded = true
                                SearchSession.borrowFallbackNotice = notice
                            }
                        },
                    )
                    ensureActive()
                    SearchSession.resultPages.append(batch.items)
                    SearchSession.page = batch.nextPage
                    SearchSession.nextUrl = batch.nextUrl
                    SearchSession.usedBorrow = SearchSession.usedBorrow || batch.borrowed
                    if (batch.endReached) SearchSession.endReached = true
                }
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (_: Exception) {
                ensureActive()
                loadMoreFailed = true
            } finally {
                if (coroutineContext[Job]?.isActive == true) loadingMore = false
            }
        }
    }
}
