package com.nexio.pixiv.ui.glass

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.haooz.nexioui.material.NexioMaterial
import com.haooz.nexioui.material.NexioMaterialLevel
import com.haooz.softglass.GlassMaterialLevel
import com.haooz.softglass.glass.BrightTone
import com.haooz.softglass.glass.GlassFill
import com.haooz.softglass.glass.GlassTone
import com.haooz.softglass.glass.SoftGlassStyle
import com.haooz.softglass.glass.ThemeFill
import com.haooz.softglass.platform.isRenderEffectSupported
import com.haooz.softglass.platform.isSoftGlassShaderAvailable
import com.haooz.softglass.surfaceAlpha
import com.haooz.softglass.tuning
import com.nexio.pixiv.data.PrefsKeys

/**
 * 应用材质质量档（柔光 / 液态 / 清透磨砂 / 无材质），玻璃模糊、折射、边光都读它；默认柔光。
 *
 * 照搬 NexioSchedule 的 4 档机制：档位字符串持久化（best / liquid / balanced / none），
 * 能力按档降级——柔光 / 液态缺 AGSL 着色落到清透磨砂，连模糊都没有才落到无材质。
 * 清透磨砂只要 RenderEffect 模糊；无材质档玻璃件全部退实色。
 *
 * 档位是唯一事实来源：写盘走 [apply]，同步落到 NexioUI 的 [NexioMaterial.level] 与
 * SoftGlass 的 [SoftGlassTheme]（由 [com.nexio.pixiv.ui.theme.NexioPixivTheme] 下发）。
 */
object AppMaterialSettings {

    const val KEY_APP_MATERIAL = PrefsKeys.APP_MATERIAL
    /** 顶栏「渐进模糊样式」的持久化键（默认样式 true / COUI 样式 false）。 */
    const val KEY_TRUE_PROGRESSIVE_BLUR = PrefsKeys.TRUE_PROGRESSIVE_BLUR
    const val PREFS_NAME = PrefsKeys.FILE_SETTINGS

    const val BEST = "best"
    const val LIQUID = "liquid"
    const val BALANCED = "balanced"
    const val NONE = "none"

    /** 卡片表面白膜的液态档额外降幅（pp）：白膜会压平位移场。 */
    private const val LIQUID_CARD_SURFACE_ALPHA_DROP = 0.04f

    private fun materialLevel(): GlassMaterialLevel = when (level) {
        BEST -> GlassMaterialLevel.SOFT
        LIQUID -> GlassMaterialLevel.LIQUID
        NONE -> GlassMaterialLevel.NONE
        else -> GlassMaterialLevel.FROSTED
    }

    /**
     * 分段胶囊（NexioUI SegmentedControl）的玻璃权重。
     * 档位越「液态」玻璃越强，无材质档直接把玻璃层关掉、退成实色胶囊 ——
     * 这样切档时页面上所有胶囊切换件都跟着变，而不是只有底栏在变。
     */
    fun segmentedGlassAlpha(): Float = when (level) {
        LIQUID -> 1f
        BEST -> 0.9f
        BALANCED -> 0.6f
        NONE -> 0f
        else -> 1f
    }

    /** 当前档位对应的 softglass 材质档，供主题一次下发。 */
    fun glassLevel(): GlassMaterialLevel = materialLevel()

    /** 柔光 / 液态两档的玻璃渲染能力：模糊（RenderEffect）与着色（AGSL）缺一不可。 */
    fun isGlassCapable(): Boolean = isFrostedCapable() && isSoftGlassShaderAvailable()

    /** 清透磨砂档的能力门槛：只要 RenderEffect 模糊。 */
    fun isFrostedCapable(): Boolean = isRenderEffectSupported()

    /** 卡片能否挂玻璃：卡片壁纸采样面由 AGSL 绘制，无材质档不可用。 */
    fun isCardGlassAvailable(): Boolean = level != NONE && isSoftGlassShaderAvailable()

    /** 某一档在当前机器上是否可用（无材质恒可用）。 */
    fun isLevelCapable(level: String): Boolean = when (level) {
        NONE -> true
        BALANCED -> isFrostedCapable()
        BEST, LIQUID -> isGlassCapable()
        else -> false
    }

    /** 档位是否可切换：本机至少支持清透磨砂。 */
    fun isMaterialSelectable(): Boolean = lockedLevel == null && isFrostedCapable()

    /** 当前档位；组合期可读，写入走 [apply]。 */
    var level: String by mutableStateOf(BEST)
        private set

    /** 顶栏「渐进模糊样式」：true = 默认样式（AGSL 逐像素渐变），false = COUI 样式（两遍高斯）。 */
    var trueProgressiveBlur: Boolean by mutableStateOf(true)
        private set

    /** 平台锁定的档位（null = 用户可选）。 */
    var lockedLevel: String? = null
        private set

    fun lockTo(level: String) {
        lockedLevel = level
        this.level = level
        syncGlassConsumers()
    }

    fun entries(): List<Pair<String, String>> = listOf(
        BEST to "柔光玻璃",
        LIQUID to "液态玻璃",
        BALANCED to "清透磨砂",
        NONE to "无材质",
    )

