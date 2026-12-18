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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.annotation.ExperimentalCoilApi
import coil.imageLoader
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
import com.nexio.pixiv.data.AiTranslationCache
import com.nexio.pixiv.data.AppSettings
import com.nexio.pixiv.data.AuthManager
import com.nexio.pixiv.ui.components.SettingsGroup
import com.nexio.pixiv.ui.components.bottomBarContentPadding
import com.nexio.pixiv.ui.glass.AppMaterialSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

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

@OptIn(ExperimentalCoilApi::class)
@Composable
fun SettingsScreen(
    backdrop: GlassBackdrop,
    scrollBehavior: SharedScrollBehavior,
    onOpenAbout: () -> Unit,
    onLogin: () -> Unit,
    onLogout: () -> Unit,
    onSyncFavorites: () -> Unit,
    onOpenAiTranslate: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val haptic = AppSettings.haptic
    val masterImage = AppSettings.masterImage
    val columns = AppSettings.gridColumns
    val rowScale = AppSettings.gridRowScale
    val uriHandler = androidx.compose.ui.platform.LocalUriHandler.current
    var confirmLogout by remember { mutableStateOf(false) }

    // 缓存统计与清理：译文缓存 + Coil 图片缓存
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var confirmClearCache by remember { mutableStateOf(false) }
    // 账号侧过滤设置：受限模式（R-18）与 AI 展示，只有用户主动开同步时才会写
    var accountState by remember { mutableStateOf<String?>(null) }
    var syncing by remember { mutableStateOf(false) }
    fun refreshAccount() {
        if (!AuthManager.isLoggedIn) return
        scope.launch {
            val restricted = com.nexio.pixiv.data.AccountSettings.restrictedMode().getOrNull()
            val ai = com.nexio.pixiv.data.AccountSettings.showAi().getOrNull()
            accountState = if (restricted == null && ai == null) {
                "读取失败"
            } else {
                // 受限模式是账号的另一套开关，和网页「浏览与显示」不是一回事，措辞要分开
                buildString {
                    append(if (restricted == true) "受限模式开" else "受限模式关")
                    append(" · ")
                    append(if (ai == false) "账号隐藏 AI" else "账号显示 AI")
                }
            }
        }
    }
    fun pushAccountFilter() {
        if (!AuthManager.isLoggedIn) return
        scope.launch {
            syncing = true
            // AI 展示有官方接口，能真正同步；
            // R-18 / R-18G 的「浏览与显示」pixiv 只在网页版开放（官方帮助写明 App 无法变更），
            // 这里不去写受限模式，免得看起来"同步了"其实改的是另一个设置。
            com.nexio.pixiv.data.AccountSettings.setShowAi(AppSettings.showAi)
            syncing = false
            refreshAccount()
        }
    }
    LaunchedEffect(AuthManager.isLoggedIn) { if (AuthManager.isLoggedIn) refreshAccount() }
    var cacheTick by remember { mutableStateOf(0) }
    var cacheSummary by remember { mutableStateOf("统计中…") }
    LaunchedEffect(cacheTick) {
        cacheSummary = withContext(Dispatchers.IO) {
            val (count, bytes) = AiTranslationCache.stats(context)
            val disk = context.imageLoader.diskCache?.size ?: 0L
            "译文 $count 篇 ${formatBytes(bytes)} · 图片缓存 ${formatBytes(disk)}"
        }
    }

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
                checked = AppSettings.renameOnSave,
                onCheckedChange = { AppSettings.updateRenameOnSave(it) },
                title = "保存时用标题命名",
                summary = "画师 - 标题 - id_p页；关掉则用 pixiv_id_p页",
                modifier = Modifier.preferenceClip(RowPosition.Middle),
            )
            SwitchPreference(
                checked = AppSettings.r18Enabled,
                onCheckedChange = {
                    AppSettings.updateR18Enabled(it)
                    if (AppSettings.syncAccountFilter) pushAccountFilter()
                },
                title = "R-18 作品",
                summary = if (AuthManager.isLoggedIn) {
                    "允许显示 R-18 内容与 R-18 排行"
                } else {
                    "登录后可用"
                },
                enabled = AuthManager.isLoggedIn,
                modifier = Modifier.preferenceClip(RowPosition.Middle),
            )
            SwitchPreference(
                checked = AppSettings.r18gEnabled,
                onCheckedChange = {
                    AppSettings.updateR18GEnabled(it)
                    if (AppSettings.syncAccountFilter) pushAccountFilter()
                },
                title = "R-18G 作品",
                summary = "更重的分级；开启会同时打开 R-18",
                enabled = AuthManager.isLoggedIn && AppSettings.r18Enabled,
                modifier = Modifier.preferenceClip(RowPosition.Middle),
            )
            SwitchPreference(
                checked = AppSettings.showAi,
                onCheckedChange = {
                    AppSettings.updateShowAi(it)
                    if (AppSettings.syncAccountFilter) pushAccountFilter()
                },
                title = "AI 作品",
                summary = "关掉则过滤掉 AI 生成的作品",
                modifier = Modifier.preferenceClip(RowPosition.Middle),
            )
            SwitchPreference(
                checked = AppSettings.syncAccountFilter,
                onCheckedChange = { on ->
                    AppSettings.updateSyncAccountFilter(on)
                    if (on) pushAccountFilter() else refreshAccount()
                },
                title = "同步到 pixiv 账号",
                summary = when {
                    !AuthManager.isLoggedIn -> "登录后可用"
                    syncing -> "正在同步…"
                    accountState == null -> "正在读取账号设置…"
                    else -> "AI 展示会同步到账号；R-18 / R-18G 受 pixiv 限制只能网页改 · $accountState"
                },
                enabled = AuthManager.isLoggedIn,
                modifier = Modifier.preferenceClip(RowPosition.Middle),
            )
            com.haooz.nexioui.basiccomponent.BasicComponent(
                title = "pixiv 网页版浏览设置",
                summary = "R-18 / R-18G 的显示开关只能在网页端修改",
                modifier = Modifier
                    .preferenceClip(RowPosition.Middle)
                    .clickable {
                        uriHandler.openUri("https://www.pixiv.net/settings/viewing")
                    },
            )
            com.haooz.nexioui.basiccomponent.BasicComponent(
                title = "排行来源",
                summary = "pixiv.net / ranking.php",
                modifier = Modifier.preferenceClip(RowPosition.Middle),
            )
            com.haooz.nexioui.basiccomponent.BasicComponent(
                title = "清理缓存",
                summary = cacheSummary,
                modifier = Modifier.preferenceClip(RowPosition.Last).clickable { confirmClearCache = true },
            )
        }
        SettingsGroup(title = "AI") {
            com.haooz.nexioui.basiccomponent.BasicComponent(
                title = "AI 翻译",
                summary = when {
                    !AiSettings.enabled -> "未启用"
                    AiSettings.apiKey.isBlank() -> "已启用 · 还没填 API Key"
                    else -> "已启用 · ${AiSettings.model}"
                },
                modifier = Modifier.preferenceClip(RowPosition.Last).clickable { onOpenAiTranslate() },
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
        show = confirmClearCache,
        title = "清理缓存？",
        summary = "会删掉译文缓存与图片缓存，译文需要重新翻译",
        liquidGlassBackdrop = overlayDialogBackdrop(backdrop),
        onDismissRequest = { confirmClearCache = false },
    ) {
        androidx.compose.foundation.layout.Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            FlatTextButton(
                text = "取消",
                onClick = { confirmClearCache = false },
                modifier = Modifier.weight(1f),
            )
            FlatTextButton(
                text = "清理",
                onClick = {
                    confirmClearCache = false
                    scope.launch {
                        withContext(Dispatchers.IO) {
                            AiTranslationCache.clear(context)
                            context.imageLoader.memoryCache?.clear()
                            context.imageLoader.diskCache?.clear()
                        }
                        cacheTick++
                    }
                },
                colors = ButtonDefaults.textButtonColorsPrimary(),
                modifier = Modifier.weight(1f),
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

/** 字节数给人看的写法：1.2 MB / 34 KB。 */
private fun formatBytes(bytes: Long): String = when {
    bytes >= 1024L * 1024 * 1024 -> "%.1f GB".format(bytes / 1024.0 / 1024 / 1024)
    bytes >= 1024L * 1024 -> "%.1f MB".format(bytes / 1024.0 / 1024)
    bytes >= 1024L -> "%d KB".format(bytes / 1024)
    else -> "$bytes B"
}
