package com.nexio.pixiv.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import coil.annotation.ExperimentalCoilApi
import coil.imageLoader
import com.haooz.nexioui.arrowpreference.ArrowPreference
import com.haooz.nexioui.button.ButtonDefaults
import com.haooz.nexioui.button.FlatTextButton
import com.haooz.nexioui.card.Card
import com.haooz.nexioui.dropdown.DropdownEntry
import com.haooz.nexioui.dropdown.DropdownItem
import com.haooz.nexioui.dropdown.OptionDropdownMenu
import com.haooz.nexioui.icon.NexioIcons
import com.haooz.nexioui.icon.basic.Check
import com.haooz.nexioui.icon.extended.ChevronBackward
import com.haooz.nexioui.icon.extended.ChevronForward
import com.haooz.nexioui.iconbutton.IconButton
import com.haooz.nexioui.overlaydialog.OverlayDialog
import com.haooz.nexioui.overlaydialog.overlayDialogBackdrop
import com.haooz.nexioui.progressiveblurtopbar.ProgressiveBlurTopBar
import com.haooz.nexioui.scrolledge.scrollEdge
import com.haooz.nexioui.smalltitle.SmallTitle
import com.haooz.nexioui.switchpreference.SwitchPreference
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.nexioui.topappbar.CollapsibleTopAppBar
import com.haooz.nexioui.topappbar.collapsibleTopInset
import com.haooz.nexioui.topappbar.topBarContentTopPadding
import com.haooz.nexioui.topbarmaterial.rememberTopBarMaterialState
import com.haooz.softglass.backdrop.GlassBackdrop
import com.haooz.softglass.backdrop.backdrops.layerBackdrop
import com.haooz.softglass.shape.ContinuousRoundedRectangle
import com.haooz.softglass.shape.continuousClip
import com.nexio.pixiv.data.AiSettings
import com.nexio.pixiv.data.AiTranslationCache
import com.nexio.pixiv.data.AppHttp
import com.nexio.pixiv.data.AppSettings
import com.nexio.pixiv.data.AuthManager
import com.nexio.pixiv.data.FollowNotify
import com.nexio.pixiv.data.HomeTab
import com.nexio.pixiv.data.I18n.t
import com.nexio.pixiv.ui.components.DetailPageBackdrop
import com.nexio.pixiv.ui.components.SettingsGroup
import com.nexio.pixiv.ui.components.documentTopBarBlurHeight
import com.nexio.pixiv.ui.glass.AppMaterialSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 设置（二级页）：外观 / 数据 / AI / 关于。
 *
 * 先把页面骨架立起来，设置项随后一组一组搬过来。
 */
