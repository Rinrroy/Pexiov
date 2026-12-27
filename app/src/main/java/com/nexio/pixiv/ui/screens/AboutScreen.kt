package com.nexio.pixiv.ui.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import com.haooz.nexioui.arrowpreference.ArrowPreference
import com.haooz.nexioui.button.FlatIconButton
import com.haooz.nexioui.card.Card
import com.haooz.nexioui.cardexpand.CardExpand
import com.haooz.nexioui.icon.NexioIcons
import com.haooz.nexioui.icon.extended.ChevronBackward
import com.haooz.nexioui.icon.extended.ChevronForward
import com.haooz.nexioui.icon.extended.Sort
import com.haooz.nexioui.iconbutton.IconButton
import com.haooz.nexioui.smalltitle.SmallTitle
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.softglass.backdrop.backdrops.layerBackdrop
import com.haooz.softglass.shape.continuousClip
import com.nexio.pixiv.R
import com.nexio.pixiv.data.I18n.t
import com.nexio.pixiv.ui.UpdateViewModel
import com.nexio.pixiv.ui.components.SettingsGroup
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** 关于页：渐变底 + 应用图标 + 名称版本 + 信息卡 + 可展开致谢。 */
@Composable
internal fun AboutScreen(
    updates: UpdateViewModel,
    onBack: () -> Unit,
    onOpenSecret: () -> Unit = {},
    onOpenUpdate: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val pageBackdrop = com.haooz.softglass.backdrop.backdrops.rememberLayerBackdrop()
    val uriHandler = LocalUriHandler.current
    var thanksOpen by remember { mutableStateOf(true) }
    val scope = rememberCoroutineScope()
    val scrollState = rememberScrollState()
    val density = LocalDensity.current
    val collapsed by remember {
        derivedStateOf { scrollState.value > with(density) { 24.dp.roundToPx() } }
    }
    val backRound by animateFloatAsState(
        targetValue = if (collapsed) 1f else 0f,
        animationSpec = tween(durationMillis = 200),
        label = "aboutBackRound",
    )

    androidx.compose.foundation.layout.Box(modifier = modifier.fillMaxSize()) {
        // 动态流光背景（NexioUI BgEffectBackground，与 NexioSchedule 同源）；录进采样层
        com.haooz.nexioui.background.BgEffectBackground(
            dynamicBackground = true,
            modifier = Modifier
                .fillMaxSize()
                .layerBackdrop(pageBackdrop),
            isDark = NexioTheme.isDark,
        ) {}

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(scrollState)
                .statusBarsPadding()
                .padding(horizontal = 16.dp),
        ) {
            Spacer(Modifier.height(72.dp))

            // 应用图标（与启动器同稿）
            com.nexio.pixiv.ui.components.AppIcon(
                size = 112.dp,
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .continuousClip(28.dp)
                    // 长按入口：按住计时，松手即取消
                    .pointerInput(Unit) {
                        detectTapGestures(
                            onPress = {
                                val job = scope.launch {
                                    delay(5_000)
                                    onOpenSecret()
                                }
                                tryAwaitRelease()
                                job.cancel()
                            },
                        )
                    },
            )

            Spacer(Modifier.height(24.dp))
            NexioText(
                text = t(R.string.app_name),
                style = NexioTheme.textStyles.title2,
                color = Color(0xFF7A3E8F),
                modifier = Modifier.align(Alignment.CenterHorizontally),
            )
            Spacer(Modifier.height(8.dp))
            NexioText(
                text = "v${com.nexio.pixiv.BuildConfig.VERSION_NAME}",
                style = NexioTheme.textStyles.body2,
                color = NexioTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.align(Alignment.CenterHorizontally),
            )

            Spacer(Modifier.height(56.dp))

            val repoBody: @Composable () -> Unit = {
                Column {
                    ArrowPreference(
                        title = t(R.string.check_updates),
                        summary = updates.summary,
                        onClick = onOpenUpdate,
                    )
                    ArrowPreference(
                        title = t(R.string.developer),
                        summary = "Rinrroy",
                        onClick = { uriHandler.openUri("https://github.com/Rinrroy") },
                    )
                    ArrowPreference(
                        title = t(R.string.source_repository),
                        onClick = { uriHandler.openUri("https://github.com/Rinrroy/Pexiov") },
                    )
                    ArrowPreference(
                        title = t(R.string.open_source_license),
                        summary = "AGPL-3.0",
                        onClick = { uriHandler.openUri("https://www.gnu.org/licenses/agpl-3.0.html") },
                    )
                    ArrowPreference(
                        title = t(R.string.data_sources),
                        summary = "pixiv.net",
                        onClick = { uriHandler.openUri("https://www.pixiv.net") },
                    )
                }
            }
            Card(modifier = Modifier.fillMaxWidth()) { repoBody() }

            Spacer(Modifier.height(12.dp))

            val thanksBody: @Composable () -> Unit = {
                Column {
                    val arrowRotation by animateFloatAsState(
                        targetValue = if (thanksOpen) -90f else 90f,
                        animationSpec = tween(durationMillis = 200),
                        label = "thanksArrow",
                    )
                    com.haooz.nexioui.basiccomponent.BasicComponent(
                        title = t(R.string.special_thanks),
                        onClick = { thanksOpen = !thanksOpen },
                        endActions = {
                            Icon(
                                imageVector = NexioIcons.ChevronForward,
                                contentDescription = if (thanksOpen) t(R.string.collapse) else t(R.string.show),
                                tint = NexioTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier
                                    .size(18.dp)
                                    .rotate(arrowRotation),
                            )
                        },
                    )
                    CardExpand(visible = thanksOpen) {
                        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
                            ThanksRow(t(R.string.icon_design), "Alittlejelly") {
                                uriHandler.openUri("https://github.com/Alittlejelly")
                            }
                            ThanksRow(t(R.string.features_data_layer_reference), "Hikari-Pixiv") {
                                uriHandler.openUri("https://github.com/silorny/Hikari-Pixiv")
                            }
                            ThanksRow(t(R.string.ui_landscape_adaptation), "Sennagi") {
                                uriHandler.openUri("https://github.com/Sennagi")
                            }
                            ThanksRow(t(R.string.onboarding_design_credit), "NexioSchedule") {
                                uriHandler.openUri("https://github.com/HaoZai000/NexioSchedule")
                            }
                            ThanksRow("NexioUI", "HaoZai000") {
                                uriHandler.openUri("https://github.com/HaoZai000/NexioUI")
                            }
                            ThanksRow("SoftGlass", "HaoZai000") {
                                uriHandler.openUri("https://github.com/HaoZai000/SoftGlass")
                            }
                            ThanksRow("Miuix", "Yukonga") {
                                uriHandler.openUri("https://github.com/compose-miuix-ui/miuix")
                            }
                            ThanksRow("OkHttp", "Square") {
                                uriHandler.openUri("https://github.com/square/okhttp")
                            }
                            ThanksRow("Coil", "Coil-kt") {
                                uriHandler.openUri("https://github.com/coil-kt/coil")
                            }
                            ThanksRow(t(R.string.technical_support), "SoxiaLiSA") {
                                uriHandler.openUri("https://github.com/SoxiaLiSA")
                            }
                            ThanksRow(t(R.string.community_contributions), "suiren0219 · tanxue0118 · SystemTemp") {
                                uriHandler.openUri("https://github.com/Rinrroy/Pexiov/graphs/contributors")
                            }
                            ThanksRow("Gson", "Google") {
                                uriHandler.openUri("https://github.com/google/gson")
                            }
                            ThanksRow("kotlinx-datetime", "JetBrains") {
                                uriHandler.openUri("https://github.com/Kotlin/kotlinx-datetime")
                            }
                            ThanksRow("AndroidX / Jetpack Compose", "Google") {
                                uriHandler.openUri("https://developer.android.com/jetpack/androidx")
                            }
                        }
                    }
                }
            }
            Card(modifier = Modifier.fillMaxWidth()) { thanksBody() }

            Spacer(Modifier.height(32.dp))
        }

        // 返回：页面顶部是扁平箭头；滑动后缩成圆点式玻璃圆钮（与二级页顶栏同款）
        Box(
            modifier = Modifier
                .align(Alignment.TopStart)
                .statusBarsPadding()
                .padding(start = 12.dp, top = 4.dp),
        ) {
            // 淡入淡出交给控件自己的 alpha 参数（IconButton 的 backdropAlpha / shadowAlpha / contentAlpha）：
            // 玻璃控件外层套 alpha < 1 的 graphicsLayer 会把 RenderEffect 丢掉，过渡途中出现灰色方框。
            if (backRound > 0f) {
                IconButton(
                    onClick = onBack,
                    backdrop = pageBackdrop,
                    icon = NexioIcons.ChevronBackward,
                    contentDescription = t(R.string.back),
                    performHapticFeedback = false,
                    iconSize = 25.dp,
                    iconOffset = DpOffset(x = (-2).dp, y = 0.dp),
                    backdropAlpha = backRound,
                    shadowAlpha = backRound,
                    contentAlpha = backRound,
                )
            }
            if (backRound < 1f) {
                FlatIconButton(
                    onClick = onBack,
                    modifier = Modifier.graphicsLayer { alpha = 1f - backRound },
                ) {
                    Icon(
                        imageVector = NexioIcons.ChevronBackward,
                        contentDescription = t(R.string.back),
                        tint = NexioTheme.colorScheme.onSurface,
                    )
                }
            }
        }
    }
}

@Composable
private fun ThanksRow(name: String, author: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        NexioText(
            text = name,
            style = NexioTheme.textStyles.body2,
            color = NexioTheme.colorScheme.primary,
            modifier = Modifier
                .weight(1f),
        )
        NexioText(
            text = author,
            style = NexioTheme.textStyles.footnote1,
            color = NexioTheme.colorScheme.onSurfaceVariant,
        )
    }
}
