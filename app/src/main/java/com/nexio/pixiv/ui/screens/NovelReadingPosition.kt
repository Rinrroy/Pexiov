package com.nexio.pixiv.ui.screens

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.haooz.nexioui.navstack.LocalContentFrozen
import com.haooz.nexioui.navstack.LocalPageVisible
import com.nexio.pixiv.data.HistoryEntry
import com.nexio.pixiv.data.HistoryStore
import com.nexio.pixiv.data.Novel
import com.nexio.pixiv.data.NovelProgress
import com.nexio.pixiv.data.SeriesApi
import com.nexio.pixiv.data.SeriesStore
import kotlinx.coroutines.flow.first

// 正文前固定为作品卡和翻译卡。临时状态（如翻译进度条）留在卡内，不占用独立行。
private const val HEADER_ITEMS = 2

internal class NovelReadingPosition(private val lines: List<String>) {
    val list = LazyListState()
    private var session: HistoryEntry? = null
    var ready by mutableStateOf(false)
        private set

    suspend fun open(novel: Novel) {
        if (ready) return
        // 正文布局完成后才登记历史，避免空白页或加载占位行覆盖旧断点。
        snapshotFlow { list.layoutInfo.totalItemsCount }.first { it >= HEADER_ITEMS + lines.size + 1 }
        val entry = session ?: HistoryStore.openNovel(novel).also { session = it }
        val progress = entry.progress
        if (progress != null) {
            val target = progress.resolve(lines) ?: return
            list.scrollToItem(HEADER_ITEMS + target)
            val row = list.layoutInfo.visibleItemsInfo.firstOrNull { it.key == target }
            if (row != null) {
                val offset = progress.offsetFor(lines[target], row.size)
                if (offset > 0) list.scrollToItem(row.index, offset)
            }
        }
        ready = true
    }

    fun save() {
        val entry = session ?: return
        if (!ready) return
        val info = list.layoutInfo
        if (info.visibleItemsInfo.isEmpty() || info.totalItemsCount < HEADER_ITEMS + lines.size + 1) return
        // 短文在横竖屏切换后可能整篇可见。布局收缩到顶部时不应误清旧断点。
        if (!list.canScrollBackward && !list.canScrollForward) return
        if (list.firstVisibleItemIndex < HEADER_ITEMS) {
            HistoryStore.saveNovel(entry, null)
            return
        }
        // 以内容区顶边为基准，忽略已滑入顶栏模糊区的段落以及结尾提示。
        val row = info.visibleItemsInfo.firstOrNull { it.key is Int && it.offset + it.size > 0 } ?: return
        val anchor = NovelProgress.capture(lines, row.key as Int, -row.offset, row.size) ?: return
        HistoryStore.saveNovel(entry, anchor)
    }

    suspend fun restart() {
        list.scrollToItem(0)
        session?.let { HistoryStore.saveNovel(it, null) }
    }
}

@Composable
internal fun rememberNovelReadingPosition(novel: Novel, lines: List<String>, cacheReady: Boolean): NovelReadingPosition {
    val position = remember(novel.id, lines) { NovelReadingPosition(lines) }
    val visible = LocalPageVisible.current && !LocalContentFrozen.current
    val owner = SeriesApi.owner
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(position, visible, cacheReady, owner) {
        if (visible && cacheReady && lines.isNotEmpty()) {
            position.open(novel)
            if (owner > 0 && owner == SeriesApi.owner) novel.seriesRef?.let { SeriesStore.markRead(it, novel.id) }
        }
    }
    if (visible && position.ready) {
        LaunchedEffect(position) {
            // 不为滚动中的每个像素重写历史。中途退后台和被其他页覆盖由下方单独兜底。
            var scrolling = false
            snapshotFlow { position.list.isScrollInProgress }.collect { moving ->
                if (scrolling && !moving) position.save()
                scrolling = moving
            }
        }
        DisposableEffect(position, lifecycle) {
            val observer = LifecycleEventObserver { _, event ->
                if (event == Lifecycle.Event.ON_PAUSE) position.save()
            }
            lifecycle.addObserver(observer)
            onDispose {
                lifecycle.removeObserver(observer)
                position.save()
            }
        }
    }
    return position
}
