package com.nexio.pixiv.ui.screens

import android.annotation.SuppressLint
import android.view.View
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.haooz.nexioui.button.FlatIconButton
import com.haooz.nexioui.icon.NexioIcons
import com.haooz.nexioui.icon.extended.Close
import com.haooz.nexioui.navstack.LocalContentFrozen
import com.haooz.nexioui.progressindicator.CircularProgressIndicator
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
import com.nexio.pixiv.data.AuthManager
import com.nexio.pixiv.data.UserAgents
import kotlinx.coroutines.launch

private val LoginHeaderHeight = 56.dp

/** WebView 登录页：截获 pixiv:// 回调里的 code 换令牌。加载完成前用同色遮罩，避免白屏闪烁。 */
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
    val surface = NexioTheme.colorScheme.surface
    // 页面转场期间先不挂 WebView：AndroidView 是真实 View，转场首帧定位未稳会盖住整页。
    // 注意转场进度为 0 的那一帧 LocalContentFrozen 还是 false，所以必须等「转场出现过」再挂。
    val frozen = LocalContentFrozen.current
    var sawTransition by remember { mutableStateOf(false) }
    var entered by remember { mutableStateOf(false) }
    LaunchedEffect(frozen) {
        if (frozen) {
            sawTransition = true
        } else if (sawTransition) {
            entered = true
        }
    }
    val showWebView = entered || (!frozen && sawTransition)

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(surface),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding(),
        ) {
            Spacer(modifier = Modifier.height(LoginHeaderHeight))
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(surface),
            ) {
                if (showWebView) {
                    AndroidView(
                        modifier = Modifier.fillMaxSize(),
                        update = { view ->
                            // 只留同色页面底和加载指示：网页真正加载完成前或正在转场时，
                            // 都不让原生 WebView 出画，避免它首帧/销毁时整屏闪白。
                            // 用 INVISIBLE 而不是从组合里移除：预测性返回取消时页面状态还在。
                            view.visibility = if (pageLoaded && !frozen) View.VISIBLE else View.INVISIBLE
                        },
                        factory = { context ->
                            WebView(context).apply {
                                visibility = View.INVISIBLE
                                setBackgroundColor(surface.toArgb())
                                settings.javaScriptEnabled = true
                                settings.domStorageEnabled = true
                                settings.userAgentString = UserAgents.MOBILE
                                webViewClient = object : WebViewClient() {
                                    // 不用 onPageCommitVisible：它在空白文档提交时就会触发，
                                    // 此时 WebView 还是白底，提前显示它返回时会闪白一帧。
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
                }
                if (!pageLoaded) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(surface),
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularProgressIndicator()
                    }
                }
            }
        }

        // 顶栏放在内容层之后组合：AndroidView 首帧定位未稳时会盖住先组合的兄弟节点，顶栏最后画就不会被盖掉。
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(surface)
                .statusBarsPadding()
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
    }
}
