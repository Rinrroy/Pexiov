package com.nexio.pixiv.data

import android.content.Context
import android.util.AtomicFile
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex

/** 阅读进度属于具体作品，跳读最新篇不会把旧篇一起标成已读。 */
internal data class SeriesEntry(
    val owner: Long,
    val ref: SeriesRef,
    val followedAt: Long = 0L,
    val read: Set<Long> = emptySet(),
    val latest: SeriesLatest? = null,
    val authorId: Long = 0L,
) {
    val key get() = "$owner/${ref.key}"
    val followed get() = followedAt > 0L
    val unread get() = latest?.let { it.id !in read } == true

    fun mark(id: Long) = if (id > 0 && id !in read) copy(read = read + id) else this

    fun unfollow() = copy(followedAt = 0L, latest = null)

    fun refresh(page: SeriesPage): SeriesEntry {
        require(ref.key == page.ref.key)
        return copy(
            ref = page.ref,
            latest = if (page.latestResolved) page.latest?.summary else latest,
            authorId = page.authorId.takeIf { it > 0 } ?: page.latest?.summary?.userId?.takeIf { it > 0 } ?: authorId,
        )
    }
}

internal object SeriesLibrary {
    fun shelf(items: Collection<SeriesEntry>, owner: Long, filter: SeriesFilter): List<SeriesEntry> =
        items.filter { it.owner == owner && it.followed && !filter.hiddenUser(it.authorId) }.map { entry ->
            val latest = entry.latest
            if (latest != null && !filter.allows(entry.ref, latest)) entry.copy(latest = null) else entry
        }.sortedWith(
            compareByDescending<SeriesEntry> { it.unread }
                .thenByDescending { it.latest?.timestamp ?: 0L }
                .thenByDescending { it.followedAt },
        )

    /** 逐项回报结果，取消时保留已完成的条目。登录失效或限流时停止请求。 */
    suspend fun checkShelf(
        shelf: List<SeriesEntry>,
        active: (SeriesEntry) -> Boolean,
        load: suspend (SeriesEntry) -> SeriesPage,
        success: (SeriesEntry, SeriesPage) -> Unit,
        failure: (SeriesEntry, Exception) -> Unit,
    ): FollowCheckResult {
        var outcome = FollowCheckResult.Skipped
        var stopped: Exception? = null
        for (item in shelf) {
            currentCoroutineContext().ensureActive()
            if (!active(item)) continue
            val reason = stopped
            if (reason != null) {
                failure(item, reason)
                continue
            }
            try {
                val result = load(item)
                currentCoroutineContext().ensureActive()
                if (active(item)) {
                    success(item, result)
                    outcome = outcome.merge(FollowCheckResult.Completed)
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                currentCoroutineContext().ensureActive()
                if (active(item)) {
                    failure(item, error)
                    outcome = FollowCheckResult.Failed
                }
                if (error is SeriesLoginError || error.message == "HTTP 429") stopped = error
            }
        }
        return outcome
    }

    // 显式字段名，避免 release 混淆后无法恢复。只保存最新篇的显示信息，不保存正文和图片。
    fun encode(entries: Collection<SeriesEntry>): String = JsonArray().apply {
        entries.forEach { entry ->
            add(
                JsonObject().apply {
                    addProperty("owner", entry.owner)
                    addProperty("id", entry.ref.id)
                    addProperty("title", entry.ref.title)
                    addProperty("novel", entry.ref.novel)
                    addProperty("since", entry.followedAt)
                    addProperty("author", entry.authorId)
                    add("read", JsonArray().apply { entry.read.forEach { add(it) } })
                    entry.latest?.let { latest ->
                        addProperty("work", latest.id)
                        addProperty("name", latest.title)
                        addProperty("date", latest.date)
                        addProperty("rating", latest.rating)
                        addProperty("ai", latest.generated)
                        addProperty("user", latest.userId)
                        addProperty("cover", latest.coverUrl)
                        add("tags", JsonArray().apply { latest.tags.forEach { add(it) } })
                    }
                },
            )
        }
    }.toString()

    // 旧版没有保存最新篇的作者和标签。损坏的摘要可重新拉取，关键身份和进度损坏时禁止覆盖源文件。
    fun decode(raw: String): Map<String, SeriesEntry> = buildMap {
        JsonParser.parseString(raw).asJsonArray.forEach { value ->
            val row = value.asJsonObject
            fun field(key: String) = row.get(key)?.takeIf { it.isJsonPrimitive }?.asString
            fun id(key: String) = requireNotNull(field(key)?.toLongOrNull()?.takeIf { it > 0 })
            val author = field("author")?.toLongOrNull()?.takeIf { it > 0 } ?: 0L
            val latest = runCatching {
                if (field("work") == null) return@runCatching null
                SeriesLatest(
                    id("work"),
                    field("name").orEmpty(),
                    field("date").orEmpty(),
                    requireNotNull(field("rating")?.toIntOrNull()?.takeIf { it >= 0 }),
                    requireNotNull(field("ai")?.toBooleanStrictOrNull()),
                    field("user")?.toLongOrNull() ?: author,
                    row.getAsJsonArray("tags")?.map { it.asString }.orEmpty(),
                    field("cover").orEmpty(),
                )
            }.getOrNull()
            val entry = SeriesEntry(
                owner = id("owner"),
                ref = SeriesRef(id("id"), field("title").orEmpty(), requireNotNull(field("novel")?.toBooleanStrictOrNull())),
                followedAt = requireNotNull(field("since")?.toLongOrNull()?.takeIf { it >= 0 }),
                read = row.getAsJsonArray("read").mapTo(linkedSetOf()) { item ->
                    requireNotNull(item.asString.toLongOrNull()?.takeIf { it > 0 })
                },
                latest = latest,
                authorId = author,
            )
            require(put(entry.key, entry) == null)
        }
    }
}

internal object SeriesStore {
    private val entries = MutableStateFlow<Map<String, SeriesEntry>>(emptyMap())
    val state = entries.asStateFlow()
    private val checking = MutableStateFlow(false)
    val busy = checking.asStateFlow()
    private val problems = MutableStateFlow<Map<String, String>>(emptyMap())
    val issues = problems.asStateFlow()

