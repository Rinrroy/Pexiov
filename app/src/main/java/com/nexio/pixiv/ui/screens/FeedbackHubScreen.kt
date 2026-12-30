package com.nexio.pixiv.ui.screens

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import com.haooz.nexioui.arrowpreference.ArrowPreference
import com.nexio.pixiv.R
import com.nexio.pixiv.data.I18n.t
import com.nexio.pixiv.ui.PexiovIcons
import com.nexio.pixiv.ui.components.NexioSubPage
import com.nexio.pixiv.ui.components.SettingsGroup

@Composable
internal fun FeedbackHubScreen(
    onBack: () -> Unit,
    onOpenFeedback: () -> Unit,
    onOpenRoadmap: () -> Unit,
    modifier: Modifier = Modifier,
    onOpenFeatureLog: () -> Unit = {},
) {
    val uriHandler = LocalUriHandler.current
    NexioSubPage(
        title = t(R.string.feedback),
        onBack = onBack,
        modifier = modifier,
    ) { behavior, _, _ ->
        PreferenceBody(behavior) {
            val icons = SettingsIconColors.current
            SettingsGroup(title = t(R.string.feedback_ideas)) {
                SettingsLink(
                    t(R.string.app_feedback),
                    PexiovIcons.Feedback,
                    RowPosition.First,
                    onOpenFeedback,
                    iconTint = icons.purple,
                )
                SettingsLink(
                    t(R.string.development_progress),
                    PexiovIcons.History,
                    RowPosition.Middle,
                    onOpenRoadmap,
                    iconTint = icons.teal,
                )
                SettingsLink(
                    t(R.string.report_github),
                    PexiovIcons.Links,
                    RowPosition.Last,
                    { uriHandler.openUri("https://github.com/Rinrroy/Pexiov/issues") },
                    iconTint = icons.purple,
                )
            }
            SettingsGroup(title = t(R.string.log_recording)) {
                ArrowPreference(
                    title = t(R.string.feature_log_recording),
                    summary = t(R.string.log_start_hint),
                    onClick = onOpenFeatureLog,
                    modifier = Modifier.preferenceClip(RowPosition.Single),
                )
            }
            SettingsGroup(title = t(R.string.contact)) {
                SettingsLink(
                    t(R.string.telegram_group),
                    PexiovIcons.Telegram,
                    RowPosition.First,
                    { uriHandler.openUri("https://t.me/PexiovChat") },
                    detail = "PexiovChat",
                    iconTint = icons.blue,
                )
                SettingsLink(
                    t(R.string.telegram_channel),
                    PexiovIcons.Telegram,
                    RowPosition.Middle,
                    { uriHandler.openUri("https://t.me/Pexiov_release") },
                    detail = "Pexiov_release",
                    iconTint = icons.blue,
                )
                SettingsLink(
                    t(R.string.official_site),
                    PexiovIcons.Network,
                    RowPosition.Middle,
                    { uriHandler.openUri("https://pexiov.top/") },
                    detail = "pexiov.top",
                    iconTint = icons.blue,
                )
                SettingsLink(
                    t(R.string.author_github),
                    PexiovIcons.Profile,
                    RowPosition.Last,
                    { uriHandler.openUri("https://github.com/Rinrroy") },
                    detail = "Rinrroy",
                    iconTint = icons.orange,
                )
            }
        }
    }
}
