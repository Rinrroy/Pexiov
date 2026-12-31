package com.nexio.pixiv.notify

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.nexio.pixiv.data.AppIconManager
import com.nexio.pixiv.data.FollowCheckResult
import com.nexio.pixiv.data.FollowNotify
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** 广播只等任务入队；实际网络请求不占用广播窗口。 */
class FollowCheckReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != FollowNotify.ACTION_CHECK) return
        val request = OneTimeWorkRequestBuilder<FollowCheckWorker>()
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .build()
        val operation = WorkManager.getInstance(context)
            .enqueueUniqueWork(FollowNotify.ACTION_CHECK, ExistingWorkPolicy.KEEP, request)
        val pending = goAsync()
        operation.result.addListener({ pending.finish() }, context.mainExecutor)
    }
}

class FollowCheckWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        when (FollowNotify.check(applicationContext, retry = runAttemptCount > 0)) {
            FollowCheckResult.Completed, FollowCheckResult.Skipped -> Result.success()
            // 有限重试，避免持续失败的任务一直占用唯一工作名。
            FollowCheckResult.Failed -> if (runAttemptCount < 2) Result.retry() else Result.failure()
        }
    }
}

/** 开机与应用更新后闹钟会被系统清掉，这里补排一次。 */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val appContext = context.applicationContext
        if (intent.action == Intent.ACTION_MY_PACKAGE_REPLACED) AppIconManager.ensure(appContext)
        when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            -> FollowNotify.sync(appContext)
        }
    }
}