    @Synchronized
    private fun report(key: String, error: Exception? = null) {
        if (error == null && key !in problems.value) return
        problems.value = if (error == null) problems.value - key else problems.value + (key to seriesError(error))
    }

    private val diskError = MutableStateFlow(false)
    val storageFailed = diskError.asStateFlow()
    private val lock = Mutex()
    private val writes = Channel<Map<String, SeriesEntry>>(Channel.CONFLATED)
    private var ready = false

    @Synchronized
    fun init(context: Context) {
        if (ready) return
        val file = AtomicFile(File(context.filesDir, "series-v1.json"))
        try {
            if (file.baseFile.exists()) entries.value = SeriesLibrary.decode(file.readFully().decodeToString())
        } catch (_: Exception) {
            diskError.value = true
            return // 不用空架覆盖读取失败的文件
        }
        ready = true
        diskError.value = false
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            for (snapshot in writes) {
                diskError.value = runCatching {
                    val bytes = SeriesLibrary.encode(snapshot.values).encodeToByteArray()
                    val out = file.startWrite()
                    try {
                        out.write(bytes)
                        file.finishWrite(out)
                    } catch (error: Exception) {
                        file.failWrite(out)
                        throw error
                    }
                }.isFailure
            }
        }
    }

    @Synchronized
    fun retryStorage(context: Context) {
        if (ready) writes.trySend(entries.value) else init(context)
    }

    @Synchronized
    private fun update(account: Long, ref: SeriesRef, change: (SeriesEntry) -> SeriesEntry) {
        if (!ready || ref.id <= 0 || account <= 0 || SeriesApi.owner != account) return
        val before = entries.value
        val key = "$account/${ref.key}"
        val old = before[key] ?: SeriesEntry(account, ref)
        val next = change(old)
        if (next == old) return
        val updated = before.toMutableMap()
        updated.remove(key)
        if (next.followed || next.read.isNotEmpty()) updated[key] = next
        // 未追更的阅读足迹只保留最近 200 个系列，已追更的进度不淘汰。
        val history = updated.values.filter { !it.followed && it.owner == account }
        if (history.size > 200) updated.remove(history.first().key)
        entries.value = updated
        writes.trySend(updated)
    }

    fun markRead(ref: SeriesRef, workId: Long) = update(SeriesApi.owner, ref) { it.mark(workId) }

    fun follow(account: Long, page: SeriesPage) = update(account, page.ref) {
        report(it.key)
        it.refresh(page).copy(followedAt = System.currentTimeMillis())
    }

    fun unfollow(account: Long, ref: SeriesRef) = update(account, ref) {
        report(it.key)
        it.unfollow()
    }

    /** 始终合并到当前进度。检查过程中取消的系列不会重新上架。 */
    fun refresh(account: Long, page: SeriesPage) = update(account, page.ref) {
        if (page.latestResolved) report(it.key)
        if (it.followed) it.refresh(page) else it
    }

    /** 手动与后台共用。小说缺最新篇时才翻页，失败时保留该系列的原快照。 */
    suspend fun checkUpdates(onRefreshed: (String) -> Unit = {}): FollowCheckResult {
        val account = SeriesApi.owner
        if (account <= 0) return FollowCheckResult.Skipped
        if (!ready) return FollowCheckResult.Failed
        if (!lock.tryLock()) return FollowCheckResult.Skipped
        checking.value = true
        try {
            val filter = SeriesFilter.current()
            val shelf = SeriesLibrary.shelf(entries.value.values, account, filter)
            fun active(item: SeriesEntry) = account == SeriesApi.owner && filter == SeriesFilter.current() &&
                entries.value[item.key]?.followedAt == item.followedAt
            return SeriesLibrary.checkShelf(
                shelf = shelf,
                active = ::active,
                load = { item ->
                    SeriesApi.load(account, item.ref, filter).resolveLatest { cursor ->
                        check(active(item))
                        SeriesApi.load(account, item.ref, filter, cursor)
                    }
                },
                success = { item, page ->
                    refresh(account, page)
                    onRefreshed(item.key)
                },
                failure = { item, error -> report(item.key, error) },
            )
        } finally {
            checking.value = false
            lock.unlock()
        }
    }
}
