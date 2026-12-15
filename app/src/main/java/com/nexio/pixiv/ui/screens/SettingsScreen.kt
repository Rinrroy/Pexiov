package com.nexio.pixiv.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.haooz.nexioui.arrowpreference.ArrowPreference
import com.haooz.nexioui.overlaydialog.OverlayDialog
import com.haooz.nexioui.overlaydialog.overlayDialogBackdrop
import com.haooz.nexioui.textbutton.TextButton
import com.haooz.softglass.backdrop.GlassBackdrop
import com.haooz.softglass.shape.ContinuousRoundedRectangle
import com.haooz.softglass.shape.continuousClip
import androidx.compose.ui.draw.clip
import com.nexio.pixiv.data.AppSettings
import com.nexio.pixiv.data.AuthManager
import com.haooz.nexioui.card.Card
import com.haooz.nexioui.dropdown.DropdownEntry
import com.haooz.nexioui.dropdown.DropdownItem
import com.haooz.nexioui.dropdown.OptionDropdownMenu
import com.haooz.nexioui.material.NexioMaterial
import com.haooz.nexioui.material.NexioMaterialLevel
import com.haooz.nexioui.scrolledge.scrollEdge
import com.haooz.nexioui.smalltitle.SmallTitle
import com.haooz.nexioui.topappbar.SharedScrollBehavior
import com.haooz.nexioui.topappbar.topBarContentTopPadding
import com.haooz.nexioui.switchpreference.SwitchPreference
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
import com.nexio.pixiv.ui.components.SettingsGroup

private val MaterialLevels = listOf(
    NexioMaterialLevel.Soft to "柔光玻璃",
    NexioMaterialLevel.Liquid to "液态玻璃",
    NexioMaterialLevel.Frosted to "清透磨砂",
    NexioMaterialLevel.None to "无材质",
)

