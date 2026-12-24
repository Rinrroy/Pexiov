package com.nexio.pixiv.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nexio.pixiv.data.ErrorText
import com.nexio.pixiv.data.HistoryKind
import com.nexio.pixiv.data.HistoryStore
import com.nexio.pixiv.data.Illust
import com.nexio.pixiv.data.Novel
import com.nexio.pixiv.data.PixivRepository
import com.nexio.pixiv.data.RecommendBatch
import com.nexio.pixiv.data.UserProfile
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * 画师主页数据：资料 + 插画列表 + 小说列表（页内「插画 / 小说」分页切换），页面出栈时由 [PageViewModelScope] 一起清掉。
 *
 * - 插画按 app-api 的 `next_url` 游标续页（一次 30 条），上滑触底接着拉；
 * - 小说先取作者全部小说 id（网页 profile/all，未登录也能用），再按 30 条一批水合，
 *   同样触底续页，老作品不会只停在第一页。
 */
internal class UserViewModel(
    private val userId: Long,
    private val repository: PixivRepository = PixivRepository(),
) : ViewModel() {

    var profile by mutableStateOf<UserProfile?>(null)
        private set
    var works by mutableStateOf<List<Illust>>(emptyList())
        private set
    var loading by mutableStateOf(true)
        private set
    var loadingMore by mutableStateOf(false)
        private set
    var endReached by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)
        private set

    /** 作者作品总数（插画+漫画+小说，网页 profile/all）；拿不到为 0，界面回落到已加载数。 */
    var totalWorks by mutableStateOf(0)
        private set

    /** 作者的小说（按新→旧），第一次切到「小说」页才加载。 */
    var novels by mutableStateOf<List<Novel>>(emptyList())
        private set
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
    var tab by mutableStateOf(0)
        private set

    private var nextUrl: String? = null
    private var moreJob: Job? = null
    private var novelCursor = 0
    private var novelsJob: Job? = null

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
        nextUrl = null
        endReached = false
        loadingMore = false
        viewModelScope.launch {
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
            val batch = runCatching { repository.userIllustsBatch(userId) }
                .getOrDefault(RecommendBatch(emptyList(), null))
            works = batch.items.distinctBy { it.id }.mapIndexed { index, illust -> illust.copy(rank = index + 1) }
            nextUrl = batch.nextUrl
            endReached = batch.nextUrl == null
            if (loaded == null && works.isEmpty()) error = ErrorText.of("加载失败")
            loading = false
            // 首屏就拉小说 id：作者发过小说才显示「插画 / 小说」分页
            ensureNovelsLoaded()
        }
    }

    /** 上滑触底：按游标续接下一页；没有游标或正在加载时直接忽略。 */
    fun loadMore() {
        val cursor = nextUrl ?: return
        if (loading || loadingMore || endReached) return
        loadingMore = true
        moreJob = viewModelScope.launch {
            val batch = runCatching { repository.userIllustsBatch(userId, cursor) }
                .getOrDefault(RecommendBatch(emptyList(), null))
            if (batch.items.isNotEmpty()) {
                val seen = works.mapTo(HashSet()) { it.id }
                val base = works.size
                // 序号跨页续编：解析器给的是页内 1..30，不重排的话每页都会从 #1 重来
                val appended = batch.items.filter { seen.add(it.id) }
                    .mapIndexed { index, illust -> illust.copy(rank = base + index + 1) }
                works = works + appended
            }
            nextUrl = batch.nextUrl?.takeIf { it != cursor }
            if (nextUrl == null) endReached = true
            loadingMore = false
        }
    }

    /** 首屏就调用（用来判断作者有没有小说）：拿全部小说 id，再水合第一批。 */
    fun ensureNovelsLoaded() {
        if (novelsLoaded || novelsLoading) return
        novelsLoading = true
        novelsJob = viewModelScope.launch {
            val ids = runCatching { repository.userNovelIds(userId) }.getOrDefault(emptyList())
            novelIds = ids
            novelCursor = 0
            val first = ids.take(PAGE)
            val loaded = runCatching { repository.userNovels(userId, first) }.getOrDefault(emptyList())
            novels = loaded.distinctBy { it.id }
            novelCursor = first.size
            novelsEndReached = novelCursor >= ids.size
            novelsLoaded = true
            novelsLoading = false
            // 只写小说的作者：默认停在「小说」分页，不然一进来只看到空空的插画页
            if (works.isEmpty() && ids.isNotEmpty()) tab = 1
        }
    }

    /** 小说列表上滑触底：按 id 顺序再水合一批。 */
    fun loadMoreNovels() {
        if (novelsLoading || novelsLoadingMore || novelsEndReached || !novelsLoaded) return
        val batch = novelIds.drop(novelCursor).take(PAGE)
        if (batch.isEmpty()) {
            novelsEndReached = true
            return
        }
        novelsLoadingMore = true
        novelsJob = viewModelScope.launch {
            val loaded = runCatching { repository.userNovels(userId, batch) }.getOrDefault(emptyList())
            if (loaded.isNotEmpty()) {
                val seen = novels.mapTo(HashSet()) { it.id }
                novels = novels + loaded.filter { seen.add(it.id) }
            }
            novelCursor += batch.size
            novelsEndReached = novelCursor >= novelIds.size
            novelsLoadingMore = false
        }
    }

    private companion object {
        const val PAGE = 30
    }
}
