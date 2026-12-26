package com.nexio.pixiv.ui

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nexio.pixiv.data.ContentFilter
import com.nexio.pixiv.data.FeedPage
import com.nexio.pixiv.data.FollowFeed
import com.nexio.pixiv.data.Illust
import com.nexio.pixiv.data.Novel
import com.nexio.pixiv.data.PixivRepository
import com.nexio.pixiv.data.RecommendBatch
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
 * - 最新：插画·漫画 / 小说，`v1/illust/new` 与 `v1/novel/new` 按 max_id 续页。
 */
class FeedViewModel(
    private val repository: PixivRepository = PixivRepository(),
) : ViewModel() {
    internal var owner by mutableStateOf(FollowFeed.owner)
        private set
    /** 0 关注者 / 1 追更列表 / 2 好P友 / 3 最新。 */
    var tab by mutableStateOf(0)
        private set
    /** 「关注者」里的二级分类：0 插画·漫画 / 1 小说。 */
    var followSub by mutableStateOf(0)
        private set
    /** 「最新」里的二级分类：0 插画·漫画 / 1 小说。 */
    var newTab by mutableStateOf(0)
        private set
    /** 「好P友」里的二级分类：0 插画·漫画 / 1 小说。 */
    var mypixivTab by mutableStateOf(0)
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
    private var request: Job? = null

    // ── 关注者 · 小说（v1/novel/follow） ────────────────────
    var followNovels by mutableStateOf<List<Novel>>(emptyList())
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

    // ── 追更列表 · pixiv 云端追更（小说系列的 watchedSeriesIds） ──
    internal var cloudWatch by mutableStateOf<List<com.nexio.pixiv.data.WatchSeries>?>(null)
        private set
    internal var cloudWatchLoading by mutableStateOf(false)
        private set
    internal var cloudWatchError by mutableStateOf<String?>(null)
        private set
    private var cloudWatchJob: Job? = null

    // ── 好P友 · 插画·漫画（MyPixiv 互关好友的新作） ──────────
    var mypixivWorks by mutableStateOf<List<Illust>>(emptyList())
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
    var mypixivNovels by mutableStateOf<List<Novel>>(emptyList())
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
    var newWorks by mutableStateOf<List<Illust>>(emptyList())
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
    private var illustDone = false
    private var mangaDone = false
    private var newWorksJob: Job? = null

    // ── 最新 · 小说 ────────────────────────────────────────
    var newNovels by mutableStateOf<List<Novel>>(emptyList())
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
                    page = null
                    scroll = LazyListState()
                    failedOffset = null
                    refreshing = false
                    loadingMore = false
                    manualMore = false
                    followSub = 0
                    followNovels = emptyList()
                    followNovelsNext = null
                    followNovelsEnd = false
                    followNovelsLoaded = false
                    followNovelsLoading = false
                    followNovelsLoadingMore = false
                    followNovelsRefreshing = false
                    mypixivWorks = emptyList()
                    mypixivWorksNext = null
                    mypixivWorksEnd = false
                    mypixivWorksLoaded = false
                    mypixivWorksLoading = false
                    mypixivWorksLoadingMore = false
                    mypixivNovels = emptyList()
                    mypixivNovelsNext = null
                    mypixivNovelsEnd = false
                    mypixivNovelsLoaded = false
                    mypixivNovelsLoading = false
                    mypixivNovelsLoadingMore = false
                    newWorks = emptyList()
                    newWorksLoaded = false
                    newWorksEnd = false
                    newWorksLoading = false
                    newWorksLoadingMore = false
                    illustCursor = null
                    mangaCursor = null
                    illustDone = false
                    mangaDone = false
                    newNovels = emptyList()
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

    /** 切标签：第一次切到某标签才拉它的首屏。 */
    fun selectTab(index: Int) {
        tab = index.coerceIn(0, 3)
        when (tab) {
            0 -> ensureLoaded()
            2 -> ensureMypixivLoaded()
            3 -> ensureNewLoaded()
        }
    }

    fun selectNewTab(index: Int) {
        newTab = index.coerceIn(0, 1)
        ensureNewLoaded()
    }

    /** 关注者的二级分类：插画·漫画 / 小说。 */
    fun selectFollowSub(index: Int) {
        followSub = index.coerceIn(0, 1)
        if (followSub == 1) ensureFollowNovelsLoaded() else ensureLoaded()
    }

    internal fun ensureFollowNovelsLoaded() {
        if (!followNovelsLoaded && !followNovelsLoading) loadFollowNovels(null)
    }

    fun loadMoreFollowNovels() {
        val cursor = followNovelsNext ?: return
        if (followNovelsLoading || followNovelsLoadingMore || followNovelsEnd) return
        loadFollowNovels(cursor)
    }

    /** 下拉刷新关注者小说：从首屏重拉。 */
    fun refreshFollowNovels() {
        if (followNovelsLoading || followNovelsLoadingMore) return
        followNovelsRefreshing = true
        followNovelsEnd = false
        followNovelsNext = null
        loadFollowNovels(null)
    }

    private fun loadFollowNovels(cursor: String?) {
        if (cursor == null) followNovelsLoading = true else followNovelsLoadingMore = true
        followNovelsJob = viewModelScope.launch {
            val batch = runCatching { repository.followNovels(cursor) }
                .getOrDefault(com.nexio.pixiv.data.NovelBatch(emptyList(), null))
            if (cursor == null) {
                followNovels = batch.items.distinctBy { it.id }
                followNovelsLoaded = true
                followNovelsNext = batch.nextUrl
                followNovelsEnd = batch.nextUrl == null
            } else if (batch.items.isNotEmpty()) {
                val seen = followNovels.mapTo(HashSet()) { it.id }
                followNovels = followNovels + batch.items.filter { seen.add(it.id) }
                followNovelsNext = batch.nextUrl?.takeIf { it != cursor }
                if (followNovelsNext == null) followNovelsEnd = true
            } else {
                followNovelsEnd = true
            }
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
                if (account == FollowFeed.owner) cloudWatch = list
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (_: com.nexio.pixiv.data.WatchWebLoginError) {
                if (account == FollowFeed.owner) {
                    cloudWatchError = "云端追更需要网页登录态：到「我的」里用浏览器登录一次再回来喵"
                }
            } catch (_: Exception) {
                if (account == FollowFeed.owner) cloudWatchError = "云端追更没读到，晚点再试喵"
            } finally {
                if (coroutineContext[Job] == cloudWatchJob) cloudWatchLoading = false
            }
        }
    }

    fun selectMypixivTab(index: Int) {
        mypixivTab = index.coerceIn(0, 1)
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
                        .none { ContentFilter.visible(it.work) }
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
        if (mypixivTab == 0) {
            if (!mypixivWorksLoaded && !mypixivWorksLoading) loadMypixivWorks(null)
        } else {
            if (!mypixivNovelsLoaded && !mypixivNovelsLoading) loadMypixivNovels(null)
        }
    }

    fun loadMoreMypixiv() {
        if (mypixivTab == 0) {
            val cursor = mypixivWorksNext ?: return
            if (mypixivWorksLoading || mypixivWorksLoadingMore || mypixivWorksEnd) return
            loadMypixivWorks(cursor)
        } else {
            val cursor = mypixivNovelsNext ?: return
            if (mypixivNovelsLoading || mypixivNovelsLoadingMore || mypixivNovelsEnd) return
            loadMypixivNovels(cursor)
        }
    }

    /** 下拉刷新好P友：当前二级分类从首屏重拉。 */
    fun refreshMypixiv() {
        if (mypixivTab == 0) {
            if (mypixivWorksLoading || mypixivWorksLoadingMore) return
            mypixivRefreshing = true
            mypixivWorksEnd = false
            mypixivWorksNext = null
            loadMypixivWorks(null)
        } else {
            if (mypixivNovelsLoading || mypixivNovelsLoadingMore) return
            mypixivRefreshing = true
            mypixivNovelsEnd = false
            mypixivNovelsNext = null
            loadMypixivNovels(null)
        }
    }

    /** 下拉刷新最新：当前二级分类从首屏重拉。 */
    fun refreshNew() {
        if (newTab == 0) {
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
        if (cursor == null) mypixivWorksLoading = true else mypixivWorksLoadingMore = true
        mypixivWorksJob = viewModelScope.launch {
            val batch = runCatching { repository.mypixivIllusts(cursor) }
                .getOrDefault(RecommendBatch(emptyList(), null))
            if (cursor == null) {
                mypixivWorks = batch.items.distinctBy { it.id }
                    .mapIndexed { index, illust -> illust.copy(rank = index + 1) }
                mypixivWorksLoaded = true
            } else if (batch.items.isNotEmpty()) {
                val seen = mypixivWorks.mapTo(HashSet()) { it.id }
                val base = mypixivWorks.size
                // 序号跨页续编：解析器给的是页内 1..30，不重排每页都会从 #1 重来
                val appended = batch.items.filter { seen.add(it.id) }
                    .mapIndexed { index, illust -> illust.copy(rank = base + index + 1) }
                mypixivWorks = mypixivWorks + appended
            }
            mypixivWorksNext = batch.nextUrl?.takeIf { it != cursor }
            if (mypixivWorksNext == null) mypixivWorksEnd = true
            mypixivWorksLoading = false
            mypixivWorksLoadingMore = false
            mypixivRefreshing = false
        }
    }

    private fun loadMypixivNovels(cursor: String?) {
        if (cursor == null) mypixivNovelsLoading = true else mypixivNovelsLoadingMore = true
        mypixivNovelsJob = viewModelScope.launch {
            val batch = runCatching { repository.mypixivNovels(cursor) }
                .getOrDefault(com.nexio.pixiv.data.NovelBatch(emptyList(), null))
            if (cursor == null) {
                mypixivNovels = batch.items.distinctBy { it.id }
                mypixivNovelsLoaded = true
            } else if (batch.items.isNotEmpty()) {
                val seen = mypixivNovels.mapTo(HashSet()) { it.id }
                mypixivNovels = mypixivNovels + batch.items.filter { seen.add(it.id) }
            }
            mypixivNovelsNext = batch.nextUrl?.takeIf { it != cursor }
            if (mypixivNovelsNext == null) mypixivNovelsEnd = true
            mypixivNovelsLoading = false
            mypixivNovelsLoadingMore = false
            mypixivRefreshing = false
        }
    }

    // ── 最新 ───────────────────────────────────────────────
    fun ensureNewLoaded() {
        if (newTab == 0) {
            if (!newWorksLoaded && !newWorksLoading) loadNewWorks(refresh = true)
        } else {
            if (!newNovelsLoaded && !newNovelsLoading) loadNewNovels(refresh = true)
        }
    }

    fun loadMoreNew() {
        if (newTab == 0) {
            if (!newWorksLoading && !newWorksLoadingMore && !newWorksEnd) loadNewWorks(refresh = false)
        } else {
            if (!newNovelsLoading && !newNovelsLoadingMore && !newNovelsEnd) loadNewNovels(refresh = false)
        }
    }

    private fun loadNewWorks(refresh: Boolean) {
        if (refresh) {
            newWorksLoading = true
            illustCursor = null
            mangaCursor = null
            illustDone = false
            mangaDone = false
            newWorks = emptyList()
            newWorksEnd = false
            newWorksLoaded = false
        } else {
            newWorksLoadingMore = true
        }
        newWorksJob = viewModelScope.launch {
            coroutineScope {
                val illustId = if (refresh) null else illustCursor
                val mangaId = if (refresh) null else mangaCursor
                val illustDeferred = if (illustDone) null else async {
                    runCatching { repository.newIllusts("illust", illustId) }
                        .getOrDefault(RecommendBatch(emptyList(), null))
                }
                val mangaDeferred = if (mangaDone) null else async {
                    runCatching { repository.newIllusts("manga", mangaId) }
                        .getOrDefault(RecommendBatch(emptyList(), null))
                }
                val illustBatch = illustDeferred?.await()
                val mangaBatch = mangaDeferred?.await()
                if (illustDeferred != null) {
                    if (illustBatch!!.items.isEmpty()) illustDone = true
                    else illustCursor = illustBatch.items.minOf { it.id }.takeIf { it < (illustId ?: Long.MAX_VALUE) }
                }
                if (mangaDeferred != null) {
                    if (mangaBatch!!.items.isEmpty()) mangaDone = true
                    else mangaCursor = mangaBatch.items.minOf { it.id }.takeIf { it < (mangaId ?: Long.MAX_VALUE) }
                }
                val incoming = (illustBatch?.items.orEmpty() + mangaBatch?.items.orEmpty())
                    .sortedByDescending { it.id }
                val seen = newWorks.mapTo(HashSet()) { it.id }
                // 插画、漫画各自带页内序号，合并后按整体顺序重编，跨页也接着排
                newWorks = (newWorks + incoming.filter { seen.add(it.id) })
                    .mapIndexed { index, illust -> illust.copy(rank = index + 1) }
                newWorksLoaded = true
                if (illustDone && mangaDone) newWorksEnd = true
            }
            newWorksLoading = false
            newWorksLoadingMore = false
            newRefreshing = false
        }
    }

    private fun loadNewNovels(refresh: Boolean) {
        if (refresh) {
            newNovelsLoading = true
            novelCursor = null
            newNovels = emptyList()
            newNovelsEnd = false
            newNovelsLoaded = false
        } else {
            newNovelsLoadingMore = true
        }
        newNovelsJob = viewModelScope.launch {
            val batch = runCatching { repository.newNovels(if (refresh) null else novelCursor) }
                .getOrDefault(com.nexio.pixiv.data.NovelBatch(emptyList(), null))
            if (batch.items.isEmpty()) {
                newNovelsEnd = true
            } else {
                val seen = newNovels.mapTo(HashSet()) { it.id }
                newNovels = newNovels + batch.items.filter { seen.add(it.id) }
                novelCursor = batch.items.minOf { it.id }
                if (batch.nextUrl == null && batch.items.size < 20) newNovelsEnd = true
            }
            newNovelsLoaded = true
            newNovelsLoading = false
            newNovelsLoadingMore = false
            newRefreshing = false
        }
    }
}
