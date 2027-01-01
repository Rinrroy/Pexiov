package com.nexio.pixiv.data

import android.content.Context
import android.widget.Toast
import androidx.annotation.StringRes
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit
import com.google.gson.JsonArray
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.nexio.pixiv.R
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext

internal enum class BookmarkIntent(val wire: String, val visibility: BookmarkVisibility? = null) {
    Ensure("ensure"),
    Public("public", BookmarkVisibility.PUBLIC),
    Private("private", BookmarkVisibility.PRIVATE),
    Remove("remove"),
    Legacy("legacy"),
    ;

    fun confirmedBy(saved: BookmarkSelection?): Boolean = when (this) {
        Ensure, Legacy -> saved != null
        Remove -> saved == null
        Public, Private -> saved?.visibility == visibility
    }

    companion object {
        fun decode(rows: Set<String>): Map<String, BookmarkIntent> = rows.associate { row ->
            val action = row.substringAfter(':', "")
            row.substringBefore(':') to (entries.firstOrNull { it.wire == action } ?: Legacy)
        }
    }
}

internal class BookmarkEdit(val owner: Long, val work: Illust)

/** 设备星标沿用原文件。手动导入的公开收藏按 UID 隔离，账号私密收藏和标签不写入偏好。 */
class FavoritesStore(context: Context, private val scope: CoroutineScope) {
    private val app = context.applicationContext
    private val local = context.getSharedPreferences(PrefsKeys.FILE_FAVORITES, Context.MODE_PRIVATE)
    private val imports = context.getSharedPreferences(PrefsKeys.FILE_BOOKMARKS, Context.MODE_PRIVATE)
    private var device by mutableStateOf(BookmarkLibrary.readDevice(local.getString(PrefsKeys.ITEMS, null)))
    private var copies by mutableStateOf(BookmarkLibrary.readCopies(imports.getString(PrefsKeys.ITEMS, null)))
    private var seenOwner by mutableLongStateOf(BookmarkApi.owner)
    // 工作跟随根页面，列表项滑出屏幕后仍能完成。每个作品同时只发起一次同步。
    private val pending = mutableStateMapOf<Long, Job>()
    // 只记账号、作品和快捷操作。旧记录缺少目标，交给编辑弹层确认。
    private var unconfirmed by mutableStateOf(
        BookmarkIntent.decode(imports.getStringSet(PrefsKeys.BOOKMARK_UNCONFIRMED, emptySet()).orEmpty()),
    )
    // 开启「收藏不经本地」后只同步账号的收藏：只用来点亮爱心，不进本地喜欢列表。
    private var accountLiked by mutableStateOf(
        BookmarkLibrary.readAccountLiked(imports.getStringSet(PrefsKeys.BOOKMARK_ACCOUNT_LIKED, emptySet()).orEmpty()),
    )
    // 关闭本地功能后不再往本机记「点过爱心」：爱心状态直接来自 pixiv 云端收藏（公开 + 私密），只放内存。
    private var cloudLiked by mutableStateOf<Map<Long, Set<Long>>>(emptyMap())

    // 星标列表可能很大，整表 JSON 序列化放到 IO 线程；CONFLATED 通道只保留最新一份，连续点星标不会堆积写盘。
    // pending 里存最新快照：IO 写入协程被唤醒后取走写盘；[flush] 可在退后台时直接把它补落盘。
    private val deviceWrites = Channel<Unit>(Channel.CONFLATED)
    private val copyWrites = Channel<Unit>(Channel.CONFLATED)
    private val devicePending = AtomicReference<List<Illust>?>(null)
    private val copyPending = AtomicReference<Map<Long, List<Illust>>?>(null)
    private val deviceWriteLock = Any()
    private val copyWriteLock = Any()
    private val writer = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    init {
        writer.launch {
            for (unused in deviceWrites) writeDevice()
        }
        writer.launch {
            for (unused in copyWrites) writeCopies()
        }
        // 退出页面后让写入协程消费完最后一份快照再结束。
        scope.coroutineContext[Job]?.invokeOnCompletion {
            deviceWrites.close()
            copyWrites.close()
        }
    }

