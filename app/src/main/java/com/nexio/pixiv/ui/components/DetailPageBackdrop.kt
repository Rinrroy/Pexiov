package com.nexio.pixiv.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.haooz.softglass.backdrop.GlassBackdrop
import com.haooz.softglass.backdrop.backdrops.layerBackdrop
import com.haooz.softglass.backdrop.backdrops.rememberLayerBackdrop
import com.haooz.nexioui.theme.NexioTheme

/**
 * 二级页采样层。
 * [content] 是被录制的内容（滚动区），[overlay] 是玻璃控件（顶栏/圆钮），
 * 必须画在录制层之外——玻璃采自己会无限递归导致 RenderThread 栈溢出。
 */
@Composable
fun DetailPageBackdrop(
    modifier: Modifier = Modifier,
    content: @Composable (whiteBackdrop: GlassBackdrop) -> Unit,
    overlay: @Composable BoxScope.(contentBackdrop: GlassBackdrop, whiteBackdrop: GlassBackdrop) -> Unit,
) {
    val whiteBackdrop = rememberLayerBackdrop()
    val contentBackdrop = rememberLayerBackdrop()
    Box(modifier = modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .layerBackdrop(whiteBackdrop)
                .background(NexioTheme.colorScheme.background),
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .layerBackdrop(contentBackdrop),
        ) {
            content(whiteBackdrop)
        }
        overlay(contentBackdrop, whiteBackdrop)
    }
}
