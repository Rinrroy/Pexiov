package com.nexio.pixiv.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import com.nexio.pixiv.R

/**
 * 应用图标：关于页与启动器同稿。
 * 前景原图四周留了一圈白边（给自适应图标裁切用的），在关于页里要放大一点把白边挤出可见范围，
 * 剩下的才是粉色圆角方块 + 白色 P。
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
            modifier = Modifier
                .matchParentSize()
                .graphicsLayer {
                    // 前景图里粉色方块只占 108dp 画布的约 74%，放大到铺满整块
                    scaleX = 1.36f
                    scaleY = 1.36f
                },
        )
    }
}
