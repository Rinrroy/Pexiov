package com.nexio.pixiv.data

import androidx.compose.runtime.Immutable

/** 用户预览卡里的一张作品缩略图，带分级（0 全年龄 / 1 R-18 / 2 R-18G），供界面按设置过滤。 */
@Immutable
data class UserPreviewThumb(
    val url: String,
    val rating: Int = 0,
)

/** 搜索到的画师。 */
@Immutable
data class PixivUser(
    val userId: Long,
    val name: String,
    val avatarUrl: String = "",
    /** 作品预览缩略图（用户搜索 / 推荐用户的 `user_previews[].illusts`，最多 3 张）。 */
    val previews: List<UserPreviewThumb> = emptyList(),
    /** 接口给的关注状态（`user_previews[].user.is_followed`）；没带就是 null，界面再单独去查。 */
    val isFollowed: Boolean? = null,
) {
    val profileUrl: String get() = "https://www.pixiv.net/users/$userId"
}

/** 画师主页用的资料（网页 `ajax/user/{id}?full=1`）。 */
@Immutable
data class UserProfile(
    val userId: Long,
    val name: String,
    val avatarUrl: String,
    val comment: String,
    val isFollowed: Boolean,
    val following: Int,
    val illustCount: Int = 0,
)

/** 推荐用户的一批：用户列表 + 翻页游标 `next_url`。 */
@Immutable
data class UserBatch(
    val users: List<PixivUser>,
    val nextUrl: String?,
)
