package com.nexio.pixiv.data

/**
 * 异步关注请求发出前的登录会话快照。
 * [generation] 在每次登录 / 退出时递增，因此退出后重新登录同一账号也不能被旧回调写入。
 */
internal data class AuthSessionSnapshot(
    val accountId: Long,
    val generation: Long,
) {
    val isLoggedIn: Boolean get() = accountId > 0L

    fun isStillCurrent(current: AuthSessionSnapshot): Boolean =
        isLoggedIn && current.accountId == accountId && current.generation == generation
}
