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
 * 前景矢量在文件里内缩的比例（见 ic_launcher_foreground.xml）。
 * 启动器只露出中间 72/108 的蒙版区，同一份矢量放到桌面上会显得更大，
 * 所以矢量按桌面口径缩得狠一点。
 */
private const val FOREGROUND_INSET = 0.68f

/** 关于页要的是内缩后的观感（视觉上 0.84 那档），把矢量再放大回去补差。 */
private const val ABOUT_SCALE = 0.84f / FOREGROUND_INSET

/**
 * 应用图标：关于页与启动器同稿。
 * 背景是纯青底、前景是白色 P 的矢量（素材来自「小果冻的素材」，作者 Alittlejelly）；
 * 关于页整块 108dp 可见，启动器只露中间一块，所以两边各取各的缩放。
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
                    scaleX = ABOUT_SCALE
                    scaleY = ABOUT_SCALE
                },
        )
    }
}
