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
import com.nexio.pixiv.data.PixivRepository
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

    init {
        if (detail == null) load()
    }

    fun load() {
        viewModelScope.launch {
            error = null
            val loaded = repository.novelDetail(novel.id)
            when {
                loaded == null || loaded.id != novel.id -> error = I18n.t(R.string.reader_load_failed)
                loaded.content.isBlank() -> error = I18n.t(
                    if (AuthManager.isLoggedIn) R.string.no_text_available_read_yet else R.string.this_work_can_only_be,
                )
                else -> {
                    val merged = loaded.withPreview(novel)
                    detail = merged
                    NovelDetailCache.put(merged)
                }
            }
        }
    }
}
