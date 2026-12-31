package com.nexio.pixiv.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nexio.pixiv.R
import com.nexio.pixiv.data.CommentFailure
import com.nexio.pixiv.data.ErrorText
import com.nexio.pixiv.data.I18n.t
import com.nexio.pixiv.data.Illust
import com.nexio.pixiv.data.PixivRepository
import com.nexio.pixiv.data.PixivWeb
import com.nexio.pixiv.data.RecommendBatch
import com.nexio.pixiv.ui.components.InlineCommentsState
import com.nexio.pixiv.ui.screens.mergeIllustDetail
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

internal data class LikeNotice(val message: String, val needLogin: Boolean = false)

/**
 * 作品详情页的数据：详情补齐、相关推荐、作者的其他作品。
 *
 * 页面出栈时由 [PageViewModelScope] 连 ViewModel 一起清掉，不把整页作品列表留在 Activity 里。
 */
internal class DetailViewModel(
    private val initial: Illust,
    private val repository: PixivRepository = PixivRepository(),
    private val relatedRequest: suspend (Long, String?) -> RecommendBatch = repository::relatedBatch,
) : ViewModel() {

    var detail by mutableStateOf(initial)
        private set

    /** 详情接口还没返回（列表条目只有标题和封面）：简介区先出骨架占位。 */
    var detailLoading by mutableStateOf(initial.comment.isBlank() && initial.tags.isEmpty())
        private set
    var recommendations by mutableStateOf<List<Illust>>(emptyList())
        private set
    var relatedLoadingMore by mutableStateOf(false)
        private set
    var relatedEndReached by mutableStateOf(false)
        private set

    /** 首屏相关推荐正在请求（只在列表还空的时候用来显示加载中）。 */
    var relatedLoading by mutableStateOf(false)
        private set

    /** 首屏相关推荐请求失败（重试后仍失败）：详情页据此露出重试入口，而不是直接藏掉整块。 */
    var relatedFailed by mutableStateOf(false)
        private set
    private var relatedNextUrl: String? = null
    private var relatedJob: Job? = null
    private var relatedLoadMoreJob: Job? = null
    private var relatedGeneration = 0
    private val relatedIds = HashSet<Long>()
    var otherWorks by mutableStateOf<List<Illust>>(emptyList())
        private set

    var liking by mutableStateOf(false)
        private set
    var liked by mutableStateOf(false)
        private set

    /** 内嵌评论区状态随 ViewModel 保留：深层埋栈卸载后返回不再重新请求或闪现加载态。 */
    val commentsState = InlineCommentsState()

    /** 埋点是否已上报：埋层重新挂载时不重复计数。 */
    var analyticsLogged = false

    /** 最近一次已写入浏览历史的字段指纹：埋层后台预恢复时不重复写入，避免打乱浏览历史顺序或触发磁盘序列化。 */
    var lastRecordedHistoryKey: Any? = null

    /** 是否已过首次转场落定：埋层恢复挂载时立即可用，不再等待动画帧错开。 */
    val isSettled: Boolean get() = settleCommitted

    suspend fun likeArtwork(): LikeNotice? {
        if (liked || liking) return null
        liking = true
        return try {
            val added = PixivWeb.likeArtwork(detail.id)
            if (added) detail = detail.copy(likeCount = detail.likeCount + 1)
            liked = true
            if (added) null else LikeNotice(t(R.string.local_ui_0034))
        } catch (e: CancellationException) {
            throw e
        } catch (e: CommentFailure) {
            LikeNotice(e.message ?: t(R.string.local_ui_0090), e.needLogin)
        } catch (e: IOException) {
            LikeNotice(ErrorText.of(e))
        } catch (_: Exception) {
            LikeNotice(t(R.string.local_ui_0090))
        } finally {
            liking = false
        }
    }

    private var extrasStarted = false
    private var settleCommitted = false
    private var pendingDetail: Illust? = null

    init {
        // 网络请求可以先跑，但结果不能在看片/形变动画中途写进 Compose 状态：
        // detail 变化会重组整张详情页并重新布局，动画中提交会把连贯动画拖出掉帧。
        viewModelScope.launch {
            val fetched = repository.illustDetail(initial.id)?.takeIf { it.id == initial.id }
            if (fetched == null) {
                detailLoading = false
            } else {
                val merged = mergeIllustDetail(initial, fetched)
                if (settleCommitted) commitDetail(merged) else pendingDetail = merged
            }
        }
    }

    private fun commitDetail(merged: Illust) {
        val authorChanged = merged.userId != detail.userId
        detail = if (liked) merged.copy(likeCount = maxOf(detail.likeCount, merged.likeCount)) else merged
        detailLoading = false
        // 列表条目没带画师 id（如外链预览）时，等详情回来再拉其他作品。
        if (extrasStarted && authorChanged) loadOtherWorks(merged.userId)
    }

    /** 转场（含形变一镜到底）落定后先提交已拉回的详情补齐。 */
    fun commitPendingDetail() {
        settleCommitted = true
        pendingDetail?.let {
            pendingDetail = null
            commitDetail(it)
        }
    }

    /** 详情补齐错帧落稳后再启动二屏列表请求（相关推荐 + 作者其他作品）。 */
    fun startLoadingExtras() {
        loadExtras()
    }

    /** 转场（含形变一镜到底）落定后再提交详情，并请求二屏数据。 */
    fun onTransitionSettled() {
        commitPendingDetail()
        startLoadingExtras()
    }

    // 二屏列表等进入动画到终点，快速返回时不发出这两组请求。
    private fun loadExtras() {
        if (extrasStarted) return
        extrasStarted = true
        loadRelated()
        loadOtherWorks(detail.userId)
    }

    /** 相关推荐「换一批」：丢掉当前游标，从第一页重新取。 */
    fun refreshRelated() {
        if (!extrasStarted) return
        loadRelated()
    }

    private fun loadRelated() {
        relatedGeneration++
        val generation = relatedGeneration
        relatedLoadMoreJob?.cancel()
        relatedJob?.cancel()
        relatedLoadingMore = false
        // 立即重置去重索引，不能等请求返回才清，否则在途续页会往旧集合里写。
        relatedIds.clear()
        relatedIds.addAll(recommendations.map { it.id })
        relatedEndReached = false
        relatedNextUrl = null
        relatedFailed = false
        relatedLoading = true
        relatedJob = viewModelScope.launch {
            // 偶发失败（限流、断网）按指数退避自动重试，最多 3 次：600 / 1200 / 2400 ms
            var batch = fetchRelatedWithBackoff(initial.id, null)
            if (generation != relatedGeneration) return@launch
            relatedLoading = false
            if (batch == null) {
                relatedFailed = true
                return@launch
            }
            relatedIds.clear()
            recommendations = batch.items.filter { relatedIds.add(it.id) }
            relatedNextUrl = batch.nextUrl
            relatedEndReached = batch.nextUrl == null
        }
    }

    /**
     * 首屏相关推荐拉取：失败后最多自动重试 3 次，按 600 / 1200 / 2400 ms 指数退避，
     * 仍失败返回 null。限流/瞬时断网通常在前两次内恢复，避免整块被静默吞掉。
     */
    private suspend fun fetchRelatedWithBackoff(id: Long, cursor: String?): RecommendBatch? {
        var result = fetchRelated(id, cursor)
        if (result != null) return result
        var backoffMs = 600L
        repeat(3) {
            delay(backoffMs)
            backoffMs *= 2
            result = fetchRelated(id, cursor)
            if (result != null) return result
        }
        return null
    }

    /** 相关推荐请求：失败（网络异常 / 非 2xx）返回 null；协程取消照常向上抛。 */
    private suspend fun fetchRelated(id: Long, cursor: String? = null): RecommendBatch? = try {
        relatedRequest(id, cursor)
    } catch (cancel: CancellationException) {
        throw cancel
    } catch (_: Exception) {
        null
    }

    /** 详情页相关推荐复用瀑布流时继续取下一批；游标只按同一个 illust_id 续接。 */
    fun loadMoreRelated() {
        val cursor = relatedNextUrl ?: return
        if (relatedLoading || relatedLoadingMore || relatedEndReached) return
        relatedFailed = false
        relatedLoadingMore = true
        val generation = relatedGeneration
        relatedLoadMoreJob = viewModelScope.launch {
            try {
                val batch = fetchRelatedMoreWithRetry(initial.id, cursor)
                if (generation != relatedGeneration) return@launch
                if (batch != null) {
                    val fresh = batch.items.filter { relatedIds.add(it.id) }
                    if (fresh.isNotEmpty()) recommendations = recommendations + fresh
                    relatedNextUrl = batch.nextUrl?.takeIf { it != cursor }
                    relatedEndReached = relatedNextUrl == null
                    relatedFailed = false
                } else {
                    relatedFailed = true
                }
            } catch (cancel: CancellationException) {
                throw cancel
            } finally {
                if (generation == relatedGeneration) relatedLoadingMore = false
            }
        }
    }

    /**
     * 翻页拉取相关推荐：失败先自动重试一次（退避 600ms），仍失败返回 null。
     * 首屏走 [fetchRelatedWithBackoff]（3 次），翻页只加一次自动重试以免滚动时长时间卡住。
     */
    private suspend fun fetchRelatedMoreWithRetry(id: Long, cursor: String?): RecommendBatch? {
        val first = fetchRelated(id, cursor)
        if (first != null) return first
        delay(600)
        return fetchRelated(id, cursor)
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
