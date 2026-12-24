package com.nexio.pixiv.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nexio.pixiv.data.Illust
import com.nexio.pixiv.data.PixivRepository
import com.nexio.pixiv.ui.screens.mergeIllustDetail
import kotlinx.coroutines.launch

/**
 * 作品详情页的数据：详情补齐、相关推荐、作者的其他作品。
 *
 * 页面出栈时由 [PageViewModelScope] 连 ViewModel 一起清掉，不把整页作品列表留在 Activity 里。
 */
internal class DetailViewModel(
    private val initial: Illust,
    private val repository: PixivRepository = PixivRepository(),
) : ViewModel() {

    var detail by mutableStateOf(initial)
        private set
    var recommendations by mutableStateOf<List<Illust>>(emptyList())
        private set
    var otherWorks by mutableStateOf<List<Illust>>(emptyList())
        private set

    private var extrasStarted = false
    private var settleCommitted = false
    private var pendingDetail: Illust? = null

    init {
        // 网络请求可以先跑，但结果不能在看片/形变动画中途写进 Compose 状态：
        // detail 变化会重组整张详情页并重新布局，动画中提交会把连贯动画拖出掉帧。
        viewModelScope.launch {
            repository.illustDetail(initial.id)?.takeIf { it.id == initial.id }?.let { d ->
                val merged = mergeIllustDetail(initial, d)
                if (settleCommitted) commitDetail(merged) else pendingDetail = merged
            }
        }
    }

    private fun commitDetail(merged: Illust) {
        val authorChanged = merged.userId != detail.userId
        detail = merged
        // 列表条目没带画师 id（如外链预览）时，等详情回来再拉其他作品。
        if (extrasStarted && authorChanged) loadOtherWorks(merged.userId)
    }

    /** 转场（含形变一镜到底）落定后再提交详情，并请求二屏数据。 */
    fun onTransitionSettled() {
        settleCommitted = true
        pendingDetail?.let { pendingDetail = null; commitDetail(it) }
        loadExtras()
    }

    // 二屏列表等进入动画到终点，快速返回时不发出这两组请求。
    private fun loadExtras() {
        if (extrasStarted) return
        extrasStarted = true
        loadRelated()
        loadOtherWorks(detail.userId)
    }

    private fun loadRelated() {
        viewModelScope.launch {
            recommendations = runCatching { repository.related(initial.id) }
                .getOrDefault(emptyList())
                .distinctBy { it.id }
        }
    }

    private fun loadOtherWorks(authorId: Long) {
        if (authorId <= 0) return
        viewModelScope.launch {
            val works = runCatching {
                repository.userWorks(authorId, excludeId = initial.id, limit = 10)
            }.getOrDefault(emptyList())
            if (authorId != detail.userId) return@launch
            otherWorks = works.map { work ->
                // 精简条目可能缺少署名。
                if (work.userName.isBlank()) work.copy(userName = detail.userName) else work
            }
        }
    }
}
