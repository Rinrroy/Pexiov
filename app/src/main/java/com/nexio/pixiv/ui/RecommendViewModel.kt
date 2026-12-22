package com.nexio.pixiv.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nexio.pixiv.data.AuthManager
import com.nexio.pixiv.data.ErrorText
import com.nexio.pixiv.data.Illust
import com.nexio.pixiv.data.Novel
import com.nexio.pixiv.data.PixivRepository
import com.nexio.pixiv.data.PixivisionApi
import com.nexio.pixiv.data.PixivisionItem
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * 推荐页数据持有者，照官方 App 主页分三栏：插画 / 漫画 / 小说。
 *
 * 放在 ViewModel 里跨页面切换存活：切 tab（推荐页离开组合被销毁）或从二级页回来时，
 * 列表直接复用已加载结果，不再重新请求、不再重铺骨架；只有登录态变化或用户主动下拉刷新才重新拉。
 * 上滑触底时按响应里的 next_url 续接下页并去重追加；刷新会清掉游标从首屏重来。
 */
class RecommendViewModel(
    private val repository: PixivRepository = PixivRepository(),
) : ViewModel() {

    /** 当前分类：0 = 插画，1 = 漫画，2 = 小说。 */
    var tab by mutableStateOf(0)
        private set

    // ── 插画 ───────────────────────────────────────────────
    var items by mutableStateOf<List<Illust>>(emptyList())
        private set
    var loading by mutableStateOf(false)
        private set
    var refreshing by mutableStateOf(false)
        private set
    var loadingMore by mutableStateOf(false)
        private set
    var endReached by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)
        private set
    var loaded by mutableStateOf(false)
        private set

    // ── 漫画 ───────────────────────────────────────────────
    var mangaItems by mutableStateOf<List<Illust>>(emptyList())
        private set
    var mangaLoading by mutableStateOf(false)
        private set
    var mangaRefreshing by mutableStateOf(false)
        private set
    var mangaLoadingMore by mutableStateOf(false)
        private set
    var mangaEndReached by mutableStateOf(false)
        private set
    var mangaError by mutableStateOf<String?>(null)
        private set
    var mangaLoaded by mutableStateOf(false)
        private set

    // ── 小说 ───────────────────────────────────────────────
    var novels by mutableStateOf<List<Novel>>(emptyList())
        private set
    var novelsLoading by mutableStateOf(false)
        private set
    var novelsRefreshing by mutableStateOf(false)
        private set
    var novelsLoadingMore by mutableStateOf(false)
        private set
    var novelsEndReached by mutableStateOf(false)
        private set
    var novelsError by mutableStateOf<String?>(null)
        private set
    var novelsLoaded by mutableStateOf(false)
        private set

    /** 推荐页顶部的 pixivision 特辑卡片（抓首页 HTML，取前若干条）。 */
    var pixivision by mutableStateOf<List<PixivisionItem>>(emptyList())
        private set

    private var nextUrl: String? = null
    private var mangaNextUrl: String? = null
    private var novelsNextUrl: String? = null
    private var job: Job? = null
    private var moreJob: Job? = null
    private var mangaJob: Job? = null
    private var mangaMoreJob: Job? = null
    private var novelsJob: Job? = null
    private var novelsMoreJob: Job? = null

    /** 切换分类：第一次切到该分类才拉首屏。 */
    fun selectTab(index: Int) {
        tab = index.coerceIn(0, 2)
        when (tab) {
            0 -> ensureLoaded()
            1 -> ensureMangaLoaded()
            else -> ensureNovelsLoaded()
        }
    }

    /** 首屏加载：已加载过就直接复用，切 tab / 从二级页回来不再重复请求。 */
    fun ensureLoaded() {
        if (!AuthManager.isLoggedIn || loaded || loading) return
        load()
    }

    fun ensureMangaLoaded() {
        if (!AuthManager.isLoggedIn || mangaLoaded || mangaLoading) return
        loadManga()
    }

    fun ensureNovelsLoaded() {
        if (!AuthManager.isLoggedIn || novelsLoaded || novelsLoading) return
        loadNovels()
    }

    /** 用户主动下拉刷新：只刷新当前分类。 */
    fun refresh() {
        if (!AuthManager.isLoggedIn) return
        when (tab) {
            0 -> if (!loading && !refreshing) load(isRefresh = true)
            1 -> if (!mangaLoading && !mangaRefreshing) loadManga(isRefresh = true)
            else -> if (!novelsLoading && !novelsRefreshing) loadNovels(isRefresh = true)
        }
    }

    fun load(isRefresh: Boolean = false) {
        if (!AuthManager.isLoggedIn) return
        job?.cancel()
        moreJob?.cancel()
        error = null
        loadingMore = false
        nextUrl = null
        endReached = false
        if (isRefresh) refreshing = true else loading = true
        // 特辑卡片单独拉：它挂了不影响推荐列表
        viewModelScope.launch {
            pixivision = PixivisionApi.list(10)
        }
        job = viewModelScope.launch {
            runCatching { repository.recommended() }
                .onSuccess { batch ->
                    items = batch.items
                    nextUrl = batch.nextUrl
                    endReached = batch.nextUrl == null
                    loaded = true
                }
                .onFailure { if (items.isEmpty()) error = ErrorText.of(it) }
            loading = false
            refreshing = false
        }
    }

    fun loadManga(isRefresh: Boolean = false) {
        if (!AuthManager.isLoggedIn) return
        mangaJob?.cancel()
        mangaMoreJob?.cancel()
        mangaError = null
        mangaLoadingMore = false
        mangaNextUrl = null
        mangaEndReached = false
        if (isRefresh) mangaRefreshing = true else mangaLoading = true
        mangaJob = viewModelScope.launch {
            runCatching { repository.recommendedManga() }
                .onSuccess { batch ->
                    mangaItems = batch.items
                    mangaNextUrl = batch.nextUrl
                    mangaEndReached = batch.nextUrl == null
                    mangaLoaded = true
                }
                .onFailure { if (mangaItems.isEmpty()) mangaError = ErrorText.of(it) }
            mangaLoading = false
            mangaRefreshing = false
        }
    }

    fun loadNovels(isRefresh: Boolean = false) {
        if (!AuthManager.isLoggedIn) return
        novelsJob?.cancel()
        novelsMoreJob?.cancel()
        novelsError = null
        novelsLoadingMore = false
        novelsNextUrl = null
        novelsEndReached = false
        if (isRefresh) novelsRefreshing = true else novelsLoading = true
        novelsJob = viewModelScope.launch {
            runCatching { repository.recommendedNovels() }
                .onSuccess { batch ->
                    novels = batch.items
                    novelsNextUrl = batch.nextUrl
                    novelsEndReached = batch.nextUrl == null
                    novelsLoaded = true
                }
                .onFailure { if (novels.isEmpty()) novelsError = ErrorText.of(it) }
            novelsLoading = false
            novelsRefreshing = false
        }
    }

    /** 触底续接：按当前分类带上一批的 next_url 拉下一页，按 id 去重追加。 */
    fun loadMore() {
        if (!AuthManager.isLoggedIn) return
        when (tab) {
            0 -> loadMoreIllusts()
            1 -> loadMoreManga()
            else -> loadMoreNovels()
        }
    }

    private fun loadMoreIllusts() {
        val cursor = nextUrl
        if (loading || refreshing || loadingMore) return
        if (endReached || cursor.isNullOrBlank()) return
        loadingMore = true
        moreJob = viewModelScope.launch {
            runCatching { repository.recommended(cursor) }
                .onSuccess { batch ->
                    val seen = items.mapTo(HashSet()) { it.id }
                    val base = items.size
                    // 序号跨页续编，不按每页从 1 重排（倒影带上的 #名次 才不会重复）
                    val appended = batch.items.filter { seen.add(it.id) }
                        .mapIndexed { index, illust -> illust.copy(rank = base + index + 1) }
                    items = items + appended
                    nextUrl = batch.nextUrl
                    if (batch.nextUrl == null) endReached = true
                }
            loadingMore = false
        }
    }

    private fun loadMoreManga() {
        val cursor = mangaNextUrl
        if (mangaLoading || mangaRefreshing || mangaLoadingMore) return
        if (mangaEndReached || cursor.isNullOrBlank()) return
        mangaLoadingMore = true
        mangaMoreJob = viewModelScope.launch {
            runCatching { repository.recommendedManga(cursor) }
                .onSuccess { batch ->
                    val seen = mangaItems.mapTo(HashSet()) { it.id }
                    val base = mangaItems.size
                    val appended = batch.items.filter { seen.add(it.id) }
                        .mapIndexed { index, illust -> illust.copy(rank = base + index + 1) }
                    mangaItems = mangaItems + appended
                    mangaNextUrl = batch.nextUrl
                    if (batch.nextUrl == null) mangaEndReached = true
                }
            mangaLoadingMore = false
        }
    }

    private fun loadMoreNovels() {
        val cursor = novelsNextUrl
        if (novelsLoading || novelsRefreshing || novelsLoadingMore) return
        if (novelsEndReached || cursor.isNullOrBlank()) return
        novelsLoadingMore = true
        novelsMoreJob = viewModelScope.launch {
            runCatching { repository.recommendedNovels(cursor) }
                .onSuccess { batch ->
                    val seen = novels.mapTo(HashSet()) { it.id }
                    novels = novels + batch.items.filter { seen.add(it.id) }
                    novelsNextUrl = batch.nextUrl
                    if (batch.nextUrl == null) novelsEndReached = true
                }
            novelsLoadingMore = false
        }
    }

    /** 登出：清掉账号推荐，重新登录后重新拉一次。 */
    fun clear() {
        job?.cancel()
        moreJob?.cancel()
        mangaJob?.cancel()
        mangaMoreJob?.cancel()
        novelsJob?.cancel()
        novelsMoreJob?.cancel()
        items = emptyList()
        mangaItems = emptyList()
        novels = emptyList()
        nextUrl = null
        mangaNextUrl = null
        novelsNextUrl = null
        error = null
        mangaError = null
        novelsError = null
        loaded = false
        mangaLoaded = false
        novelsLoaded = false
        loading = false
        refreshing = false
        loadingMore = false
        mangaLoading = false
        mangaRefreshing = false
        mangaLoadingMore = false
        novelsLoading = false
        novelsRefreshing = false
        novelsLoadingMore = false
        endReached = false
        mangaEndReached = false
        novelsEndReached = false
    }
}
