package com.nexio.pixiv.data

/** 动态与喜欢共用的分类顺序。动图随插画，漫画以作品类型为准，不按总页数或标签猜测。 */
internal object WorkKind {
    const val ILLUSTRATION = 0
    const val MANGA = 1
    const val NOVEL = 2

    fun accepts(index: Int, work: Illust): Boolean = when (index) {
        ILLUSTRATION -> !work.isManga
        MANGA -> work.isManga
        else -> false
    }

    /** 动态「关注者」的分类显示顺序：默认 插画 · 漫画 · 小说，设置小说优先时 小说 · 插画 · 漫画。 */
    fun followingOrder(novelFirst: Boolean): List<Int> =
        if (novelFirst) listOf(NOVEL, ILLUSTRATION, MANGA) else listOf(ILLUSTRATION, MANGA, NOVEL)

    /** 动态「关注者」新顺序里的第一项（也是小说优先开启后的默认分类）。 */
    fun followingDefault(novelFirst: Boolean): Int = followingOrder(novelFirst).first()
}
