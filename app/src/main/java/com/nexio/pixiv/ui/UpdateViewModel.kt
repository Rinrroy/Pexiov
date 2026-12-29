package com.nexio.pixiv.ui

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nexio.pixiv.BuildConfig
import com.nexio.pixiv.R
import com.nexio.pixiv.data.AppSettings
import com.nexio.pixiv.data.I18n.t
import com.nexio.pixiv.data.InvalidUpdate
import com.nexio.pixiv.data.UpdateChecker
import com.nexio.pixiv.data.UpdateInstaller
import com.nexio.pixiv.data.UpdateRateLimit
import java.io.File
import java.time.LocalDate
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * 应用更新状态机（照 NexioSchedule 的更新一套）：
 * - 自动检查每天只成功查一次：日期落 `update_last_check_date`，网络/解析失败不写日期，留给下次前台重试；
 * - 查到的新版本落缓存，启动提醒弹窗与更新页共用同一份；
 * - 「忽略本次」只记住该版本 tag，不再为它弹启动提醒；出现更新的版本会重新提醒。
 */
internal class UpdateViewModel : ViewModel() {
    var info by mutableStateOf(
        AppSettings.cachedUpdateInfo()?.takeIf { UpdateChecker.isNewer(it.tag, BuildConfig.VERSION_NAME) },
    )
        private set
    var checking by mutableStateOf(false)
        private set
    var failed by mutableStateOf(false)
        private set
    private var failureLabel by mutableIntStateOf(R.string.update_retry_hint)
    private var manualRequest = false
    private var promptOnFound = true
    private var pendingPrompt: Job? = null
    private var task: Job? = null
    private val percent = MutableStateFlow(0)
    val progress = percent.asStateFlow()
    var visible by mutableStateOf(false)
        private set
    var downloading by mutableStateOf(false)
        private set
    var apk by mutableStateOf<File?>(null)
        private set
    var error by mutableStateOf<Int?>(null)
        private set
    var installRequested by mutableStateOf(false)
        private set
    var waitingForPermission by mutableStateOf(false)
        private set

    init {
        // 缓存里的 tag 已不比当前版本新：清掉旧缓存，免得更新页继续显示旧结果
        if (AppSettings.cachedUpdateInfo() != null && info == null) {
            AppSettings.storeUpdateCheckResult(null)
        }
    }

    /** 已检查到比当前版本更新的版本。 */
    val hasUpdate: Boolean
        get() = info?.let { UpdateChecker.isNewer(it.tag, BuildConfig.VERSION_NAME) } == true

    /** 上一次检查失败（网络 / 限流 / 超时）。 */
    val failure: Int
        get() = failureLabel

    /** 每次检查结束自增一次：更新页据此提示失败原因或「已是最新版本」。 */
    var checkSerial by mutableIntStateOf(0)
        private set

    val summary: String
        get() = when {
            checking -> t(R.string.checking)
            downloading -> t(R.string.downloading)
            apk != null && hasUpdate -> t(R.string.local_ui_0037)
            hasUpdate -> t(R.string.new_version_available).format(info?.version.orEmpty())
            failed -> t(R.string.local_ui_0074)
            else -> "v${BuildConfig.VERSION_NAME}"
        }

    /** 启动 / 回前台 / 进入更新页时的自动检查：每天只成功查一次。 */
    fun checkIfDue(prompt: Boolean = true) {
        if (!prompt) {
            // 已进入版本页，取消在途检查及延迟任务的重复弹窗，不中断下载。
            promptOnFound = false
            pendingPrompt?.cancel()
            visible = false
        }
        if (!AppSettings.autoUpdateCheck) return
        if (checking || downloading || waitingForPermission) return
        if (AppSettings.updateLastCheckDate() == LocalDate.now().toString()) return
        check(manual = false, prompt = prompt)
    }

    /**
     * 检查更新。
     *
     * @param manual 手动触发（不受「打开应用时检查更新」开关限制）
     * @param prompt 发现新版本时是否弹出更新弹窗；更新页自己展示结果时传 false
     */
    fun check(manual: Boolean, prompt: Boolean = true) {
        if (downloading || waitingForPermission) return
        if (prompt && visible) return
        if (!manual && !AppSettings.autoUpdateCheck) return
        if (checking) {
            if (manual) manualRequest = true
            return
        }
        pendingPrompt?.cancel()
        manualRequest = manual
        promptOnFound = prompt
        checking = true
        failed = false
        viewModelScope.launch {
            val result = UpdateChecker.latest()
            ensureActive()
            if (!manualRequest && !AppSettings.autoUpdateCheck) {
                checking = false
                return@launch
            }
            checking = false
            val latest = result.getOrNull()
            if (latest == null) {
                failureLabel = when (result.exceptionOrNull()) {
                    is UpdateRateLimit -> R.string.github_rate_limit
                    is java.io.InterruptedIOException -> R.string.update_check_timeout
                    is java.io.IOException -> R.string.github_unreachable
                    else -> R.string.release_parse_error
                }
                failed = true
            } else {
                val newer = UpdateChecker.isNewer(latest.tag, BuildConfig.VERSION_NAME)
                if (newer) {
                    if (info?.asset != latest.asset || apk?.isFile != true) apk = null
                    error = null
                    info = latest
                    AppSettings.storeUpdateCheckResult(latest)
                } else {
                    info = null
                    AppSettings.storeUpdateCheckResult(null)
                }
                AppSettings.markUpdateChecked()
                failed = false
                if (newer && promptOnFound && AppSettings.updateReminder) {
                    pendingPrompt = viewModelScope.launch {
                        delay(2200)
                        if (info?.tag == latest.tag && AppSettings.autoUpdateCheck && AppSettings.updateReminder &&
                            AppSettings.updateIgnoredVersion() != latest.tag
                        ) {
                            visible = true
                        }
                    }
                }
            }
            checkSerial++
        }
    }

    /** 弹窗「忽略本次」：记住该版本不再弹启动提醒，更新页照样能更新它。 */
    fun ignoreThisVersion() {
        info?.tag?.let { AppSettings.ignoreUpdateVersion(it) }
        visible = false
    }

    fun dismiss() {
        task?.cancel()
        task = null
        visible = false
        downloading = false
        installRequested = false
        waitingForPermission = false
        error = null
    }

    fun downloadOrInstall(context: Context) {
        val release = info ?: return
        if (release.asset == null || downloading || waitingForPermission || installRequested) return
        error = null
        if (apk?.isFile == true) {
            installRequested = true
            return
        }
        apk = null
        percent.value = 0
        downloading = true
        val app = context.applicationContext
        task = viewModelScope.launch {
            try {
                val file = UpdateInstaller.download(app, release) { percent.value = it }
                ensureActive()
                apk = file
                installRequested = true
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (failure: Exception) {
                ensureActive()
                error = if (failure is InvalidUpdate) R.string.apk_verification_failed else R.string.update_download_failed
            } finally {
                if (task === coroutineContext[Job]) {
                    downloading = false
                    task = null
                }
            }
        }
    }

    fun handOff(permission: Boolean) {
        installRequested = false
        waitingForPermission = permission
    }

    fun permissionResult(granted: Boolean) {
        if (!waitingForPermission) return
        waitingForPermission = false
        if (granted) installRequested = true else error = R.string.install_permission_denied
    }

    fun installerFailed() {
        waitingForPermission = false
        installRequested = false
        if (apk?.isFile != true) apk = null
        error = R.string.installer_unavailable
    }
}
