package com.nexio.pixiv.ui.screens

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.haooz.nexioui.arrowpreference.ArrowPreference
import com.nexio.pixiv.data.AiSettings
import com.nexio.pixiv.data.AppHttp
import com.nexio.pixiv.data.AppSettings
import com.nexio.pixiv.data.I18n.t
import com.nexio.pixiv.ui.components.NexioSubPage
import com.nexio.pixiv.ui.components.SettingsGroup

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
    onOpenPrivacy: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    NexioSubPage(title = t("设置"), onBack = onBack, modifier = modifier) { behavior, _, _ ->
        PreferenceBody(behavior) {
            SettingsGroup(title = t("外观与内容")) {
                ArrowPreference(
                    title = t("外观"),
                    summary = t("主题、语言、材质与排列都在这喵"),
                    onClick = onOpenAppearance,
                    modifier = Modifier.preferenceClip(RowPosition.First),
                )
                ArrowPreference(
                    title = t("浏览与内容"),
                    summary = t("图片加载、R-18 与 AI 过滤都在这喵"),
                    onClick = onOpenBrowse,
                    modifier = Modifier.preferenceClip(RowPosition.Middle),
                )
                ArrowPreference(
                    title = t("动态"),
                    summary = t("动态页显示哪些标签、单列还是多列都在这喵"),
                    onClick = onOpenDynamic,
                    modifier = Modifier.preferenceClip(RowPosition.Middle),
                )
                ArrowPreference(
                    title = t("保存与缓存"),
                    summary = t("命名、分类文件夹与缓存清理都在这喵"),
                    onClick = onOpenStorage,
                    modifier = Modifier.preferenceClip(RowPosition.Last),
                )
            }
            SettingsGroup(title = t("连接与通知")) {
                ArrowPreference(
                    title = t("网络"),
                    summary = t(if (AppHttp.directEnabled) "ECH 直连已开启 · 代理/VPN 下自动让路" else "免代理直连与网络自检"),
                    onClick = onOpenNetwork,
                    modifier = Modifier.preferenceClip(RowPosition.First),
                )
                ArrowPreference(
                    title = t("通知管理"),
                    summary = t("关注新作、追更、特辑和下载提醒都在这喵"),
                    onClick = onOpenNotify,
                    modifier = Modifier.preferenceClip(RowPosition.Middle),
                )
                ArrowPreference(
                    title = t("更新设置"),
                    summary = when {
                        !AppSettings.autoUpdateCheck -> t("自动检查更新已关闭")
                        !AppSettings.updateReminder -> t("自动检查更新 · 更新提醒已关闭")
                        else -> t("自动检查更新 · 更新提醒")
                    },
                    onClick = onOpenUpdateSettings,
                    modifier = Modifier.preferenceClip(RowPosition.Last),
                )
            }
            SettingsGroup(title = t("其他")) {
                ArrowPreference(
                    title = t("外部链接与跳转"),
                    summary = t("划词菜单、外链跳转和默认打开都在这喵"),
                    onClick = onOpenLinks,
                    modifier = Modifier.preferenceClip(RowPosition.First),
                )
                ArrowPreference(
                    title = t("AI 翻译"),
                    summary = when {
                        !AiSettings.enabled -> "未启用 · ${AiSettings.engineLabel}"
                        !AiSettings.isReady() -> "${AiSettings.engineLabel} · 配置未完成"
                        else -> "${AiSettings.engineLabel} · ${AiSettings.model}"
                    },
                    onClick = onOpenAiTranslate,
                    modifier = Modifier.preferenceClip(RowPosition.Middle),
                )
                ArrowPreference(
                    title = t("桌面小组件"),
                    summary = t("预览并添加到桌面喵"),
                    onClick = onOpenWidget,
                    modifier = Modifier.preferenceClip(RowPosition.Middle),
                )
                ArrowPreference(
                    title = t("隐私与统计"),
                    summary = t(if (AppSettings.analyticsEnabled) "匿名使用统计已开启" else "匿名使用统计已关闭"),
                    onClick = onOpenPrivacy,
                    modifier = Modifier.preferenceClip(RowPosition.Last),
                )
            }
        }
    }
}
