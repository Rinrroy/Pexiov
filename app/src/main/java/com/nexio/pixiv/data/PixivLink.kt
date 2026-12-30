package com.nexio.pixiv.data

import android.net.Uri
import androidx.core.net.toUri

/**
 * pixiv 站内链接 → 应用内页面。
 *
 * 认几类稳定路径：作品（`/artworks/{id}`、短链 `/i/{id}`）、画师（`/users/{id}`、
 * 旧版 `member.php?id=`）、标签（`/tags/{名字}`）、pixivision 文章（`/a/{id}`）、
 * pixiv.me 短链（`/{用户名}`）。语言前缀（`/en/`、`/zh-tw/`）先剥掉。
 */
sealed interface PixivLink {
    /** 作品详情。 */
    data class Artwork(val id: Long) : PixivLink

    /** 小说详情（`/novel/show.php?id={id}`）。 */
    data class Novel(val id: Long) : PixivLink

    /** 画师主页。 */
    data class User(val id: Long) : PixivLink

    /** 标签搜索结果。 */
    data class Tag(val name: String) : PixivLink

    /** pixivision 特辑正文。 */
    data class Pixivision(val id: Long) : PixivLink

    /** pixiv.me 短链：只有用户名，需要再解析成 UID。 */
    data class Me(val name: String) : PixivLink

    /** 认不出来：留在浏览器里。 */
    data object Unknown : PixivLink

    companion object {
        private val localePrefix = Regex("^[a-z]{2}(-[a-z]{2,4})?$")

        fun parse(raw: String?): PixivLink {
            if (raw.isNullOrBlank()) return Unknown
            val uri = runCatching { raw.toUri() }.getOrNull() ?: return Unknown
            val scheme = uri.scheme?.lowercase().orEmpty()
            if (scheme != "https" && scheme != "http") return Unknown
            val host = uri.host?.lowercase().orEmpty()
            val segments = uri.pathSegments.filter { it.isNotEmpty() }
            // `/en/artworks/123` 这类语言前缀剥一层
            val path = segments.dropWhile { localePrefix.matches(it) }.ifEmpty { segments }

            return when {
                host.endsWith("pixivision.net") -> pathPixivision(path)
                host.endsWith("pixiv.me") -> path.getOrNull(0)?.let { Me(it) } ?: Unknown
                host == "pixiv.net" || host.endsWith(".pixiv.net") -> pathPixiv(path, uri)
                else -> Unknown
            }
        }

        /** pixivision：`/a/{id}` 是文章，`/c/{分类}`、`/t/{标签}` 交给浏览器。 */
        private fun pathPixivision(path: List<String>): PixivLink {
            val head = path.firstOrNull()?.lowercase().orEmpty()
            return when (head) {
                "a" -> path.getOrNull(1)?.toLongOrNull()?.let { Pixivision(it) } ?: Unknown
                else -> Unknown
            }
        }

        private fun pathPixiv(path: List<String>, uri: Uri): PixivLink {
            val head = path.firstOrNull()?.lowercase().orEmpty()
            return when (head) {
                "artworks", "i" -> path.getOrNull(1)?.toLongOrNull()
                    ?.let { Artwork(it) }
                    ?: Unknown

                "novel" -> if (path.getOrNull(1)?.lowercase() == "show.php") {
                    uri.getQueryParameter("id")?.toLongOrNull()?.takeIf { it > 0 }?.let { Novel(it) } ?: Unknown
                } else {
                    Unknown
                }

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