@Composable
fun SettingsScreen(
    backdrop: GlassBackdrop,
    scrollBehavior: SharedScrollBehavior,
    onOpenAbout: () -> Unit,
    onLogin: () -> Unit,
    onLogout: () -> Unit,
    onSyncFavorites: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptic = AppSettings.haptic
    val masterImage = AppSettings.masterImage
    val columns = AppSettings.gridColumns
    val rowScale = AppSettings.gridRowScale
    val uriHandler = androidx.compose.ui.platform.LocalUriHandler.current
    var confirmLogout by remember { mutableStateOf(false) }
    var showHostDialog by remember { mutableStateOf(false) }
    var hostDraft by remember { mutableStateOf("") }
    var showApiDialog by remember { mutableStateOf(false) }
    var apiDraft by remember { mutableStateOf("") }

    val materialLevel = AppSettings.materialLevel
    val levelName = MaterialLevels[materialLevel].second

    val scrollState = rememberScrollState()
    Column(
        modifier = modifier
            .fillMaxSize()
            .scrollEdge(scrollState, scrollBehavior)
            .nestedScroll(scrollBehavior.nestedScrollConnection)
            .verticalScroll(scrollState)
            .padding(horizontal = 16.dp)
            .padding(top = topBarContentTopPadding(scrollBehavior), bottom = 110.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        SettingsGroup(title = "账号") {
            if (AuthManager.isLoggedIn) {
                ArrowPreference(
                    title = AuthManager.userName.ifEmpty { "已登录" },
                    summary = "打开 pixiv 账号主页 · R18 已解锁",
                    onClick = {
                        if (AuthManager.userId != 0L) {
                            uriHandler.openUri("https://www.pixiv.net/users/${AuthManager.userId}")
                        }
                    },
                    modifier = Modifier.preferenceClip(RowPosition.First),
                )
                ArrowPreference(
                    title = "同步账号收藏",
                    summary = "把账号公开收藏合并进本地星标",
                    onClick = onSyncFavorites,
                    modifier = Modifier.preferenceClip(RowPosition.Middle),
                )
                ArrowPreference(
                    title = "退出登录",
                    onClick = { confirmLogout = true },
                    modifier = Modifier.preferenceClip(RowPosition.Last),
                )
            } else {
                ArrowPreference(
                    title = "登录 pixiv",
                    summary = "同步收藏 · 解锁 R18 排行",
                    onClick = onLogin,
                    modifier = Modifier.preferenceClip(RowPosition.Single),
                )
            }
        }
        SettingsGroup(title = "外观") {
            SwitchPreference(
                checked = haptic,
                onCheckedChange = { AppSettings.updateHaptic(it) },
                title = "触感反馈",
                summary = "拖动底栏与按压卡片时振动",
                modifier = Modifier.preferenceClip(RowPosition.First),
            )
            // 材质档：下拉直选，写回全局 NexioMaterial.level
            OptionDropdownMenu(
                entries = listOf(
                    DropdownEntry(
                        items = MaterialLevels.mapIndexed { index, (_, name) ->
                            DropdownItem(
                                text = name,
                                selected = index == materialLevel,
                                onClick = {
                                    AppSettings.updateMaterialLevel(index)
                                    NexioMaterial.level = NexioMaterialLevel.entries[index]
                                },
                            )
                        },
                    ),
                ),
                title = "材质档",
                summary = levelName,
                liquidGlassBackdrop = backdrop,
                modifier = Modifier.preferenceClip(RowPosition.Middle),
            )
            // 排列：列数 + 行高，共同决定瀑布流的错落密度
            OptionDropdownMenu(
                entries = listOf(
                    DropdownEntry(
                        items = listOf(
                            Triple(1, "单列大卡", "1"),
                            Triple(2, "两列", "2"),
                            Triple(3, "三列", "3"),
                        ).map { (value, name, _) ->
                            DropdownItem(
                                text = name,
                                selected = value == columns,
                                onClick = { AppSettings.updateGridColumns(value) },
                            )
                        },
                    ),
                ),
                title = "排列列数",
                summary = when (columns) {
                    1 -> "单列大卡"
                    3 -> "三列"
                    else -> "两列"
                },
                liquidGlassBackdrop = backdrop,
                modifier = Modifier.preferenceClip(RowPosition.Middle),
            )
            OptionDropdownMenu(
                entries = listOf(
                    DropdownEntry(
                        items = listOf(0 to "紧凑", 1 to "标准", 2 to "宽松").map { (value, name) ->
                            DropdownItem(
                                text = name,
                                selected = value == rowScale,
                                onClick = { AppSettings.updateGridRowScale(value) },
                            )
                        },
                    ),
                ),
                title = "排列行高",
                summary = when (rowScale) {
                    0 -> "紧凑"
                    2 -> "宽松"
                    else -> "标准"
                },
                liquidGlassBackdrop = backdrop,
                modifier = Modifier.preferenceClip(RowPosition.Last),
            )
        }
        SettingsGroup(title = "图片源") {
            OptionDropdownMenu(
                entries = listOf(
                    DropdownEntry(
                        items = listOf(
                            0 to "官方来源 · i.pximg.net",
                            1 to "镜像来源 · i.pixiv.re",
                            2 to "自定义来源",
                        ).map { (value, name) ->
                            DropdownItem(
                                text = name,
                                selected = value == AppSettings.imageSource,
                                onClick = {
                                    if (value == 2) {
                                        hostDraft = AppSettings.imageHost
                                        showHostDialog = true
                                    } else {
                                        AppSettings.updateImageSource(value)
                                    }
                                },
                            )
                        },
                    ),
                ),
                title = "图片来源",
                summary = when (AppSettings.imageSource) {
                    1 -> "镜像 i.pixiv.re"
                    2 -> "自定义 ${AppSettings.imageHost}"
                    else -> "官方 i.pximg.net"
                },
                liquidGlassBackdrop = backdrop,
                modifier = Modifier.preferenceClip(RowPosition.First),
            )
            ArrowPreference(
                title = "接口中转",
                summary = AppSettings.apiBase.ifBlank { "未设置 · 直连 pixiv" },
                onClick = {
                    apiDraft = AppSettings.apiBase
                    showApiDialog = true
                },
                modifier = Modifier.preferenceClip(RowPosition.Last),
            )
        }
        SettingsGroup(title = "数据") {
            SwitchPreference(
                checked = masterImage,
                onCheckedChange = { AppSettings.updateMasterImage(it) },
                title = "加载大图",
                summary = "列表使用 1200px 原图而非缩略图",
                modifier = Modifier.preferenceClip(RowPosition.First),
            )
            SwitchPreference(
                checked = AppSettings.r18Enabled,
                onCheckedChange = { AppSettings.updateR18Enabled(it) },
                title = "R-18 排行",
                summary = if (AuthManager.isLoggedIn) "在主页显示 R-18 折叠区" else "登录后可用",
                enabled = AuthManager.isLoggedIn,
                modifier = Modifier.preferenceClip(RowPosition.Middle),
            )
            com.haooz.nexioui.basiccomponent.BasicComponent(
                title = "排行来源",
                summary = "pixiv.net / ranking.php",
                modifier = Modifier.preferenceClip(RowPosition.Last),
            )
        }
        SettingsGroup(title = "关于") {
            ArrowPreference(
                title = "关于 Pexiov",
                summary = "v${com.nexio.pixiv.BuildConfig.VERSION_NAME}",
                onClick = onOpenAbout,
                modifier = Modifier.preferenceClip(RowPosition.Single),
            )
        }
    }

    OverlayDialog(
        show = confirmLogout,
        title = "退出登录？",
        summary = "本地星标会保留，账号同步与 R18 排行将不可用",
        liquidGlassBackdrop = overlayDialogBackdrop(backdrop),
        onDismissRequest = { confirmLogout = false },
    ) {
        androidx.compose.foundation.layout.Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            TextButton(
                text = "取消",
                onClick = { confirmLogout = false },
                backdrop = backdrop,
                primary = false,
                modifier = Modifier.weight(1f),
            )
            TextButton(
                text = "退出",
                onClick = {
                    confirmLogout = false
                    onLogout()
                },
                backdrop = backdrop,
                primary = true,
                modifier = Modifier.weight(1f),
            )
        }
    }

    OverlayDialog(
        show = showHostDialog,
        title = "自定义图片源",
        summary = "填主机名即可，不要带 https://",
        liquidGlassBackdrop = overlayDialogBackdrop(backdrop),
        onDismissRequest = { showHostDialog = false },
    ) {
        androidx.compose.foundation.layout.Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            com.haooz.nexioui.textfield.TextField(
                value = hostDraft,
                onValueChange = { hostDraft = it },
                label = "i.pixiv.re",
                useLabelAsPlaceholder = true,
                modifier = Modifier.fillMaxWidth(),
            )
            androidx.compose.foundation.layout.Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                TextButton(
                    text = "取消",
                    onClick = { showHostDialog = false },
                    backdrop = backdrop,
                    primary = false,
                    modifier = Modifier.weight(1f),
                )
                TextButton(
                    text = "保存",
                    onClick = {
                        if (hostDraft.isNotBlank()) {
                            AppSettings.updateImageHost(hostDraft)
                            AppSettings.updateImageSource(2)
                        }
                        showHostDialog = false
                    },
                    backdrop = backdrop,
                    primary = true,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }

    OverlayDialog(
        show = showApiDialog,
        title = "接口中转",
        summary = "填 Cloudflare Worker 域名，例如 https://pixiv.xxx.workers.dev",
        liquidGlassBackdrop = overlayDialogBackdrop(backdrop),
        onDismissRequest = { showApiDialog = false },
    ) {
        androidx.compose.foundation.layout.Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            com.haooz.nexioui.textfield.TextField(
                value = apiDraft,
                onValueChange = { apiDraft = it },
                label = "https://xxx.workers.dev",
                useLabelAsPlaceholder = true,
                modifier = Modifier.fillMaxWidth(),
            )
            androidx.compose.foundation.layout.Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                TextButton(
                    text = "清除",
                    onClick = {
                        AppSettings.updateApiBase("")
                        showApiDialog = false
                    },
                    backdrop = backdrop,
                    primary = false,
                    modifier = Modifier.weight(1f),
                )
                TextButton(
                    text = "保存",
                    onClick = {
                        AppSettings.updateApiBase(apiDraft)
                        showApiDialog = false
                    },
                    backdrop = backdrop,
                    primary = true,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

/** 设置行圆角：组内首尾行裁成与卡片一致的 G2 圆角，中间行直角。 */
@Composable
fun Modifier.preferenceClip(position: RowPosition): Modifier = when (position) {
    RowPosition.Single -> this.continuousClip(20.dp)
    RowPosition.First -> this.clip(ContinuousRoundedRectangle(topStart = 20.dp, topEnd = 20.dp, bottomEnd = 0.dp, bottomStart = 0.dp))
    RowPosition.Last -> this.clip(ContinuousRoundedRectangle(topStart = 0.dp, topEnd = 0.dp, bottomEnd = 20.dp, bottomStart = 20.dp))
    RowPosition.Middle -> this
}

enum class RowPosition { Single, First, Middle, Last }
