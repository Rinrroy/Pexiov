package com.nexio.pixiv.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.drawscope.inset
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import com.nexio.pixiv.R

/** 与桌面一致，显示自适应图标 108dp 图层中央的 72dp，外轮廓由调用方裁切。 */
@Composable
fun AppIcon(size: Dp, modifier: Modifier = Modifier) {
    val background = painterResource(R.drawable.ic_launcher_background)
    val foreground = painterResource(R.drawable.ic_launcher_foreground)
    Canvas(modifier = modifier.size(size).clipToBounds()) {
        inset(-this.size.width / 4f, -this.size.height / 4f) {
            with(background) { draw(size = this@inset.size) }
            with(foreground) { draw(size = this@inset.size) }
        }
    }
}
