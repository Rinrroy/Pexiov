package com.nexio.pixiv.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.haooz.nexioui.button.ButtonDefaults
import com.haooz.nexioui.button.FlatTextButton
import com.haooz.nexioui.card.Card
import com.haooz.nexioui.icon.NexioIcons
import com.haooz.nexioui.icon.extended.Download
import com.haooz.nexioui.iconbutton.IconButton
import com.haooz.nexioui.navstack.LocalContentFrozen
import com.haooz.nexioui.navstack.LocalPageVisible
import com.haooz.nexioui.overlaydialog.OverlayDialog
import com.haooz.nexioui.overlaydialog.overlayDialogBackdrop
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.softglass.backdrop.GlassBackdrop
import com.nexio.pixiv.R
import com.nexio.pixiv.data.ContentFilter
import com.nexio.pixiv.data.DownloadQueue
import com.nexio.pixiv.data.I18n
import com.nexio.pixiv.data.I18n.t
import com.nexio.pixiv.data.Illust
import com.nexio.pixiv.data.PixivRepository
import com.nexio.pixiv.data.SeriesRef
import com.nexio.pixiv.ui.morph.hiddenWhileMorphSource
import com.nexio.pixiv.ui.morph.morphSourceBounds
import com.nexio.pixiv.ui.morph.rememberMorphSourceBounds

