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
import com.nexio.pixiv.data.ContentFilter
import com.nexio.pixiv.data.DownloadQueue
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
            work == null || work.id != id -> error = t("加载失败，请重试")
            !ContentFilter.visible(work) -> error = t("此章节已被过滤或屏蔽")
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
                text = t("系列目录与追更"),
                modifier = Modifier.fillMaxWidth(),
                onClick = { onOpenSeries(series) },
                enabled = requested == 0L,
                colors = ButtonDefaults.textButtonColorsPrimary(),
            )
            if (detail.seriesPrevId > 0L || detail.seriesNextId > 0L) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    FlatTextButton(
                        text = t("上一话"),
                        enabled = detail.seriesPrevId > 0L && requested == 0L,
                        onClick = { requested = detail.seriesPrevId },
                        modifier = Modifier.weight(1f),
                    )
                    FlatTextButton(
                        text = t("下一话"),
                        enabled = detail.seriesNextId > 0L && requested == 0L,
                        onClick = { requested = detail.seriesNextId },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            val status = if (requested > 0L) t("加载中…") else error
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
    val count = detail.pageCount.coerceAtLeast(1)
    val canSave = detail.thumbUrl.isNotBlank()
    fun enqueue(indices: List<Int>) {
        show = false
        val added = DownloadQueue.enqueue(detail, indices)
        val message = when {
            DownloadQueue.errorMessage.value != null -> t("下载记录异常，请在下载队列中重试")
            added == 0 -> t("所选页已在下载记录中")
            DownloadQueue.state.value.paused -> "${t("已加入下载队列")} · $added ${t("页")} · ${t("已暂停")}"
            else -> "${t("已加入下载队列")} · $added ${t("页")}"
        }
        onNotice(message)
    }
    IconButton(
        onClick = { show = true },
        backdrop = backdrop,
        icon = NexioIcons.Download,
        contentDescription = t("下载"),
    )
    OverlayDialog(
        show = show,
        title = t("下载"),
        summary = when {
            !canSave -> t("没有可用的原图地址")
            detail.isUgoira -> t("动图既能保存成会动的 GIF，也能只存静态封面喵")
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
                    DownloadQueue.errorMessage.value != null -> t("下载记录异常，请在下载队列中重试")
                    added == 0 -> t("这个动图已在下载记录中")
                    DownloadQueue.state.value.paused -> "${t("已加入下载队列")} · ${t("动图 GIF")} · ${t("已暂停")}"
                    else -> "${t("已加入下载队列")} · ${t("动图 GIF")}"
                }
                onNotice(message)
            },
        )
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
                text = t("保存动图 GIF"),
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
                detail.isUgoira -> t("保存封面")
                count == 1 -> t("保存原图")
                else -> "${t("保存当前页")} · ${current + 1} / $count"
            },
            onClick = { onEnqueue(listOf(current)) },
            enabled = canSave,
            modifier = Modifier.fillMaxWidth(),
            colors = if (detail.isUgoira) ButtonDefaults.textButtonColors() else ButtonDefaults.textButtonColorsPrimary(),
        )
        if (count > 1) {
            FlatTextButton(
                text = "${t("保存全部")} · $count ${t("页")}",
                onClick = { onEnqueue((0 until count).toList()) },
                enabled = canSave,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            FlatTextButton(
                text = t("取消"),
                onClick = onDismiss,
                modifier = Modifier.weight(1f),
            )
            FlatTextButton(
                text = t("下载队列"),
                onClick = {
                    onDismiss()
                    onOpenDownloads()
                },
                modifier = Modifier.weight(1f),
            )
        }
    }
}
