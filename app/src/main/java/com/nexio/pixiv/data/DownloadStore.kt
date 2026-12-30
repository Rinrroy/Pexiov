package com.nexio.pixiv.data

import com.google.gson.JsonParser
import com.google.gson.stream.JsonWriter
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption.ATOMIC_MOVE
import java.nio.file.StandardCopyOption.REPLACE_EXISTING

/** 页码从 0 开始。文件名和目录在入队时确定，重启、重试都不受后来更改的偏好影响。 */
internal data class DownloadPage(
    val id: Long,
    val index: Int,
    val title: String,
    val url: String,
    val base: String,
    val dir: String,
    val saved: Boolean = false,
    val failure: String? = null,
    val pendingUri: String? = null,
    val galleryUri: String? = null,
) {
    val key = when {
        url.startsWith(UgoiraGifUrlPrefix) -> if (id > 0) "${id}_gif" else "${url}_gif"
        id > 0 -> "${id}_p$index"
        else -> "${url}_p$index"
    }
    val waiting get() = !saved && failure == null
}

/** 进行中只属于当前进程。磁盘上它仍是待下载，恢复时先核对 [DownloadPage.pendingUri]。 */
internal data class DownloadState(val pages: List<DownloadPage> = emptyList(), val paused: Boolean = false) {
    fun enqueue(requests: List<DownloadPage>): DownloadState = enqueueCount(requests).first

    /**
     * 把请求加入队列，返回新状态和实际生效的页数。
     *
     * - 已完成（[DownloadPage.saved]）的页不重复加入；
     * - 之前失败的页再次被请求（在详情页 / 看图页重新点保存）会清掉失败、按原位置重新排队；
     * - 新页追加在队尾。
     */
    fun enqueueCount(requests: List<DownloadPage>): Pair<DownloadState, Int> {
        val known = pages.associateByTo(HashMap()) { it.key }
        val valid = requests.filter { it.index >= 0 && it.url.isNotBlank() }
        val retryKeys = valid.mapNotNullTo(HashSet()) { request -> known[request.key]?.takeIf { it.failure != null }?.key }
        val fresh = valid.filter { it.key !in known }.distinctBy { it.key }
        if (retryKeys.isEmpty() && fresh.isEmpty()) return this to 0
        val next = ArrayList<DownloadPage>(pages.size + fresh.size)
        if (retryKeys.isEmpty()) {
            next.addAll(pages)
        } else {
            pages.mapTo(next) { if (it.key in retryKeys) it.copy(failure = null) else it }
        }
        next.addAll(fresh)
        return copy(pages = next) to (retryKeys.size + fresh.size)
    }

    fun retry(key: String?): DownloadState {
        val first = pages.indexOfFirst { it.failure != null && (key == null || key == it.key) }
        if (first < 0) return this
        val next = pages.toMutableList()
        next[first] = pages[first].copy(failure = null)
        if (key == null) {
            for (index in first + 1 until next.size) {
                val page = next[index]
                if (page.failure != null) next[index] = page.copy(failure = null)
            }
        }
        return copy(pages = next)
    }

    /** 移除一条请求：没下完的取消，已保存的只删记录（相册里的图还在）。 */
    fun remove(key: String) = copy(pages = pages.filterNot { it.key == key })

    fun clearCompleted() = copy(pages = pages.filterNot { it.saved })

    fun replace(page: DownloadPage): DownloadState {
        val index = pages.indexOfFirst { it.key == page.key }
        if (index < 0 || pages[index] == page) return this
        return copy(pages = pages.toMutableList().apply { set(index, page) })
    }

    /**
     * 下一张可以开始下载的页。
     *
     * 同一作品还有失败页没处理时（重试之前），先跳过它后面排队的页：失败页重试后是最后才写进相册的，
     * 若让它后面的页先下完，相册按时间排就会「p0、p2、p1」乱序。把失败页重试 / 移除后恢复排队。
     */
    fun nextRunnable(): DownloadPage? = runnablePages().firstOrNull()

    fun runnablePages(): Sequence<DownloadPage> {
        val blocked = pages.mapNotNullTo(HashSet()) { page ->
            if (page.failure != null) workKey(page) else null
        }
        return pages.asSequence().filter { it.waiting && workKey(it) !in blocked }
    }

    /** 同一作品的排队单位：插画 / 漫画按作品 id，动图 gif 自己一条（不挡同作品的静态页）。 */
    private fun workKey(page: DownloadPage): String = when {
        page.id <= 0 -> "url:${page.key}"
        page.url.startsWith(UgoiraGifUrlPrefix) -> "${page.id}_gif"
        else -> page.id.toString()
    }
}

/** 手写稳定的字段名，避免升级或混淆后无法恢复。临时文件与目标同目录，刷盘后原子替换。 */
internal class DownloadStore(private val file: File) {
    fun load(): DownloadState {
        if (!file.exists()) return DownloadState()
        val root = file.bufferedReader().use { JsonParser.parseReader(it).asJsonObject }
        require(root.get("version").asInt == 1)
        val pages = root.getAsJsonArray("pages").map { item ->
            val row = item.asJsonObject
            DownloadPage(
                id = row.get("id").asLong,
                index = row.get("index").asInt,
                title = row.get("title").asString,
                url = row.get("url").asString,
                base = row.get("base").asString,
                dir = row.get("dir").asString,
                saved = row.get("saved").asBoolean,
                failure = row.get("failure")?.asString,
                pendingUri = row.get("pending")?.asString,
                galleryUri = row.get("galleryUri")?.asString,
            )
        }
        return DownloadState(paused = root.get("paused").asBoolean).enqueue(pages)
    }

    fun save(state: DownloadState) {
        val temp = File(file.path + ".tmp")
        try {
            temp.outputStream().use { output ->
                val json = JsonWriter(output.bufferedWriter())
                json.beginObject()
                json.name("version").value(1L)
                json.name("paused").value(state.paused)
                json.name("pages").beginArray()
                for (page in state.pages) {
                    json.beginObject()
                    json.name("id").value(page.id)
                    json.name("index").value(page.index.toLong())
                    json.name("title").value(page.title)
                    json.name("url").value(page.url)
                    json.name("base").value(page.base)
                    json.name("dir").value(page.dir)
                    json.name("saved").value(page.saved)
                    page.failure?.let { json.name("failure").value(it) }
                    page.pendingUri?.let { json.name("pending").value(it) }
                    page.galleryUri?.let { json.name("galleryUri").value(it) }
                    json.endObject()
                }
                json.endArray().endObject()
                json.flush()
                output.fd.sync()
            }
            Files.move(temp.toPath(), file.toPath(), ATOMIC_MOVE, REPLACE_EXISTING)
        } finally {
            temp.delete()
        }
    }
}
