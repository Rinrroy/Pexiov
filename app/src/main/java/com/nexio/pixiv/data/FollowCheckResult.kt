package com.nexio.pixiv.data

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

internal enum class FollowCheckResult {
    Completed,
    Skipped,
    Failed,
    ;

    fun merge(other: FollowCheckResult): FollowCheckResult = when {
        this == Failed || other == Failed -> Failed
        this == Completed || other == Completed -> Completed
        else -> Skipped
    }
}

/** 单项失败不阻塞其余检查；只有完成的项从完成时刻开始冷却。 */
internal suspend fun runFollowCheck(
    lastSuccess: Long,
    cooldownMs: Long,
    now: () -> Long = System::currentTimeMillis,
    recordSuccess: (Long) -> Unit,
    check: suspend () -> FollowCheckResult,
): FollowCheckResult {
    currentCoroutineContext().ensureActive()
    val elapsed = now() - lastSuccess
    if (lastSuccess > 0 && elapsed in 0L until cooldownMs) return FollowCheckResult.Skipped
    return try {
        val result = check()
        currentCoroutineContext().ensureActive()
        if (result == FollowCheckResult.Completed) recordSuccess(now())
        result
    } catch (cancel: CancellationException) {
        throw cancel
    } catch (_: Exception) {
        currentCoroutineContext().ensureActive()
        FollowCheckResult.Failed
    }
}
