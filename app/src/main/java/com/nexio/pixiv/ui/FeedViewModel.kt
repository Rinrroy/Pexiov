package com.nexio.pixiv.ui

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nexio.pixiv.R
import com.nexio.pixiv.data.AppSettings
import com.nexio.pixiv.data.ContentFilter
import com.nexio.pixiv.data.FeedPage
import com.nexio.pixiv.data.FollowFeed
import com.nexio.pixiv.data.I18n.t
import com.nexio.pixiv.data.Illust
import com.nexio.pixiv.data.Novel
import com.nexio.pixiv.data.PixivRepository
import com.nexio.pixiv.data.RecommendBatch
import com.nexio.pixiv.data.WorkKind
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch

/**
 * 动态页（照官方 App「最新」页分四个标签）：关注者 / 追更列表 / 好P友 / 最新。
 *
 * - 关注者：关注画师的新作（[FollowFeed]，游标 offset 续页）；
 * - 追更列表：系列追更架（数据在 SeriesStore，不在这里存）；
 * - 好P友：MyPixiv 互关好友的新作 —— `v2/illust/mypixiv` 与 `v1/novel/mypixiv`，游标 next_url 续页；
 * - 最新：插画 / 漫画 / 小说，`v1/illust/new` 与 `v1/novel/new` 按 max_id 续页。
 */
