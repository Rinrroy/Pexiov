package com.nexio.pixiv.ui.screens

import com.nexio.pixiv.R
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
import com.nexio.pixiv.data.PixivWeb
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
    bottomPadding: androidx.compose.ui.unit.Dp = 24.dp,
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
        verticalArrangement = Arrangement.spacedBy(12.dp),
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
            SettingsGroup(title = "Refresh Token") {
                ArrowPreference(
                    title = t(R.string.export_token),
                    summary = t(R.string.peek_or_copy_own_devices),
                    onClick = { if (!busy) onExport() },
                    modifier = Modifier.preferenceClip(RowPosition.First),
                )
                HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                ArrowPreference(
                    title = t(R.string.fetch_fresh_credential),
                    summary = t(R.string.refresh_token_renew_hint),
                    onClick = ::renew,
                    modifier = Modifier.preferenceClip(RowPosition.Last),
                )
            }
            if (busy) Hint(t(R.string.swapping_credential)) else if (status.isNotEmpty()) Hint(status)
            SettingsGroup(title = t(R.string.web_session)) {
                val state = webLogin
                val summary = when (state) {
                    null -> t(R.string.checking_web_sign)
                    PixivWeb.WebLoginState.Unavailable -> t(R.string.local_ui_0053)
                    PixivWeb.WebLoginState.Ok ->
                        bookmarkText(
                            "正常，和当前账号一致；评论、贴纸、云端追更和网页浏览设置同步都能用喵",
                            "正常，和目前帳號一致；評論、貼圖、雲端追更和網頁瀏覽設定同步都能用喵",
                            "Active and matches the current account. Comments, stickers, cloud watchlist and web viewing-settings sync all work.",
                            "有効で現在のアカウントと一致しています。コメント・スタンプ・クラウド追更・Web閲覧設定の同期が使えます。",
                        )
                    PixivWeb.WebLoginState.None -> bookmarkText(
                        "还没有网页登录态：评论、贴纸、云端追更用不了；点下面用应用内登录补一次就能补齐喵",
                        "還沒有網頁登入態：評論、貼圖、雲端追更用不了；點下面用應用內登入補一次就能補齊喵",
                        "No web session yet: comments, stickers and cloud watchlist aren't available. Sign in again in-app below to get it.",
                        "Webログイン状態がまだありません。下のアプリ内ログインをもう一度行うと使えるようになります。",
                    )
                    PixivWeb.WebLoginState.Expired -> bookmarkText(
                        "网页登录态过期了：评论、贴纸会提示去登录；点下面用应用内登录刷新一下喵",
                        "網頁登入態過期了：評論、貼圖會提示去登入；點下面用應用內登入重新整理一下喵",
                        "Web session expired: comments and stickers will ask you to sign in. Sign in again in-app below to refresh it.",
                        "Webログイン状態の有効期限が切れました。下のアプリ内ログインで更新してください。",
                    )
                    is PixivWeb.WebLoginState.Mismatch -> bookmarkText(
                        "应用内网页登录的是另一个账号（UID ${state.webUid}），评论写不了；重新用应用内登录换成当前账号喵",
                        "應用內網頁登入的是另一個帳號（UID ${state.webUid}），評論寫不了；重新用應用內登入換成目前帳號喵",
                        "The in-app web session belongs to another account (UID ${state.webUid}), so comments won't post. Sign in again in-app with the current account.",
                        "アプリ内Webログインが別のアカウント（UID ${state.webUid}）になっています。現在のアカウントでログインし直してください。",
                    )
                }
                ArrowPreference(
                    title = t(R.string.web_sign_status),
                    summary = summary,
                    onClick = { webCheck++ },
                    modifier = Modifier.preferenceClip(RowPosition.First),
                )
                HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                ArrowPreference(
                    title = t(R.string.refresh_web_session),
                    summary = bookmarkText(
                        "用应用内网页登录再登一次（同一个账号），只为了补齐网页 Cookie 喵",
                        "用應用內網頁登入再登一次（同一個帳號），只為了補齊網頁 Cookie 喵",
                        "Sign in again in-app with the same account to refresh the web cookies.",
                        "同じアカウントでアプリ内Webログインをやり直し、Web Cookie を更新します。",
                    ),
                    onClick = onOpenLogin,
                    modifier = Modifier.preferenceClip(RowPosition.Last),
                )
            }
            Hint(
                bookmarkText(
                    "浏览器登录、Refresh Token 登录只拿 App 令牌，不会种下网页 Cookie；要用评论 / 贴纸 / 云端追更，得用应用内登录补一次喵",
                    "瀏覽器登入、Refresh Token 登入只拿 App 令牌，不會種下網頁 Cookie；要用評論 / 貼圖 / 雲端追更，得用應用內登入補一次喵",
                    "Browser sign-in and Refresh Token sign-in only give the app token, not web cookies. Use in-app sign-in to get them.",
                    "ブラウザログイン・Refresh Token ログインはアプリ用トークンのみで、Web Cookie は保存されません。コメント等を使うにはアプリ内ログインを行ってください。",
                ),
            )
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
    NexioSubPage(title = t(if (export) "导出 Token" else "使用 Refresh Token 登录"), onBack = onBack, recordKey = visible) { behavior, _, _ ->
        PreferenceBody(behavior) {
            SettingsGroup(title = "Refresh Token") {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Hint(t(if (export) "拿着这枚令牌就能进，别给陌生人，也别粘到可疑的地方喵" else "把令牌贴进来就行，不用开网页喵"))
                    if (!export) {
                        Hint(
                            bookmarkText(
                                "注意：Refresh Token 登录只拿到 App 令牌，不会种下网页 Cookie；评论、贴纸、云端追更和网页浏览设置同步要用「应用内登录」补齐网页登录态（之后可在 我的 → 账号管理 → 登录凭证 里刷新）喵",
                                "注意：Refresh Token 登入只拿到 App 令牌，不會種下網頁 Cookie；評論、貼圖、雲端追更和網頁瀏覽設定同步要用「應用內登入」補齊網頁登入態（之後可在 我的 → 帳號管理 → 登入憑證 裡重新整理）喵",
                                "Note: Refresh Token sign-in only gets the app token and no web cookies. Comments, stickers, cloud watchlist and web viewing-settings sync need an in-app sign-in (you can refresh it in Profile → Account → Sign-in credentials).",
                                "注意：Refresh Token ログインではアプリ用トークンのみで Web Cookie は保存されません。コメント・スタンプ・クラウド追更・Web閲覧設定の同期には「アプリ内ログイン」が必要です（「マイページ → アカウント管理 → ログイン資格情報」から更新できます）。",
                            ),
                        )
                    }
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
                            text = t(if (busy) "登录中…" else "登录"),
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
