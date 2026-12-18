package com.nexio.pixiv.data

/**
 * 热门标签封面的进程内缓存（10 分钟）。
 *
 * `ajax/search/tags/{tag}` 每个标签一次小请求，翻来覆去进搜索页没必要重拉；
 * 封面为空也缓存——「这个标签没有官方封面」同样是结论，省得反复问。
 */
internal object TagCoverCache {

    private const val TTL_MS = 10 * 60 * 1000L
    private data class Entry(val url: String, val at: Long)

    private val map = HashMap<String, Entry>()

    @Synchronized
    fun peek(tag: String, now: Long): String? {
        val e = map[tag] ?: return null
        return if (now - e.at <= TTL_MS) e.url else null
    }

    @Synchronized
    fun put(tag: String, url: String, now: Long) {
        if (map.size > 200) map.clear()
        map[tag] = Entry(url, now)
    }
}
