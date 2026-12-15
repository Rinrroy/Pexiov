package com.nexio.pixiv.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.softglass.backdrop.GlassBackdrop
import com.haooz.softglass.backdrop.backdrops.layerBackdrop
import com.haooz.softglass.backdrop.backdrops.rememberLayerBackdrop

/**
 * 二级页采样层（卡片玻璃版）。
 *
 * - [content] 只负责「录制」：画进 contentBackdrop，给顶栏 / 圆钮 / 卡片采样，不接手势；
 * - [interactive] 画在录制层之外、屏幕上的真实可交互那一份，卡片玻璃（drawBackdrop）
 *   采 contentBackdrop 而不会采到自己；
 * - [overlay] 顶栏 / 圆钮等玻璃控件（同样画在录制层之外）。
 *
 * 两者内容一致；content 一份固定置 [LocalCardGlassEnabled] = false（录制副本不叠玻璃，避免嵌套采样）。
 */
@Composable
fun DetailPageBackdrop(
    modifier: Modifier = Modifier,
    content: @Composable (whiteBackdrop: GlassBackdrop, contentBackdrop: GlassBackdrop) -> Unit,
    interactive: @Composable (whiteBackdrop: GlassBackdrop, contentBackdrop: GlassBackdrop) -> Unit,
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
            androidx.compose.runtime.CompositionLocalProvider(
                LocalCardGlassEnabled provides false,
            ) {
                content(whiteBackdrop, contentBackdrop)
            }
        }
        Box(modifier = Modifier.fillMaxSize()) {
            androidx.compose.runtime.CompositionLocalProvider(
                LocalCardGlassBackdrop provides contentBackdrop,
                LocalCardGlassEnabled provides true,
            ) {
                interactive(whiteBackdrop, contentBackdrop)
            }
        }
        overlay(contentBackdrop, whiteBackdrop)
    }
}
