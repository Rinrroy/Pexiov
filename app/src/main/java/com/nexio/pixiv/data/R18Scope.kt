package com.nexio.pixiv.data

import com.nexio.pixiv.R
import com.nexio.pixiv.data.I18n.t

/**
 * 全局「R-18 限制」三档（移植自 Pixiv-Shaft 的搜索 R-18 三档，Pexiov 这里扩成全站口径）。
 *
 * 只在渲染期按真实年龄分级 [Illust.xRestrict] / [Novel.xRestrict] 判定，不往搜索词里拼 `R-18`
 * 关键字——那只命中字面标签，会把蹭标签的全年龄作品混进来。能否拉到 R-18 作品仍由账号的浏览
 * 设置决定（设置里的 R-18 / R-18G 开关会同步账号），这一档只决定「拿到的这批里显示哪些」。
 */
enum class R18Scope(val id: Int) {
    /** 跟随设置里的「R-18 作品 / R-18G 作品」两个开关（默认）。 */
    ALL(0),

    /** 仅安全：只要全年龄，无论两个开关怎么设。 */
    SAFE_ONLY(1),

    /** 仅 R-18：只要分级 ≥ 1 的作品；全局「R-18 作品」关着也让路，R-18G 仍看全局 R-18G 开关。 */
    R18_ONLY(2),
    ;

    /**
     * 这一档放不放行某个分级。`ALL` 恒放行（交给全局开关在别处卡），
     * `SAFE_ONLY` 只认 0，`R18_ONLY` 认 1，2 及以上看全局 R-18G 开关。
     */
    fun accepts(rating: Int, r18gEnabled: Boolean): Boolean = when (this) {
        ALL -> true
        SAFE_ONLY -> rating <= 0
        R18_ONLY -> rating == 1 || (rating >= 2 && r18gEnabled)
    }

    /** 菜单 / 设置里的档位文案。 */
    fun label(): String = when (this) {
        ALL -> t(R.string.all)
        SAFE_ONLY -> t(R.string.r18_mode_safe_only)
        R18_ONLY -> t(R.string.r18_mode_r18_only)
    }

    companion object {
        val DEFAULT: R18Scope = ALL

        fun fromId(value: Int): R18Scope = entries.firstOrNull { it.id == value } ?: DEFAULT
    }
}
