package com.nexio.pixiv.data

import android.content.Context
import com.nexio.pixiv.R
import java.io.File
import java.io.IOException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import okhttp3.Call

internal data class DownloadProgress(val key: String, val bytes: Long = 0, val total: Long = -1)

/** 进程内单消费者。所有磁盘写入串行执行，网络、文件和相册 I/O 均不占用界面线程。 */
object DownloadQueue {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    // 通知同步含通知栏/渠道 Binder IPC：放到独立 FIFO 单线程执行，既不在主线程/业务锁内卡 IPC，也不丢中间完成事件。
    private val notifyExecutor = java.util.concurrent.Executors.newSingleThreadExecutor { r ->
        Thread(r, "Pexiov-DownloadNotify").apply { isDaemon = true }
    }
    private val changes = Channel<Unit>(Channel.CONFLATED)
    private val writes = Mutex()
    private lateinit var store: DownloadStore
    private lateinit var appContext: Context
    private var persisted: DownloadState? = null
    private var currentCall: Call? = null
    private var currentJob: Job? = null
    private var removed = false
    private var interrupted = false
    private val stateFlow = MutableStateFlow(DownloadState())
    private val progressFlow = MutableStateFlow<DownloadProgress?>(null)
    private val errorFlow = MutableStateFlow<Int?>(null)
    internal val state = stateFlow.asStateFlow()
    internal val progress = progressFlow.asStateFlow()
    internal val errorMessage = errorFlow.asStateFlow()

    @Synchronized
    fun init(context: Context) {
        if (::store.isInitialized) return
        val app = context.applicationContext
        appContext = app
        store = DownloadStore(File(app.noBackupFilesDir, "original-downloads.json"))
        scope.launch {
            for (event in changes) {
                try {
                    if (persisted == null) {
                        val loaded = store.load()
                        synchronized(this@DownloadQueue) {
                            persisted = loaded
                            stateFlow.value = loaded.enqueue(state.value.pages)
                            refreshNotification()
                        }
                    }
                    checkpoint()
                    errorFlow.value = null
                    startNext(app)
                } catch (_: Exception) {
                    errorFlow.value = if (persisted == null) R.string.download_read_error else R.string.download_write_error
                }
            }
        }
        wake()
    }

    /** 返回实际新增的页数，已在队列内的页（含已完成、失败）不重复加入。 */
    fun enqueue(illust: Illust, indices: List<Int>): Int {
        val added = enqueue(
            illust.id,
            illust.title,
            illust.userName,
            illust.type,
            illust.pageUrls,
            indices,
            userId = illust.userId,
            illust = illust,
        )
        if (added > 0) Analytics.log("download", mapOf("count" to added))
        return added
    }

    internal fun enqueue(
        id: Long,
        title: String,
        userName: String,
        type: Int,
        urls: List<String>,
        indices: List<Int>,
        userId: Long = 0L,
        illust: Illust? = null,
    ): Int {
        val dir = SaveFileName.imageSubDir(type, AppSettings.saveByType)
        val rename = AppSettings.renameOnSave
        // 印上提交时的相册页序：正序从最后一页往回写，相册按保存时间最新在前时，第一页就在最上面。
        val requests = GallerySaveOrder.writeOrder(indices, AppSettings.saveOrder).mapNotNull { index ->
            val url = urls.getOrNull(index) ?: return@mapNotNull null
            val base = SaveFileName.base(title, userName, id, index, rename)
            DownloadPage(id, index, title, url, base, dir)
        }
        val added = synchronized(this) {
            val before = state.value
            val (updated, count) = before.enqueueCount(requests)
            if (updated !== before) update(updated)
            count
        }
        val work = illust ?: Illust(
            rank = 0,
            id = id,
            title = title,
            userName = userName,
            userId = userId,
            tags = emptyList(),
            width = 0,
            height = 0,
            viewCount = 0,
            thumbUrl = urls.firstOrNull().orEmpty(),
            type = type,
            pageCount = urls.size.coerceAtLeast(1),
        )
        LikeAutomation.onDownload(work)
        return added
    }

    /** 动图（ugoira）整段编码成 GIF 存相册：一条队列任务，不计页数。 */
    fun enqueueUgoiraGif(illust: Illust): Int {
        val dir = SaveFileName.imageSubDir(2, AppSettings.saveByType)
        val page = DownloadPage(
            id = illust.id,
            index = 0,
            title = illust.title,
            url = UgoiraGifUrlPrefix + illust.id,
            base = SaveFileName.gifBase(illust.title, illust.userName, illust.id, AppSettings.renameOnSave),
            dir = dir,
        )
        val added = synchronized(this) {
            val before = state.value
            val (updated, count) = before.enqueueCount(listOf(page))
            if (updated !== before) update(updated)
            count
        }
        if (added > 0) Analytics.log("download", mapOf("count" to added))
        LikeAutomation.onDownload(illust)
        return added
    }

    @Synchronized
    internal fun setPaused(paused: Boolean) {
        update(state.value.copy(paused = paused))
        if (paused) interruptActive()
    }

    private fun interruptActive() {
        interrupted = true
        currentCall?.cancel()
        currentJob?.cancel()
    }

    @Synchronized
    internal fun retry(key: String? = null) = update(state.value.retry(key))

