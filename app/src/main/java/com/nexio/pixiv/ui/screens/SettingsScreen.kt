package com.nexio.pixiv.ui.screens

import android.os.Build
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.haooz.nexioui.arrowpreference.ArrowPreference
import com.haooz.nexioui.button.ButtonDefaults
import com.haooz.nexioui.button.FlatTextButton
import com.haooz.nexioui.card.Card
import com.haooz.nexioui.dropdown.DropdownEntry
import com.haooz.nexioui.dropdown.DropdownItem
import com.haooz.nexioui.dropdown.OptionDropdownMenu
import com.haooz.nexioui.overlaydialog.OverlayDialog
import com.haooz.nexioui.overlaydialog.overlayDialogBackdrop
import com.haooz.nexioui.scrolledge.scrollEdge
import com.haooz.nexioui.smalltitle.SmallTitle
import com.haooz.nexioui.switchpreference.SwitchPreference
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.nexioui.topappbar.SharedScrollBehavior
import com.haooz.nexioui.topappbar.topBarContentTopPadding
import com.haooz.softglass.backdrop.GlassBackdrop
import com.haooz.softglass.shape.ContinuousRoundedRectangle
import com.haooz.softglass.shape.continuousClip
import com.nexio.pixiv.data.AiSettings
import com.nexio.pixiv.data.AppSettings
import com.nexio.pixiv.data.AuthManager
import com.nexio.pixiv.ui.components.SettingsGroup
import com.nexio.pixiv.ui.components.bottomBarContentPadding
import com.nexio.pixiv.ui.glass.AppMaterialSettings

/**
 * 材质档入口：柔光 / 液态 / 清透磨砂 / 无材质四项平铺（不收二级菜单）。
 * 缺 AGSL 着色时玻璃两档不出现；本机只支持磨砂时 summary 给出原因；
 * 写盘走 [AppMaterialSettings.persistAndApply]（字符串键 + 能力降级 + NexioMaterial 同步）。
 */
@Composable
private fun MaterialSettingsEntries(backdrop: GlassBackdrop) {
    val effectiveLevel = AppMaterialSettings.level
    val softTierAvailable = AppMaterialSettings.isGlassCapable()
    val materialLocked = !AppMaterialSettings.isMaterialSelectable()

    fun selectAppMaterial(value: String) {
        AppMaterialSettings.persistAndApply(value)
    }

    val items = if (materialLocked) {
        listOf(
            DropdownItem(
                text = AppMaterialSettings.labelOf(AppMaterialSettings.NONE),
                selected = effectiveLevel == AppMaterialSettings.NONE,
                onClick = { selectAppMaterial(AppMaterialSettings.NONE) },
            ),
        )
    } else {
        listOfNotNull(
            if (softTierAvailable) {
                DropdownItem(
                    text = AppMaterialSettings.labelOf(AppMaterialSettings.BEST),
                    selected = effectiveLevel == AppMaterialSettings.BEST,
                    onClick = { selectAppMaterial(AppMaterialSettings.BEST) },
                )
            } else {
                null
            },
            if (softTierAvailable) {
                DropdownItem(
                    text = AppMaterialSettings.labelOf(AppMaterialSettings.LIQUID),
                    selected = effectiveLevel == AppMaterialSettings.LIQUID,
                    onClick = { selectAppMaterial(AppMaterialSettings.LIQUID) },
                )
            } else {
                null
            },
            DropdownItem(
                text = AppMaterialSettings.labelOf(AppMaterialSettings.BALANCED),
                selected = effectiveLevel == AppMaterialSettings.BALANCED,
                onClick = { selectAppMaterial(AppMaterialSettings.BALANCED) },
            ),
            DropdownItem(
                text = AppMaterialSettings.labelOf(AppMaterialSettings.NONE),
                selected = effectiveLevel == AppMaterialSettings.NONE,
                onClick = { selectAppMaterial(AppMaterialSettings.NONE) },
            ),
        )
    }
    OptionDropdownMenu(
        entries = listOf(DropdownEntry(items = items)),
        title = "应用材质效果",
        summary = when {
            materialLocked -> "当前系统版本不支持其他效果"
            !softTierAvailable -> "当前系统版本仅支持清透磨砂"
            else -> AppMaterialSettings.labelOf(effectiveLevel)
        },
        liquidGlassBackdrop = backdrop,
        modifier = Modifier.preferenceClip(RowPosition.Middle),
    )
}

