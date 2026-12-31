package com.nexio.pixiv.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.unit.dp
import com.haooz.nexioui.button.ButtonDefaults
import com.haooz.nexioui.button.FlatTextButton
import com.haooz.nexioui.overlaydialog.NexioPopupHost
import com.haooz.nexioui.overlaydialog.OverlayDialog
import com.haooz.nexioui.scaffold.Scaffold
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
import com.nexio.pixiv.R
import com.nexio.pixiv.data.Announcement
import com.nexio.pixiv.data.AnnouncementStore
import com.nexio.pixiv.data.AnnouncementsClient
import com.nexio.pixiv.data.BioLinks
import com.nexio.pixiv.data.I18n.t

/**
 * 启动公告弹窗：后台控制台下发，每次打开应用拉一次。
 *
 * · 每条公告只弹一次：点「知道了」后记入 [AnnouncementStore]，确认后不再弹；
 * · 没确认直接返回 / 点遮罩：不记已读，下次打开还会提醒；
 * · 多条未读按后台顺序（更新时间倒序）逐个弹，同一轮最多弹完为止。
 */
@Composable
internal fun AnnouncementHost(allowPrompt: Boolean) {
    var queue by remember { mutableStateOf<List<Announcement>>(emptyList()) }
    var current by remember { mutableStateOf<Announcement?>(null) }
    var visible by remember { mutableStateOf(false) }
    var closing by remember { mutableStateOf(false) }
    var fetched by remember { mutableStateOf(false) }

    // 每次启动只拉一次；失败静默（公告不重要，不弹错也不重试打扰）。
    LaunchedEffect(Unit) {
        if (fetched) return@LaunchedEffect
        fetched = true
        val seen = AnnouncementStore.seen()
        queue = AnnouncementsClient.fetch().filter { it.id !in seen }
    }

    // 等当前页面允许弹窗（不在登录 / 引导 / 编辑弹层等场景）再拿一条出来。
    LaunchedEffect(allowPrompt, queue, visible, closing, current) {
        if (!allowPrompt || visible || closing || current != null) return@LaunchedEffect
        val next = queue.firstOrNull() ?: return@LaunchedEffect
        queue = queue.drop(1)
        current = next
        visible = true
    }

    val announcement = current
    if (announcement == null && !visible) return
    // 放在导航栈与采样层外，用独立的 popupHost（同 UpdateHost 口径）。
    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = Color.Transparent,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        popupHost = { NexioPopupHost() },
    ) {
        OverlayDialog(
            show = visible,
            title = announcement?.title?.ifBlank { t(R.string.announcement) } ?: t(R.string.announcement),
            onDismissRequest = {
                // 没点确认：不记已读，但本次打开不再继续弹后面的，下次启动再提醒。
                queue = emptyList()
                visible = false
                closing = true
            },
            onDismissFinished = {
                closing = false
                current = null
                visible = false
            },
            enablePredictiveBackGesture = false,
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                val content = announcement?.content.orEmpty()
                if (content.isNotEmpty()) {
                    val linkColor = NexioTheme.colorScheme.primary
                    val annotatedContent = remember(content, linkColor) {
                        announcementAnnotatedContent(content, linkColor)
                    }
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 340.dp)
                            .verticalScroll(rememberScrollState()),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        NexioText(
                            text = annotatedContent,
                            style = NexioTheme.textStyles.body1,
                            color = NexioTheme.colorScheme.onSurfaceSecondary,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
                FlatTextButton(
                    text = t(R.string.got),
                    colors = ButtonDefaults.textButtonColorsPrimary(),
                    modifier = Modifier.fillMaxWidth(),
                    onClick = {
                        announcement?.id?.let(AnnouncementStore::markSeen)
                        visible = false
                        closing = true
                    },
                )
            }
        }
    }
}

/**
 * 将公告正文中的网址构造成 Compose 官方的 [LinkAnnotation.Url] 富文本。
 *
 * 不提供自定义 `linkInteractionListener`，由 `Text` 内置通过 `LocalUriHandler`
 * 交给系统默认浏览器打开，同时保留链接无障碍语义与交互态样式。
 */
internal fun announcementAnnotatedContent(
    content: String,
    linkColor: Color,
): AnnotatedString {
    val linkStyles = TextLinkStyles(
        style = SpanStyle(
            color = linkColor,
            textDecoration = TextDecoration.Underline,
        ),
        hoveredStyle = SpanStyle(
            color = linkColor.copy(alpha = 0.85f),
            textDecoration = TextDecoration.Underline,
        ),
        pressedStyle = SpanStyle(
            color = linkColor.copy(alpha = 0.65f),
            textDecoration = TextDecoration.Underline,
        ),
    )
    return buildAnnotatedString {
        BioLinks.parse(content).forEach { segment ->
            val url = segment.url
            if (url == null) {
                append(segment.text)
            } else {
                withLink(
                    LinkAnnotation.Url(
                        url = url,
                        styles = linkStyles,
                    ),
                ) {
                    append(segment.text)
                }
            }
        }
    }
}