    /** 取走最新的星标快照写盘；同文件同一把锁，IO 协程与 [flush] 不会乱序互相覆盖。 */
    private fun writeDevice() {
        synchronized(deviceWriteLock) {
            val value = devicePending.getAndSet(null) ?: return
            local.edit { putString(PrefsKeys.ITEMS, AppJson.gson.toJson(value)) }
        }
    }

    private fun writeCopies() {
        synchronized(copyWriteLock) {
            val value = copyPending.getAndSet(null) ?: return
            imports.edit { putString(PrefsKeys.ITEMS, AppJson.gson.toJson(value)) }
        }
    }

    /**
     * 把还没写到 SharedPreferences 的收藏快照立刻补落盘（App 退到后台时调用）。
     * 序列化仍在 IO 线程做；apply() 会进系统的 QueuedWork，Activity 停止时系统会等它刷完。
     */
    fun flush() {
        writer.launch {
            writeDevice()
            writeCopies()
        }
    }

    private fun rememberUnconfirmed(next: Map<String, BookmarkIntent>) {
        if (unconfirmed == next) return
        val rows = next.mapTo(hashSetOf()) { (key, intent) -> "$key:${intent.wire}" }
        imports.edit { putStringSet(PrefsKeys.BOOKMARK_UNCONFIRMED, rows) }
        unconfirmed = next
    }

    private fun rememberAccountLiked(next: Map<Long, Set<Long>>) {
        if (accountLiked == next) return
        imports.edit {
            putStringSet(PrefsKeys.BOOKMARK_ACCOUNT_LIKED, BookmarkLibrary.writeAccountLiked(next))
        }
        accountLiked = next
    }

    /** 只同步账号的收藏：点亮爱心但不进本地列表（「收藏不经本地」开启时用）。 */
    private fun addAccountLiked(owner: Long, id: Long) {
        if (owner <= 0) return
        val ids = accountLiked[owner].orEmpty()
        if (id in ids) return
        rememberAccountLiked(accountLiked + (owner to ids + id))
    }

    private fun clearAccountLiked(owner: Long, id: Long) {
        val ids = accountLiked[owner] ?: return
        if (id !in ids) return
        val left = ids - id
        rememberAccountLiked(if (left.isEmpty()) accountLiked - owner else accountLiked + (owner to left))
    }

    private fun setCloudLiked(owner: Long, id: Long, liked: Boolean) {
        if (owner <= 0) return
        val current = cloudLiked[owner].orEmpty()
        val next = if (liked) current + id else current - id
        if (next == current) return
        cloudLiked = if (next.isEmpty()) cloudLiked - owner else cloudLiked + (owner to next)
    }

    /** 记 / 取消「已喜欢」：本地功能开着时写本地点击记录；关掉时只改内存里的云端爱心状态。 */
    private fun markLiked(owner: Long, id: Long, liked: Boolean) {
        if (owner <= 0) return
        if (!AppSettings.localFeaturesEnabled) {
            setCloudLiked(owner, id, liked)
        } else if (liked) {
            addAccountLiked(owner, id)
        } else {
            clearAccountLiked(owner, id)
        }
    }

