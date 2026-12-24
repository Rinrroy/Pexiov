package com.nexio.pixiv.ui.screens

import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.os.PersistableBundle
import android.view.WindowManager
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import com.haooz.nexioui.arrowpreference.ArrowPreference
import com.haooz.nexioui.button.ButtonDefaults
import com.haooz.nexioui.button.FlatTextButton
import com.haooz.nexioui.divider.HorizontalDivider
import com.haooz.nexioui.scrolledge.scrollEdge
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.nexioui.topappbar.collapsibleTopInset
import com.nexio.pixiv.data.AuthManager
import com.nexio.pixiv.data.I18n.t
import com.nexio.pixiv.ui.components.NexioSubPage
import com.nexio.pixiv.ui.components.SettingsGroup
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun PreferenceBody(
    scrollBehavior: com.haooz.nexioui.topappbar.SharedScrollBehavior,
    scrollable: Boolean = true,
    hasSmallTitle: Boolean = true,
    content: @Composable ColumnScope.() -> Unit,
) {
    val scroll = rememberScrollState()
    Column(
        modifier = Modifier.fillMaxSize().imePadding()
            .scrollEdge(scroll, scrollBehavior)
            .collapsibleTopInset(scrollBehavior)
            .nestedScroll(scrollBehavior.nestedScrollConnection)
            .verticalScroll(scroll, enabled = scrollable).navigationBarsPadding()
            .padding(
                PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = subPageTopPadding(hasSmallTitle),
                    bottom = 24.dp,
                ),
            ),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        content = content,
    )
}

@Composable
internal fun Hint(text: String) {
    NexioText(text = text, style = NexioTheme.textStyles.footnote1, color = NexioTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun SensitiveContent(secure: Boolean, hide: () -> Unit) {
    val activity = LocalActivity.current
    val onHide by rememberUpdatedState(hide)
    DisposableEffect(activity, secure) {
        val window = activity?.window
        val flag = WindowManager.LayoutParams.FLAG_SECURE
        val added = secure && window != null && window.attributes.flags and flag == 0
        if (added) window.addFlags(flag)
        val lifecycle = (activity as? LifecycleOwner)?.lifecycle
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE) onHide()
        }
        lifecycle?.addObserver(observer)
        onDispose {
            lifecycle?.removeObserver(observer)
            if (added) window.clearFlags(flag)
        }
    }
}

@Composable
internal fun AccountScreen(onBack: () -> Unit, onExport: () -> Unit) {
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("") }
    fun renew() {
        if (busy || !AuthManager.isLoggedIn) return
        busy = true
        status = ""
        scope.launch {
            try {
                val result = AuthManager.refreshAccount()
                status = if (result.isSuccess) t("换好了，新凭证收着") else t("没换成，旧的还能用")
            } finally {
                busy = false
            }
        }
    }
    NexioSubPage(
        title = t("登录凭证"),
        onBack = onBack,
        recordKey = busy to status,
    ) { behavior, _, _ ->
        PreferenceBody(behavior) {
            SettingsGroup(title = "Refresh Token") {
                ArrowPreference(
                    title = t("导出 Token"),
                    summary = t("看一眼或者复制走，只给自己的设备用喵"),
                    onClick = { if (!busy) onExport() },
                    modifier = Modifier.preferenceClip(RowPosition.First),
                )
                HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                ArrowPreference(
                    title = t("换一枚新凭证"),
                    summary = t("觉得令牌旧了、不太好使，就点这里重拿一枚喵"),
                    onClick = ::renew,
                    modifier = Modifier.preferenceClip(RowPosition.Last),
                )
            }
            if (busy) Hint(t("正在更新凭证，稍等一下喵…")) else if (status.isNotEmpty()) Hint(status)
        }
    }
}

@Composable
internal fun TokenScreen(export: Boolean, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val account = AuthManager.info
    var text by remember(account) { mutableStateOf("") }
    var visible by remember(account) { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    var foreground by remember { mutableStateOf(true) }
    SensitiveContent(true) {
        text = ""
        visible = false
        foreground = false
    }
    fun exportToken(copy: Boolean) {
        if (busy || !AuthManager.isLoggedIn) return
        foreground = true
        busy = true
        scope.launch {
            try {
                val secret = withContext(Dispatchers.IO) { AuthManager.exportRefreshToken() }
                if (!foreground || AuthManager.info !== account || !AuthManager.isLoggedIn) return@launch
                if (secret.isBlank()) {
                    message = t("令牌不可用，请重新登录")
                } else if (copy) {
                    val clip = ClipData.newPlainText("Pexiov", secret).apply {
                        description.extras = PersistableBundle().apply { putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true) }
                    }
                    val clipboard = context.getSystemService(ClipboardManager::class.java)
                    if (clipboard != null) {
                        clipboard.setPrimaryClip(clip)
                        message = t("复制好了，收好别弄丢喵")
                        text = ""
                        visible = false
                    }
                } else {
                    text = secret
                    visible = true
                }
            } finally {
                busy = false
            }
        }
    }
    NexioSubPage(title = t(if (export) "导出 Token" else "使用 Refresh Token 登录"), onBack = onBack, recordKey = visible) { behavior, _, _ ->
        PreferenceBody(behavior) {
            SettingsGroup(title = "Refresh Token") {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Hint(t(if (export) "拿着这枚令牌就能进，别给陌生人，也别粘到可疑的地方喵" else "把令牌贴进来就行，不用开网页喵"))
                    if (export) {
                        NexioText(
                            text = if (visible) text else "••••••••••••••••••••••••",
                            style = NexioTheme.textStyles.body2,
                            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            FlatTextButton(
                                text = t(if (visible) "隐藏" else "查看"),
                                onClick = {
                                    if (visible) {
                                        visible = false
                                        text = ""
                                    } else {
                                        exportToken(false)
                                    }
                                },
                                modifier = Modifier.weight(1f),
                            )
                            FlatTextButton(
                                text = t("复制"),
                                onClick = { exportToken(true) },
                                colors = ButtonDefaults.textButtonColorsPrimary(),
                                modifier = Modifier.weight(1f),
                            )
                        }
                    } else {
                        ApiKeyField(
                            value = text,
                            onValueChange = { if (!busy) text = it },
                            visible = visible,
                            onToggleVisible = { visible = !visible },
                            label = "Refresh Token",
                            modifier = Modifier.fillMaxWidth(),
                        )
                        FlatTextButton(
                            text = t(if (busy) "登录中…" else "登录"),
                            onClick = {
                                if (!busy) {
                                    val input = text.trim()
                                    if (input.isBlank() || input.any { it.isWhitespace() }) {
                                        message = t("请输入完整的 Refresh Token")
                                    } else {
                                        busy = true
                                        visible = false
                                        message = ""
                                        scope.launch {
                                            val result = AuthManager.loginWithRefreshToken(input)
                                            busy = false
                                            text = ""
                                            if (result.isSuccess) {
                                                onBack()
                                            } else {
                                                message = t("登录失败，请检查令牌和网络")
                                            }
                                        }
                                    }
                                }
                            },
                            colors = ButtonDefaults.textButtonColorsPrimary(),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    if (message.isNotBlank()) Hint(message)
                }
            }
        }
    }
}
