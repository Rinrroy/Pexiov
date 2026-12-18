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
        fun resolve(stored: String?, hasPriorData: Boolean): GuideState = when (stored) {
            COMPLETE.name -> COMPLETE
            EXISTING.name -> EXISTING
            null -> if (hasPriorData) EXISTING else PENDING
            else -> PENDING
        }
    }
}
