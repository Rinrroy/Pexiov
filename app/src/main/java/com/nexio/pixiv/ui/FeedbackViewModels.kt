package com.nexio.pixiv.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nexio.pixiv.data.Analytics
import com.nexio.pixiv.data.FeedbackClient
import com.nexio.pixiv.data.FeedbackKind
import com.nexio.pixiv.data.FeedbackRecord
import com.nexio.pixiv.data.I18n
import com.nexio.pixiv.data.RoadmapRecord
import kotlinx.coroutines.launch

/** 应用内反馈表单：类型、标题、内容、邮箱、提交状态。随页面出栈由 [PageViewModelScope] 一起清掉。 */
internal class FeedbackFormViewModel : ViewModel() {

    var kind by mutableStateOf(FeedbackKind.Bug)
    var title by mutableStateOf("")
    var content by mutableStateOf("")
    var email by mutableStateOf("")
    var submitting by mutableStateOf(false)
        private set
    var emailError by mutableStateOf(false)
        private set

    /** 提交成功后的单号；非空即代表当前处于「成功态」。 */
    var submittedId by mutableStateOf<String?>(null)
        private set

    val canSubmit: Boolean get() = content.trim().length >= 5 && !submitting

    /** 邮箱留空视为「不填」，只有填了才校验格式。 */
    fun validateEmail(): Boolean {
        val value = email.trim()
        emailError = value.isNotEmpty() && !EMAIL_PATTERN.matches(value)
        return !emailError
    }

    suspend fun submit(): Result<String> {
        if (!canSubmit) return Result.failure(IllegalArgumentException(I18n.t("反馈内容太短了喵，至少写 5 个字")))
        submitting = true
        val result = FeedbackClient.submit(kind = kind, title = title, content = content, email = email)
        submitting = false
        result.onSuccess { id ->
            submittedId = id.ifBlank { "—" }
            Analytics.log("feedback_submit", mapOf("kind" to kind.wire))
        }
        return result
    }

    /** 清空表单回到可填写状态（成功态点「再写一条」）。 */
    fun resetForNext() {
        title = ""
        content = ""
        email = ""
        emailError = false
        submittedId = null
    }

    private companion object {
        val EMAIL_PATTERN = Regex("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$")
    }
}

/** 我的反馈：本机提交过的反馈列表与删除。 */
internal class FeedbackHistoryViewModel : ViewModel() {

    var records by mutableStateOf<List<FeedbackRecord>>(emptyList())
        private set
    var loading by mutableStateOf(true)
        private set
    var error by mutableStateOf<String?>(null)
        private set
    var deleting by mutableStateOf(false)
        private set

    init {
        load()
    }

    fun load() {
        viewModelScope.launch {
            loading = true
            error = null
            FeedbackClient.fetchMine().fold(
                onSuccess = { list ->
                    records = list
                    error = null
                },
                onFailure = { error = it.message ?: I18n.t("加载失败喵") },
            )
            loading = false
        }
    }

    fun delete(id: String, onResult: (Result<Unit>) -> Unit) {
        if (deleting) return
        deleting = true
        viewModelScope.launch {
            val result = FeedbackClient.deleteMine(id)
            result.onSuccess { records = records.filterNot { it.id == id } }
            deleting = false
            onResult(result)
        }
    }
}

/** 开发进度：公开进度列表、筛选与分页。 */
internal class FeedbackRoadmapViewModel : ViewModel() {

    var records by mutableStateOf<List<RoadmapRecord>>(emptyList())
        private set
    var loading by mutableStateOf(false)
        private set
    var loadingMore by mutableStateOf(false)
        private set
    var hasMore by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)
        private set
    var filter by mutableStateOf<FeedbackKind?>(null)
        private set

    init {
        loadFirst()
    }

    fun selectFilter(kind: FeedbackKind?) {
        if (filter == kind) return
        filter = kind
        loadFirst()
    }

    fun loadFirst() {
        viewModelScope.launch {
            loading = true
            loadingMore = false
            error = null
            records = emptyList()
            hasMore = false
            FeedbackClient.fetchRoadmap(offset = 0, kind = filter).fold(
                onSuccess = { page ->
                    records = page.records
                    hasMore = page.hasMore
                    error = null
                },
                onFailure = { error = it.message ?: I18n.t("加载失败喵") },
            )
            loading = false
        }
    }

    fun loadMore() {
        if (loading || loadingMore || !hasMore) return
        loadingMore = true
        viewModelScope.launch {
            FeedbackClient.fetchRoadmap(offset = records.size, kind = filter).fold(
                onSuccess = { page ->
                    records = records + page.records
                    hasMore = page.hasMore
                },
                onFailure = { /* 留在底部，滚动再触发重试 */ },
            )
            loadingMore = false
        }
    }
}
