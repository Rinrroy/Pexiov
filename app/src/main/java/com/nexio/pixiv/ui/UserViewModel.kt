package com.nexio.pixiv.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nexio.pixiv.R
import com.nexio.pixiv.data.AuthManager
import com.nexio.pixiv.data.ErrorText
import com.nexio.pixiv.data.HistoryKind
import com.nexio.pixiv.data.HistoryStore
import com.nexio.pixiv.data.I18n.t
import com.nexio.pixiv.data.Illust
import com.nexio.pixiv.data.Novel
import com.nexio.pixiv.data.PixivRepository
import com.nexio.pixiv.data.UserNovelsAppApi
import com.nexio.pixiv.data.UserProfile
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * 画师主页数据：资料 + 插画列表 + 小说列表（页内「插画 / 小说」分页切换），页面出栈时由 [PageViewModelScope] 一起清掉。
 *
 * - 插画按 app-api 的 `next_url` 游标续页（一次 30 条），上滑触底接着拉；
 * - 小说登录后优先走 app-api 的 `v1/user/novels` 游标续页（与关注动态同源，不受网页账号隐藏 R-18 影响）；
 *   未登录或拿不到时退回网页 profile/all 拿全部小说 id，再按 30 条一批水合，同样触底续页。
 */
internal class UserViewModel(
    private val userId: Long,
    private val repository: PixivRepository = PixivRepository(),
) : ViewModel() {

    var profile by mutableStateOf<UserProfile?>(null)
        private set
    private val workPages = rankedIllustPages()
    val works: List<Illust> get() = workPages.items
    var loading by mutableStateOf(true)
        private set
    var loadingMore by mutableStateOf(false)
        private set
    var moreFailed by mutableStateOf(false)
        private set
    var novelsMoreFailed by mutableStateOf(false)
        private set
    var endReached by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)
        private set

    /** 作者作品总数（插画+漫画+小说，网页 profile/all）；拿不到为 0，界面回落到已加载数。 */
    var totalWorks by mutableIntStateOf(0)
        private set

    /** 作者的小说（按新→旧），第一次切到「小说」页才加载。 */
    private val novelPages = PagedItems(Novel::id)
    val novels: List<Novel> get() = novelPages.items
    var novelsLoading by mutableStateOf(false)
        private set
    var novelsLoadingMore by mutableStateOf(false)
        private set
    var novelsEndReached by mutableStateOf(false)
        private set
    var novelsLoaded by mutableStateOf(false)
        private set

    /** 作者的全部小说 id（按新→旧）；为空表示这位作者没发过小说，页面就不显示「插画 / 小说」切换。 */
    var novelIds by mutableStateOf<List<Long>>(emptyList())
        private set

    /** 当前显示的分页：0 = 插画，1 = 小说。 */
    var tab by mutableIntStateOf(0)
        private set

    private var nextUrl: String? = null
    private var moreJob: Job? = null
    private var novelCursor = 0
    private var novelsJob: Job? = null
    /** 小说走 app-api 游标分页（登录时）：与关注动态同源，包含网页 profile/all 隐藏的 R-18 小说。 */
    private var novelsViaApp = false
    private var novelsNextUrl: String? = null

    fun selectTab(index: Int) {
        if (index == tab || index !in 0..1) return
        tab = index
        if (index == 1) ensureNovelsLoaded()
    }

    init {
        load()
    }

    fun load() {
        moreJob?.cancel()
        moreFailed = false
        nextUrl = null
        endReached = false
        loadingMore = false
        moreJob = viewModelScope.launch {
            loading = true
            error = null
            val loaded = runCatching { repository.userProfile(userId) }.getOrNull()
            profile = loaded
            totalWorks = runCatching { repository.userWorkTotal(userId) }.getOrDefault(0)
            loaded?.let {
                HistoryStore.record(
                    kind = HistoryKind.User,
                    id = userId.toString(),
                    title = it.name,
                    cover = it.avatarUrl,
                )
            }
            val batch = pageOrNull { repository.userIllustsBatch(userId) }
            moreFailed = batch == null
            if (batch != null) {
                workPages.replace(batch.items)
                nextUrl = batch.nextUrl
                endReached = nextUrl == null
            }
            if (loaded == null && works.isEmpty()) error = ErrorText.of(t(R.string.failed_load))
            loading = false
            // 首屏就拉小说 id：作者发过小说才显示「插画 / 小说」分页
            ensureNovelsLoaded()
        }
    }

    /** 上滑触底：按游标续接下一页；没有游标或正在加载时直接忽略。 */
    fun loadMore() {
        if (loading || loadingMore || endReached) return
        val cursor = nextUrl
        loadingMore = true
        moreJob = viewModelScope.launch {
            val batch = pageOrNull { repository.userIllustsBatch(userId, cursor) }
            moreFailed = batch == null
            if (batch != null) {
                if (cursor == null) workPages.replace(batch.items) else workPages.append(batch.items)
                nextUrl = batch.nextUrl?.takeIf { it != cursor }
                endReached = nextUrl == null
                error = null
            }
            loadingMore = false
        }
    }

    /**
     * 首屏就调用（用来判断作者有没有小说）。登录后优先走 app-api 的 `v1/user/novels`：
     * 网页 `profile/all` 的 novels 键受网页账号 `user_x_restrict` 影响，隐藏 R-18 时连 id 都不会返回，
     * 而关注动态走 app-api 能看到这些小说，两边就会对不上。未登录或 app-api 拿不到时退回网页 id 水合。
     */
    fun ensureNovelsLoaded() {
        if (novelsLoaded || novelsLoading) return
        novelsLoading = true
        novelsMoreFailed = false
        novelsJob = viewModelScope.launch {
            val appBatch = if (AuthManager.isLoggedIn) {
                pageOrNull { UserNovelsAppApi.batch(userId) }
            } else {
                null
            }
            if (appBatch != null && (appBatch.items.isNotEmpty() || appBatch.nextUrl != null)) {
                novelsViaApp = true
                novelsNextUrl = appBatch.nextUrl
                novelPages.replace(appBatch.items)
                novelIds = appBatch.items.map { it.id }
                novelsEndReached = appBatch.nextUrl == null
                novelsLoaded = true
                novelsLoading = false
                if (works.isEmpty() && novelIds.isNotEmpty()) tab = 1
                return@launch
            }
            novelsViaApp = false
            val ids = pageOrNull { repository.userNovelIds(userId) }
            if (ids == null) {
                novelsMoreFailed = true
                novelsLoading = false
                return@launch
            }
            novelIds = ids
            novelCursor = 0
            appendWebNovels()
            novelsLoaded = true
            novelsLoading = false
            // 只写小说的作者：默认停在「小说」分页，不然一进来只看到空空的插画页
            if (works.isEmpty() && ids.isNotEmpty()) tab = 1
        }
    }

    /** 小说列表上滑触底：app-api 按游标续页，网页路径按 id 顺序再水合一批。 */
    fun loadMoreNovels() {
        if (novelsLoading || novelsLoadingMore || novelsEndReached || !novelsLoaded) return
        novelsLoadingMore = true
        novelsJob = viewModelScope.launch {
            val cursor = novelsNextUrl
            if (novelsViaApp && cursor != null) {
                val batch = pageOrNull { UserNovelsAppApi.batch(userId, cursor) }
                novelsMoreFailed = batch == null
                if (batch != null) {
                    novelPages.append(batch.items)
                    novelsNextUrl = batch.nextUrl?.takeIf { it != cursor }
                    novelsEndReached = novelsNextUrl == null
                }
            } else {
                appendWebNovels()
            }
            novelsLoadingMore = false
        }
    }

    private suspend fun appendWebNovels() {
        val batch = novelIds.subList(novelCursor, minOf(novelCursor + PAGE, novelIds.size))
        val loaded = pageOrNull { repository.userNovels(userId, batch) }
        novelsMoreFailed = loaded == null
        if (loaded == null) return
        novelPages.append(loaded)
        novelCursor += batch.size
        novelsEndReached = novelCursor >= novelIds.size
    }

    private companion object {
        const val PAGE = 30
    }
}
