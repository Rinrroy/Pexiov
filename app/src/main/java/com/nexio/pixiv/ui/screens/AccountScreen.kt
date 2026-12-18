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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import coil.compose.AsyncImage
import com.haooz.nexioui.arrowpreference.ArrowPreference
import com.haooz.nexioui.button.ButtonDefaults
import com.haooz.nexioui.button.FlatIconButton
import com.haooz.nexioui.button.FlatTextButton
import com.haooz.nexioui.card.Card
import com.haooz.nexioui.divider.HorizontalDivider
import com.haooz.nexioui.icon.NexioIcons
import com.haooz.nexioui.icon.extended.Hide
import com.haooz.nexioui.icon.extended.Refresh
import com.haooz.nexioui.icon.extended.Show
import com.haooz.nexioui.iconbutton.IconButton
import com.haooz.nexioui.scrolledge.scrollEdge
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.nexioui.topappbar.collapsibleTopInset
import com.haooz.nexioui.topappbar.topBarContentTopPadding
import com.nexio.pixiv.data.AuthManager
import com.nexio.pixiv.data.ExternalOpen
import com.nexio.pixiv.data.I18n.t
import com.nexio.pixiv.ui.components.NexioSubPage
import com.nexio.pixiv.ui.components.SettingsGroup
import java.text.DateFormat
import java.util.Date
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun PreferenceBody(
    scrollBehavior: com.haooz.nexioui.topappbar.SharedScrollBehavior,
    content: @Composable ColumnScope.() -> Unit,
) {
    val scroll = rememberScrollState()
    Column(
        modifier = Modifier.fillMaxSize().imePadding()
            .scrollEdge(scroll, scrollBehavior)
            .collapsibleTopInset(scrollBehavior)
            .nestedScroll(scrollBehavior.nestedScrollConnection)
            .verticalScroll(scroll).navigationBarsPadding()
            .padding(horizontal = 16.dp).padding(top = topBarContentTopPadding(scrollBehavior), bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        content = content,
    )
}

@Composable
internal fun InfoLine(
    label: String,
    value: String,
    note: String = "",
    last: Boolean = false,
    action: (@Composable () -> Unit)? = null,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 15.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Column(
            Modifier.weight(
                if (note.isNotBlank()) 2f else if (action ==
                    null
                ) 1f else 0.8f,
            ),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            NexioText(text = label, style = NexioTheme.textStyles.body1)
            if (note.isNotBlank()) Hint(note)
        }
        NexioText(
            text = value.ifBlank { t("未获取") },
            style = NexioTheme.textStyles.body2,
            color = NexioTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.End,
            modifier = Modifier.weight(if (note.isBlank()) 1.6f else 1f),
        )
        action?.invoke()
    }
    if (!last) HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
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
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val info = AuthManager.info
    val uid = AuthManager.userId
    var reveal by remember(uid) { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("") }
    SensitiveContent(reveal) { reveal = false }
    fun sync() {
        if (busy || !AuthManager.isLoggedIn) return
        busy = true
        reveal = false
        status = ""
        scope.launch {
            try {
                val result = AuthManager.refreshAccount()
                status = if (result.isSuccess) t("账号资料已更新") else t("同步失败，已保留原有资料")
            } finally {
                busy = false
            }
        }
    }
    LaunchedEffect(uid) {
        if (AuthManager.isLoggedIn && info.handle.isEmpty() && info.email.isEmpty()) sync()
    }
    val method = when (info.method) {
        "web" -> t("网页授权")
        "token" -> "Refresh Token"
        else -> t("OAuth2 令牌")
    }
    val expiry = when {
        info.expiresAt == 0L -> t("未获取")
        info.expiresAt <= System.currentTimeMillis() -> t("访问令牌已到期，请求时自动续期")
        else -> t("自动续期") + " · " + DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(info.expiresAt))
    }
    NexioSubPage(
        title = t("账号信息"),
        onBack = onBack,
        recordKey = Triple(info, reveal, busy),
        endAction = { backdrop, alpha, shadow ->
            IconButton(
                onClick = ::sync,
                enabled = !busy,
                backdrop = backdrop,
                icon = NexioIcons.Refresh,
                contentDescription = t("刷新账号信息"),
                backdropAlpha = alpha,
                shadowAlpha = shadow,
            )
        },
    ) { behavior, _ ->
        PreferenceBody(behavior) {
            Card(modifier = Modifier.fillMaxWidth(), insideMargin = PaddingValues(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    AsyncImage(
                        model = AuthManager.userAvatar,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.size(58.dp).clip(CircleShape),
                    )
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        NexioText(
                            text = AuthManager.userName.ifBlank { "pixiv" },
                            style = NexioTheme.textStyles.headline2,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Hint("UID $uid" + if (info.handle.isNotEmpty()) " · @${info.handle}" else "")
                    }
                }
            }
            if (busy) Hint(t("正在同步账号资料…")) else if (status.isNotEmpty()) Hint(status)
            SettingsGroup(title = t("基本信息")) {
                InfoLine(t("昵称"), AuthManager.userName)
                InfoLine("Pixiv UID", uid.toString())
                InfoLine(t("账号名"), info.handle.takeIf { it.isNotBlank() }?.let { "@$it" }.orEmpty())
                InfoLine(t("邮箱地址"), if (reveal) info.email else info.maskedEmail) {
                    if (info.email.isNotBlank()) {
                        FlatIconButton(onClick = { reveal = !reveal }) {
                            Icon(
                                imageVector = if (reveal) NexioIcons.Hide else NexioIcons.Show,
                                contentDescription = t(if (reveal) "隐藏邮箱" else "显示邮箱"),
                                tint = NexioTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                }
                InfoLine(t("邮箱验证"), info.verified?.let { t(if (it) "已验证" else "未验证") }.orEmpty())
                InfoLine(t("会员状态"), info.premium?.let { if (it) "pixiv Premium" else t("普通用户") }.orEmpty())
                val rating = when (info.rating) {
                    0 -> t("全年龄")
                    1 -> "R-18"
                    2 -> "R-18 / R-18G"
                    else -> t("未获取")
                }
                InfoLine(t("浏览限制"), rating, last = true)
            }
            SettingsGroup(title = t("令牌与安全")) {
                InfoLine(t("登录方式"), method, expiry)
                ArrowPreference(
                    title = t("导出 Token"),
                    summary = t("查看或复制 Refresh Token，仅用于自己的设备"),
                    onClick = { if (!busy) onExport() },
                    modifier = Modifier.preferenceClip(RowPosition.Middle),
                )
                HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                ArrowPreference(
                    title = t("刷新凭证与同步信息"),
                    summary = t("更新登录凭证、邮箱、会员与浏览限制"),
                    onClick = ::sync,
                    modifier = Modifier.preferenceClip(RowPosition.Last),
                )
            }
            SettingsGroup(title = t("Pixiv 账号设置")) {
                ArrowPreference(
                    title = t("打开账号主页"),
                    onClick = { ExternalOpen.open(context, "https://www.pixiv.net/users/$uid") },
                    modifier = Modifier.preferenceClip(RowPosition.First),
                )
                ArrowPreference(
                    title = t("pixiv 网页版浏览设置"),
                    onClick = { ExternalOpen.open(context, "https://www.pixiv.net/settings/viewing") },
                    modifier = Modifier.preferenceClip(RowPosition.Last),
                )
            }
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
                        message = t("已复制，请妥善保管")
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
    NexioSubPage(title = t(if (export) "导出 Token" else "使用 Refresh Token 登录"), onBack = onBack, recordKey = visible) { behavior, _ ->
        PreferenceBody(behavior) {
            SettingsGroup(title = "Refresh Token") {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Hint(t(if (export) "持有此令牌即可登录。请勿分享给他人或粘贴到不可信的网站。" else "请粘贴自己账号的 Refresh Token，无需打开网页。"))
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
