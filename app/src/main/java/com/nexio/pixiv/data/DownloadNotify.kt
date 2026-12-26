package com.nexio.pixiv.data

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.nexio.pixiv.MainActivity
import com.nexio.pixiv.R

/**
 * 下载通知：后台下载时挂一条常驻进度，全部下完 / 失败后再各说一声。
 *
 * 跟着 [DownloadQueue] 的队列状态走：进度按页数算，不跟着字节刷新，
 * 免得通知栏一秒钟抖好几次。
 */
internal object DownloadNotify {
    private const val CHANNEL_PROGRESS = "download_progress"
    private const val CHANNEL_RESULT = "download_result"
    private const val ID_PROGRESS = 2001
    private const val ID_DONE = 2002
    private const val ID_FAILURE = 2003

    /** 已经报告过的页，避免同一次保存反复响。 */
    private val savedSeen = mutableSetOf<String>()
    private val failedSeen = mutableSetOf<String>()
    private val driveDoneSeen = mutableSetOf<String>()
    private val driveFailedSeen = mutableSetOf<String>()
    private var seeded = false

    /** 队列状态变化时调用（下载开始、每页结束、暂停、重试、清空）。 */
    @Synchronized
    fun sync(context: Context, state: DownloadState) {
        val app = context.applicationContext
        val manager = app.getSystemService(NotificationManager::class.java) ?: return
        // 只为传云盘登记的小说 txt 不算「下载图片」的进度与结果
        val savedPages = state.pages.filter { it.saved && !it.driveOnly }
        val failedPages = state.pages.filter { it.failure != null }
        val driveDonePages = state.pages.filter { it.driveDone }
        val driveFailedPages = state.pages.filter { it.driveFailure != null }
        val savedKeys = savedPages.mapTo(hashSetOf()) { it.key }
        val failedKeys = failedPages.mapTo(hashSetOf()) { it.key }
        val driveDoneKeys = driveDonePages.mapTo(hashSetOf()) { it.key }
        val driveFailedKeys = driveFailedPages.mapTo(hashSetOf()) { it.key }
        if (!seeded) {
            savedSeen += savedKeys
            failedSeen += failedKeys
            driveDoneSeen += driveDoneKeys
            driveFailedSeen += driveFailedKeys
            seeded = true
        }
        val newlySaved = savedPages.filter { it.key !in savedSeen }
        val newlyFailed = failedPages.filter { it.key !in failedSeen }
        val newlyDriveDone = driveDonePages.filter { it.key !in driveDoneSeen }
        val newlyDriveFailed = driveFailedPages.filter { it.key !in driveFailedSeen }
        savedSeen.clear()
        savedSeen += savedKeys
        failedSeen.clear()
        failedSeen += failedKeys
        driveDoneSeen.clear()
        driveDoneSeen += driveDoneKeys
        driveFailedSeen.clear()
        driveFailedSeen += driveFailedKeys

        val enabled = NotifySettings.downloadEnabledInPrefs(app) && canNotify(app)
        if (!enabled) {
            runCatching {
                manager.cancel(ID_PROGRESS)
                manager.cancel(ID_DONE)
                manager.cancel(ID_FAILURE)
            }
            return
        }
        val waiting = state.pages.count { it.waiting }
        val uploading = state.pages.count { it.uploadPending }
        if (waiting > 0) {
            val done = state.pages.count { it.saved && !it.driveOnly }
            val total = done + waiting
            ensureChannels(app)
            val notification = NotificationCompat.Builder(app, CHANNEL_PROGRESS)
                .setSmallIcon(R.drawable.ic_notify)
                .setContentTitle(if (state.paused) "下载已暂停喵" else "正在下载喵")
                .setContentText("已保存 $done / $total 张")
                .setProgress(total, done, false)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setSilent(true)
                .setCategory(NotificationCompat.CATEGORY_PROGRESS)
                .setContentIntent(openDownloads(app))
                .build()
            runCatching { manager.notify(ID_PROGRESS, notification) }
        } else if (uploading > 0) {
            val uploaded = state.pages.count { it.driveDone }
            val total = uploaded + uploading
            ensureChannels(app)
            val notification = NotificationCompat.Builder(app, CHANNEL_PROGRESS)
                .setSmallIcon(R.drawable.ic_notify)
                .setContentTitle("正在上传到谷歌云盘喵")
                .setContentText("已上传 $uploaded / $total 个")
                .setProgress(total, uploaded, false)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setSilent(true)
                .setCategory(NotificationCompat.CATEGORY_PROGRESS)
                .setContentIntent(openDownloads(app))
                .build()
            runCatching { manager.notify(ID_PROGRESS, notification) }
            if (newlyFailed.isNotEmpty()) notifyFailure(app, manager, newlyFailed)
            if (newlySaved.isNotEmpty()) notifyDone(app, manager, newlySaved)
        } else {
            runCatching { manager.cancel(ID_PROGRESS) }
            if (newlyFailed.isNotEmpty()) notifyFailure(app, manager, newlyFailed)
            if (newlySaved.isNotEmpty()) notifyDone(app, manager, newlySaved)
            if (newlyDriveFailed.isNotEmpty()) notifyDriveFailure(app, manager, newlyDriveFailed)
            if (newlyDriveDone.isNotEmpty()) notifyDriveDone(app, manager, newlyDriveDone)
        }
    }

