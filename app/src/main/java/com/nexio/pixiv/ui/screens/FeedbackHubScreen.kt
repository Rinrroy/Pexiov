package com.nexio.pixiv.ui.screens

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import com.haooz.nexioui.arrowpreference.ArrowPreference
import com.nexio.pixiv.R
import com.nexio.pixiv.data.I18n.t
import com.nexio.pixiv.ui.components.NexioSubPage
import com.nexio.pixiv.ui.components.SettingsGroup

/**
 * 问题反馈（入口页）：联系我们 / 反馈与建议 / 开发进度。
 *
 * 照 NexioSchedule 的「问题反馈」页；Pexiov 没有 QQ 群，联系一组放官网和作者主页。
 */
@Composable
internal fun FeedbackHubScreen(
    onBack: () -> Unit,
    onOpenFeedback: () -> Unit,
    onOpenRoadmap: () -> Unit,
    onOpenFeatureLog: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val uriHandler = LocalUriHandler.current
    NexioSubPage(
        title = t(R.string.feedback),
        onBack = onBack,
        modifier = modifier,
    ) { behavior, _, _ ->
        PreferenceBody(behavior) {
            SettingsGroup(title = t(R.string.contact)) {
                ArrowPreference(
                    title = t(R.string.official_site),
                    summary = t(R.string.about_summary),
                    onClick = { uriHandler.openUri("https://pexiov.top/") },
                    modifier = Modifier.preferenceClip(RowPosition.First),
                )
                ArrowPreference(
                    title = t(R.string.author_github),
                    summary = t(R.string.author_github_summary),
                    onClick = { uriHandler.openUri("https://github.com/Rinrroy") },
                    modifier = Modifier.preferenceClip(RowPosition.Last),
                )
            }
            SettingsGroup(title = t(R.string.feedback_ideas)) {
                ArrowPreference(
                    title = t(R.string.report_github),
                    summary = t(R.string.report_github_summary),
                    onClick = { uriHandler.openUri("https://github.com/Rinrroy/Pexiov/issues") },
                    modifier = Modifier.preferenceClip(RowPosition.First),
                )
                ArrowPreference(
                    title = t(R.string.app_feedback),
                    summary = t(R.string.send_bug_report_or_feature),
                    onClick = onOpenFeedback,
                    modifier = Modifier.preferenceClip(RowPosition.Last),
                )
            }
            SettingsGroup(title = t(R.string.development_progress)) {
                ArrowPreference(
                    title = t(R.string.view_development_progress),
                    summary = t(R.string.progress_new_features_fixes),
                    onClick = onOpenRoadmap,
                    modifier = Modifier.preferenceClip(RowPosition.Single),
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
        }
    }
}
