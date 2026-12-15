package com.nexio.pixiv.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.softglass.shape.ContinuousRoundedRectangle
import com.haooz.softglass.shape.continuousSurface
import com.nexio.pixiv.ui.glass.AppMaterialSettings

/** 卡面圆角：与 NexioUI Card 默认圆角一致（20dp）。 */
val CardGlassCorner: Dp = 20.dp

/**
 * 卡片采样层底下是否有"有内容"的背景（壁纸 / 图片）。
 * 与 Nexio 同口径：玻璃需要有内容的底可采才显形，纯色底上退回实色 Card；默认 false（主页无壁纸）。
 * 将来接入壁纸后置 true，卡片可按 Nexio 课卡口径叠加柔光玻璃层。
 */
val LocalCardGlassHasContent = staticCompositionLocalOf { false }

/** 无壁纸时卡片垫底色的不透明度（照搬 Nexio 课卡 COURSE_CARD_BACKING_ALPHA）。 */
private const val CARD_BACKING_ALPHA = 0.92f

/**
 * 卡片垫底色：页底色 @CARD_BACKING_ALPHA。
 * 照搬 Nexio 课卡口径（courseCardSolidBacking）：纯色页上卡片要垫一层近不透明的页底色，
 * 否则会透出底下的内容。将来有壁纸时返回 null，改由柔光玻璃层采壁纸。
 */
@Composable
fun cardSolidBacking(): Color? {
    if (LocalCardGlassHasContent.current) return null
    return NexioTheme.colorScheme.surface.copy(alpha = CARD_BACKING_ALPHA)
}

/**
 * 卡片实色表面（照搬 Nexio 课卡 rememberCourseCardSurface 口径）：
 * 页底色垫底 → 表面色（surfaceContainer）复合其上，压成一层实色。
 */
@Composable
fun cardSurfaceColor(): Color {
    val backing = cardSolidBacking() ?: Color.Transparent
    return NexioTheme.colorScheme.surfaceContainer.compositeOver(backing)
}

/**
 * 分层表面 modifier（照搬 Nexio 课卡 layeringSurfaceModifier）：
 * 垫底纯色 → （将来有壁纸时此处挂柔光玻璃）→ 表面色，顺序不可对调。
 */
@Composable
fun layeringCardSurfaceModifier(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = CardGlassCorner,
): Modifier {
    val shape = ContinuousRoundedRectangle(cornerRadius)
    val backing = cardSolidBacking()
    val surface = cardSurfaceColor()
    return modifier
        .then(
            if (backing != null) {
                Modifier.background(backing, shape)
            } else {
                Modifier
            },
        )
        .continuousSurface(color = surface, cornerRadius = cornerRadius)
}

/**
 * 卡面容器（照搬 Nexio 课卡实色口径）：
 * 连续曲率圆角 + 页底色垫底 + surfaceContainer 表面色；点击走语义 + 轻触回调。
 * 内容区的按压反馈仍由内部组件自己负责。
 */
@Composable
fun GlassCardBox(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = CardGlassCorner,
    contentPadding: PaddingValues = PaddingValues(0.dp),
    onClick: (() -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    val shape = ContinuousRoundedRectangle(cornerRadius)
    val surfaceModifier = layeringCardSurfaceModifier(cornerRadius = cornerRadius)
    Box(
        modifier = modifier
            .then(surfaceModifier)
            .then(
                if (onClick != null) {
                    Modifier
                        .semantics {
                            role = Role.Button
                            onClick {
                                onClick()
                                true
                            }
                        }
                } else {
                    Modifier
                },
            )
            .padding(contentPadding),
    ) {
        content()
    }
}
