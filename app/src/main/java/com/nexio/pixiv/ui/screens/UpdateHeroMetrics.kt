package com.nexio.pixiv.ui.screens

import androidx.annotation.StringRes
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.haooz.nexioui.motion.MORPH_BACKGROUND_SHRINK
import com.nexio.pixiv.R
import com.nexio.pixiv.ui.data.ChangelogEntry
import com.nexio.pixiv.ui.data.changelogData
import kotlin.math.PI
import kotlin.math.sin

/** 版本卡宽高比（宽 / 高）。 */
internal const val HeroCardAspect = 1.0f

/** 版本卡在宽屏上的宽度上限。 */
internal val HeroCardMaxWidth = 440.dp

/** 版本卡圆角（dp），也是翻成日志页时的起始圆角。 */
internal const val HeroCardCornerDp = 20f

/** 翻转角：整张卡绕自身横轴旋转的角度。 */
internal const val HeroFlipDegrees = 180f

/** 翻转时的下潜深度（相对卡片高度）。 */
internal const val HeroFlipDipRatio = 0.5f

/** 展开缩放的起止比例，与翻转后半程重叠。 */
internal const val HeroGrowStart = 0.4f
internal const val HeroGrowEnd = 1f

/** 展开相位：起点前恒为 0，之后平滑增长到 1。 */
internal fun heroGrowProgress(p: Float): Float {
    val t = ((p - HeroGrowStart) / (HeroGrowEnd - HeroGrowStart)).coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}

/** 相机距离（乘以 density 转成像素），越小透视越强。 */
internal const val HeroFlipCamera = 40f

/** 正面卡的最大弯曲幅度（相对半轴）。 */
internal const val HeroChangelogFrontBend = 0.35f

/** 背面日志页的收缩基准（dp），还需按屏幕宽高比补偿。 */
internal const val HeroChangelogBackCurveDp = 110f

/** 弯曲强度：两端为 0、中段最大，与下潜共用同一条 sin(πp) 时间线。 */
internal fun heroFlipCurve(p: Float): Float = sin(PI.toFloat() * p)

/** 状态胶囊的柔光 shader 缓存键；尺寸与其它玻璃件不同，不能共用 uniform。 */
internal const val HeroPillGlassKey = "PexiovSoftGlassLiveHeroPill"

/** 底部按钮玻璃采样层的 shader 通道 key。 */
internal const val UpdateActionGlassKey = "PexiovUpdateActionButton"

/** 未填充那一段灰白的不透明度：留一丝底色，别糊成死白。 */
internal const val UpdateActionTrackAlpha = 0.94f

/** 版本卡形变源 id：从版本卡翻进日志页拍背景快照时整块排除（含其下展开的日志卡）。 */
internal const val UPDATE_CHANGELOG_SOURCE_ID = "update-changelog-entry"

/** 版本号去掉前缀与构建号：`1.6.116` / `v1.6.116` → `1.6.116`。 */
internal fun versionCore(version: String): String? {
    val core = version.trim().removePrefix("v").removePrefix("V")
        .takeWhile { it != '-' && it != '+' }
    return core.takeIf { it.isNotEmpty() && it.all { c -> c.isDigit() || c == '.' } }
}

/** 只显示与目标版本匹配的日志，避免把已安装版本的条目当作新版说明。 */
internal fun changelogFor(version: String): ChangelogEntry? {
    val core = versionCore(version) ?: return null
    return changelogData.firstOrNull { versionCore(it.version) == core }
}

internal enum class UpdateStatus(@StringRes val label: Int) {
    Unchecked(R.string.legacy_not_checked),
    Checking(R.string.checking),
    Available(R.string.update_available),
    Failed(R.string.local_ui_0074),
    Current(R.string.up_to_date),
}

internal fun updateStatus(checking: Boolean, available: Boolean, failed: Boolean, checkedToday: Boolean): UpdateStatus = when {
    checking -> UpdateStatus.Checking
    available -> UpdateStatus.Available
    failed -> UpdateStatus.Failed
    checkedToday -> UpdateStatus.Current
    else -> UpdateStatus.Unchecked
}

/** 带 `v` 前缀的版本号；非数字版本原样返回。 */
internal fun displayVersion(version: String): String {
    val raw = version.trim().substringBefore('T').trim()
    val first = raw.firstOrNull() ?: return raw
    return if (first.isDigit()) "v$raw" else raw
}

/** 版本卡大号版本数字：显示完整版本号（如 1.6.116），位数多时自动缩字号。 */
internal fun heroVersionText(version: String): String = versionCore(version) ?: displayVersion(version)

internal fun heroVersionFontSize(text: String) = when {
    text.length <= 3 -> 64.sp
    text.length == 4 -> 58.sp
    text.length == 5 -> 50.sp
    text.length == 6 -> 44.sp
    else -> 38.sp
}

internal fun backdropOpenProgress(value: Float): Float =
    ((1f - value) / (1f - MORPH_BACKGROUND_SHRINK)).coerceIn(0f, 1f)

internal fun backdropCloseProgress(value: Float): Float =
    ((value - MORPH_BACKGROUND_SHRINK) / (1f - MORPH_BACKGROUND_SHRINK)).coerceIn(0f, 1f)
