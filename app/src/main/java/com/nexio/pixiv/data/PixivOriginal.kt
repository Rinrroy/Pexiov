package com.nexio.pixiv.data

import java.util.concurrent.ConcurrentHashMap

/**
 * 由 `img-master` 的 1200px 图反推**原图**地址。
 *
 * pixiv 的原图在 `img-original/img/年/月/日/时/分/秒/{id}_p{页}.{扩展名}`，
 * 扩展名取决于上传时格式（png / jpg / gif 都有），所以按顺序给出候选、逐个试。
 * 同一作品一旦命中过某个扩展名，后续页优先试该扩展名，避免每页都先吃一次 404。
 * 以前保存用的是 masterUrl（1200px 压缩版），所以存下来不是原图。
 */
object PixivOriginal {

    private val MASTER = Regex(
        """/img-master/img/(\d{4}/\d{2}/\d{2}/\d{2}/\d{2}/\d{2})/(\d+)_p(\d+)_[^/]+\.(\w+)$""",
    )
    private val ORIGINAL = Regex(
        """/img-original/img/\d{4}/\d{2}/\d{2}/\d{2}/\d{2}/\d{2}/(\d+)_p\d+\.(jpg|png|gif)$""",
    )
    private val EXTENSIONS = listOf("jpg", "png", "gif")
    private val preferredExt = ConcurrentHashMap<Long, String>()

    /** 默认按 jpg → png → gif 的顺序返回候选原图地址；已命中过格式的作品优先试命中扩展名；解析不出来时退回原 URL。 */
    fun candidates(masterUrl: String, index: Int = 0): List<String> {
        if (masterUrl.isEmpty()) return emptyList()
        val match = MASTER.find(masterUrl) ?: return listOf(masterUrl)
        val path = match.groupValues[1]
        val id = match.groupValues[2]
        val page = if (index >= 0) index else match.groupValues[3].toIntOrNull() ?: 0
        val preferred = preferredExt[id.toLongOrNull()]
        val order = if (preferred != null && preferred != EXTENSIONS[0]) {
            listOf(preferred) + EXTENSIONS.filter { it != preferred }
        } else {
            EXTENSIONS
        }
        return order.map { ext ->
            "https://i.pximg.net/img-original/img/$path/${id}_p$page.$ext"
        }
    }

    /** 记录命中的原图扩展名，让同作品其余页跳过前面必败的候选请求。 */
    fun recordHit(originalUrl: String) {
        val match = ORIGINAL.find(originalUrl) ?: return
        val id = match.groupValues[1].toLongOrNull() ?: return
        preferredExt[id] = match.groupValues[2]
    }

    /** 候选里最后一个的扩展名（用于失败兜底命名）。 */
    fun guessedExtension(url: String): String =
        url.substringAfterLast('.', "jpg").lowercase()
}
