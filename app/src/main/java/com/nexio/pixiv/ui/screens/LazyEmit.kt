package com.nexio.pixiv.ui.screens

import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridScope
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.runtime.Composable

/**
 * 列表 / 瀑布流共用的条目发射器：同一份条目代码既能进 LazyColumn 也能进 LazyStaggeredGrid。
 * 跨列条目在瀑布流里用 fullSpan（LazyColumn 只有一列，忽略这个标记）。
 */
internal class LazyEmit(
    private val list: LazyListScope? = null,
    private val grid: LazyStaggeredGridScope? = null,
) {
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

    fun count(count: Int, key: (Int) -> Any, fullSpan: Boolean = false, itemContent: @Composable (Int) -> Unit) {
        val l = list
        if (l != null) {
            l.items(count = count, key = key, contentType = { "skeleton" }) { itemContent(it) }
        } else {
            val g = grid ?: return
            g.items(
                count = count,
                key = key,
                contentType = { "skeleton" },
                span = if (fullSpan) { _: Int -> StaggeredGridItemSpan.FullLine } else null,
            ) {
                itemContent(it)
            }
        }
    }
}
