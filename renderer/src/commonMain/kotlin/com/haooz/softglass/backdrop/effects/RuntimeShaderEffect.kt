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
    // Smooth 适配。渐进模糊的两遍自己换算 pxScale，其他自定义着色器走原路径。
    // 标准实时玻璃程序（柔光 / 液态 / 清透磨砂共用 SOFT_GLASS_LIVE_SHADER）都支持
    // downsampleScale：分段胶囊、搜索框、弹层、弹窗、书签圆钮这些液态 / 磨砂档的控件
    // 滑动时也一起降采样，不再只有最初那几颗钮在降。
    // 底栏（NexioUI BottomBar 的选中胶囊、液态底栏的整条玻璃与滑块透镜）除外：
    // 底栏一直挂在屏幕上、面积小，降采样收益有限，而它带自绘的透镜 / 连续胶囊，
    // 降采样后容易整块玻璃画不出来（滑动后底栏变灰、材质消失），保持全分辨率。
    val bottomBarGlass = key == "NexioSoftGlassLiveBottomBarPill" ||
        key.startsWith("PexiovLiquidBottomBarGlass_") ||
        key.startsWith("PexiovLiquidBottomBarSliderLens")
    // 全尺寸也用同一份程序，转场只切换像素比例，避免第一次点开时再编译一个变体。
    val scaleGlass = variant == LiveShaderVariant.SELF_LIGHT && !bottomBarGlass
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