    /**
     * 关闭本地功能后拉一次 pixiv 云端收藏（公开 + 私密）作为已点爱心的状态，
     * 并清掉本机旧的点击记录；之后不再写入本地。
     */
    suspend fun syncCloudLiked(): Result<Int> {
        val owner = BookmarkApi.owner
        if (owner <= 0 || AppSettings.localFeaturesEnabled) {
            return Result.failure(IllegalStateException("cloud hearts not active"))
        }
        return try {
            val fetched = withContext(Dispatchers.IO) { BookmarkLibrary.pullLikedIds(owner, BookmarkApi::works) }
            if (BookmarkApi.owner != owner) return Result.failure(IllegalStateException("Account changed"))
            val merged = fetched.toMutableSet()
            // 还在同步中的点击以本地意图为准，避免旧快照把刚点的爱心盖掉。
            pending.keys.forEach { id ->
                when (unconfirmed["$owner/$id"]) {
                    BookmarkIntent.Remove -> merged.remove(id)
                    BookmarkIntent.Ensure, BookmarkIntent.Public, BookmarkIntent.Private -> merged.add(id)
                    else -> Unit
                }
            }
            cloudLiked = cloudLiked + (owner to merged)
            if (accountLiked.isNotEmpty()) rememberAccountLiked(emptyMap())
            Result.success(merged.size)
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (error: Exception) {
            Result.failure(error)
        }
    }

    private val syncLock = Mutex()
    private val syncSlots = Semaphore(4)
    private var revision by mutableLongStateOf(0L)
    // 仅账号内容可能改变时才重载云端页。本地移除或核对已有收藏不打断瀑布流滚动。
    internal var accountRevision by mutableLongStateOf(0L)
        private set
    internal var editor by mutableStateOf<BookmarkEdit?>(null)
        private set

    val items: List<Illust> by derivedStateOf {
        BookmarkLibrary.local(device, copies, BookmarkApi.owner)
    }
    // 账号、导入或本地星标变化时重建一次。滚动中新卡片只查当前账号可见的 ID。
    private val starredIds by derivedStateOf {
        val ids = items.mapTo(HashSet(items.size)) { it.id }
        val owner = BookmarkApi.owner
        if (owner > 0) {
            if (AppSettings.localFeaturesEnabled) {
                // 爱心 = 本地喜欢列表里的作品 + 当前账号只同步不写本地的收藏。
                ids += accountLiked[owner].orEmpty()
            } else {
                // 关闭本地功能：爱心只看 pixiv 云端收藏（公开 + 私密），不再读本地点击记录。
                ids.clear()
                ids += cloudLiked[owner].orEmpty()
            }
        }
        ids
    }

    private fun saveDevice(value: List<Illust>) {
        device = value
        devicePending.set(value)
        deviceWrites.trySend(Unit)
    }

    private fun dropCopy(owner: Long, id: Long, keepStar: Boolean = false) {
        val list = copies[owner] ?: return
        val copy = list.firstOrNull { it.id == id } ?: return
        // 只有确认转为私密并移除唯一的公开副本时，才把星标转存到设备。
        if (keepStar && device.none { it.id == id }) saveDevice(listOf(copy) + device)
        val updated = copies + (owner to list.filterNot { it.id == id })
        copies = updated
        copyPending.set(updated)
        copyWrites.trySend(Unit)
    }

    internal fun removeLocal(owner: Long, id: Long, allowSyncing: Boolean = false) {
        if (owner != BookmarkApi.owner || (!allowSyncing && syncing(id))) return
        rememberUnconfirmed(unconfirmed - "$owner/$id")
        revision++
        dropCopy(owner, id)
        markLiked(owner, id, false)
        if (device.any { it.id == id }) saveDevice(device.filterNot { it.id == id })
    }

    // 爱心 = 本地喜欢列表里的作品 + 当前账号只同步不写本地的收藏。浏览云端列表不会把私密作品自动加入本机。
    fun contains(id: Long): Boolean = id in starredIds

    internal fun syncing(id: Long) = pending.containsKey(id)

    internal fun needsRetry(id: Long) = !syncing(id) && "${BookmarkApi.owner}/$id" in unconfirmed

    private fun notify(@StringRes message: Int) = Toast.makeText(app, I18n.t(message), Toast.LENGTH_SHORT).show()

    /** 切换喜欢；[automate] 为 true 时加上喜欢后按设置联动自动关注画师 / 自动下载。 */
    fun toggle(illust: Illust, automate: Boolean = true) {
        if (illust.id <= 0 || editor != null) return
        val owner = BookmarkApi.owner
        resetAccount(owner)
        // 关掉「本地功能」后，默认的本地喜欢也只记在账号上（爱心仍点亮，但不写入本地喜欢列表）。
        val skipLocal = !AppSettings.localFeaturesEnabled && owner > 0
        if (syncing(illust.id)) {
            // 正在同步时允许立刻反悔：本地状态马上切换，远端等上一个同步结束后再收敛到最新状态。
            val previous = pending[illust.id]
            if (contains(illust.id)) {
                removeLocal(owner, illust.id, allowSyncing = true)
                Analytics.log("bookmark_remove")
                if (owner > 0) startRemoveSync(owner, illust.id, previous)
            } else {
                if (skipLocal) markLiked(owner, illust.id, true) else saveDevice(listOf(illust) + device)
                Analytics.log("bookmark_add")
                if (automate) LikeAutomation.onLiked(illust)
                if (owner > 0) startEnsureSync(owner, illust.id, quiet = false, previous = previous)
            }
            return
        }
        if (contains(illust.id)) {
            removeLocal(owner, illust.id)
            Analytics.log("bookmark_remove")
            return
        }
        if (skipLocal) markLiked(owner, illust.id, true) else saveDevice(listOf(illust) + device)
        Analytics.log("bookmark_add")
        if (automate) LikeAutomation.onLiked(illust)
        if (owner > 0) syncOne(owner, illust.id)
    }

    /** 下载队列触发的自动喜欢：只补上喜欢，不再触发自动关注 / 自动下载。 */
    internal fun likeAutomatically(illust: Illust) {
        toggle(illust, automate = false)
    }

    /**
     * 点按收藏按钮：按设置里的「快捷收藏方式」执行。
     * 默认走原来的 [toggle]；也可设为公开收藏 / 私密收藏 / 取消收藏。
     */
    fun quickBookmark(illust: Illust) {
        val action = AppSettings.effectiveBookmarkQuickAction
        FeatureLog.trace("收藏", "quick", "action=$action id=${illust.id}")
        // 已喜欢时再点一次一律取消喜欢：本地 / 公开 / 私密三种轻点方式都走二次点击取消。
        if (action != BookmarkQuick.REMOVE && contains(illust.id)) {
            removeBookmark(illust)
            return
        }
        when (action) {
            BookmarkQuick.PUBLIC -> saveWithVisibility(illust, BookmarkVisibility.PUBLIC)
            BookmarkQuick.PRIVATE -> saveWithVisibility(illust, BookmarkVisibility.PRIVATE)
            BookmarkQuick.REMOVE -> removeBookmark(illust)
            else -> toggle(illust)
        }
    }

    /** 收藏为指定可见性：未收藏就加上；已有收藏但可见性不同就改过来，保留已有标签。 */
    internal fun saveWithVisibility(
        illust: Illust,
        visibility: BookmarkVisibility,
        detail: suspend (Long, Long) -> BookmarkDetail = BookmarkApi::detail,
        change: suspend (Long, Long, BookmarkSelection?, BookmarkSelection?) -> Unit = BookmarkApi::change,
    ) {
        if (illust.id <= 0 || editor != null) return
        val owner = BookmarkApi.owner
        resetAccount(owner)
        if (syncing(illust.id)) return
        // 「收藏不经本地」：只同步账号收藏，不写入本地喜欢列表（爱心仍点亮）。
        val skipLocal = AppSettings.effectiveBookmarkSkipLocal && owner > 0
        val added = !contains(illust.id)
        if (added) {
            if (skipLocal) markLiked(owner, illust.id, true) else saveDevice(listOf(illust) + device)
        }
        Analytics.log("bookmark_add")
        if (added) LikeAutomation.onLiked(illust)
        if (owner <= 0) return
        val intent = if (visibility == BookmarkVisibility.PRIVATE) BookmarkIntent.Private else BookmarkIntent.Public
        val retryingPrivate = unconfirmed["$owner/${illust.id}"] == BookmarkIntent.Private
        rememberUnconfirmed(unconfirmed + ("$owner/${illust.id}" to intent))
        revision++
        val job = scope.launch(start = kotlinx.coroutines.CoroutineStart.LAZY) {
            var mayHaveChanged = false
            try {
                val saved = detail(owner, illust.id).saved
                val target = saved?.copy(visibility = visibility) ?: BookmarkSelection(visibility, emptySet())
                if (saved != target) {
                    mayHaveChanged = true
                    change(owner, illust.id, saved, target)
                }
                if (owner == BookmarkApi.owner && pending[illust.id] === coroutineContext[Job]) {
                    rememberUnconfirmed(unconfirmed - "$owner/${illust.id}")
                    // 公开快照可能是唯一的爱心来源。先记录账号收藏，再移除转私密的快照。
                    if (skipLocal) markLiked(owner, illust.id, true)
                    if (visibility == BookmarkVisibility.PRIVATE) {
                        val keepStar = !skipLocal && (
                            saved?.visibility == BookmarkVisibility.PUBLIC ||
                                (retryingPrivate && saved?.visibility == BookmarkVisibility.PRIVATE)
                            )
                        dropCopy(owner, illust.id, keepStar)
                    }
                }
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (_: Exception) {
                if (owner == BookmarkApi.owner && contains(illust.id) &&
                    pending[illust.id] === coroutineContext[Job]
                ) {
                    notify(if (skipLocal) R.string.sync_failed_hold_heart_retry else R.string.saved_locally_hold_heart_retry)
                }
            } finally {
                if (mayHaveChanged) accountRevision++
                if (pending[illust.id] === coroutineContext[Job]) {
                    pending.remove(illust.id)
                    revision++
                }
            }
        }
        pending[illust.id] = job
        job.start()
    }

    /** 取消收藏：移除本地星标，登录时同时删掉 pixiv 上的这条收藏。 */
    private fun removeBookmark(illust: Illust) {
        if (illust.id <= 0 || editor != null) return
        val owner = BookmarkApi.owner
        resetAccount(owner)
        if (syncing(illust.id)) {
            val previous = pending[illust.id]
            removeLocal(owner, illust.id, allowSyncing = true)
            Analytics.log("bookmark_remove")
            if (owner > 0) startRemoveSync(owner, illust.id, previous)
            return
        }
        removeLocal(owner, illust.id)
        Analytics.log("bookmark_remove")
        if (owner <= 0) return
        startRemoveSync(owner, illust.id, previous = null)
    }

    /** 等前一个同步任务结束后再删除远端收藏；本地星标已先行移除。 */
    private fun startRemoveSync(owner: Long, id: Long, previous: Job?) {
        val key = "$owner/$id"
        rememberUnconfirmed(unconfirmed + (key to BookmarkIntent.Remove))
        revision++
        val job = scope.launch(start = kotlinx.coroutines.CoroutineStart.LAZY) {
            previous?.join()
            try {
                val saved = BookmarkApi.detail(owner, id).saved
                if (saved != null) BookmarkApi.change(owner, id, saved, null)
                if (owner == BookmarkApi.owner) {
                    if (pending[id] === coroutineContext[Job]) {
                        rememberUnconfirmed(unconfirmed - key)
                    }
                    dropCopy(owner, id)
                }
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (_: Exception) {
                if (owner == BookmarkApi.owner && pending[id] === coroutineContext[Job]) {
                    notify(R.string.remove_local_sync_failed)
                }
            } finally {
                if (owner == BookmarkApi.owner) accountRevision++
                if (pending[id] === coroutineContext[Job]) {
                    pending.remove(id)
                    revision++
                }
            }
        }
        pending[id] = job
        job.start()
    }

    /**
     * 批量本地收藏：一次写存档，登录后逐条后台同步 pixiv（不逐条弹 Toast）。
     * 已经在本地星标或正在同步的跳过；返回本次真正新增的条数。
     */
    fun favoriteBatch(works: List<Illust>): Int {
        if (editor != null) return 0
        val owner = BookmarkApi.owner
        resetAccount(owner)
        val targets = works.distinctBy { it.id }.filter { it.id > 0 && !contains(it.id) && !syncing(it.id) }
        if (targets.isEmpty()) return 0
        if (!AppSettings.localFeaturesEnabled && owner > 0) {
            targets.forEach { markLiked(owner, it.id, true) }
        } else {
            saveDevice(targets + device)
        }
        Analytics.log("bookmark_add")
        if (owner > 0) {
            val intents = targets.associate { "$owner/${it.id}" to BookmarkIntent.Ensure }
            rememberUnconfirmed(unconfirmed + intents)
            targets.forEach { syncOne(owner, it.id, quiet = true) }
        }
        return targets.size
    }

    internal fun retryIntent(edit: BookmarkEdit): BookmarkIntent? = unconfirmed["${edit.owner}/${edit.work.id}"]

    internal fun retry(edit: BookmarkEdit) {
        if (edit.owner != BookmarkApi.owner || !needsRetry(edit.work.id) || editor != null) return
        when (val intent = retryIntent(edit)) {
            BookmarkIntent.Ensure -> if (contains(edit.work.id)) syncOne(edit.owner, edit.work.id)
            // 删除只能在编辑弹层核对原收藏并二次确认后通过 submit 提交。
            BookmarkIntent.Remove, BookmarkIntent.Legacy, null -> return
            else -> saveWithVisibility(edit.work, checkNotNull(intent.visibility))
        }
    }

    private fun syncOne(owner: Long, id: Long, quiet: Boolean = false) {
        if (owner <= 0 || syncing(id)) return
        startEnsureSync(owner, id, quiet, previous = null)
    }

    /** 等前一个同步任务结束后确保远端公开收藏存在；本地星标已先行更新。 */
    private fun startEnsureSync(owner: Long, id: Long, quiet: Boolean, previous: Job?) {
        val key = "$owner/$id"
        if (!quiet) rememberUnconfirmed(unconfirmed + (key to BookmarkIntent.Ensure))
        revision++
        val job = scope.launch(start = kotlinx.coroutines.CoroutineStart.LAZY) {
            previous?.join()
            var mayHaveChanged = false
            try {
                syncSlots.withPermit {
                    BookmarkLibrary.ensureBookmark(
                        read = { BookmarkApi.detail(owner, id).saved },
                        add = { target ->
                            mayHaveChanged = true
                            BookmarkApi.change(owner, id, null, target)
                        },
                    )
                }
                if (owner == BookmarkApi.owner && pending[id] === coroutineContext[Job]) {
                    rememberUnconfirmed(unconfirmed - key)
                }
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (_: Exception) {
                if (owner == BookmarkApi.owner && contains(id) && !quiet &&
                    pending[id] === coroutineContext[Job]
                ) {
                    // 关掉本地功能后爱心只在云端，失败文案不再提「已存到本地」。
                    notify(
                        if (!AppSettings.localFeaturesEnabled) {
                            R.string.sync_failed_hold_heart_retry
                        } else {
                            R.string.saved_locally_hold_heart_retry
                        },
                    )
                }
            } finally {
                if (mayHaveChanged) accountRevision++
                if (pending[id] === coroutineContext[Job]) {
                    pending.remove(id)
                    revision++
                }
            }
        }
        pending[id] = job
        job.start()
    }

    fun edit(illust: Illust) {
        val owner = BookmarkApi.owner
        resetAccount(owner)
        if (owner <= 0L) {
            notify(R.string.sign_then_hold_star_choose)
            return
        }
        if (editor == null) editor = BookmarkEdit(owner, illust)
    }

    internal fun resetAccount(owner: Long) {
        if (owner != BookmarkApi.owner) return
        if (editor?.owner != owner) editor = null
        if (seenOwner != owner) {
            val previous = pending.values.toList()
            pending.clear()
            previous.forEach { it.cancel() }
            seenOwner = owner
            revision++
        }
    }

    internal fun dismiss(edit: BookmarkEdit) {
        if (editor === edit) editor = null
    }

    private fun record(edit: BookmarkEdit, saved: BookmarkSelection?) {
        BookmarkApi.checkOwner(edit.owner)
        check(editor === edit)
        resetAccount(edit.owner)
        val intent = retryIntent(edit)
        if (intent?.confirmedBy(saved) == true) {
            rememberUnconfirmed(unconfirmed - "${edit.owner}/${edit.work.id}")
        }
        if (saved == null) markLiked(edit.owner, edit.work.id, false)
        if (saved?.visibility != BookmarkVisibility.PUBLIC) {
            val keepStar = !AppSettings.effectiveBookmarkSkipLocal && intent == BookmarkIntent.Private && saved != null
            dropCopy(edit.owner, edit.work.id, keepStar = keepStar)
        }
    }

    internal suspend fun inspect(edit: BookmarkEdit): BookmarkDetail {
        pending[edit.work.id]?.join()
        check(editor === edit)
        val result = BookmarkApi.detail(edit.owner, edit.work.id)
        record(edit, result.saved)
        return result
    }

    internal suspend fun submit(edit: BookmarkEdit, original: BookmarkSelection?, target: BookmarkSelection?) {
        check(editor === edit)
        try {
            BookmarkApi.change(edit.owner, edit.work.id, original, target)
            record(edit, target)
            if (target != null && edit.owner == BookmarkApi.owner && !contains(edit.work.id)) {
                // 长按爱心在编辑弹层里选公开 / 私密保存时，同样补上爱心状态；
                // 开了「收藏不经本地」就只记账号收藏，不写本地星标。
                if (AppSettings.effectiveBookmarkSkipLocal && edit.owner > 0) {
                    markLiked(edit.owner, edit.work.id, true)
                } else {
                    saveDevice(listOf(edit.work) + device)
                }
            }
            rememberUnconfirmed(unconfirmed - "${edit.owner}/${edit.work.id}")
        } finally {
            // POST 超时也可能已在服务端生效，丢弃进行中的列表与导入结果。
            if (edit.owner == BookmarkApi.owner) {
                accountRevision++
                revision++
            }
        }
    }

    /**
     * 批量移除账号收藏（收藏页多选编辑底栏）：逐条读原状态再删，已不存在的收藏直接跳过。
     * 每条独立容错，返回未能移除的作品 id；完成后刷新账号列表。
     */
    internal suspend fun removeAccountBookmarks(ids: List<Long>): List<Long> {
        val owner = BookmarkApi.owner
        if (owner <= 0L) return ids
        val failed = mutableListOf<Long>()
        for (id in ids) {
            try {
                pending[id]?.join()
                val saved = BookmarkApi.detail(owner, id).saved
                if (saved != null && owner == BookmarkApi.owner) {
                    BookmarkApi.change(owner, id, saved, null)
                }
                if (owner == BookmarkApi.owner) {
                    rememberUnconfirmed(unconfirmed - "$owner/$id")
                    dropCopy(owner, id)
                    markLiked(owner, id, false)
                    Analytics.log("bookmark_remove")
                }
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (_: Exception) {
                failed += id
            }
        }
        if (owner == BookmarkApi.owner) {
            accountRevision++
            revision++
        }
        return failed
    }

    /** 仅下拉公开收藏。分页失败、切号、并行编辑或取消时都不发布部分结果。返回本次读取到的去重作品数。 */
    suspend fun syncPublic(): Result<Int> {
        if (!syncLock.tryLock()) return Result.failure(IllegalStateException("Sync in progress"))
        return try {
            val owner = BookmarkApi.owner
            val version = revision
            val before = copies
            check(owner > 0 && editor == null && pending.isEmpty())
            val (works, updated) = withContext(Dispatchers.IO) {
                val works = BookmarkLibrary.pullPublic(owner, BookmarkApi::works)
                val updated = BookmarkLibrary.replacePublic(before, owner, works)
                works to updated
            }
            currentCoroutineContext().ensureActive()
            synchronized(AuthManager) {
                check(BookmarkLibrary.canPublish(owner, BookmarkApi.owner, version, revision, editor != null))
                check(before === copies)
                copies = updated
                copyPending.set(updated)
                copyWrites.trySend(Unit)
                if (unconfirmed.isNotEmpty()) {
                    val confirmed = works.map { "$owner/${it.id}" }.filter {
                        unconfirmed[it] in listOf(BookmarkIntent.Ensure, BookmarkIntent.Public)
                    }
                    rememberUnconfirmed(unconfirmed - confirmed)
                }
                revision++
                Result.success(works.size)
            }
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (error: Exception) {
            Result.failure(error)
        } finally {
            syncLock.unlock()
        }
    }
}

internal object BookmarkLibrary {
    // 已有收藏不发写请求。新增时还会由 BookmarkApi.change 在写前和写后复核。
    suspend fun ensureBookmark(read: suspend () -> BookmarkSelection?, add: suspend (BookmarkSelection) -> Unit): Boolean {
        if (read() != null) return false
        add(BookmarkSelection(BookmarkVisibility.PUBLIC, emptySet()))
        return true
    }

    private val stringFields = arrayOf(
        "title",
        "userName",
        "thumbUrl",
        "createDate",
        "comment",
        "seriesTitle",
        "titleTranslation",
        "captionTranslation",
        "previewCoverUrl",
    )

    // 旧版 Gson 存档没有新增字段，反射创建对象时也不会使用 Kotlin 的默认参数。
    private fun decode(array: JsonElement): List<Illust> {
        if (!array.isJsonArray) return emptyList()
        return array.asJsonArray.mapNotNull { item ->
            if (!item.isJsonObject) return@mapNotNull null
            runCatching {
                val json = item.asJsonObject
                val id = json.get("id")?.asString?.toLongOrNull() ?: return@mapNotNull null
                if (id <= 0) return@mapNotNull null
                // 新增的字符串字段也要补：Gson 反射建对象不走 Kotlin 默认值，缺字段会是 null，
                // 之后 copy() 的非空检查会抛错，整条旧收藏就被丢掉了。
                for (field in stringFields) {
                    if (json.get(field)?.isJsonPrimitive != true) json.addProperty(field, "")
                }
                if (json.get("tagTranslations")?.isJsonObject != true) json.add("tagTranslations", JsonObject())
                val tags = JsonArray()
                json.get("tags")?.takeIf { it.isJsonArray }?.asJsonArray?.forEach { tag ->
                    if (tag.isJsonPrimitive && tag.asJsonPrimitive.isString) tags.add(tag.asString)
                }
                json.add("tags", tags)
                val work = AppJson.gson.fromJson(json, Illust::class.java)
                if (work.pageCount > 0) work else work.copy(pageCount = 1)
            }.getOrNull()
        }.distinctBy { it.id }
    }

    fun readDevice(raw: String?): List<Illust> = runCatching { decode(JsonParser.parseString(raw ?: "[]")) }.getOrDefault(emptyList())

    fun readCopies(raw: String?): Map<Long, List<Illust>> = runCatching {
        JsonParser.parseString(raw ?: "{}").asJsonObject.entrySet().mapNotNull { (key, value) ->
            val uid = key.toLongOrNull()?.takeIf { it > 0 } ?: return@mapNotNull null
            uid to decode(value)
        }.toMap()
    }.getOrDefault(emptyMap())

    fun canPublish(owner: Long, currentOwner: Long, version: Long, revision: Long, editing: Boolean) =
        owner > 0 && owner == currentOwner && version == revision && !editing

    fun replacePublic(copies: Map<Long, List<Illust>>, owner: Long, works: List<Illust>): Map<Long, List<Illust>> =
        if (works.isEmpty()) copies - owner else copies + (owner to works)

    /** 本地喜欢（新的在前）排在同步来的公开收藏快照前面，新收藏才会出现在列表顶部。 */
    fun local(device: List<Illust>, copies: Map<Long, List<Illust>>, owner: Long): List<Illust> =
        if (owner > 0) (device + copies[owner].orEmpty()).distinctBy { it.id } else device

    /** `uid:id` 字符串集合 → 账号收藏（不写本地的那些）映射。 */
    fun readAccountLiked(rows: Set<String>): Map<Long, Set<Long>> {
        val out = HashMap<Long, MutableSet<Long>>()
        rows.forEach { row ->
            val uid = row.substringBefore(':').toLongOrNull() ?: return@forEach
            val id = row.substringAfter(':', "").toLongOrNull() ?: return@forEach
            if (uid > 0 && id > 0) out.getOrPut(uid) { HashSet() }.add(id)
        }
        return out
    }

    fun writeAccountLiked(liked: Map<Long, Set<Long>>): Set<String> =
        liked.flatMapTo(HashSet()) { (uid, ids) -> ids.map { "$uid:$it" } }

    /** 拉取公开 + 私密收藏的全部作品 id（关闭本地功能时用来同步已喜欢状态）；分页异常时整体失败。 */
    suspend fun pullLikedIds(
        owner: Long,
        load: suspend (BookmarkQuery, BookmarkCursor?) -> BookmarkPage<Illust>,
    ): Set<Long> {
        val ids = LinkedHashSet<Long>()
        for (visibility in BookmarkVisibility.entries) {
            val query = BookmarkQuery(owner, visibility)
            val seen = hashSetOf<BookmarkCursor?>()
            var cursor: BookmarkCursor? = null
            do {
                currentCoroutineContext().ensureActive()
                check(seen.add(cursor))
                val page = load(query, cursor)
                page.items.forEach { ids += it.id }
                cursor = page.next
            } while (cursor != null)
        }
        return ids
    }

    suspend fun pullPublic(
        owner: Long,
        load: suspend (BookmarkQuery, BookmarkCursor?) -> BookmarkPage<Illust>,
    ): List<Illust> {
        val query = BookmarkQuery(owner, BookmarkVisibility.PUBLIC)
        val unique = linkedMapOf<Long, Illust>()
        val seen = hashSetOf<BookmarkCursor?>()
        var cursor: BookmarkCursor? = null
        do {
            currentCoroutineContext().ensureActive()
            check(seen.add(cursor))
            val page = load(query, cursor)
            page.items.forEach { unique.putIfAbsent(it.id, it) }
            cursor = page.next
        } while (cursor != null)
        return unique.values.toList()
    }
}
