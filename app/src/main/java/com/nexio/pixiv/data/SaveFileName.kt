package com.nexio.pixiv.data

/**
 * 保存到相册时的文件名。
 *
 * 命名口径贴着常见 pixiv 下载器：`画师 - 标题 - id_p页`。
 * 空字段自动省略；系统不允许的字符（\ / : * ? " < > | 与控制符）统一换成下划线，
 * 每段限长，免得标题特别长时整条路径被截断。
 */
object SaveFileName {
    private val illegal = Regex("[\\\\/:*?\"<>|\\u0000-\\u001F]")
    private val spaces = Regex("\\s+")

    /** [renamed] 关闭时退回旧的 `pixiv_{id}_p{page}`。 */
    fun base(
        title: String,
        userName: String,
        id: Long,
        page: Int,
        renamed: Boolean = true,
    ): String {
        if (!renamed) return if (id > 0) "pixiv_${id}_p$page" else "pixiv_p$page"
        val parts = buildList {
            clean(userName).takeIf { it.isNotEmpty() }?.let(::add)
            clean(title).takeIf { it.isNotEmpty() }?.let(::add)
            add(if (id > 0) "${id}_p$page" else "p$page")
        }
        return parts.joinToString(" - ")
    }

    /** 动图 GIF 的文件名（不带扩展名）：没有页码，直接「画师 - 标题 - id」。 */
    fun gifBase(title: String, userName: String, id: Long, renamed: Boolean = true): String {
        if (!renamed) return if (id > 0) "pixiv_$id" else "pixiv_ugoira"
        val parts = buildList {
            clean(userName).takeIf { it.isNotEmpty() }?.let(::add)
            clean(title).takeIf { it.isNotEmpty() }?.let(::add)
            add(if (id > 0) id.toString() else "ugoira")
        }
        return parts.joinToString(" - ")
    }

    /** 类型目录名：插画 / 漫画 / 动图。 */
    fun typeFolder(type: Int): String = when (type) {
        1 -> "漫画"
        2 -> "动图"
        else -> "插画"
    }

    /** 图片的二级目录；[byType] 关掉时返回空串，直接落在 Pictures/NexioPixiv 下。 */
    fun imageSubDir(type: Int, byType: Boolean): String = if (byType) typeFolder(type) else ""

    /** 清掉非法字符与多余空白，单段最多 48 个字。 */
    private fun clean(raw: String): String =
        spaces.replace(illegal.replace(raw.trim(), "_"), " ").trim().take(48)
}
