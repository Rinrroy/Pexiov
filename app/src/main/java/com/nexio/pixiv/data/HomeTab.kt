package com.nexio.pixiv.data

import androidx.annotation.StringRes
import com.nexio.pixiv.R

/** Persist IDs, not pager indices. Tab order can change without rewriting user preferences. */
enum class HomeTab(val id: String, @StringRes val label: Int) {
    RECOMMEND("recommend", R.string.recommendations),
    RANKING("ranking", R.string.ranking),
    FEED("feed", R.string.feed),
    PROFILE("profile", R.string.profile),
    ;

    companion object {
        fun fromId(value: String?): HomeTab = when (value) {
            "favorites" -> PROFILE // 旧版星标启动页现在从「我的」进入。
            else -> entries.firstOrNull { it.id == value } ?: RECOMMEND
        }
    }
}

/** An unfinished first run must stay pending even after the language choice creates preferences. */
internal enum class GuideState {
    PENDING,
    COMPLETE,
    EXISTING,
    ;

    companion object {
        /** 引导流程版本：1.7.0 递增到 1，升级到该版本的旧用户需要重新走一遍引导。 */
        const val CURRENT_GUIDE_VERSION = 1

        fun forLaunch(
            stored: String?,
            storedGuideVersion: Int,
            previousInstall: Long,
            firstInstall: Long,
            lastUpdate: Long,
            hasPriorData: Boolean,
        ): GuideState {
            if (storedGuideVersion < CURRENT_GUIDE_VERSION) return PENDING
            return forInstall(stored, previousInstall, firstInstall, lastUpdate, hasPriorData)
        }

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