class FeedViewModel(
    private val repository: PixivRepository = PixivRepository(),
) : ViewModel() {
    internal var owner by mutableLongStateOf(FollowFeed.owner)
        private set
    /** 0 关注者 / 1 追更列表 / 2 好P友 / 3 最新。 */
    var tab by mutableIntStateOf(0)
        private set
    /** 「关注者」里的二级分类：0 插画 / 1 漫画 / 2 小说。默认按设置里的分类顺序取第一项。 */
    var followSub by mutableIntStateOf(defaultFollowSub())
        private set
    /** 「最新」里的二级分类：0 插画 / 1 漫画 / 2 小说。 */
    var newTab by mutableIntStateOf(0)
        private set
    /** 「好P友」里的二级分类：0 插画 / 1 漫画 / 2 小说。 */
    var mypixivTab by mutableIntStateOf(0)
        private set

    internal var scroll by mutableStateOf(LazyListState())
        private set
    internal var page by mutableStateOf<FeedPage?>(null)
        private set
    internal var refreshing by mutableStateOf(false)
        private set
    internal var loadingMore by mutableStateOf(false)
        private set
    internal var failedOffset by mutableStateOf<Int?>(null)
        private set
    internal var manualMore by mutableStateOf(false)
        private set
    /** 追更页签当前看的是不是小说（false = 漫画/插画系列）。 */
    internal var shelfNovel by mutableStateOf(false)
    private var request: Job? = null

    // ── 关注者 · 小说（v1/novel/follow） ────────────────────
    private val followNovelPages = PagedItems(Novel::id)
    val followNovels: List<Novel> get() = followNovelPages.items
    var followNovelsFailed by mutableStateOf(false)
        private set
    var followNovelsLoading by mutableStateOf(false)
        private set
    var followNovelsLoadingMore by mutableStateOf(false)
        private set
    var followNovelsEnd by mutableStateOf(false)
        private set
    var followNovelsLoaded by mutableStateOf(false)
        private set
    var followNovelsRefreshing by mutableStateOf(false)
        private set
    private var followNovelsNext: String? = null
    private var followNovelsJob: Job? = null

    // ── 追更列表 · pixiv 云端追更（小说 / 漫画系列的 watchedSeriesIds） ──
    internal var cloudWatch by mutableStateOf<List<com.nexio.pixiv.data.WatchSeries>?>(null)
        private set
    internal var cloudWatchLoading by mutableStateOf(false)
        private set
    internal var cloudWatchError by mutableStateOf<String?>(null)
        private set
    private var cloudWatchJob: Job? = null

    // ── 好P友 · 插画·漫画（MyPixiv 互关好友的新作） ──────────
    private val mypixivWorkPages = rankedIllustPages()
    val mypixivWorks: List<Illust> get() = mypixivWorkPages.items
    var mypixivWorksFailed by mutableStateOf(false)
        private set
    var mypixivWorksLoading by mutableStateOf(false)
        private set
    var mypixivWorksLoadingMore by mutableStateOf(false)
        private set
    var mypixivWorksEnd by mutableStateOf(false)
        private set
    var mypixivWorksLoaded by mutableStateOf(false)
        private set
    private var mypixivWorksNext: String? = null
    private var mypixivWorksJob: Job? = null

    // ── 好P友 · 小说 ────────────────────────────────────────
    private val mypixivNovelPages = PagedItems(Novel::id)
    val mypixivNovels: List<Novel> get() = mypixivNovelPages.items
    var mypixivNovelsFailed by mutableStateOf(false)
        private set
    var mypixivNovelsLoading by mutableStateOf(false)
        private set
    var mypixivNovelsLoadingMore by mutableStateOf(false)
        private set
    var mypixivNovelsEnd by mutableStateOf(false)
        private set
    var mypixivNovelsLoaded by mutableStateOf(false)
        private set
    private var mypixivNovelsNext: String? = null
    private var mypixivNovelsJob: Job? = null

    // ── 最新 · 插画·漫画 ───────────────────────────────────
    private val newWorkPages = rankedIllustPages()
    val newWorks: List<Illust> get() = newWorkPages.items
    var newWorksFailed by mutableStateOf(false)
        private set
    var newWorksLoading by mutableStateOf(false)
        private set
    var newWorksLoadingMore by mutableStateOf(false)
        private set
    var newWorksEnd by mutableStateOf(false)
        private set
    var newWorksLoaded by mutableStateOf(false)
        private set
    private var illustCursor: Long? = null
    private var mangaCursor: Long? = null
    private var newWorksJob: Job? = null

    // ── 最新 · 小说 ────────────────────────────────────────
    private val newNovelPages = PagedItems(Novel::id)
    val newNovels: List<Novel> get() = newNovelPages.items
    var newNovelsFailed by mutableStateOf(false)
        private set
    var newNovelsLoading by mutableStateOf(false)
        private set
    var newNovelsLoadingMore by mutableStateOf(false)
        private set
    var newNovelsEnd by mutableStateOf(false)
        private set
    var newNovelsLoaded by mutableStateOf(false)
        private set

    /** 下拉刷新中（只在用户主动下拉时亮，首屏加载不算）。 */
    var mypixivRefreshing by mutableStateOf(false)
        private set
    var newRefreshing by mutableStateOf(false)
        private set
    private var novelCursor: Long? = null
    private var newNovelsJob: Job? = null

    init {
        // 离开动态页后仍然监听登出 / 换号，销毁旧账号的列表、游标和位置。
        viewModelScope.launch {
            snapshotFlow { FollowFeed.owner }.collect { account ->
                if (account != owner) {
                    request?.cancel()
                    request = null
                    mypixivWorksJob?.cancel()
                    mypixivNovelsJob?.cancel()
                    newWorksJob?.cancel()
                    newNovelsJob?.cancel()
                    followNovelsJob?.cancel()
                    cloudWatchJob?.cancel()
                    cloudWatch = null
                    cloudWatchLoading = false
                    cloudWatchError = null
                    com.nexio.pixiv.data.CloudWatchStore.reset()
                    page = null
                    scroll = LazyListState()
                    failedOffset = null
                    refreshing = false
                    loadingMore = false
                    manualMore = false
                    followSub = defaultFollowSub()
                    followNovelsRefreshing = false
                    mypixivRefreshing = false
                    newRefreshing = false
                    followNovelPages.clear()
                    followNovelsNext = null
                    followNovelsEnd = false
                    followNovelsFailed = false
                    followNovelsLoaded = false
                    followNovelsLoading = false
                    followNovelsLoadingMore = false
                    followNovelsRefreshing = false
                    mypixivWorkPages.clear()
                    mypixivWorksNext = null
                    mypixivWorksEnd = false
                    mypixivWorksFailed = false
                    mypixivWorksLoaded = false
                    mypixivWorksLoading = false
                    mypixivWorksLoadingMore = false
                    mypixivNovelPages.clear()
                    mypixivNovelsNext = null
                    mypixivNovelsEnd = false
                    mypixivNovelsFailed = false
                    mypixivNovelsLoaded = false
                    mypixivNovelsLoading = false
                    mypixivNovelsLoadingMore = false
                    newWorkPages.clear()
                    newWorksFailed = false
                    newWorksLoaded = false
                    newWorksEnd = false
                    newWorksLoading = false
                    newWorksLoadingMore = false
                    illustCursor = null
                    mangaCursor = null
                    newNovelPages.clear()
                    newNovelsFailed = false
                    newNovelsLoaded = false
                    newNovelsEnd = false
                    newNovelsLoading = false
                    newNovelsLoadingMore = false
                    novelCursor = null
                    owner = account
                }
            }
        }
    }

    /** 关注者默认二级分类：设置把小说排最前时默认看小说。 */
    private fun defaultFollowSub(): Int = WorkKind.followingDefault(AppSettings.feedNovelFirst)

    /** 切标签：第一次切到某标签才拉它的首屏。 */
    fun selectTab(index: Int) {
        tab = index.coerceIn(0, 3)
        when (tab) {
            0 -> if (followSub == WorkKind.NOVEL) ensureFollowNovelsLoaded() else ensureLoaded()
            2 -> ensureMypixivLoaded()
            3 -> ensureNewLoaded()
        }
    }

    fun selectNewTab(index: Int) {
        newTab = index.coerceIn(WorkKind.ILLUSTRATION, WorkKind.NOVEL)
        ensureNewLoaded()
    }

    /** 关注者的二级分类：插画 / 漫画 / 小说。 */
    fun selectFollowSub(index: Int) {
        followSub = index.coerceIn(WorkKind.ILLUSTRATION, WorkKind.NOVEL)
        if (followSub == WorkKind.NOVEL) ensureFollowNovelsLoaded() else ensureLoaded()
    }

    internal fun ensureFollowNovelsLoaded() {
        if (!followNovelsLoaded && !followNovelsLoading) loadFollowNovels(null)
    }

    fun loadMoreFollowNovels() {
        val cursor = followNovelsNext
        if (followNovelsLoading || followNovelsLoadingMore || followNovelsEnd) return
        loadFollowNovels(cursor)
    }

    /** 下拉刷新关注者小说：从首屏重拉。 */
    fun refreshFollowNovels() {
        if (followNovelsLoading || followNovelsLoadingMore) return
        followNovelsRefreshing = true
        loadFollowNovels(null)
    }

    private fun loadFollowNovels(cursor: String?) {
        followNovelsFailed = false
        if (cursor == null) followNovelsLoading = true else followNovelsLoadingMore = true
        followNovelsJob = viewModelScope.launch {
            val batch = pageOrNull { repository.followNovels(cursor) }
            if (batch != null) {
                if (cursor == null) followNovelPages.replace(batch.items) else followNovelPages.append(batch.items)
                followNovelsLoaded = true
                followNovelsNext = batch.nextUrl?.takeIf { it != cursor }
                followNovelsEnd = followNovelsNext == null
            }
            followNovelsFailed = batch == null && (cursor != null || !followNovelsLoaded)
            followNovelsLoading = false
            followNovelsLoadingMore = false
            followNovelsRefreshing = false
        }
    }

    // ── 追更列表 · pixiv 云端追更 ───────────────────────────

    internal fun ensureCloudWatchLoaded() {
        if (cloudWatch != null || cloudWatchLoading) return
        loadCloudWatch()
    }

    fun refreshCloudWatch() {
        if (cloudWatchLoading) return
        loadCloudWatch()
    }

    private fun loadCloudWatch() {
        val account = owner
        if (account <= 0L || account != FollowFeed.owner) return
        cloudWatchLoading = true
        cloudWatchError = null
        cloudWatchJob?.cancel()
        cloudWatchJob = viewModelScope.launch {
            try {
                val list = com.nexio.pixiv.data.WatchlistApi.load(account)
                if (account == FollowFeed.owner) {
                    cloudWatch = list
                    com.nexio.pixiv.data.CloudWatchStore.set(account, list.map { it.ref })
                }
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (_: com.nexio.pixiv.data.WatchWebLoginError) {
                if (account == FollowFeed.owner) {
                    cloudWatchError = t(R.string.sign_pixiv_web_from_profile)
                }
            } catch (_: Exception) {
                if (account == FollowFeed.owner) cloudWatchError = t(R.string.watchlist_unavailable)
            } finally {
                if (coroutineContext[Job] == cloudWatchJob) cloudWatchLoading = false
            }
        }
    }

    fun selectMypixivTab(index: Int) {
        mypixivTab = index.coerceIn(WorkKind.ILLUSTRATION, WorkKind.NOVEL)
        ensureMypixivLoaded()
    }

    internal fun ensureLoaded() {
        if (page == null && failedOffset == null && request?.isActive != true) load(0)
    }

    internal fun refresh() {
        if (!refreshing && (page != null || request?.isActive != true)) load(0)
    }

    internal fun loadMore() {
        if (request?.isActive == true || failedOffset != null) return
        load(page?.nextOffset ?: return)
    }

    internal fun retry() {
        load(failedOffset ?: return)
    }

    private fun load(offset: Int) {
        val account = owner
        if (account <= 0L || account != FollowFeed.owner) return
        request?.cancel()
        failedOffset = null
        refreshing = offset == 0 && page != null
        loadingMore = offset > 0
        request = viewModelScope.launch {
            try {
                val result = FollowFeed.load(account, offset)
                ensureActive()
                if (account != FollowFeed.owner) return@launch
                if (offset == 0) {
                    page = result
                    manualMore = false
                    scroll.requestScrollToItem(0)
                } else {
                    val previous = checkNotNull(page)
                    val merged = previous.append(result)
                    // 连续全被过滤或重复时停止自动翻页，保留继续加载入口。
                    manualMore = merged.entries.subList(previous.entries.size, merged.entries.size)
                        .none { WorkKind.accepts(followSub, it.work) && ContentFilter.visible(it.work) }
                    page = merged
                }
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (_: Exception) {
                ensureActive()
                if (account == FollowFeed.owner) failedOffset = offset
            } finally {
                // 刷新可能取消旧分页；旧任务退出时不能结束新请求的刷新动画。
                if (coroutineContext[Job] == request) {
                    refreshing = false
                    loadingMore = false
                }
            }
        }
    }

    // ── 好P友（MyPixiv 互关好友的新作） ──────────────────────
    fun ensureMypixivLoaded() {
        if (mypixivTab != WorkKind.NOVEL) {
            if (!mypixivWorksLoaded && !mypixivWorksLoading) loadMypixivWorks(null)
        } else {
            if (!mypixivNovelsLoaded && !mypixivNovelsLoading) loadMypixivNovels(null)
        }
    }

    fun loadMoreMypixiv() {
        if (mypixivTab != WorkKind.NOVEL) {
            val cursor = mypixivWorksNext
            if (mypixivWorksLoading || mypixivWorksLoadingMore || mypixivWorksEnd) return
            loadMypixivWorks(cursor)
        } else {
            val cursor = mypixivNovelsNext
            if (mypixivNovelsLoading || mypixivNovelsLoadingMore || mypixivNovelsEnd) return
            loadMypixivNovels(cursor)
        }
    }

    /** 下拉刷新好P友：当前二级分类从首屏重拉。 */
    fun refreshMypixiv() {
        if (mypixivTab != WorkKind.NOVEL) {
            if (mypixivWorksLoading || mypixivWorksLoadingMore) return
            mypixivRefreshing = true
            loadMypixivWorks(null)
        } else {
            if (mypixivNovelsLoading || mypixivNovelsLoadingMore) return
            mypixivRefreshing = true
            loadMypixivNovels(null)
        }
    }

    /** 下拉刷新最新：当前二级分类从首屏重拉。 */
    fun refreshNew() {
        if (newTab != WorkKind.NOVEL) {
            if (newWorksLoading || newWorksLoadingMore) return
            newRefreshing = true
            loadNewWorks(refresh = true)
        } else {
            if (newNovelsLoading || newNovelsLoadingMore) return
            newRefreshing = true
            loadNewNovels(refresh = true)
        }
    }

    private fun loadMypixivWorks(cursor: String?) {
        mypixivWorksFailed = false
        if (cursor == null) mypixivWorksLoading = true else mypixivWorksLoadingMore = true
        mypixivWorksJob = viewModelScope.launch {
            val batch = pageOrNull { repository.mypixivIllusts(cursor) }
            if (batch != null) {
                if (cursor == null) mypixivWorkPages.replace(batch.items) else mypixivWorkPages.append(batch.items)
                mypixivWorksLoaded = true
                mypixivWorksNext = batch.nextUrl?.takeIf { it != cursor }
                mypixivWorksEnd = mypixivWorksNext == null
            }
            mypixivWorksFailed = batch == null && (cursor != null || !mypixivWorksLoaded)
            mypixivWorksLoading = false
            mypixivWorksLoadingMore = false
            mypixivRefreshing = false
        }
    }

    private fun loadMypixivNovels(cursor: String?) {
        mypixivNovelsFailed = false
        if (cursor == null) mypixivNovelsLoading = true else mypixivNovelsLoadingMore = true
        mypixivNovelsJob = viewModelScope.launch {
            val batch = pageOrNull { repository.mypixivNovels(cursor) }
            if (batch != null) {
                if (cursor == null) mypixivNovelPages.replace(batch.items) else mypixivNovelPages.append(batch.items)
                mypixivNovelsLoaded = true
                mypixivNovelsNext = batch.nextUrl?.takeIf { it != cursor }
                mypixivNovelsEnd = mypixivNovelsNext == null
            }
            mypixivNovelsFailed = batch == null && (cursor != null || !mypixivNovelsLoaded)
            mypixivNovelsLoading = false
            mypixivNovelsLoadingMore = false
            mypixivRefreshing = false
        }
    }

    // ── 最新 ───────────────────────────────────────────────
    fun ensureNewLoaded() {
        if (newTab != WorkKind.NOVEL) {
            if (!newWorksLoaded && !newWorksLoading) loadNewWorks(refresh = true)
        } else {
            if (!newNovelsLoaded && !newNovelsLoading) loadNewNovels(refresh = true)
        }
    }

    fun loadMoreNew() {
        if (newTab != WorkKind.NOVEL) {
            if (!newWorksLoading && !newWorksLoadingMore && !newWorksEnd) loadNewWorks(refresh = !newWorksLoaded)
        } else {
            if (!newNovelsLoading && !newNovelsLoadingMore && !newNovelsEnd) loadNewNovels(refresh = !newNovelsLoaded)
        }
    }

    private fun loadNewWorks(refresh: Boolean) {
        newWorksFailed = false
        if (refresh) newWorksLoading = true else newWorksLoadingMore = true
        newWorksJob = viewModelScope.launch {
            val illustId = if (refresh) null else illustCursor
            val mangaId = if (refresh) null else mangaCursor
            // 两路共用一条时间线，整批成功再一起推进，避免漏掉失败一路的作品。
            val pages = pageOrNull {
                coroutineScope {
                    val illust = async {
                        if (refresh || illustId != null) repository.newIllusts("illust", illustId) else null
                    }
                    val manga = if (refresh || mangaId != null) repository.newIllusts("manga", mangaId) else null
                    illust.await() to manga
                }
            }
            if (pages != null) {
                val (illust, manga) = pages
                val incoming = (illust?.items.orEmpty() + manga?.items.orEmpty()).sortedByDescending { it.id }
                if (refresh) newWorkPages.replace(incoming) else newWorkPages.append(incoming)
                illustCursor = illust?.nextId(illustId)
                mangaCursor = manga?.nextId(mangaId)
                newWorksLoaded = true
                newWorksEnd = illustCursor == null && mangaCursor == null
            }
            newWorksFailed = pages == null && (!refresh || !newWorksLoaded)
            newWorksLoading = false
            newWorksLoadingMore = false
            newRefreshing = false
        }
    }

    private fun RecommendBatch.nextId(previous: Long?): Long? =
        items.minOfOrNull { it.id }?.takeIf { previous == null || it < previous }

    private fun loadNewNovels(refresh: Boolean) {
        newNovelsFailed = false
        if (refresh) newNovelsLoading = true else newNovelsLoadingMore = true
        newNovelsJob = viewModelScope.launch {
            val cursor = if (refresh) null else novelCursor
            val batch = pageOrNull { repository.newNovels(cursor) }
            if (batch != null) {
                if (refresh) newNovelPages.replace(batch.items) else newNovelPages.append(batch.items)
                novelCursor = batch.items.minOfOrNull { it.id }?.takeIf { cursor == null || it < cursor }
                newNovelsEnd = novelCursor == null || (batch.nextUrl == null && batch.items.size < 20)
                newNovelsLoaded = true
            }
            newNovelsFailed = batch == null && (!refresh || !newNovelsLoaded)
            newNovelsLoading = false
            newNovelsLoadingMore = false
            newRefreshing = false
        }
    }
}