    @Synchronized
    internal fun clearCompleted() = update(state.value.clearCompleted())

    /**
     * 移除一条下载请求：等待中的取消排队，正在下的中止当前请求，失败的丢弃失败页；
     * 已保存的只删记录（相册里的图不动）。上一个进程留下的半成品相册行顺手清掉。
     */
    @Synchronized
    internal fun remove(key: String) {
        val before = state.value
        val target = before.pages.firstOrNull { it.key == key } ?: return
        val active = progressFlow.value?.key == key
        if (active) {
            removed = true
            interruptActive()
        }
        update(before.remove(key))
        val leftover = target.pendingUri
        if (!active && leftover != null && ::appContext.isInitialized) {
            val app = appContext
            scope.launch { runCatching { ImageSaver.cancelPending(app, leftover) } }
        }
    }

    internal fun wake() {
        changes.trySend(Unit)
    }

    private fun update(next: DownloadState) {
        stateFlow.value = next
        // 通知栏跟着队列走：有等待页就挂进度条，队列清空后补一条完成 / 失败
        refreshNotification()
        wake()
    }

    @Synchronized
    internal fun refreshNotification() {
        if (!::appContext.isInitialized) return
        val snapshot = state.value
        notifyExecutor.execute { runCatching { DownloadNotify.sync(appContext, snapshot) } }
    }

    // 仅在取得写锁后取快照，避免相册回调与用户操作互相覆盖。字节进度不落盘。
    private suspend fun checkpoint() = writes.withLock {
        val snapshot = state.value
        if (persisted !== snapshot) {
            store.save(snapshot)
            persisted = snapshot
        }
    }

    @Synchronized
    private fun startNext(app: Context) {
        val snapshot = state.value
        if (progress.value != null || snapshot.paused || persisted !== snapshot) return
        val page = snapshot.nextRunnable() ?: return
        interrupted = false
        removed = false
        progressFlow.value = DownloadProgress(page.key)
        scope.launch {
            // 在协程启动后登记，确保入队即暂停时也一定会执行收尾。
            val job = currentCoroutineContext().job
            synchronized(this@DownloadQueue) {
                currentJob = job
                if (interrupted) job.cancel()
            }
            var active = page
            var lastUpdate = 0L
            val result = try {
                if (page.pendingUri != null && ImageSaver.recover(app, page.pendingUri)) {
                    Result.success(Unit)
                } else if (page.url.startsWith(UgoiraGifUrlPrefix)) {
                    ImageSaver.saveUgoiraGif(
                        context = app,
                        illustId = page.id,
                        fileNameBase = page.base,
                        subDir = page.dir,
                        onPending = { uri ->
                            active = page.copy(pendingUri = uri)
                            synchronized(this@DownloadQueue) {
                                if (!removed) stateFlow.value = state.value.replace(active)
                            }
                            checkpoint()
                        },
                        onProgress = { bytes, total ->
                            val now = System.nanoTime()
                            if (bytes == total || now - lastUpdate > 120_000_000L) {
                                lastUpdate = now
                                progressFlow.value = DownloadProgress(page.key, bytes, total)
                            }
                        },
                    )
                } else {
                    ImageSaver.saveOriginal(
                        context = app,
                        candidates = PixivOriginal.candidates(page.url, page.index),
                        fileNameBase = page.base,
                        subDir = page.dir,
                        onCall = { call ->
                            synchronized(this@DownloadQueue) {
                                currentCall = call
                                if (interrupted) call.cancel()
                            }
                        },
                        onPending = { uri ->
                            // 先记住 MediaStore 行，再写图片。崩溃重开时核对是否已公开。
                            active = page.copy(pendingUri = uri)
                            synchronized(this@DownloadQueue) {
                                if (!removed) stateFlow.value = state.value.replace(active)
                            }
                            checkpoint()
                        },
                        onProgress = { bytes, total ->
                            val now = System.nanoTime()
                            if (bytes == total || now - lastUpdate > 120_000_000L) {
                                lastUpdate = now
                                progressFlow.value = DownloadProgress(page.key, bytes, total)
                            }
                        },
                    )
                }
            } catch (failure: Exception) {
                Result.failure(failure)
            }
            synchronized(this@DownloadQueue) {
                val finished = when {
                    result.isSuccess -> page.copy(saved = true, pendingUri = null, galleryUri = page.pendingUri)
                    interrupted -> active
                    // 失败时 ImageSaver 已把没发布的相册行删掉了，别把旧 pendingUri 留给下次重试
                    else -> active.copy(failure = failureLabel(result.exceptionOrNull()), pendingUri = null)
                }
                currentJob = null
                currentCall = null
                progressFlow.value = null
                // 同一页移除又入队时，旧请求不能覆盖新任务。
                if (removed) wake() else update(state.value.replace(finished))
            }
        }
    }

    private fun failureLabel(cause: Throwable?): String = when (cause) {
        is java.net.UnknownHostException -> downloadKey(R.string.couldnt_connect_image_server)
        is java.net.SocketTimeoutException -> downloadKey(R.string.connection_timed_out)
        is IOException -> downloadKey(R.string.download_interrupted)
        is IllegalStateException -> cause.message?.take(100) ?: downloadKey(R.string.couldnt_save_image)
        else -> downloadKey(R.string.couldnt_save_image)
    }
}