    /** 关掉开关时把还挂着的进度条一起撤掉。 */
    @Synchronized
    fun cancel(context: Context) {
        val manager = context.applicationContext.getSystemService(NotificationManager::class.java) ?: return
        runCatching {
            manager.cancel(ID_PROGRESS)
            manager.cancel(ID_DONE)
            manager.cancel(ID_FAILURE)
        }
    }

    private fun notifyDone(context: Context, manager: NotificationManager, pages: List<DownloadPage>) {
        ensureChannels(context)
        val first = pages.first()
        val title = if (pages.size == 1) "下载完成喵" else "${pages.size} 张都存好了喵"
        val text = if (pages.size == 1) first.title else "最近一张：${first.title}"
        val notification = NotificationCompat.Builder(context, CHANNEL_RESULT)
            .setSmallIcon(R.drawable.ic_notify)
            .setContentTitle(title)
            .setContentText(text)
            .setAutoCancel(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(openDownloads(context))
            .build()
        runCatching { manager.notify(ID_DONE, notification) }
    }

    private fun notifyDriveDone(context: Context, manager: NotificationManager, pages: List<DownloadPage>) {
        ensureChannels(context)
        val first = pages.first()
        val title = if (pages.size == 1) "已上传到谷歌云盘喵" else "${pages.size} 个文件都传上云盘了喵"
        val text = if (pages.size == 1) first.title else "最近一个：${first.title}"
        val notification = NotificationCompat.Builder(context, CHANNEL_RESULT)
            .setSmallIcon(R.drawable.ic_notify)
            .setContentTitle(title)
            .setContentText(text)
            .setAutoCancel(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(openDownloads(context))
            .build()
        runCatching { manager.notify(ID_DONE, notification) }
    }

    private fun notifyDriveFailure(context: Context, manager: NotificationManager, pages: List<DownloadPage>) {
        ensureChannels(context)
        val first = pages.first()
        val title = if (pages.size == 1) "有文件没传上谷歌云盘喵" else "${pages.size} 个文件没传上谷歌云盘喵"
        val text = "${first.title}：${first.driveFailure ?: "上传失败"}"
        val notification = NotificationCompat.Builder(context, CHANNEL_RESULT)
            .setSmallIcon(R.drawable.ic_notify)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setAutoCancel(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(openDownloads(context))
            .build()
        runCatching { manager.notify(ID_FAILURE, notification) }
    }

    private fun notifyFailure(context: Context, manager: NotificationManager, pages: List<DownloadPage>) {
        ensureChannels(context)
        val first = pages.first()
        val title = if (pages.size == 1) "有张图没存上喵" else "${pages.size} 张没存上喵"
        val text = "${first.title}：${first.failure ?: "下载失败"}"
        val notification = NotificationCompat.Builder(context, CHANNEL_RESULT)
            .setSmallIcon(R.drawable.ic_notify)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setAutoCancel(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(openDownloads(context))
            .build()
        runCatching { manager.notify(ID_FAILURE, notification) }
    }

    private fun openDownloads(context: Context): PendingIntent {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse("pexiov://downloads"))
            .setClass(context, MainActivity::class.java)
            .addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP,
            )
        return PendingIntent.getActivity(
            context,
            ID_PROGRESS,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun canNotify(context: Context): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED

    private fun ensureChannels(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        if (manager.getNotificationChannel(CHANNEL_PROGRESS) == null) {
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL_PROGRESS, "下载进度", NotificationManager.IMPORTANCE_LOW)
                    .apply {
                        description = "后台下载时的进度条"
                        setSound(null, null)
                        enableVibration(false)
                    },
            )
        }
        if (manager.getNotificationChannel(CHANNEL_RESULT) == null) {
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL_RESULT, "下载结果", NotificationManager.IMPORTANCE_DEFAULT)
                    .apply { description = "下载完成或失败时提醒" },
            )
        }
    }
}
