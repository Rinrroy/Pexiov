package com.nexio.pixiv.ui.screens

import android.annotation.SuppressLint
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.haooz.nexioui.button.FlatIconButton
import com.haooz.nexioui.icon.NexioIcons
import com.haooz.nexioui.icon.extended.Close
import com.haooz.nexioui.progressindicator.CircularProgressIndicator
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
import com.nexio.pixiv.data.AuthManager
import com.nexio.pixiv.data.UserAgents
import kotlinx.coroutines.launch

/** WebView 登录页：截获 pixiv:// 回调里的 code 换令牌。白底 + 加载指示，避免黑屏闪烁。 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun LoginScreen(
    onDone: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    var status by remember { mutableStateOf<String?>(null) }
    var pageLoaded by remember { mutableStateOf(false) }
    var exchanging by remember { mutableStateOf(false) }
    var tokenDialog by remember { mutableStateOf(false) }
    var tokenText by remember { mutableStateOf("") }
    var tokenBusy by remember { mutableStateOf(false) }
    val loginUrl = remember { AuthManager.buildLoginUrl() }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(NexioTheme.colorScheme.background)
            .statusBarsPadding(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FlatIconButton(onClick = onClose) {
                Icon(
                    imageVector = NexioIcons.Close,
                    contentDescription = "关闭",
                    tint = NexioTheme.colorScheme.onSurface,
                )
            }
            NexioText(
                text = status ?: "登录 pixiv",
                style = NexioTheme.textStyles.headline1,
                maxLines = 1,
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 8.dp),
            )
            NexioText(
                text = "Token",
                style = NexioTheme.textStyles.body1,
                color = NexioTheme.colorScheme.primary,
                modifier = Modifier
                    .clickable { tokenDialog = true }
                    .padding(horizontal = 8.dp, vertical = 6.dp),
            )
        }

        if (tokenDialog) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.35f))
                    .clickable { if (!tokenBusy) tokenDialog = false },
                contentAlignment = Alignment.Center,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(24.dp)
                        .background(NexioTheme.colorScheme.surface, RoundedCornerShape(20.dp))
                        .clickable(enabled = false) {}
                        .padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    NexioText(text = "用 refresh_token 登录", style = NexioTheme.textStyles.headline2)
                    NexioText(
                        text = "贴一串已有的 refresh_token，直接换令牌，不走网页授权",
                        style = NexioTheme.textStyles.footnote2,
                        color = NexioTheme.colorScheme.onSurfaceVariant,
                    )
                    BasicTextField(
                        value = tokenText,
                        onValueChange = { tokenText = it },
                        singleLine = false,
                        maxLines = 4,
                        textStyle = TextStyle(
                            color = NexioTheme.colorScheme.onSurface,
                            fontSize = 14.sp,
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                NexioTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                                RoundedCornerShape(12.dp),
                            )
                            .padding(12.dp),
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        NexioText(
                            text = "取消",
                            style = NexioTheme.textStyles.body1,
                            color = NexioTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier
                                .weight(1f)
                                .clickable { if (!tokenBusy) tokenDialog = false }
                                .padding(vertical = 10.dp),
                        )
                        NexioText(
                            text = if (tokenBusy) "登录中…" else "登录",
                            style = NexioTheme.textStyles.body1,
                            color = NexioTheme.colorScheme.primary,
                            modifier = Modifier
                                .weight(1f)
                                .clickable(enabled = !tokenBusy && tokenText.isNotBlank()) {
                                    tokenBusy = true
                                    scope.launch {
                                        val result = AuthManager.loginWithRefreshToken(tokenText)
                                        tokenBusy = false
                                        if (result.isSuccess) {
                                            tokenDialog = false
                                            onDone()
                                        } else {
                                            status = "令牌无效或已过期"
                                        }
                                    }
                                }
                                .padding(vertical = 10.dp),
                        )
                    }
                }
            }
        }

        Box(modifier = Modifier.fillMaxSize()) {
            AndroidView(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.White),
                factory = { context ->
                    WebView(context).apply {
                        setBackgroundColor(android.graphics.Color.WHITE)
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        settings.userAgentString = UserAgents.MOBILE
                        webViewClient = object : WebViewClient() {
                            override fun onPageFinished(view: WebView, url: String) {
                                pageLoaded = true
                            }

                            override fun shouldOverrideUrlLoading(
                                view: WebView,
                                request: WebResourceRequest,
                            ): Boolean {
                                val url = request.url.toString()
                                if (url.startsWith("pixiv://")) {
                                    val code = request.url.getQueryParameter("code")
                                    if (code != null && !exchanging) {
                                        exchanging = true
                                        status = "正在换取令牌…"
                                        scope.launch {
                                            val result = AuthManager.exchangeCode(code)
                                            exchanging = false
                                            if (result.isSuccess) {
                                                onDone()
                                            } else {
                                                status = "登录失败，请重试"
                                                // 授权码一次性：失败后重建 PKCE 重新加载登录页
                                                pageLoaded = false
                                                view.loadUrl(AuthManager.buildLoginUrl())
                                            }
                                        }
                                    }
                                    return true
                                }
                                return false
                            }
                        }
                        loadUrl(loginUrl)
                    }
                },
            )
            if (!pageLoaded) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(NexioTheme.colorScheme.background),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator()
                }
            }
        }
    }
}
