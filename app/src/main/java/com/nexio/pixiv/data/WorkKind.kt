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
}