/** 顶栏「渐进模糊样式」行：默认样式（AGSL 逐像素渐变） / COUI 样式（两遍可变半径高斯）；无材质档下不可用。 */
@Composable
private fun ProgressiveBlurStyleEntry(backdrop: GlassBackdrop) {
    val defaultStyle = AppMaterialSettings.trueProgressiveBlur
    val blurDisabled = AppMaterialSettings.isNoneTier()
    OptionDropdownMenu(
        entries = listOf(
            DropdownEntry(
                items = listOf(
                    DropdownItem(
                        text = "默认样式",
                        selected = defaultStyle,
                        onClick = { AppMaterialSettings.persistProgressiveBlurStyle(true) },
                    ),
                    DropdownItem(
                        text = "COUI 样式",
                        selected = !defaultStyle,
                        onClick = { AppMaterialSettings.persistProgressiveBlurStyle(false) },
                    ),
                ),
            ),
        ),
        title = "渐进模糊样式",
        summary = if (blurDisabled) "无材质档下不可用" else if (defaultStyle) "默认样式" else "COUI 样式",
        enabled = !blurDisabled,
        liquidGlassBackdrop = backdrop,
        modifier = Modifier.preferenceClip(RowPosition.Last),
    )
}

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
    // AI 翻译配置：点哪一项就编辑哪一项
    var editingAi by remember { mutableStateOf<String?>(null) }
    var editingAiValue by remember { mutableStateOf("") }

    val scrollState = rememberScrollState()
    val bottomPadding = bottomBarContentPadding()
    Column(
        modifier = modifier
            .fillMaxSize()
            .scrollEdge(scrollState, scrollBehavior)
            .nestedScroll(scrollBehavior.nestedScrollConnection)
            .verticalScroll(scrollState)
            .padding(horizontal = 16.dp)
            .padding(top = topBarContentTopPadding(scrollBehavior), bottom = bottomPadding),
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
                checked = AppSettings.monetColor,
                onCheckedChange = { AppSettings.updateMonetColor(it) },
                title = "莫奈取色",
                summary = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    "跟随系统壁纸对应用配色"
                } else {
                    "需要 Android 12 及以上"
                },
                enabled = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S,
                modifier = Modifier.preferenceClip(RowPosition.First),
            )
            SwitchPreference(
                checked = haptic,
                onCheckedChange = { AppSettings.updateHaptic(it) },
                title = "触感反馈",
                summary = "拖动底栏与按压卡片时振动",
                modifier = Modifier.preferenceClip(RowPosition.Middle),
            )
            // 材质档：四档平铺 + 能力降级，写盘与生效走 AppMaterialSettings
            MaterialSettingsEntries(backdrop = backdrop)
            // 排列：列数 + 行高，共同决定瀑布流的错落密度
            OptionDropdownMenu(
                entries = listOf(
                    DropdownEntry(
                        items = listOf(
                            Triple(1, "单列大卡", "1"),
                            Triple(2, "两列", "2"),
                            Triple(3, "三列", "3"),
                            Triple(4, "四列", "4"),
                            Triple(5, "五列", "5"),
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
                    2 -> "两列"
                    3 -> "三列"
                    4 -> "四列"
                    else -> "五列"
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
                modifier = Modifier.preferenceClip(RowPosition.Middle),
            )
            // 「渐进模糊样式」紧跟在材质档后面（与上游同一张卡片），无材质档时置灰
            ProgressiveBlurStyleEntry(backdrop = backdrop)
        }
        SettingsGroup(title = "数据") {
            SwitchPreference(
                checked = masterImage,
                onCheckedChange = { AppSettings.updateMasterImage(it) },
                title = "加载大图",
                summary = "列表用 1200px 长边图，关掉则用 540px 缩略图",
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
        SettingsGroup(title = "AI 翻译") {
            SwitchPreference(
                checked = AiSettings.enabled,
                onCheckedChange = { AiSettings.update(enabled = it) },
                title = "启用 AI 翻译",
                summary = "小说页可以整篇翻译；Key 只存在本机",
                modifier = Modifier.preferenceClip(RowPosition.First),
            )
            com.haooz.nexioui.basiccomponent.BasicComponent(
                title = "接口地址",
                summary = AiSettings.endpoint,
                modifier = Modifier.preferenceClip(RowPosition.Middle).clickable {
                    editingAi = "接口地址"
                    editingAiValue = AiSettings.endpoint
                },
            )
            com.haooz.nexioui.basiccomponent.BasicComponent(
                title = "API Key",
                summary = if (AiSettings.apiKey.isBlank()) "未填写" else "已填写（${AiSettings.apiKey.take(4)}…）",
                modifier = Modifier.preferenceClip(RowPosition.Middle).clickable {
                    editingAi = "API Key"
                    editingAiValue = AiSettings.apiKey
                },
            )
            com.haooz.nexioui.basiccomponent.BasicComponent(
                title = "模型",
                summary = AiSettings.model,
                modifier = Modifier.preferenceClip(RowPosition.Middle).clickable {
                    editingAi = "模型"
                    editingAiValue = AiSettings.model
                },
            )
            com.haooz.nexioui.basiccomponent.BasicComponent(
                title = "目标语言",
                summary = AiSettings.targetLang,
                modifier = Modifier.preferenceClip(RowPosition.Last).clickable {
                    editingAi = "目标语言"
                    editingAiValue = AiSettings.targetLang
                },
            )
        }

        editingAi?.let { field ->
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    androidx.compose.material3.Text(
                        text = "编辑$field",
                        color = NexioTheme.colorScheme.onSurface,
                    )
                    androidx.compose.material3.OutlinedTextField(
                        value = editingAiValue,
                        onValueChange = { editingAiValue = it },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        com.haooz.nexioui.button.FlatTextButton(
                            text = "取消",
                            onClick = { editingAi = null },
                        )
                        com.haooz.nexioui.button.FlatTextButton(
                            text = "保存",
                            onClick = {
                                when (field) {
                                    "接口地址" -> AiSettings.update(endpoint = editingAiValue.trim())
                                    "API Key" -> AiSettings.update(apiKey = editingAiValue.trim())
                                    "模型" -> AiSettings.update(model = editingAiValue.trim())
                                    else -> AiSettings.update(targetLang = editingAiValue.trim())
                                }
                                editingAi = null
                            },
                            colors = com.haooz.nexioui.button.ButtonDefaults.textButtonColorsPrimary(),
                        )
                    }
                }
            }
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
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            FlatTextButton(
                text = "取消",
                onClick = { confirmLogout = false },
                modifier = Modifier.weight(1f),
            )
            FlatTextButton(
                text = "退出",
                onClick = {
                    confirmLogout = false
                    onLogout()
                },
                colors = ButtonDefaults.textButtonColorsPrimary(),
                modifier = Modifier.weight(1f),
            )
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
