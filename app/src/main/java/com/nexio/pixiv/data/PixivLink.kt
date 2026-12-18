package com.nexio.pixiv.data

import android.net.Uri

/**
 * pixiv.net 站内链接 → 应用内页面。
 *
 * 只认几类稳定路径：作品（`/artworks/{id}`、短链 `/i/{id}`）、画师（`/users/{id}`、
 * 旧版 `member.php?id=`）、标签（`/tags/{名字}`）。语言前缀（`/en/`、`/zh-tw/`）先剥掉。
 * 其余交给浏览器，不硬塞。
 */
sealed interface PixivLink {
    /** 作品详情。 */
    data class Artwork(val id: Long) : PixivLink

    /** 画师主页。 */
    data class User(val id: Long) : PixivLink

    /** 标签搜索结果。 */
    data class Tag(val name: String) : PixivLink

    /** 认不出来：留在浏览器里。 */
    data object Unknown : PixivLink

    companion object {
        private val localePrefix = Regex("^[a-z]{2}(-[a-z]{2,4})?$")

        fun parse(raw: String?): PixivLink {
            if (raw.isNullOrBlank()) return Unknown
            val uri = runCatching { Uri.parse(raw) }.getOrNull() ?: return Unknown
            val scheme = uri.scheme?.lowercase().orEmpty()
            if (scheme != "https" && scheme != "http") return Unknown
            val host = uri.host?.lowercase().orEmpty()
            if (host != "pixiv.net" && !host.endsWith(".pixiv.net")) return Unknown

            val segments = uri.pathSegments.filter { it.isNotEmpty() }
            // `/en/artworks/123` 这类语言前缀剥一层
            val path = segments.dropWhile { localePrefix.matches(it) }.ifEmpty { segments }
            val head = path.firstOrNull()?.lowercase().orEmpty()

            return when (head) {
                "artworks", "i" -> path.getOrNull(1)?.toLongOrNull()
                    ?.let { Artwork(it) }
                    ?: Unknown

                "users" -> path.getOrNull(1)?.toLongOrNull()
                    ?.let { User(it) }
                    ?: Unknown

                "member.php" -> uri.getQueryParameter("id")?.toLongOrNull()
                    ?.let { User(it) }
                    ?: Unknown

                "tags" -> path.getOrNull(1)?.let { Tag(Uri.decode(it)) } ?: Unknown

                else -> Unknown
            }
        }
    }
}
