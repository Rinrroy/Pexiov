package com.nexio.pixiv.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.haooz.nexioui.icon.NexioIcons
import com.haooz.nexioui.icon.extended.Download
import com.haooz.nexioui.icon.extended.FavoritesFill
import com.haooz.nexioui.icon.extended.Lock
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.softglass.GlassPreset
import com.haooz.softglass.backdrop.GlassBackdrop
import com.haooz.softglass.backdrop.GlassEffectScope
import com.haooz.softglass.backdrop.drawBackdrop
import com.haooz.softglass.backdrop.effects.blur
import com.haooz.softglass.backdrop.effects.runtimeShaderEffect
import com.haooz.softglass.glass.BarFill
import com.haooz.softglass.glass.BrightLargeTone
import com.haooz.softglass.glass.SOFT_GLASS_LIVE_SHADER
import com.haooz.softglass.glass.applySoftGlassLive
import com.haooz.softglass.shape.ContinuousCapsule
import com.nexio.pixiv.data.I18n
import com.nexio.pixiv.ui.glass.AppMaterialSettings

/** 选择态功能底栏沿用原底栏的 84% 胶囊宽度。 */
private const val ActionPillWidthFraction = 0.84f
private const val ACTION_BAR_GLASS_KEY = "PexiovBulkActionBarGlass"

/**
 * 多选功能底栏：与主页底栏同款玻璃胶囊 / 高度 / 图标文字排布，但没有页签滑块与切页，
 * 只放当前启用的批量动作（收藏 / 私密收藏 / 下载）。执行中禁用并配合顶栏进度显示。
 */
@Composable
fun BulkActionBar(
    controller: BulkSelectionController,
    backdrop: GlassBackdrop,
    modifier: Modifier = Modifier,
    height: Dp = BottomBarHeight,
) {
    val isLightTheme = !NexioTheme.isDark
    val containerColor = if (isLightTheme) {
        Color(0xFFFAFAFA).copy(alpha = AppMaterialSettings.solidSurfaceAlpha(0.5f))
    } else {
        Color(0xFF242424).copy(alpha = AppMaterialSettings.solidSurfaceAlpha(0.6f))
    }
    val iconTint = NexioTheme.colorScheme.onSurfaceContainer.copy(alpha = 0.8f)
    val glassBlur = AppMaterialSettings.glassBlurDp()
    val glassEffectsOn = AppMaterialSettings.glassEffectsEnabled()
    val barGlassStyle = AppMaterialSettings.chromeGlassStyle(
        base = GlassPreset.Default.style,
        isDark = !isLightTheme,
        fill = BarFill,
        tone = BrightLargeTone,
    )
    val shape: () -> Shape = remember { { ContinuousCapsule() } }
    val surface: DrawScope.() -> Unit = remember(containerColor) { { drawRect(containerColor) } }
    val barEffects: GlassEffectScope.() -> Unit = remember(glassBlur, glassEffectsOn, barGlassStyle) {
        {
            if (glassEffectsOn) {
                blur(glassBlur.dp.toPx())
                runtimeShaderEffect(
                    key = "${ACTION_BAR_GLASS_KEY}_${size.width.toInt()}x${size.height.toInt()}",
                    shaderString = SOFT_GLASS_LIVE_SHADER,
                    uniformShaderName = "content",
                ) {
                    applySoftGlassLive(
                        style = barGlassStyle,
                        panelWidth = size.width,
                        panelHeight = size.height,
                        padding = padding,
                    )
                }
            }
        }
    }

    BoxWithConstraints(modifier = modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        val pillWidth = maxWidth * ActionPillWidthFraction
        val actions = enabledBulkActions()
        Box(
            modifier = Modifier
                .width(pillWidth)
                .height(height)
                .drawBackdrop(
                    backdrop = backdrop,
                    shape = shape,
                    effects = barEffects,
                    onDrawSurface = if (glassEffectsOn) null else surface,
                )
                .padding(4.dp),
            contentAlignment = Alignment.Center,
        ) {
            if (actions.isEmpty()) {
                NexioText(
                    text = I18n.t("先在设置里勾选要用的长按操作喵"),
                    fontSize = 12.sp,
                    color = iconTint,
                    maxLines = 1,
                )
            } else {
                Row(
                    modifier = Modifier.fillMaxSize(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    actions.forEach { action ->
                        BulkActionItem(
                            action = action,
                            enabled = !controller.running,
                            tint = iconTint,
                            modifier = Modifier.weight(1f),
                            onClick = { controller.run(action) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun BulkActionItem(
    action: BulkAction,
    enabled: Boolean,
    tint: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Column(
        modifier = modifier
            .fillMaxHeight()
            .clip(ContinuousCapsule())
            .clickable(
                interactionSource = null,
                indication = null,
                enabled = enabled,
                role = Role.Button,
                onClick = onClick,
            )
            .graphicsLayer { alpha = if (enabled) 1f else 0.45f },
        verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            imageVector = action.icon(),
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(24.dp),
        )
        NexioText(
            text = I18n.t(action.label),
            fontSize = 11.sp,
            color = tint,
            maxLines = 1,
            fontWeight = FontWeight.Medium,
        )
    }
}

private fun BulkAction.icon(): ImageVector = when (this) {
    BulkAction.FAVORITE -> NexioIcons.FavoritesFill
    BulkAction.PRIVATE -> NexioIcons.Lock
    BulkAction.DOWNLOAD -> NexioIcons.Download
}
