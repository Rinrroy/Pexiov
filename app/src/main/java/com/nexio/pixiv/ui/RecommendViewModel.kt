package com.nexio.pixiv.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nexio.pixiv.data.AuthManager
import com.nexio.pixiv.data.ContentFilter
import com.nexio.pixiv.data.ErrorText
import com.nexio.pixiv.data.Illust
import com.nexio.pixiv.data.Novel
import com.nexio.pixiv.data.NovelBatch
import com.nexio.pixiv.data.PixivRepository
import com.nexio.pixiv.data.PixivisionApi
import com.nexio.pixiv.data.PixivisionItem
import com.nexio.pixiv.data.R18Recommend
import com.nexio.pixiv.data.RecommendBatch
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch

/**
 * 推荐页数据持有者，照官方 App 主页分三栏：插画 / 漫画 / 小说。
 *
 * 放在 ViewModel 里跨页面切换存活：切 tab（推荐页离开组合被销毁）或从二级页回来时，
 * 列表直接复用已加载结果，不再重新请求、不再重铺骨架；只有登录态变化或用户主动下拉刷新才重新拉。
 * 上滑触底时按响应里的 next_url 续接下页并去重追加；刷新成功后替换游标。
 */
class RecommendViewModel internal constructor(
    private val account: () -> Long,
    private val illustrations: suspend (String?) -> RecommendBatch,
    private val manga: suspend (String?) -> RecommendBatch,
    private val novelPage: suspend (String?) -> NovelBatch,
    private val features: suspend () -> List<PixivisionItem>,
    /** 官网 R-18 推荐（app-api 推荐流不返回 R-18）；只在一「要看 R-18」的口径下才调用。 */
    private val r18Illusts: suspend () -> List<Illust> = { emptyList() },
    private val r18Mangas: suspend () -> List<Illust> = { emptyList() },
    private val r18Novels: suspend () -> List<Novel> = { emptyList() },
    scope: CoroutineScope? = null,
) : ViewModel() {
    constructor() : this(PixivRepository())

    constructor(repository: PixivRepository) : this(
        { if (AuthManager.isLoggedIn) AuthManager.userId else 0L },
        repository::recommended,
        repository::recommendedManga,
        repository::recommendedNovels,
        { PixivisionApi.list(10) },
        { R18Recommend.illusts() },
        { R18Recommend.mangas() },
        { R18Recommend.novels() },
    )

    private val requests = scope ?: viewModelScope
    var owner by mutableLongStateOf(account())
        private set

    internal val currentAccount: Long get() = account()
    private fun ownsAccount() = owner > 0L && owner == currentAccount

    /** 当前分类：0 = 插画，1 = 漫画，2 = 小说。 */
    var tab by mutableIntStateOf(0)
        private set

    private val failedPages = androidx.compose.runtime.mutableStateMapOf<Int, Boolean>()
    internal val moreFailed: Boolean get() = failedPages[tab] == true

    // ── 插画 ───────────────────────────────────────────────
    private val illustPages = rankedIllustPages()
    val items: List<Illust> get() = illustPages.items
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
    private val mangaPages = rankedIllustPages()
    val mangaItems: List<Illust> get() = mangaPages.items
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
    private val novelPages = PagedItems(Novel::id)
    val novels: List<Novel> get() = novelPages.items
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
    private var featureJob: Job? = null
    private var resetScroll = false

    internal fun consumeScrollReset(): Boolean = resetScroll.also { resetScroll = false }

    init {
        // 推荐页离开组合后仍要取消旧账号的请求；新账号由页面可见时按当前分类懒加载。
        requests.launch {
            snapshotFlow { account() }.collect { current ->
                if (current != owner) {
                    clear()
                    resetScroll = true
                    owner = current
                }
            }
        }
    }

    // 即使底层吞掉取消或在账号观察器运行前返回，也不能回写列表、错误或加载标记。
    private fun <T> request(fetch: suspend () -> T, applyResult: (Result<T>) -> Unit): Job {
        val expected = owner
        return requests.launch {
            val result = try {
                Result.success(fetch())
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Result.failure(e)
            }
            ensureActive()
            if (expected == owner && expected == account()) applyResult(result)
        }
    }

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
        if (!ownsAccount() || loaded || loading) return
        load()
    }

    fun ensureMangaLoaded() {
        if (!ownsAccount() || mangaLoaded || mangaLoading) return
        loadManga()
    }

    fun ensureNovelsLoaded() {
        if (!ownsAccount() || novelsLoaded || novelsLoading) return
        loadNovels()
    }

    /** 用户主动下拉刷新：只刷新当前分类。 */
    fun refresh() {
        if (!ownsAccount()) return
        when (tab) {
            0 -> if (!loading && !refreshing) load(isRefresh = true)
            1 -> if (!mangaLoading && !mangaRefreshing) loadManga(isRefresh = true)
            else -> if (!novelsLoading && !novelsRefreshing) loadNovels(isRefresh = true)
        }
    }

    fun load(isRefresh: Boolean = false) {
        if (!ownsAccount()) return
        failedPages.remove(0)
        featureJob?.cancel()
        job?.cancel()
        moreJob?.cancel()
        error = null
        loadingMore = false
        refreshing = isRefresh
        loading = !isRefresh
        // 特辑卡片单独拉：它挂了不影响推荐列表
        featureJob = request(features) { result -> result.onSuccess { pixivision = it } }
        job = request({ withR18Top({ illustrations(null) }) { r18Illusts() } }) { result ->
            result
                .onSuccess { batch ->
                    illustPages.replace(batch.items, keepAsIs = true)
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
        if (!ownsAccount()) return
        failedPages.remove(1)
        mangaJob?.cancel()
        mangaMoreJob?.cancel()
        mangaError = null
        mangaLoadingMore = false
        mangaRefreshing = isRefresh
        mangaLoading = !isRefresh
        mangaJob = request({ withR18Top({ manga(null) }) { r18Mangas() } }) { result ->
            result
                .onSuccess { batch ->
                    mangaPages.replace(batch.items, keepAsIs = true)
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
        if (!ownsAccount()) return
        failedPages.remove(2)
        novelsJob?.cancel()
        novelsMoreJob?.cancel()
        novelsError = null
        novelsLoadingMore = false
        novelsRefreshing = isRefresh
        novelsLoading = !isRefresh
        novelsJob = request({ withR18TopNovels({ novelPage(null) }) { r18Novels() } }) { result ->
            result
                .onSuccess { batch ->
                    novelPages.replace(batch.items, keepAsIs = true)
                    novelsNextUrl = batch.nextUrl
                    novelsEndReached = batch.nextUrl == null
                    novelsLoaded = true
                }
                .onFailure { if (novels.isEmpty()) novelsError = ErrorText.of(it) }
            novelsLoading = false
            novelsRefreshing = false
        }
    }

    /**
     * 请求口径要看 R-18 时，把官网 R-18 推荐并到 app-api 推荐流前面（app-api 推荐流不出 R-18）。
     * 两路并发：官网首页整包很大，串行会把首屏拖成「app-api 时间 + 官网时间」。
     */
    private suspend fun withR18Top(batch: suspend () -> RecommendBatch, r18: suspend () -> List<Illust>): RecommendBatch =
        coroutineScope {
            val extraTask = if (ContentFilter.r18Wanted()) async { r18OrEmpty(r18) } else null
            val base = batch()
            val extra = extraTask?.await().orEmpty()
            if (extra.isEmpty()) base else base.copy(items = (extra + base.items).distinctBy { it.id })
        }

    private suspend fun withR18TopNovels(batch: suspend () -> NovelBatch, r18: suspend () -> List<Novel>): NovelBatch =
        coroutineScope {
            val extraTask = if (ContentFilter.r18Wanted()) async { r18OrEmpty(r18) } else null
            val base = batch()
            val extra = extraTask?.await().orEmpty()
            if (extra.isEmpty()) base else base.copy(items = (extra + base.items).distinctBy { it.id })
        }

    /** 官网 R-18 推荐是增强项：失败或超时就当没有，但不能吞掉协程取消。 */
    private suspend fun <T> r18OrEmpty(block: suspend () -> List<T>): List<T> = try {
        block()
    } catch (cancel: CancellationException) {
        throw cancel
    } catch (_: Exception) {
        emptyList()
    }

    /** 触底续接：按当前分类带上一批的 next_url 拉下一页，按 id 去重追加。 */
    fun loadMore() {
        if (!ownsAccount()) return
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
        failedPages.remove(0)
        loadingMore = true
        moreJob = request({ illustrations(cursor) }) { result ->
            result
                .onSuccess { batch ->
                    illustPages.append(batch.items)
                    nextUrl = batch.nextUrl
                    if (batch.nextUrl == null) endReached = true
                }
                .onFailure { failedPages[0] = true }
            loadingMore = false
        }
    }

    private fun loadMoreManga() {
        val cursor = mangaNextUrl
        if (mangaLoading || mangaRefreshing || mangaLoadingMore) return
        if (mangaEndReached || cursor.isNullOrBlank()) return
        failedPages.remove(1)
        mangaLoadingMore = true
        mangaMoreJob = request({ manga(cursor) }) { result ->
            result
                .onSuccess { batch ->
                    mangaPages.append(batch.items)
                    mangaNextUrl = batch.nextUrl
                    if (batch.nextUrl == null) mangaEndReached = true
                }
                .onFailure { failedPages[1] = true }
            mangaLoadingMore = false
        }
    }

    private fun loadMoreNovels() {
        val cursor = novelsNextUrl
        if (novelsLoading || novelsRefreshing || novelsLoadingMore) return
        if (novelsEndReached || cursor.isNullOrBlank()) return
        failedPages.remove(2)
        novelsLoadingMore = true
        novelsMoreJob = request({ novelPage(cursor) }) { result ->
            result
                .onSuccess { batch ->
                    novelPages.append(batch.items)
                    novelsNextUrl = batch.nextUrl
                    if (batch.nextUrl == null) novelsEndReached = true
                }
                .onFailure { failedPages[2] = true }
            novelsLoadingMore = false
        }
    }

    private fun clear() {
        failedPages.clear()
        featureJob?.cancel()
        job?.cancel()
        moreJob?.cancel()
        mangaJob?.cancel()
        mangaMoreJob?.cancel()
        novelsJob?.cancel()
        novelsMoreJob?.cancel()
        illustPages.clear()
        mangaPages.clear()
        novelPages.clear()
        pixivision = emptyList()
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
