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
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch

class FeedViewModel : ViewModel() {
    internal var owner by mutableStateOf(FollowFeed.owner)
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

    init {
        // 离开动态页后仍然监听登出 / 换号，销毁旧账号的列表、游标和位置。
        viewModelScope.launch {
            snapshotFlow { FollowFeed.owner }.collect { account ->
                if (account != owner) {
                    request?.cancel()
                    request = null
                    page = null
                    scroll = LazyListState()
                    failedOffset = null
                    refreshing = false
                    loadingMore = false
                    manualMore = false
                    owner = account
                }
            }
        }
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
}
