package com.nexio.pixiv.ui.screens

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.haooz.nexioui.arrowpreference.ArrowPreference
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
import com.nexio.pixiv.BuildConfig
import com.nexio.pixiv.R
import com.nexio.pixiv.data.AiSettings
import com.nexio.pixiv.data.AppHttp
import com.nexio.pixiv.data.AppSettings
import com.nexio.pixiv.data.I18n.t
import com.nexio.pixiv.ui.PexiovIcons
import com.nexio.pixiv.ui.components.NexioSubPage
import com.nexio.pixiv.ui.components.SettingsGroup

/** 「我的」和「设置」共用入口图标色，独立于正文和控件的主题色。 */
internal class SettingsIconColors private constructor(dark: Boolean) {
    val purple = if (dark) Color(0xFFC3A3FF) else Color(0xFF8958F6)
    val teal = if (dark) Color(0xFF4CE9C0) else Color(0xFF009B78)
    val blue = if (dark) Color(0xFF70B8FF) else Color(0xFF227DFF)
    val orange = if (dark) Color(0xFFFFC253) else Color(0xFFDD7200)
    val pink = if (dark) Color(0xFFFF89AA) else Color(0xFFF83668)

    companion object {
        private val light = SettingsIconColors(false)
        private val dark = SettingsIconColors(true)
        val current: SettingsIconColors
            @Composable get() = if (NexioTheme.isDark) dark else light
    }
}

@Composable
fun SettingsPage(
    onBack: () -> Unit,
    onOpenAppearance: () -> Unit,
    onOpenBrowse: () -> Unit,
    onOpenDynamic: () -> Unit,
    onOpenStorage: () -> Unit,
    onOpenLinks: () -> Unit,
    onOpenNetwork: () -> Unit,
    onOpenNotify: () -> Unit,
    onOpenStartup: () -> Unit,
    onOpenAiTranslate: () -> Unit,
    onOpenWidget: () -> Unit,
    onOpenXiaomiWidget: () -> Unit,
    onOpenPrivacy: () -> Unit,
    onOpenAbout: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val miuiLauncher = rememberIsMiuiLauncher()
    NexioSubPage(title = t(R.string.settings), onBack = onBack, modifier = modifier) { behavior, _, _ ->
        PreferenceBody(behavior, bottomPadding = 60.dp) {
            val icons = SettingsIconColors.current
            SettingsGroup(title = t(R.string.settings_interface)) {
                val tint = icons.purple
                SettingsLink(
                    t(R.string.appearance),
                    PexiovIcons.Appearance,
                    RowPosition.First,
                    onOpenAppearance,
                    themeModeLabel(AppSettings.themeMode),
                    iconTint = tint,
                )
                SettingsLink(
                    t(R.string.startup_controls),
                    PexiovIcons.Startup,
                    RowPosition.Middle,
                    onOpenStartup,
                    t(AppSettings.startTab.label),
                    iconTint = tint,
                )
                if (miuiLauncher) {
                    SettingsLink(
                        t(R.string.xiaomi_widgets),
                        PexiovIcons.Widgets,
                        RowPosition.Last,
                        onOpenXiaomiWidget,
                        iconTint = tint,
                    )
                } else {
                    SettingsLink(t(R.string.home_screen_widget), PexiovIcons.Widgets, RowPosition.Last, onOpenWidget, iconTint = tint)
                }
            }
            SettingsGroup(title = t(R.string.settings_content)) {
                val tint = icons.teal
                SettingsLink(t(R.string.browsing_content), PexiovIcons.Browse, RowPosition.First, onOpenBrowse, iconTint = tint)
                SettingsLink(t(R.string.feed), PexiovIcons.FeedSettings, RowPosition.Middle, onOpenDynamic, iconTint = tint)
                SettingsLink(
                    t(R.string.ai_translate),
                    PexiovIcons.Translate,
                    RowPosition.Last,
                    onOpenAiTranslate,
                    detail = when {
                        AiSettings.localModel != null -> AiSettings.engineLabel
                        !AiSettings.enabled -> t(R.string.settings_off)
                        !AiSettings.isReady() -> t(R.string.not_set_up)
                        else -> AiSettings.engineLabel
                    },
                    iconTint = tint,
                )
            }
            SettingsGroup(title = t(R.string.network_notifications)) {
                val tint = icons.blue
                SettingsLink(
                    t(R.string.network),
                    PexiovIcons.Network,
                    RowPosition.First,
                    onOpenNetwork,
                    if (AppHttp.directEnabled && !AppHttp.directBypassed) {
                        AppHttp.activeChannel?.name ?: "…"
                    } else {
                        null
                    },
                    iconTint = tint,
                )
                SettingsLink(t(R.string.links_opening), PexiovIcons.Links, RowPosition.Middle, onOpenLinks, iconTint = tint)
                SettingsLink(t(R.string.notifications), PexiovIcons.Notifications, RowPosition.Last, onOpenNotify, iconTint = tint)
            }
            SettingsGroup(title = t(R.string.settings_data)) {
                val tint = icons.orange
                SettingsLink(t(R.string.local_ui_0014), PexiovIcons.Storage, RowPosition.First, onOpenStorage, iconTint = tint)
                SettingsLink(t(R.string.privacy_analytics), PexiovIcons.Privacy, RowPosition.Middle, onOpenPrivacy, iconTint = tint)
                SettingsLink(
                    t(R.string.about_pexiov),
                    PexiovIcons.About,
                    RowPosition.Last,
                    onOpenAbout,
                    "v${BuildConfig.VERSION_NAME}",
                    iconTint = tint,
                )
            }
        }
    }
}

@Composable
internal fun SettingsLink(
    title: String,
    icon: ImageVector? = null,
    position: RowPosition,
    onClick: () -> Unit,
    detail: String? = null,
    highlight: Boolean = false,
    iconTint: Color? = null,
) {
    ArrowPreference(
        title = title,
        modifier = Modifier.preferenceClip(position),
        startAction = if (icon != null) {
            {
                Icon(icon, null, Modifier.padding(end = 10.dp).size(22.dp), tint = iconTint ?: Color.Unspecified)
            }
        } else null,
        endActions = {
            if (detail != null) {
                NexioText(
                    text = detail,
                    modifier = Modifier.widthIn(max = 112.dp),
                    color = if (highlight) NexioTheme.colorScheme.primary else NexioTheme.colorScheme.onSurface.copy(alpha = 0.68f),
                    style = NexioTheme.textStyles.footnote1,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        },
        onClick = onClick,
    )
}
