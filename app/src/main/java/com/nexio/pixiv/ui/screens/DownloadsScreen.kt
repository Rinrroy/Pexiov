package com.nexio.pixiv.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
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
import com.nexio.pixiv.R
import com.nexio.pixiv.data.DownloadPage
import com.nexio.pixiv.data.DownloadProgress
import com.nexio.pixiv.data.DownloadQueue
import com.nexio.pixiv.data.I18n.t
import com.nexio.pixiv.ui.components.EmptyState
import com.nexio.pixiv.ui.components.NexioSubPage
import com.nexio.pixiv.ui.components.RetryButton
import com.nexio.pixiv.ui.components.RetryNote
import com.nexio.pixiv.ui.components.stateItem

@Composable
internal fun DownloadsScreen(onBack: () -> Unit) {
    val state by DownloadQueue.state.collectAsState()
    val active by DownloadQueue.progress.collectAsState()
    val error by DownloadQueue.errorMessage.collectAsState()
    val list = rememberLazyListState()
    val pages = remember(state.pages) {
        state.pages.sortedBy { if (it.saved) 2 else if (it.failure != null) 1 else 0 }
    }
    val saved = remember(pages) { pages.count { it.saved } }
    val failed = remember(pages) { pages.count { it.failure != null } }
    val pending = pages.size - saved - failed
    NexioSubPage(title = t(R.string.download_queue), onBack = onBack, recordKey = state) { behavior, _, _ ->
        val navigationBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
        LazyColumn(
            state = list,
            modifier = Modifier
                .fillMaxSize()
                .scrollEdge(list, behavior)
                .collapsibleTopInset(behavior)
                .nestedScroll(behavior.nestedScrollConnection),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = subPageTopPadding(hasSmallTitle = false),
                bottom = 32.dp + navigationBottom,
            ),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            error?.let { message ->
                item {
                    RetryNote(t(message), DownloadQueue::wake)
                }
            }
            if (pages.isEmpty() && error == null) {
                stateItem(list) { EmptyState(t(R.string.local_ui_0119), detail = t(R.string.local_ui_0028)) }
            }
            if (pages.isNotEmpty()) {
                item(key = "summary") {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        NexioText(
                            text = "${t(
                                R.string.saved,
                            )} $saved / ${pages.size}    ${t(R.string.pending_download)} $pending    ${t(R.string.failed)} $failed",
                            style = NexioTheme.textStyles.footnote1,
                        )
                        ProgressBar(progress = saved.toFloat() / pages.size, modifier = Modifier.fillMaxWidth())
                        DownloadCaption("Pictures/NexioPixiv · ${t(R.string.download_clear_summary)}")
                        if (state.paused) DownloadCaption(t(R.string.taking_little_break_ill_restart))
                        if (pending > 0 || state.paused || failed > 0) {
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                if (pending > 0 || state.paused) {
                                    FlatTextButton(
                                        text = t(if (state.paused) "继续下载" else "暂停下载"),
                                        onClick = { DownloadQueue.setPaused(!state.paused) },
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                                if (failed > 0) {
                                    FlatTextButton(
                                        text = t(R.string.retry_all_failed_downloads),
                                        onClick = { DownloadQueue.retry() },
                                        colors = ButtonDefaults.textButtonColorsPrimary(),
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                            }
                        }
                        if (saved > 0) {
                            FlatTextButton(
                                text = t(R.string.clear_completed_entries),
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
                page.saved -> t(R.string.saved) + page.dir.takeIf { it.isNotBlank() }?.let { " · ${t(it)}" }.orEmpty()
                page.failure != null -> "${t(R.string.failed)} · ${t(page.failure)}"
                paused -> t(R.string.paused)
                progress == null -> t(R.string.queued)
                progress.bytes == 0L -> t(R.string.connecting)
                progress.total > 0L -> "${t(R.string.download_percent)} ${progress.bytes * 100 / progress.total}%"
                else -> "${t(R.string.download_percent)} ${progress.bytes / 1024} KiB"
            }
            val caption = if (page.url.startsWith(com.nexio.pixiv.data.UgoiraGifUrlPrefix)) {
                "#${page.id} · ${t(R.string.animated_gif)} · $label"
            } else {
                "#${page.id} · ${t(R.string.local_ui_0100)} ${page.index + 1} ${t(R.string.local_ui_0140)} · $label"
            }
            DownloadCaption(caption)
            if (!paused && progress != null && progress.total > 0) {
                ProgressBar(progress = (progress.bytes.toFloat() / progress.total).coerceIn(0f, 1f), modifier = Modifier.fillMaxWidth())
            }
        }
        if (page.failure != null) {
            RetryButton(onClick = { DownloadQueue.retry(page.key) })
        }
        FlatTextButton(
            text = when {
                page.saved -> t(R.string.remove_record)
                page.failure != null -> t(R.string.remove)
                else -> t(R.string.cancel_download)
            },
            onClick = { DownloadQueue.remove(page.key) },
        )
    }
}

@Composable
private fun DownloadCaption(text: String) {
    NexioText(text = text, color = NexioTheme.colorScheme.onSurfaceVariant, style = NexioTheme.textStyles.footnote2)
}
