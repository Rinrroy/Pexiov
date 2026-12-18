package com.nexio.pixiv.ui.screens

import android.view.ViewGroup
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import com.nexio.pixiv.data.PixivLink
import com.nexio.pixiv.ui.components.NexioSubPage

/**
 * 通用网页页：结构化数据取不到时的兜底。
 *
 * 任何「接口改版导致解析不出来」的地方，都可以直接退到这里按原网页展示，
 * 站点怎么变都能看到内容，不至于白屏。pixiv 站内链接照例接回应用内。
 */
@Composable
fun WebPageScreen(
    url: String,
    title: String,
    onBack: () -> Unit,
    onOpenIllust: (Long) -> Unit = {},
    onOpenUser: (Long) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val client = remember(url) {
        object : WebViewClient() {
            override fun shouldOverrideUrlLoading(
                view: WebView,
                request: WebResourceRequest,
            ): Boolean {
                val target = request.url.toString()
                return when (val link = PixivLink.parse(target)) {
                    is PixivLink.Artwork -> {
                        onOpenIllust(link.id)
                        true
                    }

                    is PixivLink.User -> {
                        onOpenUser(link.id)
                        true
                    }

                    else -> false
                }
            }
        }
    }

    NexioSubPage(title = title, onBack = onBack, modifier = modifier) { _, _ ->
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { context ->
                WebView(context).apply {
                    layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT,
                    )
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    settings.loadWithOverviewMode = true
                    settings.useWideViewPort = true
                    webViewClient = client
                    loadUrl(url)
                }
            },
        )
    }
}
