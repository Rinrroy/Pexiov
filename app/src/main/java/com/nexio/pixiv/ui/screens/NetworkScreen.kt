package com.nexio.pixiv.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.haooz.nexioui.arrowpreference.ArrowPreference
import com.haooz.nexioui.divider.HorizontalDivider
import com.haooz.nexioui.switchpreference.SwitchPreference
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
import com.nexio.pixiv.data.AppHttp
import com.nexio.pixiv.data.EchCheck
import com.nexio.pixiv.data.I18n.t
import com.nexio.pixiv.ui.components.NexioSubPage
import com.nexio.pixiv.ui.components.SettingsGroup
import kotlinx.coroutines.CancellationException

@Composable
internal fun NetworkScreen(onBack: () -> Unit) {
    val output = remember { mutableStateListOf<String>() }
    var test by remember { mutableStateOf<Boolean?>(null) }
    val enabled = AppHttp.directEnabled
    val supported = AppHttp.supported
    val busy = test != null
    LaunchedEffect(test) {
        val wifi = test ?: return@LaunchedEffect
        output.clear()
        try {
            EchCheck.run(wifi) { output.add(it) }
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (_: Exception) {
            output.add(t("检查中断，请重试"))
        } finally {
            test = null
        }
    }
    NexioSubPage(title = t("网络"), onBack = onBack, recordKey = Triple(output.size, busy, enabled)) { behavior, _ ->
        PreferenceBody(behavior) {
            SettingsGroup(title = t("连接方式")) {
                SwitchPreference(
                    title = t("免代理直连（ECH）"),
                    summary = t(if (supported) "对 pixiv 接口和图片启用加密握手。切换后对新请求生效。" else "需要 Android 17 或更高版本"),
                    checked = enabled,
                    enabled = supported && !busy,
                    onCheckedChange = {
                        AppHttp.setDirect(it)
                        output.clear()
                    },
                    modifier = Modifier.preferenceClip(RowPosition.Single),
                )
            }
            Hint(t("网页授权仍用系统 WebView。网络受限时，可在「我的」使用 Refresh Token 登录。"))
            SettingsGroup(title = t("网络自检")) {
                ArrowPreference(
                    title = t(if (test == false) "检查中…" else "检查当前网络"),
                    summary = t("按当前开关测试连接、排行、搜索和图片。登录后还会检查个人推荐。"),
                    onClick = { if (!busy) test = false },
                    modifier = Modifier.preferenceClip(if (supported) RowPosition.First else RowPosition.Single),
                )
                if (supported) {
                    HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                    ArrowPreference(
                        title = t(if (test == true) "检查中…" else "仅用 Wi-Fi 对照"),
                        summary = t("单次通过 Wi-Fi 测试 ECH，不经过系统 VPN。仅发匿名请求，不改变开关。"),
                        onClick = { if (!busy) test = true },
                        modifier = Modifier.preferenceClip(RowPosition.Last),
                    )
                }
            }
            if (busy || output.isNotEmpty()) {
                SettingsGroup(title = t("检查结果")) {
                    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)) {
                        output.forEachIndexed { index, line ->
                            if (index > 0) HorizontalDivider()
                            NexioText(text = line, style = NexioTheme.textStyles.footnote1, modifier = Modifier.padding(vertical = 10.dp))
                        }
                        if (busy) Hint(t("检查中…"))
                    }
                }
            }
        }
    }
}
