package com.nexio.pixiv.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.haooz.nexioui.button.ButtonDefaults
import com.haooz.nexioui.button.FlatTextButton
import com.haooz.nexioui.icon.NexioIcons
import com.haooz.nexioui.icon.extended.Delete
import com.haooz.nexioui.iconbutton.IconButton
import com.haooz.nexioui.overlaydialog.LocalOverlayDialogBackdrop
import com.haooz.nexioui.overlaydialog.NexioPopupHost
import com.haooz.nexioui.overlaydialog.OverlayDialog
import com.haooz.nexioui.overlaydialog.overlayDialogBackdrop
import com.haooz.nexioui.scaffold.Scaffold
import com.haooz.nexioui.scrolledge.scrollEdge
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.nexioui.topappbar.collapsibleTopInset
import com.haooz.nexioui.topappbar.topBarContentTopPadding
import com.haooz.softglass.shape.continuousClip
import com.nexio.pixiv.data.HistoryEntry
import com.nexio.pixiv.data.HistoryKind
import com.nexio.pixiv.data.HistoryStore
import com.nexio.pixiv.data.I18n.t
import com.nexio.pixiv.data.MuteStore
import com.nexio.pixiv.ui.components.NexioSubPage
import com.nexio.pixiv.ui.morph.hiddenWhileMorphSource
import com.nexio.pixiv.ui.morph.morphSourceBounds
import com.nexio.pixiv.ui.morph.rememberMorphSourceBounds
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** 全局浏览历史：作品、画师与小说按时间倒序混排。 */
@Composable
fun HistoryScreen(
    onBack: () -> Unit,
    onOpen: (HistoryEntry) -> Unit,
    modifier: Modifier = Modifier,
) {
    val version = HistoryStore.version
    val entries = remember(version, MuteStore.version) {
        HistoryStore.all().filterNot { entry ->
            val id = entry.id.toLongOrNull() ?: return@filterNot false
            when (entry.kind) {
                HistoryKind.User -> MuteStore.hiddenUser(id)
                HistoryKind.Novel, HistoryKind.Artwork -> MuteStore.hidden(id, entry.authorId, entry.tags, entry.kind == HistoryKind.Novel)
                else -> false
            }
        }
    }
    val formatter = remember { SimpleDateFormat("MM-dd HH:mm", Locale.getDefault()) }
    val listState = remember { LazyListState() }
    var confirmClear by remember { mutableStateOf(false) }

    // 弹窗挂到本页自己的 popupHost：直接在采样层里画玻璃弹窗会采到自己，RenderThread 递归崩溃。
    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = Color.Transparent,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        popupHost = { NexioPopupHost() },
    ) {
        NexioSubPage(
            title = com.nexio.pixiv.data.I18n.t("浏览历史"),
            onBack = onBack,
            modifier = Modifier.fillMaxSize(),
            recordKey = version to MuteStore.version,
            endAction = { backdrop, backdropAlpha, shadowAlpha ->
                if (entries.isNotEmpty()) {
                    IconButton(
                        onClick = { confirmClear = true },
                        backdrop = backdrop,
                        icon = NexioIcons.Delete,
                        contentDescription = "清空历史",
                        backdropAlpha = backdropAlpha,
                        shadowAlpha = shadowAlpha,
                    )
                }
            },
        ) { scrollBehavior, _ ->
            val popupBackdrop = LocalOverlayDialogBackdrop.current
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .scrollEdge(listState, scrollBehavior)
                    .collapsibleTopInset(scrollBehavior)
                    .nestedScroll(scrollBehavior.nestedScrollConnection),
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = topBarContentTopPadding(scrollBehavior),
                    bottom = 32.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (entries.isEmpty()) {
                    item {
                        NexioText(
                            text = com.nexio.pixiv.data.I18n.t("还没有记录喵"),
                            style = NexioTheme.textStyles.footnote1,
                            color = NexioTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                items(entries, key = { "${it.kind.key}-${it.id}" }) { entry ->
                    // 一镜到底从左侧缩略图起形（整行卡片只当点击区）：矩形和隐藏都挂在图上。
                    val morphBounds = rememberMorphSourceBounds(8f)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .continuousClip(12.dp)
                            .background(NexioTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f))
                            .clickable {
                                // 作品记录进入图片详情：登记缩略图矩形；画师 / 小说记录不参与形变
                                if (entry.kind == HistoryKind.Artwork) {
                                    entry.id.toLongOrNull()?.let { morphBounds.register(it) }
                                }
                                onOpen(entry)
                            }
                            .padding(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        AsyncImage(
                            model = entry.cover,
                            contentDescription = entry.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(64.dp)
                                .hiddenWhileMorphSource(
                                    if (entry.kind == HistoryKind.Artwork) entry.id.toLongOrNull() ?: 0L else 0L,
                                )
                                .morphSourceBounds(morphBounds)
                                .continuousClip(8.dp),
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            NexioText(
                                text = entry.title.ifBlank { entry.id },
                                style = NexioTheme.textStyles.footnote1,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            NexioText(
                                text = "${t(entry.kind.label)} · ${formatter.format(Date(entry.ts))}",
                                style = NexioTheme.textStyles.footnote2,
                                color = NexioTheme.colorScheme.onSurfaceVariant,
                            )
                            entry.progress?.let { position ->
                                NexioText(
                                    text = "${t("接着读喵")} · ${position.paragraph + 1} / ${position.count} ${t("段")}",
                                    style = NexioTheme.textStyles.footnote2,
                                    color = NexioTheme.colorScheme.primary,
                                )
                            }
                        }
                    }
                }
            }

            if (popupBackdrop != null) {
                OverlayDialog(
                    show = confirmClear,
                    title = com.nexio.pixiv.data.I18n.t("清空浏览历史？"),
                    summary = t("作品、画师和小说的浏览记录及小说阅读进度都会被清空，无法恢复"),
                    liquidGlassBackdrop = overlayDialogBackdrop(popupBackdrop),
                    renderInRootScaffold = false,
                    onDismissRequest = { confirmClear = false },
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        FlatTextButton(
                            text = com.nexio.pixiv.data.I18n.t("取消"),
                            onClick = { confirmClear = false },
                            modifier = Modifier.weight(1f),
                        )
                        FlatTextButton(
                            text = com.nexio.pixiv.data.I18n.t("清空"),
                            onClick = {
                                confirmClear = false
                                HistoryStore.clear()
                            },
                            colors = ButtonDefaults.textButtonColorsPrimary(),
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }
    }
}
