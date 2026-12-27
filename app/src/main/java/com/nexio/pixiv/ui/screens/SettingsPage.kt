package com.nexio.pixiv.ui.screens

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.haooz.nexioui.arrowpreference.ArrowPreference
import com.nexio.pixiv.R
import com.nexio.pixiv.data.AiSettings
import com.nexio.pixiv.data.AppHttp
import com.nexio.pixiv.data.AppSettings
import com.nexio.pixiv.data.I18n.t
import com.nexio.pixiv.ui.components.NexioSubPage
import com.nexio.pixiv.ui.components.SettingsGroup
import com.nexio.pixiv.widget.XiaomiWidgetPinning

/**
 * 设置（一级页）：只留分类入口，具体开关都收进各自的二级页。
 *
 * - 外观 → 主题模式、语言、材质与排列、启动与操作
 * - 浏览与内容 → 内容过滤、加载大图、详情页默认展开
 * - 保存与缓存 → 文件命名、分类文件夹、缓存管理
 * - 外部链接与跳转 → 划词菜单、外链响应、默认打开
 * - 网络 / 通知管理 / 更新设置 / AI 翻译：各自独立二级页
 */
@Composable
fun SettingsPage(
    onBack: () -> Unit,
    onOpenAppearance: () -> Unit = {},
    onOpenBrowse: () -> Unit = {},
    onOpenDynamic: () -> Unit = {},
    onOpenStorage: () -> Unit = {},
    onOpenLinks: () -> Unit = {},
    onOpenNetwork: () -> Unit = {},
    onOpenNotify: () -> Unit = {},
    onOpenUpdateSettings: () -> Unit = {},
    onOpenAiTranslate: () -> Unit = {},
    onOpenWidget: () -> Unit = {},
    onOpenXiaomiWidget: () -> Unit = {},
    onOpenPrivacy: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    // 入口只留一个：小米手机显示小米小部件，其他手机显示安卓通用小组件。
    val xiaomiPhone = XiaomiWidgetPinning.isMiuiLauncher(LocalContext.current)
    NexioSubPage(title = t(R.string.settings), onBack = onBack, modifier = modifier) { behavior, _, _ ->
        PreferenceBody(behavior) {
            SettingsGroup(title = t(R.string.appearance_content)) {
                ArrowPreference(
                    title = t(R.string.appearance),
                    summary = t(R.string.appearance_summary),
                    onClick = onOpenAppearance,
                    modifier = Modifier.preferenceClip(RowPosition.First),
                )
                ArrowPreference(
                    title = t(R.string.browsing_content),
                    summary = t(R.string.image_loading_r_18_ai),
                    onClick = onOpenBrowse,
                    modifier = Modifier.preferenceClip(RowPosition.Middle),
                )
                ArrowPreference(
                    title = t(R.string.feed),
                    summary = t(R.string.choose_which_feed_tabs_show),
                    onClick = onOpenDynamic,
                    modifier = Modifier.preferenceClip(RowPosition.Middle),
                )
                ArrowPreference(
                    title = t(R.string.saving_cache),
                    summary = t(R.string.storage_summary),
                    onClick = onOpenStorage,
                    modifier = Modifier.preferenceClip(RowPosition.Last),
                )
            }
            SettingsGroup(title = t(R.string.network_notifications)) {
                ArrowPreference(
                    title = t(R.string.network),
                    summary = t(if (AppHttp.directEnabled) R.string.ech_enabled_summary else R.string.direct_connection_diagnostics),
                    onClick = onOpenNetwork,
                    modifier = Modifier.preferenceClip(RowPosition.First),
                )
                ArrowPreference(
                    title = t(R.string.notifications),
                    summary = t(R.string.notification_settings_summary),
                    onClick = onOpenNotify,
                    modifier = Modifier.preferenceClip(RowPosition.Middle),
                )
                ArrowPreference(
                    title = t(R.string.update_settings),
                    summary = when {
                        !AppSettings.autoUpdateCheck -> t(R.string.auto_update_check_off)
                        !AppSettings.updateReminder -> t(R.string.auto_check_reminder_off)
                        else -> t(R.string.auto_check_reminder)
                    },
                    onClick = onOpenUpdateSettings,
                    modifier = Modifier.preferenceClip(RowPosition.Last),
                )
            }
            SettingsGroup(title = t(R.string.other)) {
                ArrowPreference(
                    title = t(R.string.links_opening),
                    summary = t(R.string.external_links_summary),
                    onClick = onOpenLinks,
                    modifier = Modifier.preferenceClip(RowPosition.First),
                )
                ArrowPreference(
                    title = t(R.string.ai_translate),
                    summary = when {
                        !AiSettings.enabled -> t(R.string.disabled, AiSettings.engineLabel)
                        !AiSettings.isReady() -> t(R.string.engine_setup_incomplete, AiSettings.engineLabel)
                        else -> "${AiSettings.engineLabel} · ${AiSettings.model}"
                    },
                    onClick = onOpenAiTranslate,
                    modifier = Modifier.preferenceClip(RowPosition.Middle),
                )
                if (xiaomiPhone) {
                    ArrowPreference(
                        title = t(R.string.xiaomi_widgets),
                        summary = t(R.string.xiaomi_widgets_summary),
                        onClick = onOpenXiaomiWidget,
                        modifier = Modifier.preferenceClip(RowPosition.Middle),
                    )
                } else {
                    ArrowPreference(
                        title = t(R.string.home_screen_widget),
                        summary = t(R.string.preview_add_home_screen),
                        onClick = onOpenWidget,
                        modifier = Modifier.preferenceClip(RowPosition.Middle),
                    )
                }
                ArrowPreference(
                    title = t(R.string.privacy_analytics),
                    summary = t(if (AppSettings.analyticsEnabled) R.string.anonymous_analytics else R.string.anonymous_analytics_off),
                    onClick = onOpenPrivacy,
                    modifier = Modifier.preferenceClip(RowPosition.Last),
                )
            }
        }
    }
}
