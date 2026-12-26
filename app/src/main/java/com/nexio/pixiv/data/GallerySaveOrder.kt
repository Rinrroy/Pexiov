package com.nexio.pixiv.data

/**
 * 保存到相册后的页序。相册通常把最新保存的图片排在最前，所以按页序从上到下展示，需要从最后一页开始写入；
 * 倒序则按软件页序写入。只决定新任务的入队顺序，不改文件名、页码或旧队列。
 */
internal object GallerySaveOrder {
    /** 正序：相册（最新在前）里第一页在最上面。 */
    const val PAGE_ORDER = 0
    /** 倒序：相册（最新在前）里最后一页在最上面。 */
    const val REVERSE = 1

    val all = listOf(PAGE_ORDER, REVERSE)

    fun normalize(value: Int): Int = if (value in all) value else PAGE_ORDER

    /** 把请求的页码整理成实际写入顺序（去重、去掉负页码，按所选页序写入）。 */
    fun writeOrder(indices: List<Int>, order: Int): List<Int> {
        val pages = indices.filter { it >= 0 }.distinct().sorted()
        return if (normalize(order) == PAGE_ORDER) pages.asReversed() else pages
    }
}
