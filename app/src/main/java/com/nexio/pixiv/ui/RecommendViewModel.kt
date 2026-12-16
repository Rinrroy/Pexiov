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
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * 推荐页数据持有者。
 *
 * 放在 ViewModel 里跨页面切换存活：切 tab（推荐页离开组合被销毁）或从二级页回来时，
 * 列表直接复用已加载结果，不再重新请求、不再重铺骨架；只有登录态变化或用户主动下拉刷新才重新拉。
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
    var error by mutableStateOf<String?>(null)
        private set
    var loaded by mutableStateOf(false)
        private set

    private var job: Job? = null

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
        error = null
        if (isRefresh) refreshing = true else loading = true
        job = viewModelScope.launch {
            runCatching { repository.recommended() }
                .onSuccess {
                    items = it
                    loaded = true
                }
                .onFailure { if (items.isEmpty()) error = ErrorText.of(it) }
            loading = false
            refreshing = false
        }
    }

    /** 登出：清掉账号推荐，重新登录后重新拉一次。 */
    fun clear() {
        job?.cancel()
        items = emptyList()
        error = null
        loaded = false
        loading = false
        refreshing = false
    }
}