/** 上下话必须先取到完整标签和分级，再决定能否打开。离开详情时取消跳转。 */
@Composable
internal fun DetailSeriesCard(
    detail: Illust,
    series: SeriesRef,
    repository: PixivRepository,
    onOpenSeries: (SeriesRef) -> Unit,
    onOpenDetail: (Illust) -> Unit,
) {
    var requested by remember(detail.id) { mutableLongStateOf(0L) }
    var error by remember(detail.id) { mutableStateOf<String?>(null) }
    // 上一话 / 下一话没有独立卡片：用整张系列卡片的矩形当形变起点
    val morphBounds = rememberMorphSourceBounds()
    val visible = LocalPageVisible.current && !LocalContentFrozen.current
    LaunchedEffect(requested, visible) {
        val id = requested
        if (id <= 0L) return@LaunchedEffect
        if (!visible) {
            requested = 0L
            return@LaunchedEffect
        }
        error = null
        val work = repository.illustDetail(id)
        requested = 0L
        when {
            work == null || work.id != id -> error = t(R.string.couldnt_load_try_again)
            !ContentFilter.visible(work) -> error = t(R.string.this_chapter_filtered_or_muted)
            else -> {
                morphBounds.register(work.id)
                onOpenDetail(work)
            }
        }
    }
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .hiddenWhileMorphSource(detail.seriesPrevId, detail.seriesNextId)
            .morphSourceBounds(morphBounds),
        insideMargin = PaddingValues(16.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            NexioText(
                text = detail.seriesLabel ?: series.title,
                style = NexioTheme.textStyles.body2,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            FlatTextButton(
                text = t(R.string.chapters_tracking),
                modifier = Modifier.fillMaxWidth(),
                onClick = { onOpenSeries(series) },
                enabled = requested == 0L,
                colors = ButtonDefaults.textButtonColorsPrimary(),
            )
            if (detail.seriesPrevId > 0L || detail.seriesNextId > 0L) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    FlatTextButton(
                        text = t(R.string.previous_chapter),
                        enabled = detail.seriesPrevId > 0L && requested == 0L,
                        onClick = { requested = detail.seriesPrevId },
                        modifier = Modifier.weight(1f),
                    )
                    FlatTextButton(
                        text = t(R.string.next_chapter),
                        enabled = detail.seriesNextId > 0L && requested == 0L,
                        onClick = { requested = detail.seriesNextId },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            val status = if (requested > 0L) t(R.string.loading) else error
            if (status != null) {
                NexioText(
                    text = status,
                    style = NexioTheme.textStyles.footnote1,
                    color = NexioTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/** 只在 DetailPageBackdrop.overlay 中使用。对话框由详情页自己的全屏宿主呈现。 */
@Composable
internal fun DetailDownloadButton(
    detail: Illust,
    page: () -> Int,
    backdrop: GlassBackdrop,
    onNotice: (String) -> Unit,
    onOpenDownloads: () -> Unit,
) {
    var show by remember(detail.id) { mutableStateOf(false) }
    var everShown by remember(detail.id) { mutableStateOf(false) }
    if (show) everShown = true
    val count = detail.pageCount.coerceAtLeast(1)
    val canSave = detail.thumbUrl.isNotBlank()
    fun enqueue(indices: List<Int>) {
        show = false
        val added = DownloadQueue.enqueue(detail, indices)
        val message = when {
            DownloadQueue.errorMessage.value != null -> t(R.string.download_history_retry)
            added == 0 -> t(R.string.pages_already_queued)
            DownloadQueue.state.value.paused -> I18n.quantity(R.plurals.queue_pages, added) + " · " + t(R.string.paused)
            else -> I18n.quantity(R.plurals.queue_pages, added)
        }
        onNotice(message)
    }
    IconButton(
        onClick = { show = true },
        backdrop = backdrop,
        icon = NexioIcons.Download,
        contentDescription = t(R.string.download),
    )
    if (everShown) {
        OverlayDialog(
            show = show,
            title = t(R.string.download),
            summary = when {
                !canSave -> t(R.string.no_original_image_url_available)
                detail.isUgoira -> t(R.string.ugoira_can_be_saved_as)
                else -> detail.title.takeIf { it.isNotBlank() }?.take(64)
            },
            liquidGlassBackdrop = overlayDialogBackdrop(backdrop),
            renderInRootScaffold = false,
            onDismissRequest = { show = false },
        ) {
            // 当前页只在下载弹窗内部读取，翻页不会让底部下载按钮一起重组。
            DownloadDialogContent(
                detail = detail,
                count = count,
                canSave = canSave,
                currentPage = page,
                onEnqueue = ::enqueue,
                onDismiss = { show = false },
                onOpenDownloads = onOpenDownloads,
                onGifEnqueue = { added ->
                    val message = when {
                        DownloadQueue.errorMessage.value != null -> t(R.string.download_history_retry)
                        added == 0 -> t(R.string.this_ugoira_already_downloads)
                        DownloadQueue.state.value.paused -> t(R.string.queue_gif) + " · " + t(R.string.paused)
                        else -> t(R.string.queue_gif)
                    }
                    onNotice(message)
                },
            )
        }
    }
}

@Composable
private fun DownloadDialogContent(
    detail: Illust,
    count: Int,
    canSave: Boolean,
    currentPage: () -> Int,
    onEnqueue: (List<Int>) -> Unit,
    onDismiss: () -> Unit,
    onOpenDownloads: () -> Unit,
    onGifEnqueue: (Int) -> Unit,
) {
    val current = currentPage().coerceIn(0, count - 1)
    Column(
        modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(top = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (detail.isUgoira) {
            FlatTextButton(
                text = t(R.string.save_animated_gif),
                onClick = {
                    onDismiss()
                    onGifEnqueue(DownloadQueue.enqueueUgoiraGif(detail))
                },
                enabled = true,
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.textButtonColorsPrimary(),
            )
        }
        FlatTextButton(
            text = when {
                detail.isUgoira -> t(R.string.save_cover)
                count == 1 -> t(R.string.save_original)
                else -> "${t(R.string.save_current_page)} · ${current + 1} / $count"
            },
            onClick = { onEnqueue(listOf(current)) },
            enabled = canSave,
            modifier = Modifier.fillMaxWidth(),
            colors = if (detail.isUgoira) ButtonDefaults.textButtonColors() else ButtonDefaults.textButtonColorsPrimary(),
        )
        if (count > 1) {
            FlatTextButton(
                text = I18n.quantity(R.plurals.save_all_pages, count),
                onClick = { onEnqueue((0 until count).toList()) },
                enabled = canSave,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            FlatTextButton(
                text = t(R.string.cancel),
                onClick = onDismiss,
                modifier = Modifier.weight(1f),
            )
            FlatTextButton(
                text = t(R.string.download_queue),
                onClick = {
                    onDismiss()
                    onOpenDownloads()
                },
                modifier = Modifier.weight(1f),
            )
        }
    }
}
