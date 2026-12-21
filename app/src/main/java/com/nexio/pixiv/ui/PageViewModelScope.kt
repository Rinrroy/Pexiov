package com.nexio.pixiv.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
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
