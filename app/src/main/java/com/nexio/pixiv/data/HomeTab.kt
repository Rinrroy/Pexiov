package com.nexio.pixiv.data

/** Persist IDs, not pager indices. Tab order can change without rewriting user preferences. */
enum class HomeTab(val id: String, val label: String) {
    RECOMMEND("recommend", "推荐"),
    RANKING("ranking", "排行"),
    FEED("feed", "动态"),
    FAVORITES("favorites", "星标"),
    PROFILE("profile", "我的"),
    ;

    companion object {
        fun fromId(value: String?): HomeTab = entries.firstOrNull { it.id == value } ?: RECOMMEND
    }
}

/** An unfinished first run must stay pending even after the language choice creates preferences. */
internal enum class GuideState {
    PENDING,
    COMPLETE,
    EXISTING,
    ;

    companion object {
        // 新安装可能由系统恢复过偏好。安装时间变化时，旧的完成标记不能替新安装跳过引导。
        fun forInstall(stored: String?, previousInstall: Long, firstInstall: Long, lastUpdate: Long, hasPriorData: Boolean): GuideState {
            if (firstInstall > 0 && previousInstall != firstInstall && (previousInstall > 0 || firstInstall == lastUpdate)) return PENDING
            return resolve(stored, hasPriorData)
        }

        fun resolve(stored: String?, hasPriorData: Boolean): GuideState = when (stored) {
            COMPLETE.name -> COMPLETE
            EXISTING.name -> EXISTING
            null -> if (hasPriorData) EXISTING else PENDING
            else -> PENDING
        }
    }
}
