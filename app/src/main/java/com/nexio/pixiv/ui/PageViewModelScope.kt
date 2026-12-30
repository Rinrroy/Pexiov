package com.nexio.pixiv.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner

/** 单个二级页的 ViewModel 仓库：页面出栈时整仓清掉，不把页面状态留在 Activity 里。 */
private class PageViewModelStoreOwner : ViewModelStoreOwner {
    override val viewModelStore = ViewModelStore()

    fun clear() = viewModelStore.clear()
}

/**
 * 宿主托管的按页面键索引的 [ViewModelStore] 注册表（对齐 Jetpack Navigation 3 的
 * `ViewModelStoreNavEntryDecorator`）。
 *
 * 将 ViewModel 生命周期与「页面是否处于当前 Composition 树」解耦：
 * - 页面被更深层页面盖住并从 Composition 卸载以释放节点 / GPU 图层时，其 ViewModel 保留在此表中，
 *   返回时立刻复用已拉取的业务数据，无须重发网络请求；
 * - 页面真正出栈或宿主清空时调用 [remove] / [clearAll] 立即销毁并释放；
 * - 深层嵌套超过 [maxRetained] 时通过 [trimBuried] 按 LRU 清理最老的不可见埋层仓库，
 *   保证极深嵌套（如 50+ 层）下的 Java 堆占用依然严格有界。
 */
@Stable
internal class RetainedViewModelStores(
    private val maxRetained: Int = DefaultMaxRetainedStores,
) {
    private val stores = LinkedHashMap<String, PageViewModelStoreOwner>(16, 0.75f, true)

    val size: Int get() = stores.size

    fun contains(key: String): Boolean = key in stores

    fun ownerFor(key: String): ViewModelStoreOwner =
        stores.getOrPut(key) { PageViewModelStoreOwner() }

    fun remove(key: String) {
        stores.remove(key)?.clear()
    }

    /** 仅保留仍在 [validKeys] 中的仓库，清除已永久出栈的孤立仓库。 */
    fun retainOnly(validKeys: Set<String>) {
        val iterator = stores.entries.iterator()
        while (iterator.hasNext()) {
            val entry = iterator.next()
            if (entry.key !in validKeys) {
                entry.value.clear()
                iterator.remove()
            }
        }
    }

    /** 超过 [maxRetained] 时淘汰最久未访问且不在 [pinnedKeys]（当前挂载窗口）内的埋层仓库。 */
    fun trimBuried(pinnedKeys: Set<String>) {
        if (stores.size <= maxRetained) return
        val iterator = stores.entries.iterator()
        while (stores.size > maxRetained && iterator.hasNext()) {
            val entry = iterator.next()
            if (entry.key !in pinnedKeys) {
                entry.value.clear()
                iterator.remove()
            }
        }
    }

    fun clearAll() {
        val snapshot = stores.values.toList()
        stores.clear()
        snapshot.forEach { it.clear() }
    }

    companion object {
        const val DefaultMaxRetainedStores = 16
    }
}

/**
 * 提供宿主托管的 [ViewModelStoreOwner]：仅绑定，不在组合离开时销毁，由宿主在页面真正出栈时清理。
 */
@Composable
internal fun ScopedViewModelStoreProvider(
    stores: RetainedViewModelStores,
    layerKey: String,
    content: @Composable () -> Unit,
) {
    val owner = remember(stores, layerKey) { stores.ownerFor(layerKey) }
    CompositionLocalProvider(LocalViewModelStoreOwner provides owner, content = content)
}

/**
 * 给二级页套一层自己的 [ViewModelStoreOwner]。
 *
 * 页面栈是常驻组合的，页面内容里的 `viewModel()` 会落到这里而不是 Activity；
 * 页面从栈里移除（退场动画播完）时连同 ViewModel 一起销毁。
 * `layerKey` 由 NexioNavStack 保证同一层稳定、重复路由自动加后缀。
 */
@Composable
internal fun PageViewModelScope(layerKey: String, content: @Composable () -> Unit) {
    val owner = remember(layerKey) { PageViewModelStoreOwner() }
    DisposableEffect(layerKey) {
        onDispose { owner.clear() }
    }
    CompositionLocalProvider(LocalViewModelStoreOwner provides owner, content = content)
}
