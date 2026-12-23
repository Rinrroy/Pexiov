package com.nexio.pixiv.data

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * 隐私政策同意状态（参考 NexioSchedule 的 PrivacyConsent）。
 *
 * 同意前不收集匿名统计、也不展示任何需要同意才能用的内容；
 * 按版本号记录，隐私政策有实质变更时递增 [CURRENT_VERSION] 让用户重新同意。
 */
object PrivacyConsent {

    /** 当前隐私政策版本号。 */
    const val CURRENT_VERSION = 1

    /** 是否已同意当前版本；Compose 状态，撤回后界面会立刻回到同意页。 */
    var consented by mutableStateOf(false)
        private set

    /** 启动时从本地读取同意状态（由 AppSettings.init 调用）。 */
    fun refresh() {
        consented = AppSettings.prefs().getInt(PrefsKeys.PRIVACY_CONSENT_VERSION, 0) >= CURRENT_VERSION
    }

    /** 记录用户已同意当前版本。 */
    fun setConsented() {
        AppSettings.persistInt(PrefsKeys.PRIVACY_CONSENT_VERSION, CURRENT_VERSION)
        consented = true
    }

    /** 撤回同意：清空同意状态，并丢掉还没发出去的统计事件。 */
    fun revoke() {
        AppSettings.persistInt(PrefsKeys.PRIVACY_CONSENT_VERSION, 0)
        consented = false
        Analytics.clear()
    }
}
