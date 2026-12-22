package com.nexio.pixiv.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableIntState

/**
 * 把这些状态的「读数」收进一个只有一行的小 composable 里，变化时自增 [epoch]。
 *
 * 直接写 `LaunchedEffect(listState.isScrollInProgress) { epoch++ }` 时，状态是在调用方
 * （整页 / 整个 App 根布局）的组合作用域里读的——滚动开始、结束各会让整页重组一次，
 * 材质打开后这一下最明显（正好撞上模糊重录）。放进这里读，就只重组这个空壳。
 */
@Composable
internal fun ResampleOnChange(
    epoch: MutableIntState,
    vararg keys: () -> Any?,
) {
    val snapshot = keys.map { it() }
    LaunchedEffect(snapshot) { epoch.intValue++ }
}
