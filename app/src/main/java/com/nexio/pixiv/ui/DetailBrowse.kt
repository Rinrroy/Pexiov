package com.nexio.pixiv.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.nexio.pixiv.data.Illust

/**
 * 详情页左右滑动切换上/下一个作品的来源列表。
 *
 * 列表（排行、推荐、搜索、动态、画师主页、收藏等）在点开卡片前调用 [setSource]，
 * 把当时按展示顺序排列的作品列表记下来；详情页按当前作品 id 找前后邻居。
 * 从历史、深链等不是列表点开的情况，id 不在列表里，就不响应左右滑。
 */
object DetailBrowse {
    var source: List<Illust> by mutableStateOf(emptyList())
        private set

    /** 记录一次浏览上下文：去掉无效 id 并按 id 去重，避免重复条目导致原地卡住。 */
    fun setList(works: List<Illust>) {
        source = works.filter { it.id > 0L }.distinctBy { it.id }
    }

    fun previous(id: Long): Illust? = neighbor(works = source, id = id, step = -1)

    fun next(id: Long): Illust? = neighbor(works = source, id = id, step = 1)

    fun clear() {
        source = emptyList()
    }
}

/** 在列表里按 id 找前后第 [step] 个邻居；找不到当前 id 或越界返回 null。 */
internal fun neighbor(works: List<Illust>, id: Long, step: Int): Illust? {
    val index = works.indexOfFirst { it.id == id }
    if (index < 0) return null
    return works.getOrNull(index + step)
}
