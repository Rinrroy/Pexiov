package com.nexio.pixiv.data

/** 自己的账号资料（App API `/v2/user/detail` 的 user + profile）。 */
data class MyProfile(
    val userId: Long,
    val name: String,
    val avatarUrl: String,
    val comment: String,
    val totalIllusts: Int = 0,
    val followingCount: Int? = null,
)
