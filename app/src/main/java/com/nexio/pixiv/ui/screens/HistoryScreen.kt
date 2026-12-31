package com.nexio.pixiv.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material3.Icon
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
import com.haooz.nexioui.icon.extended.Image
import com.haooz.nexioui.iconbutton.IconButton
import com.haooz.nexioui.overlaydialog.NexioPopupHost
import com.haooz.nexioui.overlaydialog.OverlayDialog
import com.haooz.nexioui.overlaydialog.overlayDialogBackdrop
import com.haooz.nexioui.scaffold.Scaffold
import com.haooz.nexioui.smalltitle.SmallTitle
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.nexioui.topappbar.collapsibleTopInset
import com.haooz.softglass.shape.continuousClip
import com.nexio.pixiv.R
import com.nexio.pixiv.data.HistoryEntry
import com.nexio.pixiv.data.HistoryKind
import com.nexio.pixiv.data.HistoryStore
import com.nexio.pixiv.data.I18n
import com.nexio.pixiv.data.I18n.t
import com.nexio.pixiv.data.MuteStore
import com.nexio.pixiv.ui.PexiovIcons
import com.nexio.pixiv.ui.components.AuthorAvatar
import com.nexio.pixiv.ui.components.EmptyState
import com.nexio.pixiv.ui.components.NexioSubPage
import com.nexio.pixiv.ui.components.PageCountBadge
import com.nexio.pixiv.ui.components.scrollEdge
import com.nexio.pixiv.ui.components.stateItem
import java.text.DateFormat
import java.util.Date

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
    val locale = I18n.locale
    val formatter = remember(locale) { DateFormat.getTimeInstance(DateFormat.SHORT, locale) }
    val dayFormat = remember(locale) { DateFormat.getDateInstance(DateFormat.MEDIUM, locale) }
    val days = remember(entries, locale) { entries.groupBy { dayFormat.format(Date(it.ts)) } }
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
            title = t(R.string.browsing_history),
            onBack = onBack,
            modifier = Modifier.fillMaxSize(),
            recordKey = version to MuteStore.version,
            endAction = { backdrop, backdropAlpha, shadowAlpha ->
                if (entries.isNotEmpty()) {
                    IconButton(
                        onClick = { confirmClear = true },
                        backdrop = backdrop,
                        icon = NexioIcons.Delete,
                        contentDescription = t(R.string.clear_history),
                        backdropAlpha = backdropAlpha,
                        shadowAlpha = shadowAlpha,
                    )
                }
            },
        ) { scrollBehavior, backdrop, _ ->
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
                    top = subPageTopPadding(hasSmallTitle = entries.isNotEmpty()),
                    bottom = SubPageBottomPadding,
                ),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (entries.isEmpty()) {
                    stateItem(listState) { EmptyState(t(R.string.local_ui_0129)) }
                }
                days.forEach { (date, records) ->
                    item(key = "date-$date") { SmallTitle(text = date) }
                    items(records, key = { "${it.kind.key}-${it.id}" }) { entry ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .continuousClip(20.dp)
                                .background(NexioTheme.colorScheme.surfaceContainer)
                                .clickable { onOpen(entry) }
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            if (entry.kind == HistoryKind.User) {
                                AuthorAvatar(entry.title, entry.cover, 56.dp)
                            } else if (entry.cover.isBlank()) {
                                Icon(
                                    if (entry.kind == HistoryKind.Novel) PexiovIcons.Series else NexioIcons.Image,
                                    contentDescription = null,
                                    tint = NexioTheme.colorScheme.primary,
                                    modifier = Modifier.size(64.dp).continuousClip(12.dp)
                                        .background(NexioTheme.colorScheme.primary.copy(alpha = 0.09f)).padding(18.dp),
                                )
                            } else {
                                Box(
                                    modifier = Modifier
                                        .size(64.dp)
                                        .continuousClip(12.dp),
                                ) {
                                    AsyncImage(
                                        model = entry.cover,
                                        contentDescription = null,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                    if (entry.kind == HistoryKind.Artwork) {
                                        PageCountBadge(
                                            entry.pageCount,
                                            Modifier.align(Alignment.BottomEnd).padding(3.dp),
                                            compact = true,
                                        )
                                    }
                                }
                            }
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                NexioText(
                                    text = entry.title.ifBlank { entry.id },
                                    style = NexioTheme.textStyles.body1,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                NexioText(
                                    text = "${t(entry.kind.label)} · ${formatter.format(Date(entry.ts))}",
                                    style = NexioTheme.textStyles.footnote1,
                                    color = NexioTheme.colorScheme.onSurface.copy(alpha = 0.62f),
                                )
                                entry.progress?.let { position ->
                                    NexioText(
                                        text = t(R.string.reading_position, position.paragraph + 1, position.count),
                                        style = NexioTheme.textStyles.footnote1,
                                        color = NexioTheme.colorScheme.primary,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            OverlayDialog(
                show = confirmClear,
                title = t(R.string.confirm_clear_history),
                summary = t(R.string.clear_history_summary),
                liquidGlassBackdrop = overlayDialogBackdrop(backdrop),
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
                        text = t(R.string.cancel),
                        onClick = { confirmClear = false },
                        modifier = Modifier.weight(1f),
                    )
                    FlatTextButton(
                        text = t(R.string.clear),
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
