package com.nexio.pixiv.data

import androidx.compose.runtime.Immutable

/** pixivision（pixiv 官方特辑站）的一篇文章。 */
@Immutable
data class PixivisionItem(
    val id: Long,
    val title: String,
    val category: String,
    val coverUrl: String,
    /** 站内地址，如 `https://www.pixivision.net/zh/a/12286`。 */
    val url: String,
)
