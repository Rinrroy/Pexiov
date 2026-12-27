package com.nexio.pixiv.ui

import android.content.Context
import androidx.compose.runtime.getValue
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
import com.nexio.pixiv.data.UpdateInfo
import com.nexio.pixiv.data.UpdateInstaller
import com.nexio.pixiv.data.UpdateRateLimit
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

internal enum class CheckStatus { Idle, Checking, Latest, Available, Failed }

internal class UpdateViewModel : ViewModel() {
    private var status by mutableStateOf(CheckStatus.Idle)
    private var failureLabel by mutableStateOf(R.string.update_retry_hint)
    private var manualRequest = false
    private var promptOnFound = true
    private var task: Job? = null
    private val percent = MutableStateFlow(0)
    val progress = percent.asStateFlow()
    var info by mutableStateOf<UpdateInfo?>(null)
        private set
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

    /** 正在检查更新。 */
    val checking: Boolean
        get() = status == CheckStatus.Checking

    /** 已检查到比当前更新的版本。 */
    val hasUpdate: Boolean
        get() = status == CheckStatus.Available && info != null

    /** 上一次检查失败（网络 / 限流 / 超时）。 */
    val failed: Boolean
        get() = status == CheckStatus.Failed

    /** 上一次检查失败的原因文案。 */
    val failure: Int
        get() = failureLabel

    /** 每次检查结束自增一次：更新页据此提示失败原因或「已是最新版本」。 */
    var checkSerial by mutableStateOf(0)
        private set

    val summary: String
        get() = when (status) {
            CheckStatus.Idle -> "v${BuildConfig.VERSION_NAME}"
            CheckStatus.Checking -> t(R.string.checking_updates)
            CheckStatus.Latest -> t(R.string.already_up_to_date)
            CheckStatus.Available -> "${t(R.string.update_available)} ${info?.tag.orEmpty()}"
            CheckStatus.Failed -> t(failureLabel)
        }

    /**
     * 检查更新。
     *
     * @param manual 手动触发（不受「打开应用时检查更新」开关限制）
     * @param prompt 发现新版本时是否弹出更新弹窗；更新页自己展示结果时传 false
     */
    fun check(manual: Boolean, prompt: Boolean = true) {
        if ((prompt && visible) || downloading || waitingForPermission || (!manual && !AppSettings.autoUpdateCheck)) return
        if (status == CheckStatus.Checking) {
            if (manual) manualRequest = true
            return
        }
        manualRequest = manual
        promptOnFound = prompt
        status = CheckStatus.Checking
        viewModelScope.launch {
            val result = UpdateChecker.latest()
            ensureActive()
            if (!manualRequest && !AppSettings.autoUpdateCheck) {
                status = CheckStatus.Idle
                return@launch
            }
            val latest = result.getOrNull()
            status = when {
                latest == null -> {
                    failureLabel = when (result.exceptionOrNull()) {
                        is UpdateRateLimit -> R.string.github_rate_limit
                        is java.io.InterruptedIOException -> R.string.update_check_timeout
                        is java.io.IOException -> R.string.github_unreachable
                        else -> R.string.release_parse_error
                    }
                    CheckStatus.Failed
                }
                !UpdateChecker.isNewer(latest.tag, BuildConfig.VERSION_NAME) -> CheckStatus.Latest
                else -> {
                    if (info?.asset != latest.asset || apk?.isFile != true) apk = null
                    error = null
                    info = latest
                    if (promptOnFound && AppSettings.updateReminder) visible = true
                    CheckStatus.Available
                }
            }
            checkSerial++
        }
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
