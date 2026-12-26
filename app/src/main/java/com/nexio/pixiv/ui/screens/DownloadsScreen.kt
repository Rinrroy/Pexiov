package com.nexio.pixiv.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.haooz.nexioui.button.ButtonDefaults
import com.haooz.nexioui.button.FlatTextButton
import com.haooz.nexioui.progressbar.ProgressBar
import com.haooz.nexioui.scrolledge.scrollEdge
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.nexioui.topappbar.collapsibleTopInset
import com.haooz.softglass.shape.continuousClip
import com.nexio.pixiv.data.DownloadPage
import com.nexio.pixiv.data.DownloadProgress
import com.nexio.pixiv.data.DownloadQueue
import com.nexio.pixiv.data.I18n.t
import com.nexio.pixiv.ui.components.NexioSubPage

@Composable
internal fun DownloadsScreen(onBack: () -> Unit) {
    val state by DownloadQueue.state.collectAsState()
    val active by DownloadQueue.progress.collectAsState()
    val error by DownloadQueue.errorMessage.collectAsState()
    val list = rememberLazyListState()
    val pages = remember(state.pages) {
        state.pages.sortedBy { if (it.saved) 2 else if (it.failure != null) 1 else 0 }
    }
    val saved = remember(pages) { pages.count { it.saved && !it.driveOnly } }
    val failed = remember(pages) { pages.count { it.failure != null } }
    val pending = pages.count { it.waiting }
    val driveTotal = remember(pages) { pages.count { it.driveRequested } }
    val driveDone = remember(pages) { pages.count { it.driveDone } }
    val driveFailed = remember(pages) { pages.count { it.driveFailure != null } }
    NexioSubPage(title = t("下载队列"), onBack = onBack, recordKey = state) { behavior, _, _ ->
        LazyColumn(
            state = list,
            modifier = Modifier
                .fillMaxSize()
                .navigationBarsPadding()
                .scrollEdge(list, behavior)
                .collapsibleTopInset(behavior)
                .nestedScroll(behavior.nestedScrollConnection),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = subPageTopPadding(hasSmallTitle = false),
                bottom = 32.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            error?.let { message ->
                item {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        NexioText(text = t(message), modifier = Modifier.weight(1f))
                        FlatTextButton(text = t("重试"), onClick = DownloadQueue::wake)
                    }
                }
            }
            if (pages.isEmpty() && error == null) {
                item { DownloadCaption(t("队列还空着喵。在详情页或看图时点保存，原图就会排队下载")) }
            }
            if (pages.isNotEmpty()) {
                item(key = "summary") {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        NexioText(
                            text = "${t("已保存")} $saved / ${saved + pending + failed}    ${t("待下载")} $pending    ${t("失败")} $failed",
                            style = NexioTheme.textStyles.footnote1,
                        )
                        val total = saved + pending + failed
                        if (total > 0) ProgressBar(progress = saved.toFloat() / total, modifier = Modifier.fillMaxWidth())
                        if (driveTotal > 0) {
                            DownloadCaption(
                                "${t("谷歌云盘")} $driveDone / $driveTotal" +
                                    if (driveFailed > 0) " · ${t("失败")} $driveFailed" else "",
                            )
                        }
                        DownloadCaption("Pictures/NexioPixiv · ${t("放心清理记录，相册里的图还在喵")}")
                        if (state.paused) DownloadCaption(t("先歇一会儿，继续时会重新下载当前页喵"))
                        if (pending > 0 || state.paused || failed > 0 || driveFailed > 0) {
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                if (pending > 0 || state.paused) {
                                    FlatTextButton(
                                        text = t(if (state.paused) "继续下载" else "暂停下载"),
                                        onClick = { DownloadQueue.setPaused(!state.paused) },
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                                if (failed > 0 || driveFailed > 0) {
                                    FlatTextButton(
                                        text = t("重试全部失败项"),
                                        onClick = { DownloadQueue.retry() },
                                        colors = ButtonDefaults.textButtonColorsPrimary(),
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                            }
                        }
                        if (pages.any { it.saved && (!it.driveRequested || it.driveDone) }) {
                            FlatTextButton(
                                text = t("清理已完成记录"),
                                onClick = DownloadQueue::clearCompleted,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                }
            }
            items(pages, key = { it.key }) { page ->
                DownloadRow(page, state.paused, active?.takeIf { it.key == page.key })
            }
        }
    }
}

@Composable
private fun DownloadRow(page: DownloadPage, paused: Boolean, progress: DownloadProgress?) {
    val uploading = progress?.upload == true
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .continuousClip(14.dp)
            .background(NexioTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f))
            .padding(horizontal = 14.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            NexioText(
                text = page.title.ifBlank { page.base },
                style = NexioTheme.textStyles.footnote1,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val label = when {
                page.saved -> t("已保存") + page.dir.takeIf { it.isNotBlank() }?.let { " · ${t(it)}" }.orEmpty()
                page.failure != null -> "${t("失败")} · ${t(page.failure)}"
                paused -> t("已暂停")
                uploading -> t("正在上传云盘…")
                progress == null -> t("等待下载")
                progress.bytes == 0L -> t("连接中…")
                progress.total > 0L -> "${t("下载中")} ${progress.bytes * 100 / progress.total}%"
                else -> "${t("下载中")} ${progress.bytes / 1024} KiB"
            }
            val driveLabel = when {
                !page.driveRequested -> null
                page.driveDone -> t("已上传云盘")
                page.driveFailure != null -> t("云盘上传失败")
                uploading -> t("正在上传云盘…")
                page.saved -> t("等待上传云盘")
                else -> null
            }
            val caption = if (page.driveOnly) {
                "→ ${t("谷歌云盘")}" + page.dir.takeIf { it.isNotBlank() }?.let { " · ${t(it)}" }.orEmpty() + " · $label"
            } else if (page.url.startsWith(com.nexio.pixiv.data.UgoiraGifUrlPrefix)) {
                "#${page.id} · ${t("动图 GIF")} · $label" + driveLabel?.let { " · $it" }.orEmpty()
            } else {
                "#${page.id} · ${t("第")} ${page.index + 1} ${t("页")} · $label" + driveLabel?.let { " · $it" }.orEmpty()
            }
            DownloadCaption(caption)
            page.driveFailure?.takeIf { page.saved }?.let { reason ->
                DownloadCaption("${t("云盘上传失败")}：$reason")
            }
            if (!paused && progress != null && progress.total > 0) {
                ProgressBar(
                    progress = (progress.bytes.toFloat() / progress.total).coerceIn(0f, 1f),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
        if (page.failure != null) {
            FlatTextButton(text = t("重试"), onClick = { DownloadQueue.retry(page.key) })
        } else if (page.driveFailure != null) {
            FlatTextButton(text = t("重试"), onClick = { DownloadQueue.retryDrive(page.key) })
        }
    }
}

@Composable
private fun DownloadCaption(text: String) {
    NexioText(text = text, color = NexioTheme.colorScheme.onSurfaceVariant, style = NexioTheme.textStyles.footnote2)
}
