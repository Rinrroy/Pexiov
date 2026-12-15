package com.nexio.pixiv.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.softglass.backdrop.GlassBackdrop
import com.haooz.softglass.backdrop.backdrops.layerBackdrop
import com.haooz.softglass.backdrop.backdrops.rememberLayerBackdrop
import com.nexio.pixiv.ui.glass.AppMaterialSettings

/**
 * 二级页采样层（与 Nexio `DocumentPageScaffold` 同构）。
 *
 * 页面底色就是主题 surface，没有壁纸也没有动效背景；采样层**只包页面内容**一份：
 * - 顶栏 / 圆钮 / 下拉 / 弹窗等玻璃控件一律画在采样层之外，采这层内容，才不会采到自己；
 * - 页内卡片走 NexioUI 实色 Card（与 Nexio 无壁纸时一致），不再自绘透明玻璃；
 * - 无材质档不挂采样层。
 *
 * @param content 页面内容；收到的是 [GlassBackdrop]，供页内浮层 / 下拉采样。
 * @param overlay 顶栏等浮层，画在内容之上，采同一层内容。
 */
@Composable
fun DetailPageBackdrop(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.(backdrop: GlassBackdrop) -> Unit,
    overlay: @Composable BoxScope.(backdrop: GlassBackdrop) -> Unit,
) {
    val contentBackdrop = rememberLayerBackdrop()
    val noneTier = AppMaterialSettings.isNoneTier()
    Box(modifier = modifier.fillMaxSize().background(NexioTheme.colorScheme.surface)) {
        Box(
            modifier = if (noneTier) {
                Modifier.fillMaxSize()
            } else {
                Modifier.fillMaxSize().layerBackdrop(contentBackdrop)
            },
        ) {
            content(contentBackdrop)
        }
        overlay(contentBackdrop)
    }
}