@OptIn(ExperimentalCoilApi::class)
@Composable
fun SettingsPage(
    onBack: () -> Unit,
    onOpenAiTranslate: () -> Unit = {},
    onOpenNetwork: () -> Unit,
    onOpenGuide: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val haptic = AppSettings.haptic
    val masterImage = AppSettings.masterImage
    val columns = AppSettings.gridColumns
    val rowScale = AppSettings.gridRowScale
    val context = LocalContext.current
    val uriHandler = androidx.compose.ui.platform.LocalUriHandler.current
    val scope = rememberCoroutineScope()
    var confirmClearCache by remember { mutableStateOf(false) }
    var cacheTick by remember { mutableIntStateOf(0) }
    var cacheSummary by remember { mutableStateOf("统计中…") }
    val notifyPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { /* 拒绝也不拦：开关照留，系统里再打开通知即可 */ }
    LaunchedEffect(Unit) { FollowNotify.load(context.applicationContext) }
    LaunchedEffect(cacheTick) {
        cacheSummary = withContext(Dispatchers.IO) {
            val (count, bytes) = AiTranslationCache.stats(context)
            val disk = context.imageLoader.diskCache?.size ?: 0L
            "译文 $count 篇 ${formatBytes(bytes)} · 图片缓存 ${formatBytes(disk)}"
        }
    }
    /** AI 展示走 App API 的 ai-show-settings，和网页同一套设置，直接写。 */
    fun pushShowAi() {
        if (!AuthManager.isLoggedIn) return
        scope.launch {
            com.nexio.pixiv.data.AccountSettings.setShowAi(AppSettings.showAi)
        }
    }
    val scrollState = rememberScrollState()
    // 选项弹层自己的采样层：只录一层纯色底，绝不录页面内容，
    // 这样 OptionDropdownMenu 的玻璃面板既能浮起来，也不会在 content 采样子树里递归。
    val menuBand = com.haooz.softglass.backdrop.backdrops.rememberLayerBackdrop()

    // 选项弹层要宿主：二级页自己起一个 popupHost，否则 OptionDropdownMenu 点开什么都不出
    com.haooz.nexioui.scaffold.Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = androidx.compose.ui.graphics.Color.Transparent,
        contentWindowInsets = androidx.compose.foundation.layout.WindowInsets(0, 0, 0, 0),
        popupHost = { com.haooz.nexioui.overlaydialog.NexioPopupHost() },
    ) {
        DetailPageBackdrop(
            modifier = Modifier.fillMaxSize(),
            headerBlur = { scrollBehavior, backdrop ->
                val material = rememberTopBarMaterialState(scrollBehavior)
                ProgressiveBlurTopBar(
                    backdrop = backdrop,
                    height = documentTopBarBlurHeight(),
                    tintIntensity = 0.12f,
                    blurAlpha = 1f,
                    maskAlpha = { 1f },
                    modifier = Modifier.align(Alignment.TopCenter),
                ) {
                    CollapsibleTopAppBar(
                        title = com.nexio.pixiv.data.I18n.t("设置"),
                        largeTitle = "设置",
                        showLargeTitle = true,
                        titleModifier = Modifier.padding(horizontal = 56.dp),
                        scrollBehavior = scrollBehavior,
                        materialState = material,
                        startAction = { backdropAlpha, shadowAlpha ->
                            IconButton(
                                onClick = onBack,
                                backdrop = backdrop,
                                icon = NexioIcons.ChevronBackward,
                                contentDescription = "返回",
                                performHapticFeedback = false,
                                iconSize = 25.dp,
                                iconOffset = DpOffset(x = (-2).dp, y = 0.dp),
                                backdropAlpha = backdropAlpha,
                                shadowAlpha = shadowAlpha,
                            )
                        },
                    )
                }
            },
            content = { scrollBehavior, backdrop ->
                Box(modifier = Modifier.fillMaxSize()) {
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .layerBackdrop(
                                menuBand,
                                recordKey = NexioTheme.isDark,
                            ),
                    ) {
                        Box(Modifier.matchParentSize().background(NexioTheme.colorScheme.surface))
                    }
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .scrollEdge(scrollState, scrollBehavior)
                            .collapsibleTopInset(scrollBehavior)
                            .nestedScroll(scrollBehavior.nestedScrollConnection)
                            .verticalScroll(scrollState)
                            .padding(horizontal = 16.dp)
                            .padding(top = topBarContentTopPadding(scrollBehavior), bottom = 32.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        SettingsGroup(title = com.nexio.pixiv.data.I18n.t("外观")) {
                            OptionDropdownMenu(
                                entries = listOf(
                                    DropdownEntry(
                                        items = com.nexio.pixiv.data.AppLanguage.entries.map { lang ->
                                            DropdownItem(
                                                text = lang.nativeLabel,
                                                selected = com.nexio.pixiv.data.LangSettings.current == lang,
                                                onClick = {
                                                    com.nexio.pixiv.data.LangSettings.select(
                                                        context.applicationContext,
                                                        lang,
                                                    )
                                                },
                                            )
                                        },
                                    ),
                                ),
                                title = com.nexio.pixiv.data.I18n.t("语言"),
                                summary = com.nexio.pixiv.data.LangSettings.current.nativeLabel,
                                liquidGlassBackdrop = menuBand,
                                modifier = Modifier.preferenceClip(RowPosition.First),
                            )
                            OptionDropdownMenu(
                                entry = DropdownEntry(
                                    items = HomeTab.entries.map { page ->
                                        DropdownItem(
                                            text = t(page.label),
                                            selected = page == AppSettings.startTab,
                                            onClick = { AppSettings.updateStartTab(page) },
                                        )
                                    },
                                ),
                                title = t("默认启动页"),
                                summary = t("下次启动时生效喵"),
                                liquidGlassBackdrop = menuBand,
                                modifier = Modifier.preferenceClip(RowPosition.Middle),
                            )
                            ArrowPreference(
                                title = t("使用引导"),
                                summary = t("重选启动页，顺便练练收藏手势喵"),
                                onClick = onOpenGuide,
                                modifier = Modifier.preferenceClip(RowPosition.Middle),
                            )
                            SwitchPreference(
                                checked = AppSettings.monetColor,
                                onCheckedChange = { AppSettings.updateMonetColor(it) },
                                title = com.nexio.pixiv.data.I18n.t("莫奈取色"),
                                summary = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                    "跟着系统壁纸取色，Android 12 以上才会动"
                                } else {
                                    "需要 Android 12 及以上"
                                },
                                enabled = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S,
                                modifier = Modifier.preferenceClip(RowPosition.Middle),
                            )
                            SwitchPreference(
                                checked = haptic,
                                onCheckedChange = { AppSettings.updateHaptic(it) },
                                title = com.nexio.pixiv.data.I18n.t("触感反馈"),
                                summary = com.nexio.pixiv.data.I18n.t("拖底栏、按卡片的时候轻轻震一下喵"),
                                modifier = Modifier.preferenceClip(RowPosition.Middle),
                            )
                            // 材质档：四档平铺 + 能力降级，写盘与生效走 AppMaterialSettings
                            MaterialEntriesPage(backdrop = menuBand)
                            OptionDropdownMenu(
                                entries = listOf(
                                    DropdownEntry(
                                        items = listOf(
                                            "1" to "单列大卡",
                                            "2" to "两列",
                                            "3" to "三列",
                                            "4" to "四列",
                                            "5" to "五列",
                                        ).map { (value, name) ->
                                            DropdownItem(
                                                text = name,
                                                selected = value == columns.toString(),
                                                onClick = { AppSettings.updateGridColumns(value.toInt()) },
                                            )
                                        },
                                    ),
                                ),
                                title = com.nexio.pixiv.data.I18n.t("排列列数"),
                                summary = when (columns) {
                                    1 -> "单列大卡"
                                    2 -> "两列"
                                    3 -> "三列"
                                    4 -> "四列"
                                    else -> "五列"
                                },
                                liquidGlassBackdrop = menuBand,
                                modifier = Modifier.preferenceClip(RowPosition.Middle),
                            )
                            OptionDropdownMenu(
                                entries = listOf(
                                    DropdownEntry(
                                        items = listOf("0" to "紧凑", "1" to "标准", "2" to "宽松").map { (value, name) ->
                                            DropdownItem(
                                                text = name,
                                                selected = value == rowScale.toString(),
                                                onClick = { AppSettings.updateGridRowScale(value.toInt()) },
                                            )
                                        },
                                    ),
                                ),
                                title = com.nexio.pixiv.data.I18n.t("排列行高"),
                                summary = when (rowScale) {
                                    0 -> "紧凑"
                                    2 -> "宽松"
                                    else -> "标准"
                                },
                                liquidGlassBackdrop = menuBand,
                                modifier = Modifier.preferenceClip(RowPosition.Middle),
                            )
                            BlurStyleEntryPage(backdrop = menuBand)
                        }
                        SettingsGroup(title = com.nexio.pixiv.data.I18n.t("数据")) {
                            ArrowPreference(
                                title = t("网络"),
                                summary = t(if (AppHttp.directEnabled) "ECH 直连已开启 · 网络自检" else "免代理直连与网络自检"),
                                onClick = onOpenNetwork,
                                modifier = Modifier.preferenceClip(RowPosition.First),
                            )
                            SwitchPreference(
                                checked = AppSettings.autoUpdateCheck,
                                onCheckedChange = AppSettings::updateAutoCheck,
                                title = t("打开应用时检查更新"),
                                summary = t("有新版再提醒，点下载才会取回安装包喵"),
                                modifier = Modifier.preferenceClip(RowPosition.Middle),
                            )
                            SwitchPreference(
                                checked = masterImage,
                                onCheckedChange = { AppSettings.updateMasterImage(it) },
                                title = com.nexio.pixiv.data.I18n.t("加载大图"),
                                summary = com.nexio.pixiv.data.I18n.t("列表用 1200px 的长边大图，关掉就退回 540px 小图喵～"),
                                modifier = Modifier.preferenceClip(RowPosition.Middle),
                            )
                            SwitchPreference(
                                checked = AppSettings.renameOnSave,
                                onCheckedChange = { AppSettings.updateRenameOnSave(it) },
                                title = com.nexio.pixiv.data.I18n.t("保存时用标题命名"),
                                summary = com.nexio.pixiv.data.I18n.t("存成 画师 - 标题 - id_p页，关掉只剩 pixiv_id_p页 哦"),
                                modifier = Modifier.preferenceClip(RowPosition.Middle),
                            )
                            SwitchPreference(
                                checked = AppSettings.saveByType,
                                onCheckedChange = { AppSettings.updateSaveByType(it) },
                                title = com.nexio.pixiv.data.I18n.t("按类型分文件夹"),
                                summary = com.nexio.pixiv.data.I18n.t("插画、漫画各自归到同名子文件夹，小说进 小说 那一格，找起来方便喵"),
                                modifier = Modifier.preferenceClip(RowPosition.Middle),
                            )
                            SwitchPreference(
                                checked = FollowNotify.enabled,
                                onCheckedChange = { on ->
                                    if (on) {
                                        val granted = ContextCompat.checkSelfPermission(
                                            context,
                                            Manifest.permission.POST_NOTIFICATIONS,
                                        ) == PackageManager.PERMISSION_GRANTED
                                        if (!granted) {
                                            notifyPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                                        }
                                    }
                                    FollowNotify.setEnabled(context.applicationContext, on)
                                },
                                title = com.nexio.pixiv.data.I18n.t("关注新作提醒"),
                                summary = if (AuthManager.isLoggedIn) {
                                    "后台每半小时悄悄看一眼关注的画师，有新作才叫你喵"
                                } else {
                                    "登录之后才能替你盯着喵"
                                },
                                enabled = AuthManager.isLoggedIn,
                                modifier = Modifier.preferenceClip(RowPosition.Middle),
                            )
                            SwitchPreference(
                                checked = AppSettings.r18Enabled,
                                onCheckedChange = { AppSettings.updateR18Enabled(it) },
                                title = com.nexio.pixiv.data.I18n.t("R-18 作品"),
                                summary = if (AuthManager.isLoggedIn) {
                                    "允许显示 R-18 内容和 R-18 排行喵"
                                } else {
                                    "先登录才有得看喵"
                                },
                                enabled = AuthManager.isLoggedIn,
                                modifier = Modifier.preferenceClip(RowPosition.Middle),
                            )
                            SwitchPreference(
                                checked = AppSettings.r18gEnabled,
                                onCheckedChange = { AppSettings.updateR18GEnabled(it) },
                                title = com.nexio.pixiv.data.I18n.t("R-18G 作品"),
                                summary = com.nexio.pixiv.data.I18n.t("比 R-18 更重一档，打开会顺手把 R-18 也开上喵"),
                                enabled = AuthManager.isLoggedIn && AppSettings.r18Enabled,
                                modifier = Modifier.preferenceClip(RowPosition.Middle),
                            )
                            SwitchPreference(
                                checked = AppSettings.showAi,
                                onCheckedChange = {
                                    AppSettings.updateShowAi(it)
                                    // 不用开关：AI 展示直接同步到账号
                                    pushShowAi()
                                },
                                title = com.nexio.pixiv.data.I18n.t("AI 作品"),
                                summary = com.nexio.pixiv.data.I18n.t("关掉就把 AI 生成的家伙筛掉"),
                                modifier = Modifier.preferenceClip(RowPosition.Middle),
                            )
                            ArrowPreference(
                                title = com.nexio.pixiv.data.I18n.t("pixiv 网页版浏览设置"),
                                summary = com.nexio.pixiv.data.I18n.t("这两个开关只认网页端喵，点了会带你去改"),
                                onClick = {
                                    com.nexio.pixiv.data.ExternalOpen.open(
                                        context,
                                        "https://www.pixiv.net/settings/viewing",
                                    )
                                },
                                modifier = Modifier.preferenceClip(RowPosition.Middle),
                            )
                            com.haooz.nexioui.basiccomponent.BasicComponent(
                                title = com.nexio.pixiv.data.I18n.t("排行来源"),
                                summary = com.nexio.pixiv.data.I18n.t("pixiv.net 的 ranking.php 呀"),
                                modifier = Modifier.preferenceClip(RowPosition.Middle),
                            )
                            com.haooz.nexioui.basiccomponent.BasicComponent(
                                title = com.nexio.pixiv.data.I18n.t("清理缓存"),
                                summary = cacheSummary,
                                modifier = Modifier.preferenceClip(RowPosition.Last).clickable { confirmClearCache = true },
                            )
                        }
                        SettingsGroup(title = com.nexio.pixiv.data.I18n.t("外部链接与跳转")) {
                            SwitchPreference(
                                checked = AppSettings.linkProcessText,
                                onCheckedChange = { AppSettings.updateLinkProcessText(it) },
                                title = com.nexio.pixiv.data.I18n.t("划词菜单显示「用 Pexiov 打开」"),
                                summary = com.nexio.pixiv.data.I18n.t("在别的应用里长按选中 pixiv 链接或 PID 时，菜单里会冒出这个入口喵"),
                                modifier = Modifier.preferenceClip(RowPosition.First),
                            )
                            SwitchPreference(
                                checked = AppSettings.linkHandleExternal,
                                onCheckedChange = { AppSettings.updateLinkHandleExternal(it) },
                                title = com.nexio.pixiv.data.I18n.t("响应外部 pixiv 链接"),
                                summary = com.nexio.pixiv.data.I18n.t("从浏览器点到 pixiv、pixiv.me、pixivision 的链接，直接钻进应用里打开喵"),
                                modifier = Modifier.preferenceClip(RowPosition.Middle),
                            )
                            ArrowPreference(
                                title = com.nexio.pixiv.data.I18n.t("默认打开 pixiv 链接"),
                                summary = com.nexio.pixiv.data.I18n.t("得去系统「默认打开 → 添加链接」里勾上 Pexiov 的域名哦，不然点网页链接会先跑浏览器"),
                                onClick = {
                                    com.nexio.pixiv.data.SystemSettings.openAppLinkSettings(
                                        context.applicationContext,
                                    )
                                },
                                modifier = Modifier.preferenceClip(RowPosition.Last),
                            )
                        }
                        SettingsGroup(title = com.nexio.pixiv.data.I18n.t("AI")) {
                            com.haooz.nexioui.basiccomponent.BasicComponent(
                                title = com.nexio.pixiv.data.I18n.t("AI 翻译"),
                                summary = when {
                                    !AiSettings.enabled -> "未启用 · ${AiSettings.engineLabel}"
                                    !AiSettings.isReady() -> "${AiSettings.engineLabel} · 配置未完成"
                                    else -> "${AiSettings.engineLabel} · ${AiSettings.model}"
                                },
                                modifier = Modifier.preferenceClip(RowPosition.Last).clickable { onOpenAiTranslate() },
                            )
                        }
                    }
                }

                OverlayDialog(
                    show = confirmClearCache,
                    title = com.nexio.pixiv.data.I18n.t("清理缓存？"),
                    summary = com.nexio.pixiv.data.I18n.t("会删掉译文缓存与图片缓存，译文需要重新翻译"),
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
                            text = com.nexio.pixiv.data.I18n.t("取消"),
                            onClick = { confirmClearCache = false },
                            modifier = Modifier.weight(1f),
                        )
                        FlatTextButton(
                            text = com.nexio.pixiv.data.I18n.t("清理"),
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
            },
            overlay = { _, _ -> },
        )
    }
}

