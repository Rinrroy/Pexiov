package com.nexio.pixiv.data

/** 搜索到的画师。 */
data class PixivUser(
    val userId: Long,
    val name: String,
    val avatarUrl: String = "",
) {
    val profileUrl: String get() = "https://www.pixiv.net/users/$userId"
}

/** 画师主页用的资料（网页 `ajax/user/{id}?full=1`）。 */
data class UserProfile(
    val userId: Long,
    val name: String,
    val avatarUrl: String,
    val comment: String,
    val isFollowed: Boolean,
    val following: Int,
    val illustCount: Int = 0,
)
