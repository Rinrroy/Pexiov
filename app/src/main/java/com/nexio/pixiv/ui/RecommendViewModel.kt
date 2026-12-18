package com.nexio.pixiv.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nexio.pixiv.data.AuthManager
import com.nexio.pixiv.data.ErrorText
import com.nexio.pixiv.data.Illust
import com.nexio.pixiv.data.PixivRepository
import com.nexio.pixiv.data.PixivisionApi
import com.nexio.pixiv.data.PixivisionItem
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * 推荐页数据持有者。
 *
 * 放在 ViewModel 里跨页面切换存活：切 tab（推荐页离开组合被销毁）或从二级页回来时，
 * 列表直接复用已加载结果，不再重新请求、不再重铺骨架；只有登录态变化或用户主动下拉刷新才重新拉。
 * 上滑触底时按响应里的 next_url 续接下页并去重追加；刷新会清掉游标从首屏重来。
 */
class RecommendViewModel(
    private val repository: PixivRepository = PixivRepository(),
) : ViewModel() {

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

    /** 推荐页顶部的 pixivision 特辑卡片（抓首页 HTML，取前若干条）。 */
    var pixivision by mutableStateOf<List<PixivisionItem>>(emptyList())
        private set

    private var nextUrl: String? = null
    private var job: Job? = null
    private var moreJob: Job? = null

    /** 首屏加载：已加载过就直接复用，切 tab / 从二级页回来不再重复请求。 */
    fun ensureLoaded() {
        if (!AuthManager.isLoggedIn || loaded || loading) return
        load()
    }

    /** 用户主动下拉刷新。 */
    fun refresh() {
        if (!AuthManager.isLoggedIn || loading || refreshing) return
        load(isRefresh = true)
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

    /** 触底续接：带上一批的 next_url 拉下一页，按 id 去重追加；失败保持游标可再触发。 */
    fun loadMore() {
        val cursor = nextUrl
        if (!AuthManager.isLoggedIn || loading || refreshing || loadingMore) return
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

    /** 登出：清掉账号推荐，重新登录后重新拉一次。 */
    fun clear() {
        job?.cancel()
        moreJob?.cancel()
        items = emptyList()
        nextUrl = null
        error = null
        loaded = false
        loading = false
        refreshing = false
        loadingMore = false
        endReached = false
    }
}
