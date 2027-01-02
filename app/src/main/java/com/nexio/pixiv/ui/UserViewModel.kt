package com.nexio.pixiv.ui

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nexio.pixiv.R
import com.nexio.pixiv.data.AuthManager
import com.nexio.pixiv.data.DownloadQueue
import com.nexio.pixiv.data.ErrorText
import com.nexio.pixiv.data.HistoryKind
import com.nexio.pixiv.data.HistoryStore
import com.nexio.pixiv.data.I18n.t
import com.nexio.pixiv.data.Illust
import com.nexio.pixiv.data.Novel
import com.nexio.pixiv.data.PixivRepository
import com.nexio.pixiv.data.PixivUser
import com.nexio.pixiv.data.UserMangaSeries
import com.nexio.pixiv.data.UserNovelSeries
import com.nexio.pixiv.data.UserNovelsAppApi
import com.nexio.pixiv.data.UserProfile
import com.nexio.pixiv.data.UserProfileCatalog
import com.nexio.pixiv.data.UserRelationKind
import com.nexio.pixiv.data.UserRequestPlan
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

/** 画师主页分页类型（按内容完整顺序排列：插画 · 漫画 · 漫画系列 · 小说 · 小说系列 · 收藏 · 约稿 · 资料）。 */
internal enum class UserTab {
    ILLUST,
    MANGA,
    MANGA_SERIES,
    NOVEL,
    NOVEL_SERIES,
    BOOKMARKS,
    REQUESTS,
    PROFILE,
}

/** 根据画师各类内容数量决定显示哪些分页（纯函数，可直接 JVM 单测）。 */
internal fun resolveUserTabs(
    illustCount: Int,
    mangaCount: Int,
    mangaSeriesCount: Int,
    novelCount: Int,
    novelSeriesCount: Int,
    isAcceptRequest: Boolean,
    profileReady: Boolean,
): List<UserTab> {
    if (!profileReady) return listOf(UserTab.ILLUST, UserTab.BOOKMARKS, UserTab.PROFILE)
    val tabs = ArrayList<UserTab>(8)
    if (illustCount > 0) tabs += UserTab.ILLUST
    if (mangaCount > 0) tabs += UserTab.MANGA
    if (mangaSeriesCount > 0) tabs += UserTab.MANGA_SERIES
    if (novelCount > 0) tabs += UserTab.NOVEL
    if (novelSeriesCount > 0) tabs += UserTab.NOVEL_SERIES
    tabs += UserTab.BOOKMARKS
    if (isAcceptRequest) tabs += UserTab.REQUESTS
    tabs += UserTab.PROFILE
    return tabs
}

/** 未手动切过分页时的默认落点：有作品优先落在首类作品，无作品有公开收藏落收藏，否则落资料。 */
internal fun pickInitialUserTab(
    tabs: List<UserTab>,
    publicBookmarkCount: Int,
    isLoggedIn: Boolean,
): UserTab = listOf(UserTab.ILLUST, UserTab.MANGA, UserTab.NOVEL).firstOrNull { it in tabs }
    ?: if (publicBookmarkCount > 0 && isLoggedIn && UserTab.BOOKMARKS in tabs) UserTab.BOOKMARKS else UserTab.PROFILE

/** 单条分页列表的状态容器：首屏加载、翻页、失败重试、游标与网页 ID 索引都在内部维护。 */
@Stable
internal class UserFeedState<T>(
    private val pages: PagedItems<T>,
) {
    val items: List<T> get() = pages.items
    var loaded by mutableStateOf(false)
    var loading by mutableStateOf(false)
    var loadingMore by mutableStateOf(false)
    var failed by mutableStateOf(false)
    var endReached by mutableStateOf(false)
    var nextUrl: String? = null
    var webMode: Boolean = false
    var webCursor: Int = 0
    var webIds: List<Long> = emptyList()
    var job: Job? = null

    fun cancelJob() {
        job?.cancel()
        job = null
        loading = false
        loadingMore = false
    }

    fun reset() {
        cancelJob()
        pages.clear()
        loaded = false
        failed = false
        endReached = false
        nextUrl = null
        webMode = false
        webCursor = 0
        webIds = emptyList()
    }

    fun replace(items: List<T>, next: String?, keepAsIs: Boolean = false) {
        pages.replace(items, keepAsIs = keepAsIs)
        nextUrl = next
        endReached = next == null
        loaded = true
        failed = false
    }

    fun append(items: List<T>, next: String?) {
        pages.append(items)
        nextUrl = next
        endReached = next == null
        failed = false
    }
}

/**
 * 画师主页数据：合并 app-api `/v2/user/detail` 与网页 `ajax/user/{id}?full=1` 及 `profile/all`，
 * 各内容分页（插画 / 漫画 / 漫画系列 / 小说 / 小说系列 / 公开收藏 / 约稿 / 资料与相关画师）按需懒加载。
 */
