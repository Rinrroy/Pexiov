package com.nexio.pixiv.data

import androidx.compose.runtime.mutableStateMapOf
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async

/**
 * 进程内已关注状态缓存。
 *
 * 关注按钮在关注列表、搜索用户卡、画师主页等处反复出现：此前每次进入组合都会请求一次
 * `/v1/user/follow/detail`，滑出屏幕再滑回来也会重新转圈。
 * 这里按当前登录账号缓存，列表接口自带的状态也写进来；同一画师的并发请求合并成一次。
 */
internal object FollowStatus {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val states = mutableStateMapOf<Long, Boolean>()
    private val pending = mutableMapOf<Long, Deferred<Boolean?>>()
    private var epoch = 0

    /** 退出登录 / 切换账号时调用：清掉上个账号的状态，避免串号。 */
    fun clear() {
        synchronized(this) {
            epoch++
            pending.clear()
        }
        states.clear()
    }

    fun cached(userId: Long): Boolean? = if (userId > 0) states[userId] else null

    /** 已知状态写入缓存（如列表接口带回来的 is_followed），不覆盖已有值。 */
    fun seed(userId: Long, following: Boolean) {
        if (userId <= 0) return
        if (userId !in states) states[userId] = following
    }

    /** 关注 / 取关成功后的本地更新，所有页面上的按钮同步刷新。 */
    fun set(userId: Long, following: Boolean) {
        if (userId > 0) states[userId] = following
    }

    /**
     * 取关注状态：命中缓存直接返回；同一用户同时被多个按钮请求时共用一次 [fetch]。
     * 失败返回 null 且不写缓存，下次进入组合还能重试。
     */
    suspend fun resolve(userId: Long, fetch: suspend () -> Boolean?): Boolean? {
        if (userId <= 0) return null
        states[userId]?.let { return it }
        val token: Int
        val request: Deferred<Boolean?>
        synchronized(this) {
            token = epoch
            request = pending[userId] ?: scope.async {
                try {
                    fetch()
                } catch (cancel: CancellationException) {
                    throw cancel
                } catch (_: Throwable) {
                    null
                }
            }.also { pending[userId] = it }
        }
        val result = try {
            request.await()
        } finally {
            synchronized(this) {
                if (pending[userId] === request) pending.remove(userId)
            }
        }
        if (token != epoch) return null
        // 请求期间用户可能已手动关注 / 取关，或别的入口已写入缓存：以缓存为准。
        states[userId]?.let { return it }
        if (result == null) return null
        states[userId] = result
        return result
    }
}
