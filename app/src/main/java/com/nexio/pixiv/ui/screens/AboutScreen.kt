package com.nexio.pixiv.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.dp
import com.haooz.nexioui.arrowpreference.ArrowPreference
import com.haooz.nexioui.button.FlatIconButton
import com.haooz.nexioui.card.Card
import com.haooz.nexioui.cardexpand.CardExpand
import com.haooz.nexioui.icon.NexioIcons
import com.haooz.nexioui.icon.extended.ChevronBackward
import com.haooz.nexioui.icon.extended.ExpandMore
import com.haooz.nexioui.icon.extended.Sort
import com.haooz.nexioui.smalltitle.SmallTitle
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.softglass.backdrop.backdrops.layerBackdrop
import com.haooz.softglass.shape.continuousClip
import com.nexio.pixiv.ui.components.SettingsGroup

/** 关于页：渐变底 + 应用图标 + 名称版本 + 信息卡 + 可展开致谢。 */
@Composable
fun AboutScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val pageBackdrop = com.haooz.softglass.backdrop.backdrops.rememberLayerBackdrop()
    val uriHandler = LocalUriHandler.current
    var thanksOpen by remember { mutableStateOf(true) }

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
                .verticalScroll(rememberScrollState())
                .statusBarsPadding()
                .padding(horizontal = 16.dp),
        ) {
            Spacer(Modifier.height(72.dp))

            // 应用图标（与启动器同稿）
            com.nexio.pixiv.ui.components.AppIcon(
                size = 112.dp,
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .continuousClip(28.dp),
            )

            Spacer(Modifier.height(24.dp))
            NexioText(
                text = "Pexiov",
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
                        title = "项目仓库",
                        onClick = { uriHandler.openUri("https://github.com/Rinrroy/Pexiov") },
                    )
                    ArrowPreference(
                        title = "开源协议",
                        summary = "AGPL-3.0",
                        onClick = { uriHandler.openUri("https://www.gnu.org/licenses/agpl-3.0.html") },
                    )
                    ArrowPreference(
                        title = "数据来源",
                        summary = "pixiv.net",
                        onClick = { uriHandler.openUri("https://www.pixiv.net") },
                    )
                }
            }
            Card(modifier = Modifier.fillMaxWidth()) { repoBody() }

            Spacer(Modifier.height(12.dp))

            val thanksBody: @Composable () -> Unit = {
                Column {
                    com.haooz.nexioui.basiccomponent.BasicComponent(
                        title = "特别致谢",
                        onClick = { thanksOpen = !thanksOpen },
                        endActions = {
                            Icon(
                                imageVector = NexioIcons.ExpandMore,
                                contentDescription = null,
                                tint = NexioTheme.colorScheme.onSurfaceVariant,
                            )
                        },
                    )
                    CardExpand(visible = thanksOpen) {
                        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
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
                            ThanksRow("pixez-flutter", "Notsfsssf") {
                                uriHandler.openUri("https://github.com/Notsfsssf/pixez-flutter")
                            }
                            ThanksRow("VideoParser", "ruijitian") {
                                uriHandler.openUri("https://github.com/ruijitian/video-parser-android")
                            }
                            ThanksRow("MaterialKolor", "jordond") {
                                uriHandler.openUri("https://github.com/jordond/MaterialKolor")
                            }
                            ThanksRow("AndroidLiquidGlass", "Kyant0") {
                                uriHandler.openUri("https://github.com/Kyant0/AndroidLiquidGlass")
                            }
                            ThanksRow("Komikku", "komikku-app") {
                                uriHandler.openUri("https://github.com/komikku-app/komikku")
                            }
                            ThanksRow("Gramophone", "FoedusProgramme") {
                                uriHandler.openUri("https://github.com/FoedusProgramme/Gramophone")
                            }
                        }
                    }
                }
            }
            Card(modifier = Modifier.fillMaxWidth()) { thanksBody() }

            Spacer(Modifier.height(32.dp))
        }

        // 返回：无玻璃圆底，直接用扁平图标按钮
        FlatIconButton(
            onClick = onBack,
            modifier = Modifier
                .align(Alignment.TopStart)
                .statusBarsPadding()
                .padding(start = 12.dp, top = 4.dp),
        ) {
            Icon(
                imageVector = NexioIcons.ChevronBackward,
                contentDescription = "返回",
                tint = NexioTheme.colorScheme.onSurface,
            )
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
