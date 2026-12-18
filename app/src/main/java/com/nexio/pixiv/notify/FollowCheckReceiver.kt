package com.nexio.pixiv.notify

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.nexio.pixiv.data.FollowNotify

/**
 * 闹钟到点：拉一次关注时间线。
 *
 * 用 goAsync 把工作挪到独立线程，收完就走，不留常驻服务；
 * 一次唤醒只有一个 HTTP 请求，拿不满 10 秒的广播窗口。
 */
class FollowCheckReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != FollowNotify.ACTION_CHECK) return
        val appContext = context.applicationContext
        val pending = goAsync()
        Thread {
            try {
                FollowNotify.check(appContext)
            } catch (_: Throwable) {
                // 网络抖动、token 失效都在 check 内部兜过，这里只保证不把进程带崩
            } finally {
                pending.finish()
            }
        }.start()
    }
}

/** 开机与应用更新后闹钟会被系统清掉，这里补排一次。 */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val appContext = context.applicationContext
        when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            -> if (FollowNotify.isEnabledInPrefs(appContext)) FollowNotify.schedule(appContext)
        }
    }
}
