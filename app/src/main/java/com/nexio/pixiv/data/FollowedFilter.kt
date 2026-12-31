package com.nexio.pixiv.data

/**
 * 「只看已关注画师」的纯决策与同步分页逻辑，方便在 JVM 单测里直接验证边界。
 */
internal fun followedIdsFor(
    enabled: Boolean,
    loggedIn: Boolean,
    accountId: Long,
    cacheOwner: Long,
    cacheIds: Set<Long>,
): Set<Long>? {
    if (!enabled || !loggedIn || accountId <= 0L || cacheOwner != accountId) return null
    return cacheIds
}

internal fun encodeFollowedIds(ids: Set<Long>): String =
    ids.asSequence().filter { it > 0L }.sorted().joinToString(",")

internal fun decodeFollowedIds(raw: String?): Set<Long> =
    raw?.split(',')?.mapNotNull { it.trim().toLongOrNull()?.takeIf { id -> id > 0L } }?.toSet().orEmpty()

/** 以本次同步期间成功完成的本地操作覆盖过期分页结果，后一次操作优先。 */
internal fun overlayFollowedChanges(
    fetched: Set<Long>,
    localChanges: Map<Long, Boolean>,
): Set<Long> {
    if (localChanges.isEmpty()) return fetched
    val merged = LinkedHashSet(fetched)
    for ((artistId, following) in localChanges) {
        if (artistId <= 0L) continue
        if (following) merged.add(artistId) else merged.remove(artistId)
    }
    return merged
}

/** 同步分页的单页结果：只保留接口层需要的字段。 */
internal data class FollowedIdPage(
    val ids: List<Long>,
    val nextOffset: Int?,
    /** 接口声称有下一页，但游标重复或无法前进；结果不完整，不能覆盖旧缓存。 */
    val invalidCursor: Boolean = false,
)

/** [complete] 为 false 表示未把关注列表拉完（页数上限或游标异常），调用方不应覆盖旧缓存。 */
internal data class FollowedSyncOutcome(
    val ids: Set<Long>,
    val complete: Boolean,
)

internal const val MAX_FOLLOWED_SYNC_PAGES = 60

/** 公开关注与私密关注分开分页拉完；去重并忽略非法 uid。 */
internal suspend fun collectFollowedIds(
    maxPages: Int = MAX_FOLLOWED_SYNC_PAGES,
    fetch: suspend (FollowVisibility, Int) -> FollowedIdPage,
): FollowedSyncOutcome {
    val ids = LinkedHashSet<Long>()
    var pages = 0
    for (visibility in FollowVisibility.entries) {
        var offset = 0
        while (true) {
            if (pages >= maxPages) return FollowedSyncOutcome(ids, complete = false)
            val page = fetch(visibility, offset)
            pages++
            page.ids.forEach { if (it > 0L) ids += it }
            if (page.invalidCursor) return FollowedSyncOutcome(ids, complete = false)
            val next = page.nextOffset ?: break
            if (next <= offset) return FollowedSyncOutcome(ids, complete = false)
            offset = next
        }
    }
    return FollowedSyncOutcome(ids, complete = true)
}