/**
 * 材质档入口：柔光 / 液态 / 清透磨砂 / 无材质四项平铺（不收二级菜单）。
 * 缺 AGSL 着色时玻璃两档不出现；本机只支持磨砂时 summary 给出原因；
 * 写盘走 [AppMaterialSettings.persistAndApply]（字符串键 + 能力降级 + NexioMaterial 同步）。
 */
@Composable
private fun MaterialEntriesPage(backdrop: GlassBackdrop) {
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
        title = com.nexio.pixiv.data.I18n.t("应用材质效果"),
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
private fun BlurStyleEntryPage(backdrop: GlassBackdrop) {
    val defaultStyle = AppMaterialSettings.trueProgressiveBlur
    val blurDisabled = AppMaterialSettings.isNoneTier()
    OptionDropdownMenu(
        entries = listOf(
            DropdownEntry(
                items = listOf(
                    DropdownItem(
                        text = com.nexio.pixiv.data.I18n.t("默认样式"),
                        selected = defaultStyle,
                        onClick = { AppMaterialSettings.persistProgressiveBlurStyle(true) },
                    ),
                    DropdownItem(
                        text = com.nexio.pixiv.data.I18n.t("COUI 样式"),
                        selected = !defaultStyle,
                        onClick = { AppMaterialSettings.persistProgressiveBlurStyle(false) },
                    ),
                ),
            ),
        ),
        title = com.nexio.pixiv.data.I18n.t("渐进模糊样式"),
        summary = if (blurDisabled) "无材质档下不可用" else if (defaultStyle) "默认样式" else "COUI 样式",
        enabled = !blurDisabled,
        liquidGlassBackdrop = backdrop,
        modifier = Modifier.preferenceClip(RowPosition.Last),
    )
}

/** 字节数给人看的写法：1.2 MB / 34 KB。 */
private fun formatBytes(bytes: Long): String = when {
    bytes >= 1024L * 1024 * 1024 -> "%.1f GB".format(bytes / 1024.0 / 1024 / 1024)
    bytes >= 1024L * 1024 -> "%.1f MB".format(bytes / 1024.0 / 1024)
    bytes >= 1024L -> "%d KB".format(bytes / 1024)
    else -> "$bytes B"
}
