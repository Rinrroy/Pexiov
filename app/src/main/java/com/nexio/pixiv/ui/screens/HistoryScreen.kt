package com.nexio.pixiv.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.softglass.shape.continuousClip
import com.nexio.pixiv.data.HistoryEntry
import com.nexio.pixiv.data.HistoryKind
import com.nexio.pixiv.data.HistoryStore
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** 特辑 / 珍藏册各自的浏览历史（最近在前）。 */
@Composable
fun HistoryScreen(
    kind: HistoryKind,
    onBack: () -> Unit,
    onOpen: (HistoryEntry) -> Unit,
    modifier: Modifier = Modifier,
) {
    // version 变化时重算，清空后能立刻反映
    val version = HistoryStore.version
    val entries = remember(version, kind) { HistoryStore.list(kind) }
    val formatter = remember { SimpleDateFormat("MM-dd HH:mm", Locale.getDefault()) }
    val title = when (kind) {
        HistoryKind.Pixivision -> "特辑历史"
        HistoryKind.Collection -> "珍藏册历史"
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(NexioTheme.colorScheme.surface),
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 96.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (entries.isEmpty()) {
                item {
                    NexioText(
                        text = "还没有记录",
                        style = NexioTheme.textStyles.footnote1,
                        color = NexioTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            items(entries, key = { it.id }) { entry ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .continuousClip(12.dp)
                        .background(NexioTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f))
                        .clickable { onOpen(entry) }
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
                            text = formatter.format(Date(entry.ts)),
                            style = NexioTheme.textStyles.footnote2,
                            color = NexioTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            SimplePill(text = "返回", onClick = onBack)
            NexioText(
                text = title,
                style = NexioTheme.textStyles.headline2,
                modifier = Modifier.weight(1f),
                maxLines = 1,
            )
            if (entries.isNotEmpty()) {
                SimplePill(text = "清空", onClick = { HistoryStore.clear(kind) })
            }
        }
        Box(modifier = Modifier.height(0.dp))
    }
}
