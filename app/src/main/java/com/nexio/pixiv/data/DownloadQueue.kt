package com.nexio.pixiv.data

import android.content.Context
import android.net.Uri
import android.provider.MediaStore
import java.io.File
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import okhttp3.Call

internal data class DownloadProgress(
    val key: String,
    val bytes: Long = 0,
    val total: Long = -1,
    /** true = 正在传谷歌云盘（不是下载原图）。 */
    val upload: Boolean = false,
)

/** 进程内单消费者。所有磁盘写入串行执行，网络、文件和相册 I/O 均不占用界面线程。 */
object DownloadQueue {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val changes = Channel<Unit>(Channel.CONFLATED)
    private val writes = Mutex()
    private lateinit var store: DownloadStore
    private lateinit var appContext: Context
    private var persisted: DownloadState? = null
    private var currentCall: Call? = null
    private var interrupted = false
    private val stateFlow = MutableStateFlow(DownloadState())
    private val progressFlow = MutableStateFlow<DownloadProgress?>(null)
    private val errorFlow = MutableStateFlow<String?>(null)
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
                            DownloadNotify.sync(app, stateFlow.value)
                        }
                    }
                    checkpoint()
                    errorFlow.value = null
                    startNext(app)
                } catch (_: Exception) {
                    errorFlow.value = if (persisted == null) "无法读取下载记录" else "无法写入下载记录，请检查剩余空间"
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
        )
        if (added > 0) Analytics.log("download", mapOf("count" to added))
        return added
    }

    internal fun enqueue(id: Long, title: String, userName: String, type: Int, urls: List<String>, indices: List<Int>): Int {
        val dir = SaveFileName.imageSubDir(type, AppSettings.saveByType)
        val rename = AppSettings.renameOnSave
        val requests = indices.distinct().mapNotNull { index ->
            val url = urls.getOrNull(index) ?: return@mapNotNull null
            val base = SaveFileName.base(title, userName, id, index, rename)
            DownloadPage(id, index, title, url, base, dir)
        }
        return synchronized(this) {
            val before = state.value
            val updated = before.enqueue(requests)
            update(updated)
            updated.pages.size - before.pages.size
        }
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
            val updated = before.enqueue(listOf(page))
            update(updated)
            updated.pages.size - before.pages.size
        }
        if (added > 0) Analytics.log("download", mapOf("count" to added))
        return added
    }

    /** 只上传、不下载：把已存进系统下载目录的文件（小说 txt）排进云盘上传队列。 */
    internal fun enqueueDriveOnly(uri: String, fileName: String, subDir: String): Int {
        val page = DownloadPage(
            id = 0,
            index = 0,
            title = fileName,
            url = DriveUploadUrlPrefix + uri,
            base = fileName.substringBeforeLast('.', fileName),
            dir = subDir,
            saved = true,
            localUri = uri,
            driveRequested = true,
        )
        return synchronized(this) {
            val before = state.value
            val updated = before.enqueue(listOf(page))
            update(updated)
            updated.pages.size - before.pages.size
        }
    }

    @Synchronized
    internal fun setPaused(paused: Boolean) {
        update(state.value.copy(paused = paused))
        if (paused) {
            interrupted = true
            currentCall?.cancel()
        }
    }

    @Synchronized
    internal fun retry(key: String? = null) = update(state.value.retry(key))

    @Synchronized
    internal fun retryDrive(key: String? = null) = update(state.value.retryDrive(key))

    @Synchronized
    internal fun clearCompleted() = update(state.value.clearCompleted())

    internal fun wake() {
        changes.trySend(Unit)
    }

    private fun update(next: DownloadState) {
        stateFlow.value = next
        // 通知栏跟着队列走：有等待页就挂进度条，队列清空后补一条完成 / 失败
        if (::appContext.isInitialized) DownloadNotify.sync(appContext, next)
        wake()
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
        val download = snapshot.pages.firstOrNull { it.waiting }
        val upload = if (download == null) snapshot.pages.firstOrNull { it.uploadPending } else null
        val page = download ?: upload ?: return
        interrupted = false
        progressFlow.value = DownloadProgress(page.key, upload = download == null)
        scope.launch {
            if (download == null) runDriveUpload(app, page) else runDownload(app, page)
        }
    }

    private suspend fun runDownload(app: Context, page: DownloadPage) {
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
                            stateFlow.value = state.value.replace(active)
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
                            stateFlow.value = state.value.replace(active)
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
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (failure: Exception) {
            Result.failure(failure)
        }
        synchronized(this@DownloadQueue) {
            val finished = when {
                result.isSuccess -> page.copy(
                    saved = true,
                    pendingUri = null,
                    localUri = active.pendingUri,
                    driveRequested = wantsDriveUpload(),
                )
                interrupted -> active
                else -> active.copy(failure = failureLabel(result.exceptionOrNull()))
            }
            currentCall = null
            progressFlow.value = null
            update(state.value.replace(finished))
        }
    }

    /** 保存后自动传云盘：设置里开了开关，并且谷歌账号已连接。 */
    private fun wantsDriveUpload(): Boolean = AppSettings.driveAutoUpload && GoogleAuth.isConnected

    /** 已存好的文件从系统媒体库读出来传给谷歌云盘（不重新下载）。 */
    private suspend fun runDriveUpload(app: Context, page: DownloadPage) {
        val result = try {
            val uri = page.localUri?.let { Uri.parse(it) } ?: error("找不到已保存的文件")
            val resolver = app.contentResolver
            var name = page.base.ifBlank { "pixiv_${page.id}" }
            var mime = "application/octet-stream"
            var size = -1L
            resolver.query(
                uri,
                arrayOf(
                    MediaStore.MediaColumns.DISPLAY_NAME,
                    MediaStore.MediaColumns.MIME_TYPE,
                    MediaStore.MediaColumns.SIZE,
                ),
                null,
                null,
                null,
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    cursor.getString(0)?.takeIf { it.isNotBlank() }?.let { name = it }
                    cursor.getString(1)?.takeIf { it.isNotBlank() }?.let { mime = it }
                    size = if (cursor.isNull(2)) -1L else cursor.getLong(2).takeIf { it > 0L } ?: -1L
                }
            }
            GoogleDrive.upload(
                name = name,
                mimeType = mime,
                size = size,
                open = { resolver.openInputStream(uri) ?: error("打不开已保存的文件") },
                folders = listOf(page.dir),
            )
            Result.success(Unit)
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (failure: Exception) {
            Result.failure(failure)
        }
        synchronized(this@DownloadQueue) {
            val finished = when {
                result.isSuccess -> page.copy(driveDone = true, driveFailure = null)
                interrupted -> page
                else -> page.copy(driveFailure = driveFailureLabel(result.exceptionOrNull()))
            }
            currentCall = null
            progressFlow.value = null
            update(state.value.replace(finished))
        }
    }

    private fun driveFailureLabel(cause: Throwable?): String = when (cause) {
        is GoogleDriveException -> cause.message?.take(100) ?: "谷歌云盘上传失败"
        is java.net.UnknownHostException -> "连不上谷歌，检查网络或代理喵"
        is IOException -> "连不上谷歌，检查网络或代理喵"
        else -> cause?.message?.take(100) ?: "谷歌云盘上传失败"
    }

    private fun failureLabel(cause: Throwable?): String = when (cause) {
        is java.net.UnknownHostException -> "无法连接图片服务器"
        is java.net.SocketTimeoutException -> "连接超时"
        is IOException -> "传输中断，请检查网络和剩余空间"
        is IllegalStateException -> cause.message?.take(100) ?: "图片保存失败"
        else -> "图片保存失败"
    }
}
