package com.nexio.pixiv.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.haooz.nexioui.arrowpreference.ArrowPreference
import com.haooz.nexioui.background.BgEffectBackground
import com.haooz.nexioui.button.ButtonDefaults
import com.haooz.nexioui.button.FlatTextButton
import com.haooz.nexioui.card.Card
import com.haooz.nexioui.divider.HorizontalDivider
import com.haooz.nexioui.icon.NexioIcons
import com.haooz.nexioui.icon.extended.ChevronBackward
import com.haooz.nexioui.iconbutton.IconButton
import com.haooz.nexioui.overlaydialog.NexioPopupHost
import com.haooz.nexioui.overlaydialog.OverlayDialog
import com.haooz.nexioui.scaffold.Scaffold
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.softglass.backdrop.backdrops.layerBackdrop
import com.haooz.softglass.backdrop.backdrops.rememberLayerBackdrop
import com.haooz.softglass.shape.continuousClip
import com.nexio.pixiv.BuildConfig
import com.nexio.pixiv.R
import com.nexio.pixiv.data.AppSettings
import com.nexio.pixiv.data.I18n.t
import com.nexio.pixiv.data.PrivacyConsent
import com.nexio.pixiv.ui.components.AppIcon
import com.nexio.pixiv.ui.components.switches.SwitchPreference

/**
 * 设置 · 隐私与统计（版式参考 NexioSchedule 的关于页）：
 * 顶部大图标 + 名称版本，下面一张卡片：匿名使用统计开关、隐私政策（撤回同意）、开源协议、项目仓库。
 * 撤回同意后 PrivacyConsent.consented 变 false，顶层会立刻回到隐私政策同意页。
 */
@Composable
internal fun PrivacySettingsScreen(onBack: () -> Unit, onOpenPolicy: () -> Unit) {
    val uriHandler = LocalUriHandler.current
    var showRevoke by remember { mutableStateOf(false) }
    val scrollState = rememberScrollState()
    val pageBackdrop = rememberLayerBackdrop()

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = Color.Transparent,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        popupHost = { NexioPopupHost() },
    ) { _ ->
        Box(Modifier.fillMaxSize()) {
            BgEffectBackground(
                dynamicBackground = true,
                modifier = Modifier.fillMaxSize().layerBackdrop(pageBackdrop),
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
                AppIcon(
                    size = 112.dp,
                    modifier = Modifier.align(Alignment.CenterHorizontally).continuousClip(28.dp),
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
                    text = "v${BuildConfig.VERSION_NAME}",
                    style = NexioTheme.textStyles.body2,
                    color = NexioTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.align(Alignment.CenterHorizontally),
                )
                Spacer(Modifier.height(48.dp))
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column {
                        SwitchPreference(
                            checked = AppSettings.analyticsEnabled,
                            onCheckedChange = { AppSettings.updateAnalyticsEnabled(it) },
                            title = t(R.string.anonymous_usage_analytics),
                            summary = t(R.string.analytics_summary),
                        )
                        HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                        ArrowPreference(
                            title = t(R.string.privacy_policy),
                            summary = t(R.string.read_full_privacy_policy),
                            endActions = {
                                NexioText(
                                    text = t(R.string.revoke_consent),
                                    color = Color(0xFFF44336),
                                    fontSize = 14.sp,
                                    modifier = Modifier.clickable { showRevoke = true },
                                )
                            },
                            onClick = onOpenPolicy,
                        )
                        HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                        ArrowPreference(
                            title = t(R.string.open_source_license),
                            summary = "AGPL-3.0",
                            onClick = { uriHandler.openUri("https://www.gnu.org/licenses/agpl-3.0.html") },
                        )
                        HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                        ArrowPreference(
                            title = t(R.string.source_repository),
                            summary = "github.com/Rinrroy/Pexiov",
                            onClick = { uriHandler.openUri("https://github.com/Rinrroy/Pexiov") },
                        )
                    }
                }
                Spacer(Modifier.height(32.dp))
            }
            IconButton(
                onClick = onBack,
                backdrop = pageBackdrop,
                icon = NexioIcons.ChevronBackward,
                contentDescription = t(R.string.back),
                performHapticFeedback = false,
                iconSize = 25.dp,
                iconOffset = DpOffset(x = (-2).dp, y = 0.dp),
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .statusBarsPadding()
                    .padding(start = 12.dp, top = 4.dp),
            )
        }

        OverlayDialog(
            show = showRevoke,
            title = t(R.string.revoke_privacy_consent),
            summary = t(R.string.privacy_revoke_summary),
            liquidGlassBackdrop = null,
            renderInRootScaffold = false,
            onDismissRequest = { showRevoke = false },
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                FlatTextButton(
                    text = t(R.string.cancel),
                    onClick = { showRevoke = false },
                    modifier = Modifier.weight(1f),
                )
                FlatTextButton(
                    text = t(R.string.revoke_consent),
                    onClick = {
                        showRevoke = false
                        PrivacyConsent.revoke()
                    },
                    colors = ButtonDefaults.textButtonColorsPrimary(),
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}
