package com.nexio.pixiv.ui.screens

import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridScope
import androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridState
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.runtime.Composable
import com.nexio.pixiv.ui.components.stateItem

/**
 * 列表 / 瀑布流共用的条目发射器：同一份条目代码既能进 LazyColumn 也能进 LazyStaggeredGrid。
 * 跨列条目在瀑布流里用 fullSpan（LazyColumn 只有一列，忽略这个标记）。
 */
internal class LazyEmit private constructor(
    private val listState: LazyListState? = null,
    private val gridState: LazyStaggeredGridState? = null,
    private val list: LazyListScope? = null,
    private val grid: LazyStaggeredGridScope? = null,
) {
    constructor(list: LazyListScope, state: LazyListState) : this(listState = state, list = list)
    constructor(grid: LazyStaggeredGridScope, state: LazyStaggeredGridState) : this(gridState = state, grid = grid)

    /** 当前列表滚动状态：卡片形变源在滚动期间直绘、不逐帧录离屏层。 */
    val scrollState: androidx.compose.foundation.gestures.ScrollableState?
        get() = listState ?: gridState

    fun stateItem(reservedScrollPx: Int = 0, content: @Composable () -> Unit) {
        if (list != null) list.stateItem(checkNotNull(listState), reservedScrollPx = reservedScrollPx, content = content)
        else checkNotNull(grid).stateItem(checkNotNull(gridState), reservedScrollPx = reservedScrollPx, content = content)
    }

    fun item(key: Any, fullSpan: Boolean = false, contentType: Any = key, content: @Composable () -> Unit) {
        val l = list
        if (l != null) {
            l.item(key = key, contentType = contentType) { content() }
        } else {
            val g = grid ?: return
            g.item(key = key, contentType = contentType, span = if (fullSpan) StaggeredGridItemSpan.FullLine else null) { content() }
        }
    }

    fun <T> items(
        items: List<T>,
        key: ((T) -> Any)? = null,
        fullSpan: Boolean = false,
        contentType: Any = "work",
        itemContent: @Composable (T) -> Unit,
    ) {
        val l = list
        if (l != null) {
            l.items(items = items, key = key, contentType = { contentType }) { itemContent(it) }
        } else {
            val g = grid ?: return
            g.items(
                items = items,
                key = key,
                contentType = { contentType },
                span = if (fullSpan) { _: T -> StaggeredGridItemSpan.FullLine } else null,
            ) { itemContent(it) }
        }
    }
}
