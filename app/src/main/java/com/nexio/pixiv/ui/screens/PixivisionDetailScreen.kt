package com.nexio.pixiv.ui.screens

import android.view.ViewGroup
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.nexio.pixiv.data.PixivLink
import com.nexio.pixiv.data.PixivisionItem
import com.nexio.pixiv.ui.components.NexioSubPage

/**
 * 特辑正文：直接上 WebView 打开 pixivision 原文。
 *
 * 之前手写解析正文，站点一改版就缺块、甚至把 HTML 标签漏进正文；
 * 这里改成原样加载网页，排版与站点一致，站点更新也不用跟着改代码。
 * 只把 pixiv 站内链接接回应用内页面，其余留在网页里。
 */
@Composable
fun PixivisionDetailScreen(
    item: PixivisionItem,
    onBack: () -> Unit,
    onOpenIllust: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val url = item.url.ifBlank { "https://www.pixivision.net/zh/a/${item.id}" }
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

                    is PixivLink.User, is PixivLink.Tag, is PixivLink.Me -> true
                    else -> !target.contains("pixivision.net")
                }
            }
        }
    }

    NexioSubPage(
        title = item.title.ifBlank { "pixivision" },
        onBack = onBack,
        modifier = modifier,
    ) { _, _ ->
        AndroidView(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 4.dp),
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
