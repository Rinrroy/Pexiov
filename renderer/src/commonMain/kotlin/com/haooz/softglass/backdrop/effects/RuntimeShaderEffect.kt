package com.haooz.softglass.backdrop.effects

import com.haooz.softglass.backdrop.GlassEffectScope
import com.haooz.softglass.backdrop.GlassEffectScopeImpl
import com.haooz.softglass.glass.SOFT_GLASS_LIVE_SELF_LIGHT_SHADER
import com.haooz.softglass.glass.SOFT_GLASS_LIVE_SHADER
import com.haooz.softglass.glass.scaledGlassShader
import com.haooz.softglass.glass.softGlassLiveMeltShader
import com.haooz.softglass.internal.LiveShaderBuildScope
import com.haooz.softglass.internal.LiveShaderVariant
import com.haooz.softglass.internal.glassChain
import com.haooz.softglass.internal.glassRuntimeShaderEffect
import com.haooz.softglass.platform.GlassRuntimeShader
import com.haooz.softglass.platform.isRuntimeShaderEffectSupported

fun GlassEffectScope.runtimeShaderEffect(
    key: String,
    shaderString: String,
    uniformShaderName: String,
    block: GlassRuntimeShader.() -> Unit,
) {
    if (!isRuntimeShaderEffectSupported()) return
    val frame = LiveShaderBuildScope.meltFrame
    // 普通态也走带自高光的程序：uSelfLight 静默时直接原样返回颜色，画面与 PLAIN 一致。
    // 这样首次按压只改 uniform，不再额外编译第二份 GPU pipeline。
    val needsMelt = frame != null && (frame.neighbors.isNotEmpty() || frame.drops.isNotEmpty())
    val variant = when {
        shaderString != SOFT_GLASS_LIVE_SHADER -> LiveShaderVariant.CUSTOM
        needsMelt -> LiveShaderVariant.MELT_4
        else -> LiveShaderVariant.SELF_LIGHT
    }
    // Smooth 适配。渐进模糊的两遍均支持 downsampleScale，其他自定义着色器走原路径。
    val chrome = key == "NexioSoftGlassLiveTextButton" || key == "NexioSoftGlassLiveBottomBarPill" ||
        key == "NexioSoftGlassLiveIconButton" || key.startsWith("PexiovLiquidBottomBarGlass_") ||
        key == "NexioSoftGlassLiveTabletNav"
    // 全尺寸也用同一份程序，转场只切换像素比例，避免第一次点开时再编译一个变体。
    val scaleGlass = variant == LiveShaderVariant.SELF_LIGHT && chrome
    if (this is GlassEffectScopeImpl) {
        val supported = scaleGlass || key.startsWith("ProgressiveBlurRadial_")
        supportsScale = supported && supportsScale != false
    }
    val source = when (variant) {
        LiveShaderVariant.SELF_LIGHT -> if (scaleGlass) scaledGlassShader else SOFT_GLASS_LIVE_SELF_LIGHT_SHADER
        LiveShaderVariant.CUSTOM -> shaderString
        else -> softGlassLiveMeltShader(variant.neighborSlots)
    }
    // 融球固定用四槽超集：1→2→3→4 个邻居只改 uMeltCount，不因邻居数换程序再编译。
    val variantSuffix = when (variant) {
        LiveShaderVariant.SELF_LIGHT -> ":light"
        LiveShaderVariant.CUSTOM -> ""
        else -> ":melt4"
    }
    val scopedKey = LiveShaderBuildScope.scopedKey(key + variantSuffix)
    // 建 shader 时记下当前外扩量，applySoftGlass 自己折算采样层尺寸，调用点不用传
    val shader = LiveShaderBuildScope.with(padding) {
        LiveShaderBuildScope.withShaderVariant(variant) {
            obtainShader(scopedKey, source).apply(block).also {
                if (scaleGlass) it.setFloatUniform("pxScale", downsampleScale)
            }
        }
    }
    renderEffect = renderEffect.glassChain(glassRuntimeShaderEffect(shader, uniformShaderName))
}
