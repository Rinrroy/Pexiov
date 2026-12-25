package com.nexio.pixiv.ui.screens

import android.annotation.SuppressLint
import android.graphics.Color
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
import com.nexio.pixiv.data.ExternalOpen
import com.nexio.pixiv.data.I18n.t
import com.nexio.pixiv.data.WebBrowserPolicy

/**
 * 应用内网页容器（内置浏览器）：用来打开 FANBOX、BOOTH、pixiv 网页版等 pixiv 附属网站。
 *
 * - WebView 的 Cookie 由系统 CookieManager 持久化，内置登录过的 pixiv / FANBOX 账号下次仍保留；
 * - 登录、注册、支付、订购等敏感页面按 [WebBrowserPolicy] 转交外部浏览器，不在内置容器里填敏感信息；
 * - 非 pixiv 关联网站也交给外部浏览器；返回手势先在网页历史里后退，退到头再关闭本页。
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun WebBrowserScreen(
    url: String,
    title: String = "",
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    var viewRef by remember { mutableStateOf<WebView?>(null) }
    var pageTitle by remember(url) { mutableStateOf(title.ifBlank { t("网页") }) }
    var canGoBack by remember(url) { mutableStateOf(false) }
    val backgroundColor = if (NexioTheme.isDark) Color.parseColor("#121212") else Color.WHITE

    fun goBack() {
        val view = viewRef
        if (view != null && view.canGoBack()) view.goBack() else onBack()
    }

    fun openOutside(target: String, sensitive: Boolean = false) {
        if (sensitive) {
            Toast.makeText(context, "登录、支付等敏感页面已交给浏览器处理喵", Toast.LENGTH_SHORT).show()
        }
        val ok = ExternalOpen.openBrowser(context, target) || ExternalOpen.open(context, target)
        if (!ok) Toast.makeText(context, "没能打开浏览器喵", Toast.LENGTH_SHORT).show()
    }

    BackHandler { goBack() }

    DisposableEffect(Unit) {
        onDispose {
            val view = viewRef
            viewRef = null
            runCatching {
                // 落盘 Cookie：内置容器里登录过的 pixiv / FANBOX 账号下次还能用
                CookieManager.getInstance().flush()
                view?.stopLoading()
                view?.destroy()
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(NexioTheme.colorScheme.background)
            .navigationBarsPadding(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 6.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            NexioText(
                text = t("返回"),
                style = NexioTheme.textStyles.body1,
                color = NexioTheme.colorScheme.primary,
                modifier = Modifier
                    .clickable(role = Role.Button) { goBack() }
                    .padding(horizontal = 10.dp, vertical = 10.dp),
            )
            NexioText(
                text = pageTitle,
                style = NexioTheme.textStyles.body1,
                color = NexioTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).padding(horizontal = 4.dp),
            )
            NexioText(
                text = t("刷新"),
                style = NexioTheme.textStyles.footnote1,
                color = NexioTheme.colorScheme.primary,
                modifier = Modifier
                    .clickable(role = Role.Button) { viewRef?.reload() }
                    .padding(horizontal = 8.dp, vertical = 10.dp),
            )
            NexioText(
                text = t("外部打开"),
                style = NexioTheme.textStyles.footnote1,
                color = NexioTheme.colorScheme.primary,
                modifier = Modifier
                    .clickable(role = Role.Button) { openOutside(viewRef?.url ?: url) }
                    .padding(horizontal = 8.dp, vertical = 10.dp),
            )
        }
        AndroidView(
            modifier = Modifier.fillMaxWidth().weight(1f),
            factory = { ctx ->
                val view = WebView(ctx)
                view.apply {
                    layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT,
                    )
                    setBackgroundColor(backgroundColor)
                    // 去掉 WebView 的 "; wv" 标记，部分 pixiv 关联网站会对 wv 差别对待
                    settings.userAgentString = settings.userAgentString.replace("; wv", "")
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    settings.databaseEnabled = true
                    settings.loadWithOverviewMode = true
                    settings.useWideViewPort = true
                    settings.javaScriptCanOpenWindowsAutomatically = true
                    settings.setSupportMultipleWindows(false)
                    settings.mediaPlaybackRequiresUserGesture = true
                    CookieManager.getInstance().setAcceptCookie(true)
                    CookieManager.getInstance().setAcceptThirdPartyCookies(view, true)
                    webViewClient = object : WebViewClient() {
                        override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                            val target = request.url?.toString().orEmpty()
                            return when (WebBrowserPolicy.decide(target)) {
                                WebBrowserPolicy.Decision.IN_APP -> false
                                WebBrowserPolicy.Decision.EXTERNAL -> {
                                    openOutside(target, sensitive = WebBrowserPolicy.isSensitive(target))
                                    true
                                }
                                WebBrowserPolicy.Decision.BLOCKED -> true
                            }
                        }

                        override fun onPageStarted(view: WebView, target: String?, favicon: android.graphics.Bitmap?) {
                            super.onPageStarted(view, target, favicon)
                            canGoBack = view.canGoBack()
                        }

                        override fun onPageFinished(view: WebView, target: String?) {
                            super.onPageFinished(view, target)
                            canGoBack = view.canGoBack()
                        }
                    }
                    webChromeClient = object : WebChromeClient() {
                        override fun onReceivedTitle(view: WebView?, received: String?) {
                            val text = received?.trim().orEmpty()
                            if (text.isNotEmpty()) pageTitle = text
                        }
                    }
                    setDownloadListener { target, _, _, _, _ -> openOutside(target) }
                    loadUrl(url)
                    viewRef = this
                }
            },
        )
    }
}
