package com.nexio.pixiv.ui

import androidx.collection.MutableLongSet
import androidx.compose.runtime.mutableStateListOf
import com.nexio.pixiv.data.Illust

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

    /** 推荐和作品搜索的首屏沿用接口原始顺序、编号及重复项，后续页仍要去重。 */
    fun replace(page: List<T>, keepAsIs: Boolean = false) {
        clear()
        if (keepAsIs) {
            page.forEach { seen.add(idOf(it)) }
            rows.addAll(page)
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
