package com.nexio.pixiv.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.haooz.nexioui.button.ButtonDefaults
import com.haooz.nexioui.button.FlatTextButton
import com.haooz.nexioui.progressbar.ProgressBar
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.nexioui.topappbar.collapsibleTopInset
import com.haooz.softglass.shape.continuousClip
import com.nexio.pixiv.R
import com.nexio.pixiv.data.DownloadPage
import com.nexio.pixiv.data.DownloadProgress
import com.nexio.pixiv.data.DownloadQueue
import com.nexio.pixiv.data.I18n.t
import com.nexio.pixiv.data.downloadLabel
import com.nexio.pixiv.ui.PexiovIcons
import com.nexio.pixiv.ui.components.EmptyState
import com.nexio.pixiv.ui.components.NexioSubPage
import com.nexio.pixiv.ui.components.RetryButton
import com.nexio.pixiv.ui.components.RetryNote
import com.nexio.pixiv.ui.components.scrollEdge
import com.nexio.pixiv.ui.components.stateItem

@Composable
internal fun DownloadsScreen(onBack: () -> Unit, onOpenDetail: (Long, String) -> Unit = { _, _ -> }) {
    val state by DownloadQueue.state.collectAsState()
    val active by DownloadQueue.progress.collectAsState()
    val error by DownloadQueue.errorMessage.collectAsState()
    val list = rememberLazyListState()
    val pages = remember(state.pages) {
        state.pages.sortedBy { if (it.saved) 2 else if (it.failure != null) 1 else 0 }
    }
    val saved = remember(pages) { pages.count { it.saved } }
    val failed = remember(pages) { pages.count { it.failure != null } }
    val uriHandler = LocalUriHandler.current
    val pending = pages.size - saved - failed
    NexioSubPage(title = t(R.string.download_queue), onBack = onBack, recordKey = state) { behavior, _, _ ->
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
                bottom = SubPageBottomPadding,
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
                    Column(
                        Modifier.fillMaxWidth().continuousClip(20.dp)
                            .background(NexioTheme.colorScheme.surfaceContainer).padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            listOf(R.string.pending_download to pending, R.string.saved to saved, R.string.failed to failed)
                                .forEach { (label, count) ->
                                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                                        NexioText(
                                            text = count.toString(),
                                            style = NexioTheme.textStyles.title3,
                                            fontWeight = FontWeight.SemiBold,
                                            color = if (label == R.string.failed && count > 0) {
                                                NexioTheme.colorScheme.error
                                            } else {
                                                NexioTheme.colorScheme.onSurface
                                            },
                                        )
                                        DownloadCaption(t(label))
                                    }
                                }
                        }
                        ProgressBar(progress = saved.toFloat() / pages.size, modifier = Modifier.fillMaxWidth())
                        DownloadCaption(
                            "Pictures/${com.nexio.pixiv.data.AppSettings.galleryFolder} · ${t(R.string.download_clear_summary)}",
                        )
                        if (state.paused) DownloadCaption(t(R.string.taking_little_break_ill_restart))
                        if (pending > 0 || state.paused || failed > 0) {
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                if (pending > 0 || state.paused) {
                                    FlatTextButton(
                                        text = t(if (state.paused) R.string.resume_downloads else R.string.pause_downloads),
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
                DownloadRow(page, state.paused, active?.takeIf { it.key == page.key }, onOpenDetail)
            }
        }
    }
}

@Composable
private fun DownloadRow(
    page: DownloadPage,
    paused: Boolean,
    progress: DownloadProgress?,
    onOpenDetail: (Long, String) -> Unit,
) {
    val uriHandler = LocalUriHandler.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .continuousClip(20.dp)
            .background(NexioTheme.colorScheme.surfaceContainer)
            .clickable(enabled = page.id > 0, role = Role.Button) { onOpenDetail(page.id, page.title) }
            .padding(horizontal = 14.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            NexioText(
                text = page.title.ifBlank { page.base },
                color = NexioTheme.colorScheme.onSurface,
                style = NexioTheme.textStyles.body1,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            val label = when {
                page.saved -> t(R.string.saved) + page.dir.takeIf { it.isNotBlank() }?.let { " · ${downloadLabel(it)}" }.orEmpty()
                page.failure != null -> "${t(R.string.failed)} · ${downloadLabel(page.failure)}"
                paused -> t(R.string.paused)
                progress == null -> t(R.string.queued)
                progress.bytes == 0L -> t(R.string.connecting)
                progress.total > 0L -> t(R.string.download_percent, progress.bytes * 100 / progress.total)
                else -> "${t(R.string.downloading)} ${progress.bytes / 1024} KiB"
            }
            val caption = if (page.url.startsWith(com.nexio.pixiv.data.UgoiraGifUrlPrefix)) {
                "#${page.id} · ${t(R.string.animated_gif)} · $label"
            } else {
                "#${page.id} · ${t(R.string.page_number, page.index + 1)} · $label"
            }
            DownloadCaption(caption)
            if (!paused && progress != null && progress.total > 0) {
                ProgressBar(progress = (progress.bytes.toFloat() / progress.total).coerceIn(0f, 1f), modifier = Modifier.fillMaxWidth())
            }
        }
        if (page.failure != null) {
            RetryButton(onClick = { DownloadQueue.retry(page.key) })
        } else if (page.galleryUri != null) {
            Icon(
                imageVector = PexiovIcons.Links,
                contentDescription = t(R.string.open_image),
                tint = NexioTheme.colorScheme.onSurface.copy(alpha = 0.68f),
                modifier = Modifier.size(40.dp).continuousClip(14.dp)
                    .clickable(role = Role.Button) { uriHandler.openUri(page.galleryUri) }
                    .padding(10.dp),
            )
        }
        Icon(
            imageVector = PexiovIcons.Close,
            contentDescription = when {
                page.saved -> t(R.string.remove_record)
                page.failure != null -> t(R.string.remove)
                else -> t(R.string.cancel_download)
            },
            tint = NexioTheme.colorScheme.onSurface.copy(alpha = 0.68f),
            modifier = Modifier.size(40.dp).continuousClip(14.dp)
                .clickable(role = Role.Button) { DownloadQueue.remove(page.key) }
                .padding(10.dp),
        )
    }
}

@Composable
private fun DownloadCaption(text: String) {
    NexioText(text = text, color = NexioTheme.colorScheme.onSurface.copy(alpha = 0.64f), style = NexioTheme.textStyles.footnote1)
}
