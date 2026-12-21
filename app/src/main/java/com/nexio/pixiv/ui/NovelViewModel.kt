package com.nexio.pixiv.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nexio.pixiv.data.I18n
import com.nexio.pixiv.data.Novel
import com.nexio.pixiv.data.PixivRepository
import kotlinx.coroutines.launch

/** 小说阅读页的正文加载：正文、失败原因、重试。页面出栈时由 [PageViewModelScope] 一起清掉。 */
internal class NovelViewModel(
    private val novel: Novel,
    private val repository: PixivRepository = PixivRepository(),
) : ViewModel() {

    var detail by mutableStateOf<Novel?>(null)
        private set
    var error by mutableStateOf<String?>(null)
        private set

    init {
        load()
    }

    fun load() {
        viewModelScope.launch {
            error = null
            val loaded = repository.novelDetail(novel.id)
            when {
                loaded == null || loaded.id != novel.id -> error = I18n.t("正文加载失败，请检查网络或访问权限")
                loaded.content.isBlank() -> error = I18n.t("暂时没有可阅读的正文")
                else -> detail = loaded.withPreview(novel)
            }
        }
    }
}
