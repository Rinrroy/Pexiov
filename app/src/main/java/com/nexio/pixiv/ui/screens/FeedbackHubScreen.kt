package com.nexio.pixiv.ui.screens

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import com.haooz.nexioui.arrowpreference.ArrowPreference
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
        title = t("问题反馈"),
        onBack = onBack,
        modifier = modifier,
    ) { behavior, _, _ ->
        PreferenceBody(behavior) {
            SettingsGroup(title = t("联系我们")) {
                ArrowPreference(
                    title = t("项目官网"),
                    summary = t("功能介绍、设置说明和更新都在这里喵"),
                    onClick = { uriHandler.openUri("https://pexiov.top/") },
                    modifier = Modifier.preferenceClip(RowPosition.First),
                )
                ArrowPreference(
                    title = t("作者主页"),
                    summary = t("GitHub 上的 Rinrroy，顺手点个星标也好喵"),
                    onClick = { uriHandler.openUri("https://github.com/Rinrroy") },
                    modifier = Modifier.preferenceClip(RowPosition.Last),
                )
            }
            SettingsGroup(title = t("反馈与建议")) {
                ArrowPreference(
                    title = t("前往 GitHub 反馈"),
                    summary = t("在 GitHub Issues 提交反馈和建议喵"),
                    onClick = { uriHandler.openUri("https://github.com/Rinrroy/Pexiov/issues") },
                    modifier = Modifier.preferenceClip(RowPosition.First),
                )
                ArrowPreference(
                    title = t("应用内反馈"),
                    summary = t("在应用内提交 Bug 报告或功能建议喵"),
                    onClick = onOpenFeedback,
                    modifier = Modifier.preferenceClip(RowPosition.Last),
                )
            }
            SettingsGroup(title = t("开发进度")) {
                ArrowPreference(
                    title = t("查看开发进度"),
                    summary = t("新功能开发与问题修复的进展喵"),
                    onClick = onOpenRoadmap,
                    modifier = Modifier.preferenceClip(RowPosition.Single),
                )
            }
            SettingsGroup(title = t("日志录制")) {
                ArrowPreference(
                    title = t("功能日志录制"),
                    summary = t("复现问题前开始录制，结束后分享给开发者喵"),
                    onClick = onOpenFeatureLog,
                    modifier = Modifier.preferenceClip(RowPosition.Single),
                )
            }
        }
    }
}
