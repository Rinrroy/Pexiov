package com.nexio.pixiv.data

/** 搜索到的画师。 */
data class PixivUser(
    val userId: Long,
    val name: String,
    val avatarUrl: String = "",
) {
    val profileUrl: String get() = "https://www.pixiv.net/users/$userId"
}
