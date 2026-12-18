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

    /** 清掉非法字符与多余空白，单段最多 48 个字。 */
    private fun clean(raw: String): String =
        spaces.replace(illegal.replace(raw.trim(), "_"), " ").trim().take(48)
}
