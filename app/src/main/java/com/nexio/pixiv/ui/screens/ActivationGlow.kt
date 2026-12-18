package com.nexio.pixiv.ui.screens

import android.graphics.RuntimeShader
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.nativeCanvas
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.softglass.platform.isRuntimeShaderEffectSupported
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

// 用自己的光场绘制欢迎页。四个色斑绕不同轨道漂移，边缘光向中心折回，保留字标下的亮区。
// 所有三角函数和调色都按帧在 CPU 上算一次，着色器只做局部距离与混色。
private const val GlowSource = """
uniform float2 viewport;
uniform float4 orbit;
uniform float4 motion;
uniform float3 primaryLight;
uniform float3 secondLight;
uniform float3 sky;
uniform float3 bloom;
uniform float strength;

float lamp(float2 p, float2 origin, float2 axes) {
    float2 d = (p - origin) * axes;
    return 1.0 - smoothstep(0.0, 1.0, dot(d, d));
}

half4 main(float2 pixel) {
    float2 uv = pixel / viewport;
    float2 center = float2(0.5, 0.4425 + motion.y * 0.0575);
    float radial = length((uv - center) * viewport) / length(viewport);
    float ring = 1.0 - smoothstep(0.0, 0.115, abs(radial - motion.z * 0.78));
    float2 p = uv + (uv - center) * ring * 0.13;
    p.x += (p.y - 0.5) * (p.y - 0.5) * orbit.y;
    p.y += 0.2 * (p.x - 0.5) * orbit.z;
    float a = lamp(p, float2(0.18 + 0.23 * orbit.x, 0.16 + 0.14 * orbit.y), float2(1.43, 2.2));
    float b = lamp(p, float2(0.91 + 0.25 * orbit.z, 0.36 + 0.19 * orbit.w), float2(1.65, 1.94));
    float c = lamp(p, float2(0.13 - 0.21 * orbit.z, 0.66 - 0.14 * orbit.x), float2(1.42, 2.44));
    float d = lamp(p, float2(0.65 + 0.23 * orbit.y, 0.87 + 0.08 * orbit.w), float2(1.48, 3.2));
    float3 field = mix(sky, primaryLight, strength * (a + d * 0.63));
    field = mix(field, secondLight, strength * max(b, c * 0.8));
    float halo = lamp(uv, float2(0.5, 0.41), float2(2.42, 3.21));
    float edge = min(min(uv.x, 1.0 - uv.x), min(uv.y, 1.0 - uv.y));
    float veil = 0.33 * (1.0 - smoothstep(0.0, 0.17, edge)) + smoothstep(0.78, 1.05, uv.y) * 0.58;
    field = mix(field, sky, max(halo * 0.88, veil));
    field = mix(field, bloom, ring * motion.w * 0.64);
    float reveal = 1.0 - smoothstep(motion.x * 0.95 - 0.32, motion.x * 0.95, radial);
    return half4(mix(float3(0.018, 0.031, 0.059), field, reveal), 1.0);
}
"""

private val lights = listOf(Color(0xFF9488F9), Color(0xFFEC8CBC), Color(0xFFFFB25F), Color(0xFFA8DE71), Color(0xFF3188EA))
private val reflections = listOf(Color(0xFF77C8FF), Color(0xFFC9A3FF), Color(0xFFFFA899), Color(0xFFFFE596), Color(0xFF40DCD0))

private fun List<Color>.sample(phase: Float): Color {
    val position = phase * size
    val index = position.toInt()
    val t = position - index
    return lerp(this[index % size], this[(index + 1) % size], t * t * (3f - 2f * t))
}

private fun RuntimeShader.rgb(name: String, color: Color) = setFloatUniform(name, color.red, color.green, color.blue)

@Composable
internal fun ActivationGlow(motion: ActivationMotion, reduced: Boolean, modifier: Modifier) {
    val dark = NexioTheme.isDark
    val sky = if (dark) Color(0xFF0A1426) else Color(0xFFF2F7FF)
    val phase = if (reduced) {
        null
    } else {
        rememberInfiniteTransition(label = "welcome").animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(18_750, easing = LinearEasing)),
            label = "glow palette",
        )
    }
    val shader = remember(dark) {
        if (isRuntimeShaderEffectSupported()) {
            runCatching {
                RuntimeShader(GlowSource).apply {
                    rgb("sky", sky)
                    rgb("bloom", if (dark) Color(0xFF5DC6E7) else Color.White)
                    setFloatUniform("strength", if (dark) 0.44f else 0.78f)
                }
            }.getOrNull()
        } else {
            null
        }
    }
    val brush = remember(shader) { shader?.let { ShaderBrush(it) } }
    Canvas(modifier) {
        if (size.isEmpty()) return@Canvas
        val t = phase?.value ?: 0f
        val angle = t * (2 * PI).toFloat()
        val first = lights.sample(t)
        val second = reflections.sample((t + 0.96f) % 1f)
        val elapsed = motion.intro.value
        val radius = ((elapsed - 120f) / 1000f).coerceIn(0f, 1f)
        val wave = ((elapsed - 150f) / 2000f).coerceIn(0f, 1f)
        if (shader != null && brush != null && drawContext.canvas.nativeCanvas.isHardwareAccelerated) {
            shader.setFloatUniform("viewport", size.width, size.height)
            shader.setFloatUniform("orbit", sin(2 * angle), cos(3 * angle), cos(angle + 1.25f), sin(2 * angle + 0.8f))
            shader.setFloatUniform("motion", radius * (2f - radius), motion.brandEnter, wave * (2f - wave), 4f * wave * (1f - wave))
            shader.rgb("primaryLight", first)
            shader.rgb("secondLight", second)
            drawRect(brush)
        } else {
            // 软件画布和不支持 RuntimeShader 的设备仍然保留缓慢漂移的双光源。
            drawRect(sky)
            val opacity = radius * (if (dark) 0.37f else 0.66f)
            drawRect(
                Brush.radialGradient(
                    listOf(first, sky),
                    Offset(size.width * 0.2f, size.height * (0.25f + 0.2f * sin(angle))),
                    size.maxDimension * 0.7f,
                ),
                alpha = opacity,
            )
            drawRect(
                Brush.radialGradient(
                    listOf(second, second.copy(alpha = 0f)),
                    Offset(
                        size.width * 0.9f,
                        size.height * (0.55f + 0.2f * cos(angle)),
                    ),
                    size.maxDimension * 0.6f,
                ),
                alpha = opacity,
            )
        }
    }
}
