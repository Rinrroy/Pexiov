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
 * 画师主页数据：资料 + 插画列表 + 小说列表（同一页面混排），页面出栈时由 [PageViewModelScope] 一起清掉。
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

    private var nextUrl: String? = null
    private var moreJob: Job? = null
    private var novelIds: List<Long> = emptyList()
    private var novelCursor = 0
    private var novelsJob: Job? = null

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
            works = batch.items.distinctBy { it.id }
            nextUrl = batch.nextUrl
            endReached = batch.nextUrl == null
            if (loaded == null && works.isEmpty()) error = ErrorText.of("加载失败")
            loading = false
            // 作品和小说同一个页面展示：首屏一起拉，不用等切 tab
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
                works = works + batch.items.filter { seen.add(it.id) }
            }
            nextUrl = batch.nextUrl?.takeIf { it != cursor }
            if (nextUrl == null) endReached = true
            loadingMore = false
        }
    }

    /** 第一次切到「小说」页时调用：拿全部小说 id，再水合第一批。 */
    fun ensureNovelsLoaded() {
        if (novelsLoaded || novelsLoading) return
        novelsLoading = true
        novelsJob = viewModelScope.launch {
            novelIds = runCatching { repository.userNovelIds(userId) }.getOrDefault(emptyList())
            novelCursor = 0
            val first = novelIds.take(PAGE)
            val loaded = runCatching { repository.userNovels(userId, first) }.getOrDefault(emptyList())
            novels = loaded.distinctBy { it.id }
            novelCursor = first.size
            novelsEndReached = novelCursor >= novelIds.size
            novelsLoaded = true
            novelsLoading = false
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