internal class UserViewModel(
    private val userId: Long,
    private val repository: PixivRepository = PixivRepository(),
) : ViewModel() {

    var profile by mutableStateOf<UserProfile?>(null)
        private set
    var catalog by mutableStateOf<UserProfileCatalog?>(null)
        private set
    var profileLoading by mutableStateOf(true)
        private set
    var refreshing by mutableStateOf(false)
        private set

    /** 正在把画师全部作品批量加入下载队列。 */
    var downloadingAll by mutableStateOf(false)
        private set

    var error by mutableStateOf<String?>(null)
        private set

    var visibleTabs by mutableStateOf(listOf(UserTab.ILLUST, UserTab.BOOKMARKS, UserTab.PROFILE))
        private set
    var tabCounts by mutableStateOf<Map<UserTab, Int>>(emptyMap())
        private set
    var activeTab by mutableStateOf(UserTab.ILLUST)
        private set

    /** 收藏分页的子分类：0 = 插画·漫画，1 = 小说。 */
    var bookmarkKind by mutableIntStateOf(0)
        private set

    val illustFeed = UserFeedState(rankedIllustPages())
    val mangaFeed = UserFeedState(rankedIllustPages())
    val mangaSeriesFeed = UserFeedState(PagedItems(UserMangaSeries::id))
    val novelFeed = UserFeedState(PagedItems(Novel::id))
    val novelSeriesFeed = UserFeedState(PagedItems(UserNovelSeries::id))
    val bookmarkIllustFeed = UserFeedState(rankedIllustPages())
    val bookmarkNovelFeed = UserFeedState(PagedItems(Novel::id))

    var requestPlans by mutableStateOf<List<UserRequestPlan>>(emptyList())
        private set
    var requestsLoaded by mutableStateOf(false)
        private set
    var requestsLoading by mutableStateOf(false)
        private set
    var requestsFailed by mutableStateOf(false)
        private set

    var relatedArtists by mutableStateOf<List<PixivUser>>(emptyList())
        private set
    var relatedLoaded by mutableStateOf(false)
        private set
    var relatedLoading by mutableStateOf(false)
        private set
    var relatedFailed by mutableStateOf(false)
        private set

    /** 各分类汇总数量（综合 app-api 与网页目录索引）。 */
    var illustCount by mutableIntStateOf(0)
        private set
    var mangaCount by mutableIntStateOf(0)
        private set
    var novelCount by mutableIntStateOf(0)
        private set
    var mangaSeriesCount by mutableIntStateOf(0)
        private set
    var novelSeriesCount by mutableIntStateOf(0)
        private set
    var totalWorks by mutableIntStateOf(0)
        private set

    private var userInteractedWithTabs = false
    private var generation = 0
    private var lastAuthState = AuthManager.isLoggedIn to AuthManager.userId
    private var profileJob: Job? = null
    private var requestsJob: Job? = null
    private var relatedJob: Job? = null

    init {
        load()
    }

    /** 登录或切换账号后重新拉取画师详情与当前分页，避免保留退出前的匿名空态。 */
    fun onAuthChanged(loggedIn: Boolean, authUid: Long) {
        val current = loggedIn to authUid
        if (current == lastAuthState) return
        lastAuthState = current
        load()
    }

    fun selectTab(tab: UserTab) {
        if (tab !in visibleTabs) return
        userInteractedWithTabs = true
        if (activeTab == tab) return
        activeTab = tab
        ensureTabLoaded(tab)
    }

    fun selectBookmarkKind(kind: Int) {
        val target = kind.coerceIn(0, 1)
        if (bookmarkKind == target) return
        bookmarkKind = target
        if (activeTab == UserTab.BOOKMARKS) {
            if (target == 0) ensureBookmarkIllustsLoaded() else ensureBookmarkNovelsLoaded()
        }
    }

    fun load() {
        val gen = ++generation
        resetAllFeeds()
        profileJob?.cancel()
        profileJob = viewModelScope.launch {
            profileLoading = true
            error = null
            try {
                fetchProfileAndCatalog(gen)
            } finally {
                if (gen == generation) profileLoading = false
            }
            if (gen != generation) return@launch
            ensureTabLoaded(activeTab)
        }
    }

    /**
     * 下拉刷新：取消全部在途子任务并重置非当前分页；当前分页原地拉首屏，成功才替换列表，
     * 失败时保留旧内容，不出现双转圈或列表闪空。
     */
    fun refresh() {
        if (refreshing || profileLoading) return
        val gen = ++generation
        cancelAllTabJobs()
        resetInactiveTabs()
        profileJob?.cancel()
        profileJob = viewModelScope.launch {
            refreshing = true
            error = null
            try {
                fetchProfileAndCatalog(gen)
                if (gen != generation) return@launch
                refreshActiveTabInPlace(gen)
            } finally {
                if (gen == generation) refreshing = false
            }
        }
    }

    fun retryActiveTab() {
        when (activeTab) {
            UserTab.ILLUST -> if (illustFeed.items.isEmpty()) reloadFeed(UserTab.ILLUST) else loadMoreIllusts()
            UserTab.MANGA -> if (mangaFeed.items.isEmpty()) reloadFeed(UserTab.MANGA) else loadMoreManga()
            UserTab.MANGA_SERIES -> if (mangaSeriesFeed.items.isEmpty()) reloadFeed(UserTab.MANGA_SERIES) else loadMoreMangaSeries()
            UserTab.NOVEL -> if (novelFeed.items.isEmpty()) reloadFeed(UserTab.NOVEL) else loadMoreNovels()
            UserTab.NOVEL_SERIES -> if (novelSeriesFeed.items.isEmpty()) reloadFeed(UserTab.NOVEL_SERIES) else loadMoreNovelSeries()
            UserTab.BOOKMARKS -> {
                if (bookmarkKind == 0) {
                    if (bookmarkIllustFeed.items.isEmpty()) {
                        bookmarkIllustFeed.reset()
                        ensureBookmarkIllustsLoaded()
                    } else {
                        loadMoreBookmarkIllusts()
                    }
                } else {
                    if (bookmarkNovelFeed.items.isEmpty()) {
                        bookmarkNovelFeed.reset()
                        ensureBookmarkNovelsLoaded()
                    } else {
                        loadMoreBookmarkNovels()
                    }
                }
            }
            UserTab.REQUESTS -> {
                requestsLoaded = false
                ensureRequestsLoaded()
            }
            UserTab.PROFILE -> {
                if (profile == null) {
                    load()
                } else {
                    relatedLoaded = false
                    ensureRelatedLoaded()
                }
            }
        }
    }

    fun loadMoreActiveTab() {
        when (activeTab) {
            UserTab.ILLUST -> loadMoreIllusts()
            UserTab.MANGA -> loadMoreManga()
            UserTab.MANGA_SERIES -> loadMoreMangaSeries()
            UserTab.NOVEL -> loadMoreNovels()
            UserTab.NOVEL_SERIES -> loadMoreNovelSeries()
            UserTab.BOOKMARKS -> {
                if (bookmarkKind == 0) loadMoreBookmarkIllusts() else loadMoreBookmarkNovels()
            }
            UserTab.REQUESTS, UserTab.PROFILE -> Unit
        }
    }

    /** 当前分类是否还有下一页可跟随滚动续拉（首屏失败由整页重试负责）。 */
    val activeCanLoadMore: Boolean
        get() {
            val feedLoaded: Boolean
            val feedHasItems: Boolean
            val feedEnd: Boolean
            when (activeTab) {
                UserTab.ILLUST -> {
                    feedLoaded = illustFeed.loaded
                    feedHasItems = illustFeed.items.isNotEmpty()
                    feedEnd =
                        illustFeed.endReached
                }
                UserTab.MANGA -> {
                    feedLoaded = mangaFeed.loaded
                    feedHasItems = mangaFeed.items.isNotEmpty()
                    feedEnd =
                        mangaFeed.endReached
                }
                UserTab.MANGA_SERIES -> {
                    feedLoaded = mangaSeriesFeed.loaded
                    feedHasItems = mangaSeriesFeed.items.isNotEmpty()
                    feedEnd =
                        mangaSeriesFeed.endReached
                }
                UserTab.NOVEL -> {
                    feedLoaded = novelFeed.loaded
                    feedHasItems = novelFeed.items.isNotEmpty()
                    feedEnd =
                        novelFeed.endReached
                }
                UserTab.NOVEL_SERIES -> {
                    feedLoaded = novelSeriesFeed.loaded
                    feedHasItems = novelSeriesFeed.items.isNotEmpty()
                    feedEnd =
                        novelSeriesFeed.endReached
                }
                UserTab.BOOKMARKS -> if (bookmarkKind == 0) {
                    feedLoaded = bookmarkIllustFeed.loaded
                    feedHasItems = bookmarkIllustFeed.items.isNotEmpty()
                    feedEnd =
                        bookmarkIllustFeed.endReached
                } else {
                    feedLoaded = bookmarkNovelFeed.loaded
                    feedHasItems = bookmarkNovelFeed.items.isNotEmpty()
                    feedEnd =
                        bookmarkNovelFeed.endReached
                }
                UserTab.REQUESTS, UserTab.PROFILE -> return false
            }
            return feedLoaded && feedHasItems && !feedEnd
        }

    val activeLoadingMore: Boolean
        get() = when (activeTab) {
            UserTab.ILLUST -> illustFeed.loadingMore
            UserTab.MANGA -> mangaFeed.loadingMore
            UserTab.MANGA_SERIES -> mangaSeriesFeed.loadingMore
            UserTab.NOVEL -> novelFeed.loadingMore
            UserTab.NOVEL_SERIES -> novelSeriesFeed.loadingMore
            UserTab.BOOKMARKS -> if (bookmarkKind == 0) bookmarkIllustFeed.loadingMore else bookmarkNovelFeed.loadingMore
            UserTab.REQUESTS, UserTab.PROFILE -> false
        }

    val activeEndReached: Boolean
        get() = when (activeTab) {
            UserTab.ILLUST -> illustFeed.endReached
            UserTab.MANGA -> mangaFeed.endReached
            UserTab.MANGA_SERIES -> mangaSeriesFeed.endReached
            UserTab.NOVEL -> novelFeed.endReached
            UserTab.NOVEL_SERIES -> novelSeriesFeed.endReached
            UserTab.BOOKMARKS -> if (bookmarkKind == 0) bookmarkIllustFeed.endReached else bookmarkNovelFeed.endReached
            UserTab.REQUESTS, UserTab.PROFILE -> true
        }

    val activeFeedFailed: Boolean
        get() = when (activeTab) {
            UserTab.ILLUST -> illustFeed.failed
            UserTab.MANGA -> mangaFeed.failed
            UserTab.MANGA_SERIES -> mangaSeriesFeed.failed
            UserTab.NOVEL -> novelFeed.failed
            UserTab.NOVEL_SERIES -> novelSeriesFeed.failed
            UserTab.BOOKMARKS -> if (bookmarkKind == 0) bookmarkIllustFeed.failed else bookmarkNovelFeed.failed
            UserTab.REQUESTS, UserTab.PROFILE -> false
        }

    private suspend fun fetchProfileAndCatalog(gen: Int) {
        val (loadedProfile, loadedCatalog) = coroutineScope {
            val p = async { runCatching { repository.userProfileDetail(userId) }.getOrNull() }
            val c = async { runCatching { repository.userProfileCatalog(userId) }.getOrNull() }
            p.await() to c.await()
        }
        if (gen != generation) return
        if (loadedProfile != null) {
            profile = loadedProfile
            HistoryStore.record(
                kind = HistoryKind.User,
                id = userId.toString(),
                title = loadedProfile.name,
                cover = loadedProfile.avatarUrl,
            )
        }
        if (loadedCatalog != null) catalog = loadedCatalog
        recomputeTabsAndCounts(profileReady = profile != null || catalog != null)
        if (profile == null && catalog == null) {
            error = ErrorText.of(t(R.string.failed_load))
        }
    }

    private fun recomputeTabsAndCounts(profileReady: Boolean) {
        val p = profile
        val c = catalog
        illustCount = maxOf(p?.illustCount ?: 0, c?.illustIds?.size ?: 0)
        mangaCount = maxOf(p?.mangaCount ?: 0, c?.mangaIds?.size ?: 0)
        novelCount = maxOf(p?.novelCount ?: 0, c?.novelIds?.size ?: 0)
        mangaSeriesCount = maxOf(p?.mangaSeriesCount ?: 0, c?.mangaSeries?.size ?: 0)
        novelSeriesCount = maxOf(p?.novelSeriesCount ?: 0, c?.novelSeries?.size ?: 0)
        totalWorks = illustCount + mangaCount + novelCount
        val publicBookmarks = p?.publicBookmarkCount ?: 0

        val tabs = resolveUserTabs(
            illustCount = illustCount,
            mangaCount = mangaCount,
            mangaSeriesCount = mangaSeriesCount,
            novelCount = novelCount,
            novelSeriesCount = novelSeriesCount,
            isAcceptRequest = p?.isAcceptRequest == true,
            profileReady = profileReady,
        )
        visibleTabs = tabs
        tabCounts = buildMap {
            if (illustCount > 0) put(UserTab.ILLUST, illustCount)
            if (mangaCount > 0) put(UserTab.MANGA, mangaCount)
            if (mangaSeriesCount > 0) put(UserTab.MANGA_SERIES, mangaSeriesCount)
            if (novelCount > 0) put(UserTab.NOVEL, novelCount)
            if (novelSeriesCount > 0) put(UserTab.NOVEL_SERIES, novelSeriesCount)
            if (publicBookmarks > 0) put(UserTab.BOOKMARKS, publicBookmarks)
        }
        if (!userInteractedWithTabs || activeTab !in tabs) {
            activeTab = pickInitialUserTab(tabs, publicBookmarks, AuthManager.isLoggedIn)
        }
    }

    private fun ensureTabLoaded(tab: UserTab) {
        when (tab) {
            UserTab.ILLUST -> ensureIllustsLoaded()
            UserTab.MANGA -> ensureMangaLoaded()
            UserTab.MANGA_SERIES -> ensureMangaSeriesLoaded()
            UserTab.NOVEL -> ensureNovelsLoaded()
            UserTab.NOVEL_SERIES -> ensureNovelSeriesLoaded()
            UserTab.BOOKMARKS -> if (bookmarkKind == 0) ensureBookmarkIllustsLoaded() else ensureBookmarkNovelsLoaded()
            UserTab.REQUESTS -> ensureRequestsLoaded()
            UserTab.PROFILE -> ensureRelatedLoaded()
        }
    }

    private suspend fun refreshActiveTabInPlace(gen: Int) {
        when (activeTab) {
            UserTab.ILLUST -> refreshWorkFeedInPlace(
                gen = gen,
                feed = illustFeed,
                appType = "illust",
                webCategory = "illust",
                webIds = catalog?.illustIds.orEmpty(),
            )
            UserTab.MANGA -> refreshWorkFeedInPlace(
                gen = gen,
                feed = mangaFeed,
                appType = "manga",
                webCategory = "manga",
                webIds = catalog?.mangaIds.orEmpty(),
            )
            UserTab.MANGA_SERIES -> {
                val batch = if (AuthManager.isLoggedIn) pageOrNull { repository.userMangaSeriesBatch(userId) } else null
                if (gen != generation) return
                if (batch != null) {
                    mangaSeriesFeed.replace(batch.items, batch.nextUrl, keepAsIs = true)
                } else {
                    catalog?.mangaSeries?.let { mangaSeriesFeed.replace(it, null, keepAsIs = true) }
                }
            }
            UserTab.NOVEL -> refreshNovelsInPlace(gen)
            UserTab.NOVEL_SERIES -> {
                val batch = if (AuthManager.isLoggedIn) pageOrNull { repository.userNovelSeriesBatch(userId) } else null
                if (gen != generation) return
                if (batch != null) {
                    novelSeriesFeed.replace(batch.items, batch.nextUrl, keepAsIs = true)
                } else {
                    catalog?.novelSeries?.let { novelSeriesFeed.replace(it, null, keepAsIs = true) }
                }
            }
            UserTab.BOOKMARKS -> if (AuthManager.isLoggedIn) {
                if (bookmarkKind == 0) {
                    val batch = pageOrNull { repository.userBookmarksIllustBatch(userId) }
                    if (gen == generation && batch != null) bookmarkIllustFeed.replace(batch.items, batch.nextUrl)
                } else {
                    val batch = pageOrNull { repository.userBookmarksNovelBatch(userId) }
                    if (gen == generation && batch != null) {
                        bookmarkNovelFeed.replace(batch.items, batch.nextUrl, keepAsIs = true)
                    }
                }
            }
            UserTab.REQUESTS -> if (AuthManager.isLoggedIn) {
                val list = pageOrNull { repository.userRequestPlans(userId) }
                if (gen == generation && list != null) {
                    requestPlans = list
                    requestsLoaded = true
                    requestsFailed = false
                }
            }
            UserTab.PROFILE -> if (AuthManager.isLoggedIn) {
                val batch = pageOrNull { repository.userRelationsBatch(userId, UserRelationKind.RELATED) }
                if (gen == generation && batch != null) {
                    relatedArtists = batch.users
                    relatedLoaded = true
                    relatedFailed = false
                }
            }
        }
    }

    private suspend fun refreshWorkFeedInPlace(
        gen: Int,
        feed: UserFeedState<Illust>,
        appType: String,
        webCategory: String,
        webIds: List<Long>,
    ) {
        if (AuthManager.isLoggedIn) {
            val batch = pageOrNull { repository.userIllustsBatch(userId, nextUrl = null, type = appType) }
            if (gen != generation) return
            if (batch != null) {
                feed.webMode = false
                feed.webIds = emptyList()
                feed.webCursor = 0
                feed.replace(batch.items, batch.nextUrl)
                return
            }
        }
        if (catalog == null) return
        if (webIds.isEmpty()) {
            if (!AuthManager.isLoggedIn) {
                feed.webMode = true
                feed.webIds = emptyList()
                feed.webCursor = 0
                feed.replace(emptyList(), null)
            }
            return
        }
        val slice = webIds.subList(0, minOf(PAGE, webIds.size))
        val items = pageOrNull { repository.userWebWorks(userId, slice, webCategory) }
        if (gen != generation || items == null) return
        feed.webMode = true
        feed.webIds = webIds
        feed.webCursor = slice.size
        feed.replace(items, next = null)
        feed.endReached = feed.webCursor >= webIds.size
    }

    private suspend fun refreshNovelsInPlace(gen: Int) {
        if (AuthManager.isLoggedIn) {
            val batch = pageOrNull { UserNovelsAppApi.batch(userId) }
            if (gen != generation) return
            if (batch != null) {
                novelFeed.webMode = false
                novelFeed.webIds = emptyList()
                novelFeed.webCursor = 0
                novelFeed.replace(batch.items, batch.nextUrl, keepAsIs = true)
                return
            }
        }
        val ids = catalog?.novelIds ?: pageOrNull { repository.userNovelIds(userId) } ?: return
        if (gen != generation) return
        if (ids.isEmpty()) {
            novelFeed.webMode = true
            novelFeed.webIds = emptyList()
            novelFeed.webCursor = 0
            novelFeed.replace(emptyList(), null, keepAsIs = true)
            return
        }
        val slice = ids.subList(0, minOf(PAGE, ids.size))
        val items = pageOrNull { repository.userNovels(userId, slice) }
        if (gen != generation || items == null) return
        novelFeed.webMode = true
        novelFeed.webIds = ids
        novelFeed.webCursor = slice.size
        novelFeed.replace(items, next = null, keepAsIs = true)
        novelFeed.endReached = novelFeed.webCursor >= ids.size
    }

    private fun reloadFeed(tab: UserTab) {
        when (tab) {
            UserTab.ILLUST -> {
                illustFeed.reset()
                ensureIllustsLoaded()
            }
            UserTab.MANGA -> {
                mangaFeed.reset()
                ensureMangaLoaded()
            }
            UserTab.MANGA_SERIES -> {
                mangaSeriesFeed.reset()
                ensureMangaSeriesLoaded()
            }
            UserTab.NOVEL -> {
                novelFeed.reset()
                ensureNovelsLoaded()
            }
            UserTab.NOVEL_SERIES -> {
                novelSeriesFeed.reset()
                ensureNovelSeriesLoaded()
            }
            else -> Unit
        }
    }

    // ── 插画 & 漫画（app-api type=illust/manga 优先，未登录退回网页 profile/all + illusts 水合） ──

    private fun ensureIllustsLoaded() = ensureWorkFeedLoaded(
        feed = illustFeed,
        appType = "illust",
        webCategory = "illust",
        webIds = { catalog?.illustIds.orEmpty() },
    )

    private fun loadMoreIllusts() = loadMoreWorkFeed(
        feed = illustFeed,
        appType = "illust",
        webCategory = "illust",
    )

    private fun ensureMangaLoaded() = ensureWorkFeedLoaded(
        feed = mangaFeed,
        appType = "manga",
        webCategory = "manga",
        webIds = { catalog?.mangaIds.orEmpty() },
    )

    private fun loadMoreManga() = loadMoreWorkFeed(
        feed = mangaFeed,
        appType = "manga",
        webCategory = "manga",
    )

    private fun ensureWorkFeedLoaded(
        feed: UserFeedState<Illust>,
        appType: String,
        webCategory: String,
        webIds: () -> List<Long>,
    ) {
        if (feed.loaded || feed.loading) return
        val gen = generation
        feed.loading = true
        feed.failed = false
        feed.job = viewModelScope.launch {
            try {
                if (AuthManager.isLoggedIn) {
                    val batch = pageOrNull { repository.userIllustsBatch(userId, nextUrl = null, type = appType) }
                    if (gen != generation) return@launch
                    if (batch != null) {
                        feed.webMode = false
                        feed.webIds = emptyList()
                        feed.webCursor = 0
                        feed.replace(batch.items, batch.nextUrl)
                        return@launch
                    }
                }
                if (catalog == null) {
                    feed.failed = true
                    return@launch
                }
                val ids = webIds()
                if (ids.isEmpty()) {
                    if (AuthManager.isLoggedIn) {
                        feed.failed = true
                    } else {
                        feed.replace(emptyList(), null)
                    }
                    return@launch
                }
                feed.webMode = true
                feed.webIds = ids
                feed.webCursor = 0
                val firstSlice = ids.subList(0, minOf(PAGE, ids.size))
                val items = pageOrNull { repository.userWebWorks(userId, firstSlice, webCategory) }
                if (gen != generation) return@launch
                if (items == null) {
                    feed.failed = true
                } else {
                    feed.webCursor = firstSlice.size
                    feed.replace(items, next = null)
                    feed.endReached = feed.webCursor >= ids.size
                }
            } finally {
                if (gen == generation) feed.loading = false
            }
        }
    }

    private fun loadMoreWorkFeed(
        feed: UserFeedState<Illust>,
        appType: String,
        webCategory: String,
    ) {
        if (feed.loading || feed.loadingMore || feed.endReached || !feed.loaded) return
        val gen = generation
        feed.loadingMore = true
        feed.failed = false
        feed.job = viewModelScope.launch {
            try {
                if (!feed.webMode) {
                    val cursor = feed.nextUrl
                    if (cursor == null) {
                        feed.endReached = true
                        return@launch
                    }
                    val batch = pageOrNull { repository.userIllustsBatch(userId, nextUrl = cursor, type = appType) }
                    if (gen != generation) return@launch
                    if (batch == null) {
                        feed.failed = true
                    } else {
                        val next = batch.nextUrl?.takeIf { it != cursor }
                        feed.append(batch.items, next)
                    }
                } else {
                    val ids = feed.webIds
                    if (feed.webCursor >= ids.size) {
                        feed.endReached = true
                        return@launch
                    }
                    val slice = ids.subList(feed.webCursor, minOf(feed.webCursor + PAGE, ids.size))
                    val items = pageOrNull { repository.userWebWorks(userId, slice, webCategory) }
                    if (gen != generation) return@launch
                    if (items == null) {
                        feed.failed = true
                    } else {
                        feed.webCursor += slice.size
                        feed.append(items, next = null)
                        feed.endReached = feed.webCursor >= ids.size
                    }
                }
            } finally {
                if (gen == generation) feed.loadingMore = false
            }
        }
    }

    // ── 漫画系列 ──────────────────────────────────────────────────────────

    private fun ensureMangaSeriesLoaded() {
        val feed = mangaSeriesFeed
        if (feed.loaded || feed.loading) return
        val gen = generation
        feed.loading = true
        feed.failed = false
        feed.job = viewModelScope.launch {
            try {
                if (AuthManager.isLoggedIn) {
                    val batch = pageOrNull { repository.userMangaSeriesBatch(userId) }
                    if (gen != generation) return@launch
                    if (batch != null) {
                        feed.replace(batch.items, batch.nextUrl, keepAsIs = true)
                        return@launch
                    }
                }
                val webSeries = catalog?.mangaSeries
                if (webSeries != null) {
                    feed.replace(webSeries, next = null, keepAsIs = true)
                } else {
                    feed.failed = true
                }
            } finally {
                if (gen == generation) feed.loading = false
            }
        }
    }

    private fun loadMoreMangaSeries() {
        val feed = mangaSeriesFeed
        val cursor = feed.nextUrl ?: return
        if (feed.loading || feed.loadingMore || feed.endReached) return
        val gen = generation
        feed.loadingMore = true
        feed.failed = false
        feed.job = viewModelScope.launch {
            try {
                val batch = pageOrNull { repository.userMangaSeriesBatch(userId, cursor) }
                if (gen != generation) return@launch
                if (batch == null) {
                    feed.failed = true
                } else {
                    feed.append(batch.items, batch.nextUrl?.takeIf { it != cursor })
                }
            } finally {
                if (gen == generation) feed.loadingMore = false
            }
        }
    }

    // ── 小说 ──────────────────────────────────────────────────────────────

    private fun ensureNovelsLoaded() {
        val feed = novelFeed
        if (feed.loaded || feed.loading) return
        val gen = generation
        feed.loading = true
        feed.failed = false
        feed.job = viewModelScope.launch {
            try {
                if (AuthManager.isLoggedIn) {
                    val batch = pageOrNull { UserNovelsAppApi.batch(userId) }
                    if (gen != generation) return@launch
                    if (batch != null) {
                        feed.webMode = false
                        feed.webIds = emptyList()
                        feed.webCursor = 0
                        feed.replace(batch.items, batch.nextUrl, keepAsIs = true)
                        return@launch
                    }
                }
                val ids = catalog?.novelIds ?: pageOrNull { repository.userNovelIds(userId) }
                if (gen != generation) return@launch
                if (ids == null) {
                    feed.failed = true
                    return@launch
                }
                if (ids.isEmpty()) {
                    feed.replace(emptyList(), null, keepAsIs = true)
                    return@launch
                }
                feed.webMode = true
                feed.webIds = ids
                feed.webCursor = 0
                val slice = ids.subList(0, minOf(PAGE, ids.size))
                val items = pageOrNull { repository.userNovels(userId, slice) }
                if (gen != generation) return@launch
                if (items == null) {
                    feed.failed = true
                } else {
                    feed.webCursor = slice.size
                    feed.replace(items, next = null, keepAsIs = true)
                    feed.endReached = feed.webCursor >= ids.size
                }
            } finally {
                if (gen == generation) feed.loading = false
            }
        }
    }

    private fun loadMoreNovels() {
        val feed = novelFeed
        if (feed.loading || feed.loadingMore || feed.endReached || !feed.loaded) return
        val gen = generation
        feed.loadingMore = true
        feed.failed = false
        feed.job = viewModelScope.launch {
            try {
                if (!feed.webMode) {
                    val cursor = feed.nextUrl
                    if (cursor == null) {
                        feed.endReached = true
                        return@launch
                    }
                    val batch = pageOrNull { UserNovelsAppApi.batch(userId, cursor) }
                    if (gen != generation) return@launch
                    if (batch == null) {
                        feed.failed = true
                    } else {
                        feed.append(batch.items, batch.nextUrl?.takeIf { it != cursor })
                    }
                } else {
                    val ids = feed.webIds
                    if (feed.webCursor >= ids.size) {
                        feed.endReached = true
                        return@launch
                    }
                    val slice = ids.subList(feed.webCursor, minOf(feed.webCursor + PAGE, ids.size))
                    val items = pageOrNull { repository.userNovels(userId, slice) }
                    if (gen != generation) return@launch
                    if (items == null) {
                        feed.failed = true
                    } else {
                        feed.webCursor += slice.size
                        feed.append(items, next = null)
                        feed.endReached = feed.webCursor >= ids.size
                    }
                }
            } finally {
                if (gen == generation) feed.loadingMore = false
            }
        }
    }

    // ── 小说系列 ──────────────────────────────────────────────────────────

    private fun ensureNovelSeriesLoaded() {
        val feed = novelSeriesFeed
        if (feed.loaded || feed.loading) return
        val gen = generation
        feed.loading = true
        feed.failed = false
        feed.job = viewModelScope.launch {
            try {
                if (AuthManager.isLoggedIn) {
                    val batch = pageOrNull { repository.userNovelSeriesBatch(userId) }
                    if (gen != generation) return@launch
                    if (batch != null) {
                        feed.replace(batch.items, batch.nextUrl, keepAsIs = true)
                        return@launch
                    }
                }
                val webSeries = catalog?.novelSeries
                if (webSeries != null) {
                    feed.replace(webSeries, next = null, keepAsIs = true)
                } else {
                    feed.failed = true
                }
            } finally {
                if (gen == generation) feed.loading = false
            }
        }
    }

    private fun loadMoreNovelSeries() {
        val feed = novelSeriesFeed
        val cursor = feed.nextUrl ?: return
        if (feed.loading || feed.loadingMore || feed.endReached) return
        val gen = generation
        feed.loadingMore = true
        feed.failed = false
        feed.job = viewModelScope.launch {
            try {
                val batch = pageOrNull { repository.userNovelSeriesBatch(userId, cursor) }
                if (gen != generation) return@launch
                if (batch == null) {
                    feed.failed = true
                } else {
                    feed.append(batch.items, batch.nextUrl?.takeIf { it != cursor })
                }
            } finally {
                if (gen == generation) feed.loadingMore = false
            }
        }
    }

    // ── 公开收藏（插画·漫画 / 小说） ───────────────────────────────────────

    private fun ensureBookmarkIllustsLoaded() {
        val feed = bookmarkIllustFeed
        if (feed.loaded || feed.loading || !AuthManager.isLoggedIn) return
        val gen = generation
        feed.loading = true
        feed.failed = false
        feed.job = viewModelScope.launch {
            try {
                val batch = pageOrNull { repository.userBookmarksIllustBatch(userId) }
                if (gen != generation) return@launch
                if (batch == null) {
                    feed.failed = true
                } else {
                    feed.replace(batch.items, batch.nextUrl)
                }
            } finally {
                if (gen == generation) feed.loading = false
            }
        }
    }

    private fun loadMoreBookmarkIllusts() {
        val feed = bookmarkIllustFeed
        val cursor = feed.nextUrl ?: return
        if (feed.loading || feed.loadingMore || feed.endReached) return
        val gen = generation
        feed.loadingMore = true
        feed.failed = false
        feed.job = viewModelScope.launch {
            try {
                val batch = pageOrNull { repository.userBookmarksIllustBatch(userId, cursor) }
                if (gen != generation) return@launch
                if (batch == null) {
                    feed.failed = true
                } else {
                    feed.append(batch.items, batch.nextUrl?.takeIf { it != cursor })
                }
            } finally {
                if (gen == generation) feed.loadingMore = false
            }
        }
    }

    private fun ensureBookmarkNovelsLoaded() {
        val feed = bookmarkNovelFeed
        if (feed.loaded || feed.loading || !AuthManager.isLoggedIn) return
        val gen = generation
        feed.loading = true
        feed.failed = false
        feed.job = viewModelScope.launch {
            try {
                val batch = pageOrNull { repository.userBookmarksNovelBatch(userId) }
                if (gen != generation) return@launch
                if (batch == null) {
                    feed.failed = true
                } else {
                    feed.replace(batch.items, batch.nextUrl, keepAsIs = true)
                }
            } finally {
                if (gen == generation) feed.loading = false
            }
        }
    }

    private fun loadMoreBookmarkNovels() {
        val feed = bookmarkNovelFeed
        val cursor = feed.nextUrl ?: return
        if (feed.loading || feed.loadingMore || feed.endReached) return
        val gen = generation
        feed.loadingMore = true
        feed.failed = false
        feed.job = viewModelScope.launch {
            try {
                val batch = pageOrNull { repository.userBookmarksNovelBatch(userId, cursor) }
                if (gen != generation) return@launch
                if (batch == null) {
                    feed.failed = true
                } else {
                    feed.append(batch.items, batch.nextUrl?.takeIf { it != cursor })
                }
            } finally {
                if (gen == generation) feed.loadingMore = false
            }
        }
    }

    // ── 约稿方案 ──────────────────────────────────────────────────────────

    private fun ensureRequestsLoaded() {
        if (requestsLoaded || requestsLoading || !AuthManager.isLoggedIn) return
        val gen = generation
        requestsLoading = true
        requestsFailed = false
        requestsJob?.cancel()
        requestsJob = viewModelScope.launch {
            try {
                val list = pageOrNull { repository.userRequestPlans(userId) }
                if (gen != generation) return@launch
                if (list == null) {
                    requestsFailed = true
                } else {
                    requestPlans = list
                    requestsLoaded = true
                }
            } finally {
                if (gen == generation) requestsLoading = false
            }
        }
    }

    // ── 资料页内嵌相关画师预览 ─────────────────────────────────────────────

    private fun ensureRelatedLoaded() {
        if (relatedLoaded || relatedLoading || !AuthManager.isLoggedIn) return
        val gen = generation
        relatedLoading = true
        relatedFailed = false
        relatedJob?.cancel()
        relatedJob = viewModelScope.launch {
            try {
                val batch = pageOrNull { repository.userRelationsBatch(userId, UserRelationKind.RELATED) }
                if (gen != generation) return@launch
                if (batch == null) {
                    relatedFailed = true
                } else {
                    relatedArtists = batch.users
                    relatedLoaded = true
                }
            } finally {
                if (gen == generation) relatedLoading = false
            }
        }
    }

    private fun cancelAllTabJobs() {
        illustFeed.cancelJob()
        mangaFeed.cancelJob()
        mangaSeriesFeed.cancelJob()
        novelFeed.cancelJob()
        novelSeriesFeed.cancelJob()
        bookmarkIllustFeed.cancelJob()
        bookmarkNovelFeed.cancelJob()
        requestsJob?.cancel()
        requestsJob = null
        requestsLoading = false
        relatedJob?.cancel()
        relatedJob = null
        relatedLoading = false
    }

    private fun resetInactiveTabs() {
        if (activeTab != UserTab.ILLUST) illustFeed.reset()
        if (activeTab != UserTab.MANGA) mangaFeed.reset()
        if (activeTab != UserTab.MANGA_SERIES) mangaSeriesFeed.reset()
        if (activeTab != UserTab.NOVEL) novelFeed.reset()
        if (activeTab != UserTab.NOVEL_SERIES) novelSeriesFeed.reset()
        if (activeTab != UserTab.BOOKMARKS || bookmarkKind != 0) bookmarkIllustFeed.reset()
        if (activeTab != UserTab.BOOKMARKS || bookmarkKind != 1) bookmarkNovelFeed.reset()
        if (activeTab != UserTab.REQUESTS) {
            requestPlans = emptyList()
            requestsLoaded = false
            requestsFailed = false
        }
        if (activeTab != UserTab.PROFILE) {
            relatedArtists = emptyList()
            relatedLoaded = false
            relatedFailed = false
        }
    }

    private fun resetAllFeeds() {
        illustFeed.reset()
        mangaFeed.reset()
        mangaSeriesFeed.reset()
        novelFeed.reset()
        novelSeriesFeed.reset()
        bookmarkIllustFeed.reset()
        bookmarkNovelFeed.reset()
        requestsJob?.cancel()
        requestsJob = null
        requestPlans = emptyList()
        requestsLoaded = false
        requestsLoading = false
        requestsFailed = false
        relatedJob?.cancel()
        relatedJob = null
        relatedArtists = emptyList()
        relatedLoaded = false
        relatedLoading = false
        relatedFailed = false
    }

    private companion object {
        const val PAGE = 30
        const val MAX_ARTIST_DOWNLOAD_WORKS = 200
    }

    /**
     * 把画师的全部插画/漫画分页拉下来并加入下载队列（最多 [MAX_ARTIST_DOWNLOAD_WORKS] 件）。
     * 未登录或正在下载返回 null；否则返回新增入队的页数。
     */
    suspend fun downloadAllWorks(): Int? {
        if (!AuthManager.isLoggedIn || downloadingAll) return null
        downloadingAll = true
        try {
            val seen = HashSet<Long>()
            var next: String? = null
            var added = 0
            while (seen.size < MAX_ARTIST_DOWNLOAD_WORKS) {
                val batch = pageOrNull { repository.userIllustsBatch(userId, next) } ?: break
                batch.items.forEach { work ->
                    if (work.id > 0 && seen.add(work.id)) {
                        added += if (work.isUgoira) {
                            DownloadQueue.enqueueUgoiraGif(work)
                        } else {
                            DownloadQueue.enqueue(work, (0 until work.pageCount.coerceAtLeast(1)).toList())
                        }
                    }
                }
                next = batch.nextUrl ?: break
            }
            return added
        } finally {
            downloadingAll = false
        }
    }
}
