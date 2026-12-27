package com.nexio.pixiv.ui

import androidx.collection.MutableLongSet
import androidx.compose.runtime.mutableStateListOf
import com.nexio.pixiv.data.Illust
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

/** 请求失败保留原游标，空页由接口显式返回。切号等取消不能触发回退或写入。 */
internal suspend inline fun <T> pageOrNull(fetch: () -> T): T? {
    val page = try {
        fetch()
    } catch (cancel: CancellationException) {
        throw cancel
    } catch (_: Exception) {
        null
    }
    currentCoroutineContext().ensureActive()
    return page
}

/**
 * 每条分页流独享一个 ID 索引，只在主线程更新。一次追加只检查新页，旧条目和编号不变。
 * 对外返回不可变快照，避免把可变列表本身用作 remember 的键后，翻页时筛选结果不更新。
 */
internal class PagedItems<T>(
    private val idOf: (T) -> Long,
    private val prepare: (T, Int) -> T = { item, _ -> item },
) {
    private val rows = mutableStateListOf<T>()
    private var seen = MutableLongSet(0)

    val items: List<T> get() = rows.toList()

    fun clear() {
        rows.clear()
        seen = MutableLongSet(0)
    }

    /** 保留首屏原始编号时也只收每个 ID 的首条，保证列表 key 唯一。 */
    fun replace(page: List<T>, keepAsIs: Boolean = false) {
        clear()
        if (keepAsIs) {
            rows.addAll(page.filter { seen.add(idOf(it)) })
        } else {
            append(page)
        }
    }

    fun append(page: List<T>) {
        if (page.isEmpty()) return
        val base = rows.size
        val added = ArrayList<T>(page.size)
        for (item in page) {
            if (seen.add(idOf(item))) added.add(prepare(item, base + added.size + 1))
        }
        if (added.isNotEmpty()) rows.addAll(added)
    }
}

internal fun rankedIllustPages() = PagedItems(Illust::id) { item, rank ->
    if (item.rank == rank) item else item.copy(rank = rank)
}
