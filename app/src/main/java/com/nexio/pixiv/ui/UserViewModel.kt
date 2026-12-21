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
import com.nexio.pixiv.data.PixivRepository
import com.nexio.pixiv.data.UserProfile
import kotlinx.coroutines.launch

/** 画师主页数据：资料 + 作品列表，页面出栈时由 [PageViewModelScope] 一起清掉。 */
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
    var error by mutableStateOf<String?>(null)
        private set

    init {
        load()
    }

    fun load() {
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
            works = runCatching { repository.userIllusts(userId) }.getOrDefault(emptyList())
            if (loaded == null && works.isEmpty()) error = ErrorText.of("加载失败")
            loading = false
        }
    }
}
