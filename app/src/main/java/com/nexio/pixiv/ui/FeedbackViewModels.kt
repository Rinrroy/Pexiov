package com.nexio.pixiv.ui

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nexio.pixiv.R
import com.nexio.pixiv.data.Analytics
import com.nexio.pixiv.data.FeatureLog
import com.nexio.pixiv.data.FeedbackAttachments
import com.nexio.pixiv.data.FeedbackClient
import com.nexio.pixiv.data.FeedbackDraftAttachment
import com.nexio.pixiv.data.FeedbackKind
import com.nexio.pixiv.data.FeedbackRecord
import com.nexio.pixiv.data.I18n.t
import com.nexio.pixiv.data.RoadmapRecord
import java.io.ByteArrayOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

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

    /** 待提交的附件（图片 / 压缩包）。 */
    var attachments by mutableStateOf<List<FeedbackDraftAttachment>>(emptyList())
        private set

    val canSubmit: Boolean get() = content.trim().length >= 5 && !submitting

    /**
     * 从系统选择器拿到的 Uri 读成附件：读文件名 / MIME / 字节，按类型与大小上限校验后加入列表。
     * 成功返回 null，失败返回一句可直接 Toast 的提示。
     */
    suspend fun addAttachment(context: Context, uri: Uri): String? = withContext(Dispatchers.IO) {
        try {
            val resolver = context.contentResolver
            var displayName = ""
            var sizeHint = -1L
            resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { c ->
                if (c.moveToFirst()) {
                    val nameIdx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (nameIdx >= 0) displayName = c.getString(nameIdx).orEmpty()
                    val sizeIdx = c.getColumnIndex(OpenableColumns.SIZE)
                    if (sizeIdx >= 0 && !c.isNull(sizeIdx)) sizeHint = c.getLong(sizeIdx)
                }
            }
            val mime = resolver.getType(uri).orEmpty()
            if (displayName.isBlank()) displayName = uri.lastPathSegment?.substringAfterLast('/').orEmpty()
            val kind = FeedbackAttachments.kindOf(mime, displayName)
                ?: throw IllegalArgumentException(t(R.string.unknown_file_type_try_different))
            val maxBytes = FeedbackAttachments.maxBytes(kind)
            val tooBig = if (kind == FeedbackAttachments.KIND_IMAGE) t(R.string.image_too_large) else t(R.string.file_too_large)
            if (sizeHint > maxBytes) throw IllegalArgumentException(tooBig)
            FeedbackAttachments.validate(attachments, 1, sizeHint.coerceAtLeast(0))?.let { throw IllegalArgumentException(it) }
            val stream = resolver.openInputStream(uri) ?: throw IllegalStateException(t(R.string.couldnt_read_attachment))
            val bytes = stream.use { input ->
                val out = ByteArrayOutputStream()
                val buf = ByteArray(64 * 1024)
                var total = 0
                while (true) {
                    val n = input.read(buf)
                    if (n <= 0) break
                    total += n
                    if (total > maxBytes) throw IllegalArgumentException(tooBig)
                    out.write(buf, 0, n)
                }
                out.toByteArray()
            }
            if (bytes.isEmpty()) throw IllegalArgumentException(t(R.string.empty_attachment))
            FeedbackAttachments.validate(attachments, 1, bytes.size.toLong())?.let { throw IllegalArgumentException(it) }
            val attachment = FeedbackDraftAttachment(
                name = displayName.ifBlank { if (kind == FeedbackAttachments.KIND_IMAGE) "image" else "file" },
                mime = mime,
                kind = kind,
                bytes = bytes,
            )
            withContext(Dispatchers.Main.immediate) { attachments = attachments + attachment }
            null
        } catch (cancel: kotlinx.coroutines.CancellationException) {
            throw cancel
        } catch (e: Exception) {
            e.message?.takeIf { it.isNotBlank() } ?: t(R.string.couldnt_read_attachment)
        }
    }

    fun removeAttachment(index: Int) {
        if (index in attachments.indices) attachments = attachments.filterIndexed { i, _ -> i != index }
    }

    /** 邮箱留空视为「不填」，只有填了才校验格式。 */
    fun validateEmail(): Boolean {
        val value = email.trim()
        emailError = value.isNotEmpty() && !EMAIL_PATTERN.matches(value)
        return !emailError
    }

    suspend fun submit(): Result<String> {
        if (!canSubmit) return Result.failure(IllegalArgumentException(t(R.string.please_write_at_least_5)))
        submitting = true
        val sent = attachments
        FeatureLog.trace("反馈", "submit", "kind=${kind.wire} attachments=${sent.size}")
        val result = FeedbackClient.submit(kind = kind, title = title, content = content, email = email, attachments = sent)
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
        attachments = emptyList()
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
                onFailure = { error = it.message ?: t(R.string.load_failed_message) },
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

    private var request: Job? = null

    fun loadFirst() {
        request?.cancel()
        request = viewModelScope.launch {
            loading = true
            loadingMore = false
            error = null
            records = emptyList()
            hasMore = false
            val result = FeedbackClient.fetchRoadmap(offset = 0, kind = filter)
            ensureActive()
            result.fold(
                onSuccess = { page ->
                    records = page.records
                    hasMore = page.hasMore
                    error = null
                },
                onFailure = { error = it.message ?: t(R.string.load_failed_message) },
            )
            loading = false
        }
    }

    fun loadMore() {
        if (loading || loadingMore || !hasMore) return
        loadingMore = true
        error = null
        request = viewModelScope.launch {
            val result = FeedbackClient.fetchRoadmap(offset = records.size, kind = filter)
            ensureActive()
            result.fold(
                onSuccess = { page ->
                    records = records + page.records
                    hasMore = page.hasMore
                },
                onFailure = { error = it.message ?: t(R.string.failed_load) },
            )
            loadingMore = false
        }
    }
}
