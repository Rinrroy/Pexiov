package com.nexio.pixiv.ui.screens

import android.annotation.SuppressLint
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.haooz.nexioui.button.FlatIconButton
import androidx.compose.material3.Icon
import com.haooz.nexioui.icon.NexioIcons
import com.haooz.nexioui.icon.extended.Close
import com.haooz.nexioui.progressindicator.CircularProgressIndicator
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
import com.nexio.pixiv.data.AuthManager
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
                        settings.userAgentString =
                            "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 " +
                                "(KHTML, like Gecko) Chrome/120.0.0.0 Mobile Safari/537.36"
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
