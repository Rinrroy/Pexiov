package com.nexio.pixiv.ui.screens

import android.annotation.SuppressLint
import android.os.Build
import android.view.View
import android.webkit.CookieManager
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.haooz.nexioui.button.ButtonDefaults
import com.haooz.nexioui.button.FlatIconButton
import com.haooz.nexioui.button.FlatTextButton
import com.haooz.nexioui.icon.NexioIcons
import com.haooz.nexioui.icon.extended.Close
import com.haooz.nexioui.navstack.LocalContentFrozen
import com.haooz.nexioui.progressindicator.CircularProgressIndicator
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
import com.nexio.pixiv.data.AuthManager
import com.nexio.pixiv.data.ExternalOpen
import com.nexio.pixiv.data.I18n.t
import com.nexio.pixiv.data.UserAgents
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val LoginHeaderHeight = 56.dp
private const val LoginTimeoutMs = 20_000L

/** 加载状态放在回调与界面共享的对象里：WebView 回调只改这里，重组不会读到旧快照。 */
private class LoginWebState {
    var loaded by mutableStateOf(false)
    var error by mutableStateOf<String?>(null)
}

/** WebView 登录页：截获 pixiv:// 回调里的 code 换令牌。加载完成前用同色遮罩，避免白屏闪烁。 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun LoginScreen(
    onDone: () -> Unit,
    onClose: () -> Unit,
    onTokenLogin: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var status by remember { mutableStateOf<String?>(null) }
    val web = remember { LoginWebState() }
    var attempt by remember { mutableIntStateOf(0) }
    var webView by remember { mutableStateOf<WebView?>(null) }
    var exchanging by remember { mutableStateOf(false) }
    // 浏览器登录模式：跳到系统浏览器登录，等 pixiv://account/login?code=… 回调换令牌。
    var browserLogin by remember { mutableStateOf(false) }
    val loginUrl = remember { AuthManager.buildLoginUrl() }
    // 登录 WebView 的 UA 用本机真实型号 / 系统版本（Google 账号会按 UA 识别设备），
    // Chrome 版本跟系统 WebView 默认 UA 走；以前写死 Pixel 8 会被认成 Pixel 8。
    val loginUserAgent = remember {
        val defaultUa = runCatching { WebSettings.getDefaultUserAgent(context) }.getOrNull()
        UserAgents.mobile(
            model = Build.MODEL.orEmpty(),
            androidVersion = Build.VERSION.RELEASE.orEmpty(),
            chromeVersion = UserAgents.chromeVersionFrom(defaultUa) ?: UserAgents.FALLBACK_CHROME_VERSION,
        )
    }
    val loadFailed = t("登录页加载失败，请检查网络或代理设置")
    val loadTimeout = t("登录页加载超时，请检查网络或代理设置")
    val noBrowser = t("没有找到可用的浏览器，请改用应用内登录或 Refresh Token 登录喵")

    fun reload() {
        web.loaded = false
        web.error = null
        exchanging = false
        status = null
        attempt += 1
        webView?.loadUrl(AuthManager.buildLoginUrl())
    }

    fun openInBrowser() {
        val url = AuthManager.buildLoginUrl()
        if (ExternalOpen.openBrowser(context, url)) {
            browserLogin = true
            web.error = null
            status = null
        } else {
            browserLogin = false
            web.error = noBrowser
        }
    }

    // 加载卡住时也要给出口：超时后显示错误、重试和 Refresh Token 入口。
    LaunchedEffect(attempt, web.loaded, exchanging, browserLogin) {
        if (browserLogin || web.loaded || exchanging) return@LaunchedEffect
        delay(LoginTimeoutMs)
        if (!web.loaded && !exchanging && web.error == null) {
            web.error = loadTimeout
        }
    }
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
                            val visible = !browserLogin && web.loaded && web.error == null && !frozen
                            view.visibility = if (visible) View.VISIBLE else View.INVISIBLE
                        },
                        factory = { context ->
                            WebView(context).apply {
                                visibility = View.INVISIBLE
                                setBackgroundColor(surface.toArgb())
                                settings.javaScriptEnabled = true
                                settings.domStorageEnabled = true
                                settings.userAgentString = loginUserAgent
                                settings.allowFileAccess = false
                                settings.allowContentAccess = false
                                settings.mixedContentMode = android.webkit.WebSettings.MIXED_CONTENT_NEVER_ALLOW
                                // 登录页要靠 cookie 保持会话：不显式打开的话，部分 ROM 的 WebView 会拒绝第三方 cookie，
                                // 点完登录又被弹回登录页，看起来就是一直循环。
                                CookieManager.getInstance().setAcceptCookie(true)
                                CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                                webViewClient = object : WebViewClient() {
                                    // 不用 onPageCommitVisible：它在空白文档提交时就会触发，
                                    // 此时 WebView 还是白底，提前显示它返回时会闪白一帧。
                                    override fun onPageFinished(view: WebView, url: String) {
                                        if (web.error == null) web.loaded = true
                                    }

                                    override fun onReceivedError(
                                        view: WebView,
                                        request: WebResourceRequest,
                                        error: WebResourceError,
                                    ) {
                                        if (request.isForMainFrame) {
                                            web.loaded = false
                                            web.error = loadFailed
                                        }
                                    }

                                    override fun onReceivedHttpError(
                                        view: WebView,
                                        request: WebResourceRequest,
                                        errorResponse: WebResourceResponse,
                                    ) {
                                        if (request.isForMainFrame && errorResponse.statusCode >= 400) {
                                            web.loaded = false
                                            web.error = loadFailed
                                        }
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
                                                status = t("正在换取令牌…")
                                                scope.launch {
                                                    val result = AuthManager.exchangeCode(code)
                                                    exchanging = false
                                                    if (result.isSuccess) {
                                                        onDone()
                                                    } else {
                                                        // 授权码一次性：失败后不再自动重载（那会变成登录页循环），
                                                        // 停在错误页把原因说清楚，由用户点「重试」重建 PKCE 再来。
                                                        val reason = result.exceptionOrNull()?.message
                                                            ?.takeIf { it.isNotBlank() }
                                                        status = t("登录失败，请重试")
                                                        web.loaded = false
                                                        web.error = if (reason != null) {
                                                            "${t("登录失败，请重试")}（$reason）"
                                                        } else {
                                                            t("登录失败，请重试")
                                                        }
                                                    }
                                                }
                                            }
                                            return true
                                        }
                                        // 登录页只允许 https / http 跳转，拦截 file:// 等本地协议。
                                        if (!url.startsWith("https://") && !url.startsWith("http://")) return true
                                        return false
                                    }
                                }
                                webView = this
                                loadUrl(loginUrl)
                            }
                        },
                    )
                }
                if (browserLogin || !web.loaded) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(surface),
                        contentAlignment = Alignment.Center,
                    ) {
                        val error = web.error
                        if (browserLogin && error == null) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 28.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(14.dp),
                            ) {
                                CircularProgressIndicator()
                                NexioText(
                                    text = t("已跳到浏览器，登录完成后会自动跳回来喵…"),
                                    style = NexioTheme.textStyles.body1,
                                    textAlign = TextAlign.Center,
                                )
                                NexioText(
                                    text = t("如果弹出「打开方式」，请选 Pexiov 喵"),
                                    style = NexioTheme.textStyles.footnote1,
                                    color = NexioTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center,
                                )
                                NexioText(
                                    text = bookmarkText(
                                        "浏览器登录只拿到 App 令牌；评论、贴纸、云端追更和网页浏览设置同步要用应用内网页登录补齐网页登录态，之后可在「我的 → 登录凭证」里刷新喵",
                                        "瀏覽器登入只拿到 App 令牌；評論、貼圖、雲端追更和網頁瀏覽設定同步要用應用內網頁登入補齊網頁登入態，之後可在「我的 → 登入憑證」裡重新整理喵",
                                        "Browser sign-in only gets the app token. Comments, stickers, cloud watchlist and web viewing-settings sync need an in-app web sign-in; you can refresh it in Me → Sign-in credentials.",
                                        "ブラウザログインではアプリ用トークンのみ取得します。コメント・スタンプ・クラウド追更・Web閲覧設定の同期にはアプリ内Webログインが必要です（「マイ → ログイン情報」から更新できます）。",
                                    ),
                                    style = NexioTheme.textStyles.footnote1,
                                    color = NexioTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center,
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    FlatTextButton(
                                        text = t("重新打开浏览器"),
                                        onClick = ::openInBrowser,
                                        colors = ButtonDefaults.textButtonColorsPrimary(),
                                    )
                                    FlatTextButton(
                                        text = t("改用应用内登录"),
                                        onClick = {
                                            browserLogin = false
                                            reload()
                                        },
                                    )
                                }
                            }
                        } else if (error == null) {
                            CircularProgressIndicator()
                        } else {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 28.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(14.dp),
                            ) {
                                NexioText(
                                    text = error,
                                    style = NexioTheme.textStyles.body1,
                                    textAlign = TextAlign.Center,
                                )
                                NexioText(
                                    text = bookmarkText(
                                        "网页授权使用系统 WebView。这里打不开时，多半是代理没有覆盖本应用或证书不受信任。浏览器登录和 Refresh Token 登录只拿 App 令牌，不会种下网页 Cookie：评论、贴纸、云端追更要用应用内登录补齐网页登录态喵",
                                        "網頁授權使用系統 WebView。這裡打不開時，多半是代理沒有覆蓋本應用或憑證不受信任。瀏覽器登入和 Refresh Token 登入只拿 App 令牌，不會種下網頁 Cookie：評論、貼圖、雲端追更要用應用內登入補齊網頁登入態喵",
                                        "Web authorization uses the system WebView. If it won't open here, the proxy probably doesn't cover this app or the certificate isn't trusted. Browser sign-in and Refresh Token sign-in only get the app token and no web cookies: comments, stickers and cloud watchlist need an in-app web sign-in.",
                                        "Web 認証はシステム WebView を使います。ここで開けない場合は、プロキシが本アプリを対象にしていないか証明書が信頼されていない可能性があります。ブラウザログイン・Refresh Token ログインではアプリ用トークンのみで Web Cookie は保存されないため、コメント・スタンプ・クラウド追更にはアプリ内Webログインが必要です。",
                                    ),
                                    style = NexioTheme.textStyles.footnote1,
                                    color = NexioTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center,
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    FlatTextButton(
                                        text = t("重试"),
                                        onClick = ::reload,
                                        colors = ButtonDefaults.textButtonColorsPrimary(),
                                    )
                                    FlatTextButton(
                                        text = t("浏览器登录"),
                                        onClick = ::openInBrowser,
                                    )
                                    FlatTextButton(
                                        text = t("改用 Refresh Token 登录"),
                                        onClick = onTokenLogin,
                                    )
                                }
                            }
                        }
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
            if (!browserLogin) {
                FlatTextButton(
                    text = t("浏览器登录"),
                    onClick = ::openInBrowser,
                )
            }
        }
    }
}