    fun labelOf(level: String): String =
        entries().firstOrNull { it.first == level }?.second ?: "柔光玻璃"

    fun isBestTier(): Boolean = level == BEST

    fun isLiquidTier(): Boolean = level == LIQUID

    fun isNoneTier(): Boolean = level == NONE

    /** 玻璃材质总开关（无材质档 false）。 */
    fun glassEffectsEnabled(): Boolean = level != NONE

    /**
     * 悬浮控件的玻璃样式：直接复用 NexioUI 的唯一实现，避免两套档位规则漂移。
     * 磨砂档无折射且关方向光；柔光 / 液态两者都留，液态换位移场 + 清透口径。
     */
    fun chromeGlassStyle(
        base: SoftGlassStyle,
        isDark: Boolean,
        fill: GlassFill = ThemeFill,
        tone: GlassTone = BrightTone,
    ): SoftGlassStyle = NexioMaterial.chromeGlassStyle(
        base = base,
        isDark = isDark,
        fill = fill,
        tone = tone,
    )

    /** 玻璃件采样模糊半径（dp），档位口径由 softglass 提供。 */
    fun glassBlurDp(): Float = materialLevel().tuning().blurDp

    /** 玻璃底色 alpha，无材质档改实色。 */
    fun glassSurfaceAlpha(milledAlpha: Float, isLight: Boolean): Float =
        materialLevel().surfaceAlpha(milledAlpha, isLight)

    /** 无材质档玻璃面实色化：半透明底色换成不透明。 */
    fun solidSurfaceAlpha(baseAlpha: Float): Float = if (level == NONE) 1f else baseAlpha

    /** 卡片表面白膜：液态档再降一档以透出折射位移。 */
    fun cardSurfaceAlpha(base: Float): Float =
        if (isLiquidTier()) (base - LIQUID_CARD_SURFACE_ALPHA_DROP).coerceAtLeast(0f) else base

    /** 顶栏是否走 COUI 样式；与材质档无关，无材质档另有遮罩优先。 */
    fun progressiveBlurUseFake(): Boolean = !trueProgressiveBlur

    fun apply(level: String) {
        this.level = normalize(level)
        syncGlassConsumers()
    }

    fun applyProgressiveBlurStyle(defaultStyle: Boolean) {
        trueProgressiveBlur = defaultStyle
    }

    var motionGlass by mutableStateOf(true)
        private set

    fun setMotionGlassEnabled(enabled: Boolean) {
        motionGlass = enabled
        com.nexio.pixiv.data.AppSettings.persistBoolean(PrefsKeys.MOTION_GLASS, enabled)
    }

    private var loaded = false

    /** 启动时从偏好载入全局状态；重复调用无副作用。旧档值 / 非法值落到柔光。 */
    fun load() {
        if (loaded) return
        loaded = true
        val store = com.nexio.pixiv.data.AppSettings.prefs()
        val stored = store.getString(KEY_APP_MATERIAL, null)
        level = if (stored != null) {
            normalize(stored)
        } else {
            // 兼容旧版序号持久化：0 柔光 / 1 液态 / 2 磨砂 / 3 无材质
            val legacy = store.getInt(PrefsKeys.LEGACY_MATERIAL_LEVEL, 0).coerceIn(0, 3)
            normalize(
                when (legacy) {
                    0 -> BEST
                    1 -> LIQUID
                    2 -> BALANCED
                    else -> NONE
                },
            )
        }
        motionGlass = store.getBoolean(PrefsKeys.MOTION_GLASS, true)
        trueProgressiveBlur = store.getBoolean(KEY_TRUE_PROGRESSIVE_BLUR, true)
        syncGlassConsumers()
    }

    /** 写盘 + 生效（设置页调用）。 */
    fun persistAndApply(value: String) {
        apply(value)
        com.nexio.pixiv.data.AppSettings.persistString(KEY_APP_MATERIAL, level)
    }

    fun persistProgressiveBlurStyle(defaultStyle: Boolean) {
        applyProgressiveBlurStyle(defaultStyle)
        com.nexio.pixiv.data.AppSettings.persistBoolean(KEY_TRUE_PROGRESSIVE_BLUR, defaultStyle)
    }

    private fun syncGlassConsumers() {
        NexioMaterial.level = when (materialLevel()) {
            GlassMaterialLevel.SOFT -> NexioMaterialLevel.Soft
            GlassMaterialLevel.LIQUID -> NexioMaterialLevel.Liquid
            GlassMaterialLevel.FROSTED -> NexioMaterialLevel.Frosted
            GlassMaterialLevel.NONE -> NexioMaterialLevel.None
        }
    }

    /** 旧值 / 非法值落到柔光；之后按档降级：缺着色落磨砂，连模糊都没有落无材质。 */
    private fun normalize(level: String): String {
        lockedLevel?.let { return it }
        val resolved = when (level) {
            BEST, LIQUID, BALANCED, NONE -> level
            else -> BEST
        }
        return when {
            isLevelCapable(resolved) -> resolved
            isFrostedCapable() -> BALANCED
            else -> NONE
        }
    }
}
