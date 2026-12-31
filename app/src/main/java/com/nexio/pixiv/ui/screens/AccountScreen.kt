package com.nexio.pixiv.ui.screens

import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.os.PersistableBundle
import android.view.WindowManager
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import com.haooz.nexioui.arrowpreference.ArrowPreference
import com.haooz.nexioui.button.ButtonDefaults
import com.haooz.nexioui.button.FlatTextButton
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.nexioui.topappbar.collapsibleTopInset
import com.nexio.pixiv.R
import com.nexio.pixiv.data.AuthManager
import com.nexio.pixiv.data.I18n.t
import com.nexio.pixiv.data.PixivWeb
import com.nexio.pixiv.ui.components.NexioSubPage
import com.nexio.pixiv.ui.components.SettingsGroup
import com.nexio.pixiv.ui.components.scrollEdge
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun PreferenceBody(
    scrollBehavior: com.haooz.nexioui.topappbar.SharedScrollBehavior,
    scrollable: Boolean = true,
    hasSmallTitle: Boolean = true,
    bottomPadding: androidx.compose.ui.unit.Dp = SubPageBottomPadding,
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
                    bottom = bottomPadding,
                ),
            ),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(
            modifier = Modifier.widthIn(max = 720.dp).fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            content = content,
        )
    }
}

@Composable
internal fun Hint(text: String) {
    NexioText(
        text = text,
        style = NexioTheme.textStyles.footnote1,
        lineHeight = 19.sp,
        color = NexioTheme.colorScheme.onSurface.copy(alpha = 0.66f),
    )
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
internal fun AccountScreen(onBack: () -> Unit, onExport: () -> Unit, onOpenLogin: () -> Unit = {}) {
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("") }
    // 网页登录态（评论 / 贴纸 / 云端追更 / 网页浏览设置同步 都要它）：null = 检查中
    var webLogin by remember { mutableStateOf<PixivWeb.WebLoginState?>(null) }
    var webCheck by remember { mutableIntStateOf(0) }
    val loginEpoch = PixivWeb.loginEpoch
    LaunchedEffect(webCheck, loginEpoch, AuthManager.isLoggedIn, AuthManager.userId) {
        webLogin = null
        webLogin = PixivWeb.loginState()
    }
    fun renew() {
        if (busy || !AuthManager.isLoggedIn) return
        busy = true
        status = ""
        scope.launch {
            try {
                val result = AuthManager.refreshAccount()
                status = if (result.isSuccess) t(R.string.swapped_new_credential_place) else t(R.string.swap_failed_old_one_still)
            } finally {
                busy = false
            }
        }
    }
    NexioSubPage(
        title = t(R.string.sign_credentials),
        onBack = onBack,
        recordKey = Triple(busy to status, webLogin, webCheck),
    ) { behavior, _, _ ->
        PreferenceBody(behavior) {
            SettingsGroup(title = t(R.string.web_session)) {
                val summary = when (val state = webLogin) {
                    null -> t(R.string.checking_web_sign)
                    PixivWeb.WebLoginState.Unavailable -> t(R.string.local_ui_0053)
                    PixivWeb.WebLoginState.Ok -> t(R.string.web_session_active)
                    PixivWeb.WebLoginState.None -> t(R.string.web_session_missing)
                    PixivWeb.WebLoginState.Expired -> t(R.string.web_session_expired_summary)
                    is PixivWeb.WebLoginState.Mismatch -> t(R.string.web_session_mismatch, state.webUid.toString())
                }
                ArrowPreference(
                    title = t(R.string.web_sign_status),
                    summary = summary,
                    onClick = { webCheck++ },
                    enabled = webLogin != null,
                    modifier = Modifier.preferenceClip(RowPosition.First),
                )
                ArrowPreference(
                    title = t(R.string.refresh_web_session),
                    summary = t(R.string.web_session_refresh_hint),
                    onClick = onOpenLogin,
                    modifier = Modifier.preferenceClip(RowPosition.Last),
                )
            }
            SettingsGroup(title = "Refresh Token") {
                ArrowPreference(
                    title = t(R.string.export_token),
                    summary = t(R.string.peek_or_copy_own_devices),
                    onClick = { if (!busy) onExport() },
                    modifier = Modifier.preferenceClip(RowPosition.First),
                )
                ArrowPreference(
                    title = t(R.string.fetch_fresh_credential),
                    summary = t(R.string.refresh_token_renew_hint),
                    onClick = ::renew,
                    modifier = Modifier.preferenceClip(RowPosition.Last),
                )
            }
            if (busy) Hint(t(R.string.swapping_credential)) else if (status.isNotEmpty()) Hint(status)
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
                    message = t(R.string.token_unavailable_sign_again)
                } else if (copy) {
                    val clip = ClipData.newPlainText("Pexiov", secret).apply {
                        description.extras = PersistableBundle().apply { putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true) }
                    }
                    val clipboard = context.getSystemService(ClipboardManager::class.java)
                    if (clipboard != null) {
                        clipboard.setPrimaryClip(clip)
                        message = t(R.string.copied_put_somewhere_safe)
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
    NexioSubPage(
        title = t(if (export) R.string.export_token else R.string.token_sign_in),
        onBack = onBack,
        recordKey = visible,
    ) { behavior, _, _ ->
        PreferenceBody(behavior) {
            SettingsGroup(title = "Refresh Token") {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Hint(t(if (export) R.string.refresh_token_export_warning else R.string.token_sign_in_hint))
                    if (export) {
                        NexioText(
                            text = if (visible) text else "••••••••••••••••••••••••",
                            style = NexioTheme.textStyles.body2,
                            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            FlatTextButton(
                                text = t(if (visible) R.string.hide else R.string.view),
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
                                text = t(R.string.copy),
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
                            text = t(if (busy) R.string.signing else R.string.sign_in),
                            onClick = {
                                if (!busy) {
                                    val input = text.trim()
                                    if (input.isBlank() || input.any { it.isWhitespace() }) {
                                        message = t(R.string.enter_complete_refresh_token)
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
                                                message = t(R.string.sign_failed_check_token_network)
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
