package com.nexio.pixiv.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nexio.pixiv.R
import com.nexio.pixiv.data.AuthManager
import com.nexio.pixiv.data.I18n
import com.nexio.pixiv.data.Novel
import com.nexio.pixiv.data.NovelRelated
import com.nexio.pixiv.data.PixivRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** 刚读过的正文留一份在内存里：详情页点「阅读」进阅读器不用再等一次网络。 */
internal object NovelDetailCache {
    private const val LIMIT = 4
    private const val MAX_CHARS = 2_000_000
    private val entries = LinkedHashMap<Long, Novel>()

    fun get(id: Long): Novel? = synchronized(entries) { entries[id] }

    fun put(novel: Novel) {
        if (novel.content.isBlank()) return
        synchronized(entries) {
            entries.remove(novel.id)
            if (novel.content.length > MAX_CHARS) return
            entries[novel.id] = novel
            while (entries.size > LIMIT || entries.values.sumOf { it.content.length } > MAX_CHARS) {
                entries.remove(entries.keys.first())
            }
        }
    }
}

/** 小说详情与阅读器的正文加载：正文、失败原因、重试。页面出栈时由 [PageViewModelScope] 一起清掉。 */
internal class NovelViewModel(
    private val novel: Novel,
    private val repository: PixivRepository = PixivRepository(),
) : ViewModel() {

    var detail by mutableStateOf(NovelDetailCache.get(novel.id))
        private set
    var error by mutableStateOf<String?>(null)
        private set
    /** 作者的其他小说（详情页顶部作者行下方横排展示）。 */
    var otherNovels by mutableStateOf<List<Novel>>(emptyList())
        private set
    /** 相关推荐：按当前作品标签找的同标签小说（排除自己与同作者）。 */
    var related by mutableStateOf<List<Novel>>(emptyList())
        private set
    var relatedLoading by mutableStateOf(false)
        private set
    var relatedFailed by mutableStateOf(false)
        private set
    private var otherRequested = false
    private var relatedSeed: List<String> = emptyList()
    private var relatedJob: Job? = null

    init {
        if (detail == null) {
            loadRelated(novel)
            load()
        } else {
            loadRelated(detail ?: novel)
            loadOtherNovels(detail?.userId ?: novel.userId)
        }
    }

    fun load() {
        viewModelScope.launch {
            error = null
            val loaded = repository.novelDetail(novel.id)
            when {
                loaded == null || loaded.id != novel.id -> {
                    error = I18n.t(R.string.reader_load_failed)
                    loadOtherNovels(novel.userId)
                }
                loaded.content.isBlank() -> {
                    error = I18n.t(
                        if (AuthManager.isLoggedIn) R.string.no_text_available_read_yet else R.string.this_work_can_only_be,
                    )
                    loadRelated(loaded)
                    loadOtherNovels(loaded.userId.takeIf { it > 0 } ?: novel.userId)
                }
                else -> {
                    val merged = loaded.withPreview(novel)
                    detail = merged
                    NovelDetailCache.put(merged)
                    loadRelated(merged)
                    loadOtherNovels(merged.userId)
                }
            }
        }
    }

    private fun loadOtherNovels(authorId: Long) {
        if (authorId <= 0 || otherRequested) return
        otherRequested = true
        viewModelScope.launch {
            val works = runCatching {
                val ids = repository.userNovelIds(authorId).filter { it != novel.id }.take(12)
                repository.userNovels(authorId, ids)
            }.getOrDefault(emptyList())
            otherNovels = works.filter { it.id != novel.id }
        }
    }

    /** 相关推荐：用当前作品最多 3 个标签找同标签小说；同一组标签不重复请求。 */
    private fun loadRelated(source: Novel) {
        val tags = NovelRelated.seedTags(source.tags)
        if (tags.isEmpty() || tags == relatedSeed) return
        relatedSeed = tags
        relatedJob?.cancel()
        relatedLoading = true
        relatedFailed = false
        relatedJob = viewModelScope.launch {
            // 偶发失败（限流、断网）先自动再试一次，免得整块静默消失
            var items = fetchRelated(source)
            if (items == null) {
                delay(600)
                items = fetchRelated(source)
            }
            relatedLoading = false
            if (items == null) {
                relatedFailed = true
            } else {
                related = items
            }
        }
    }

    private suspend fun fetchRelated(source: Novel): List<Novel>? = try {
        repository.relatedNovels(source)
    } catch (cancel: CancellationException) {
        throw cancel
    } catch (_: Exception) {
        null
    }

    /** 相关推荐加载失败后重试。 */
    fun retryRelated() {
        relatedSeed = emptyList()
        related = emptyList()
        relatedFailed = false
        loadRelated(detail ?: novel)
    }
}
