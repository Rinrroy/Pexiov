package com.nexio.pixiv.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.softglass.backdrop.GlassBackdrop
import com.haooz.softglass.backdrop.backdrops.layerBackdrop
import com.haooz.softglass.backdrop.backdrops.rememberLayerBackdrop
import com.nexio.pixiv.ui.glass.AppMaterialSettings
import kotlinx.coroutines.delay

/**
 * 二级页采样层（单份内容版）。
 *
 * - 白底层 `whiteBackdrop`：主题底色 + 动态流光，给页内卡片玻璃 / 圆钮 / 按钮采样——不会采到内容自身；
 * - 内容层 `contentBackdrop`：[content] 真实绘制并录进去，给顶栏渐进模糊采样；卡片玻璃采的是白底层，
 *   所以内容层里可以有玻璃卡片而不会递归采样；
 * - [overlay] 顶栏 / 圆钮等玻璃控件，画在内容层之上。
 */
@Composable
fun DetailPageBackdrop(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.(whiteBackdrop: GlassBackdrop, contentBackdrop: GlassBackdrop) -> Unit,
    overlay: @Composable BoxScope.(contentBackdrop: GlassBackdrop, whiteBackdrop: GlassBackdrop) -> Unit,
) {
    val whiteBackdrop = rememberLayerBackdrop()
    val contentBackdrop = rememberLayerBackdrop()
    val noneTier = AppMaterialSettings.isNoneTier()
    val isDark = NexioTheme.isDark
    // 流光在动，采样层跟着重录；节流到 ~12fps
    var bgRecordKey by remember { mutableIntStateOf(0) }
    LaunchedEffect(noneTier) {
        if (noneTier) return@LaunchedEffect
        while (true) {
            delay(80)
            bgRecordKey++
        }
    }
    Box(modifier = modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .layerBackdrop(whiteBackdrop, recordKey = bgRecordKey)
                .background(NexioTheme.colorScheme.background),
        ) {
            if (!noneTier) {
                com.haooz.nexioui.background.BgEffectBackground(
                    dynamicBackground = true,
                    isFullSize = true,
                    isDark = isDark,
                    modifier = Modifier.fillMaxSize(),
                ) {}
            }
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .layerBackdrop(contentBackdrop),
        ) {
            CompositionLocalProvider(
                LocalCardGlassBackdrop provides whiteBackdrop,
            ) {
                content(whiteBackdrop, contentBackdrop)
            }
        }
        overlay(contentBackdrop, whiteBackdrop)
    }
}
