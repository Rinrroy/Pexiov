package com.nexio.pixiv.data

/**
 * 由 `img-master` 的 1200px 图反推**原图**地址。
 *
 * pixiv 的原图在 `img-original/img/年/月/日/时/分/秒/{id}_p{页}.{扩展名}`，
 * 扩展名取决于上传时格式（png / jpg / gif 都有），所以按顺序给出候选、逐个试。
 * 以前保存用的是 masterUrl（1200px 压缩版），所以存下来不是原图。
 */
object PixivOriginal {

    private val MASTER = Regex(
        """/img-master/img/(\d{4}/\d{2}/\d{2}/\d{2}/\d{2}/\d{2})/(\d+)_p(\d+)_[^/]+\.(\w+)$""",
    )

    /** 按 jpg → png → gif 的顺序返回候选原图地址（jpg 最常见，先试它省一次 404）；解析不出来时退回原 URL。 */
    fun candidates(masterUrl: String, index: Int = 0): List<String> {
        if (masterUrl.isEmpty()) return emptyList()
        val match = MASTER.find(masterUrl) ?: return listOf(masterUrl)
        val path = match.groupValues[1]
        val id = match.groupValues[2]
        val page = if (index >= 0) index else match.groupValues[3].toIntOrNull() ?: 0
        return listOf("jpg", "png", "gif").map { ext ->
            "https://i.pximg.net/img-original/img/$path/${id}_p$page.$ext"
        }
    }

    /** 候选里最后一个的扩展名（用于失败兜底命名）。 */
    fun guessedExtension(url: String): String =
        url.substringAfterLast('.', "jpg").lowercase()
}
