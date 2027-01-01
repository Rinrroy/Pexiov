package com.nexio.pixiv.data

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * 最近一次拉到的 pixiv 云端追更 id（按账号隔离，仅内存）。
 *
 * 「本地追更」关闭后追更列表只走云端，系列页的「已追更 / 追更」状态也从这里读。
 */
internal object CloudWatchStore {
    var owner by mutableLongStateOf(0L)
        private set
    private var keys by mutableStateOf<Set<String>>(emptySet())
    var loading by mutableStateOf(false)
        private set

    private fun key(ref: SeriesRef): String = (if (ref.novel) "n" else "i") + ":" + ref.id

    fun contains(owner: Long, ref: SeriesRef): Boolean = owner > 0L && owner == this.owner && key(ref) in keys

    fun reset() {
        owner = 0L
        keys = emptySet()
    }

    fun set(owner: Long, refs: Collection<SeriesRef>) {
        if (owner <= 0L) return
        this.owner = owner
        keys = refs.map(::key).toSet()
    }

    /** 本地更新一条追更状态（追更 / 取消追更成功后同步内存，避免整表重拉）。 */
    fun mark(owner: Long, ref: SeriesRef, watched: Boolean) {
        if (owner <= 0L) return
        if (this.owner != owner) {
            this.owner = owner
            keys = emptySet()
        }
        keys = if (watched) keys + key(ref) else keys - key(ref)
    }

    /** 拉一次当前账号的云端追更 id；已有本账号缓存或正在加载时跳过。失败原样抛给调用方处理。 */
    suspend fun ensureLoaded(owner: Long) {
        if (owner <= 0L || owner != SeriesApi.owner) return
        if (this.owner == owner || loading) return
        loading = true
        try {
            val refs = loadWatchRefs(WatchlistApi::watchedSeriesIds, WatchlistApi::watchedMangaSeriesIds)
            if (owner == SeriesApi.owner) set(owner, refs)
        } finally {
            loading = false
        }
    }
}
