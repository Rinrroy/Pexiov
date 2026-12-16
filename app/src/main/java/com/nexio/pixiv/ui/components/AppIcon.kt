package com.nexio.pixiv.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import com.nexio.pixiv.R

/**
 * 应用图标：关于页与启动器同稿。
 * 背景是纯青底、前景是白色 P 的矢量（素材来自「小果冻的素材」，作者 Alittlejelly）；
 * 前景矢量自身已按 0.84 内缩，这里直接铺满即可，不再额外放大。
 */
@Composable
fun AppIcon(size: Dp, modifier: Modifier = Modifier) {
    androidx.compose.foundation.layout.Box(modifier = modifier.size(size)) {
        Image(
            painter = painterResource(R.drawable.ic_launcher_background),
            contentDescription = null,
            modifier = Modifier.matchParentSize(),
        )
        Image(
            painter = painterResource(R.drawable.ic_launcher_foreground),
            contentDescription = null,
            modifier = Modifier.matchParentSize(),
        )
    }
}
