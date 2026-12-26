package com.nexio.pixiv.ui.screens

import android.os.Build
import android.widget.Toast
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.haooz.nexioui.arrowpreference.ArrowPreference
import com.haooz.nexioui.basiccomponent.BasicComponent
import com.haooz.nexioui.divider.HorizontalDivider
import com.haooz.nexioui.dropdown.DropdownEntry
import com.haooz.nexioui.dropdown.DropdownItem
import com.haooz.nexioui.dropdown.OptionDropdownMenu
import com.haooz.nexioui.overlaydialog.NexioPopupHost
import com.haooz.nexioui.scaffold.Scaffold
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.softglass.backdrop.GlassBackdrop
import com.nexio.pixiv.data.AccountSettings
import com.nexio.pixiv.data.AppLanguage
import com.nexio.pixiv.data.AppSettings
import com.nexio.pixiv.data.AuthManager
import com.nexio.pixiv.data.BookmarkQuick
import com.nexio.pixiv.data.CacheStore
import com.nexio.pixiv.data.ExternalOpen
import com.nexio.pixiv.data.GoogleAuth
import com.nexio.pixiv.data.GoogleAuthState
import com.nexio.pixiv.data.HomeTab
import com.nexio.pixiv.data.I18n.t
import com.nexio.pixiv.data.LangSettings
import com.nexio.pixiv.data.SystemSettings
import com.nexio.pixiv.data.ThemeMode
import com.nexio.pixiv.data.cacheSizeLabel
import com.nexio.pixiv.ui.components.NexioSubPage
import com.nexio.pixiv.ui.components.SettingsGroup
import com.nexio.pixiv.ui.components.switches.SwitchPreference
import com.nexio.pixiv.ui.glass.AppMaterialSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 设置子页统一骨架：NexioSubPage + 本页自己的 popupHost，下拉菜单挂在页面里；
 * 页内所有玻璃组件 / 下拉面板都采 [NexioSubPage] 透出的同一份顶层采样源。
 */
@Composable
internal fun SettingsSubScaffold(
    title: String,
    onBack: () -> Unit,
    recordKey: Any? = null,
    scrollable: Boolean = true,
    hasSmallTitle: Boolean = true,
    content: @Composable ColumnScope.(backdrop: GlassBackdrop) -> Unit,
) {
    val dark = NexioTheme.isDark
    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = Color.Transparent,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        popupHost = { NexioPopupHost() },
    ) { _ ->
        NexioSubPage(title = title, onBack = onBack, recordKey = Pair(recordKey, dark)) { behavior, backdrop, _ ->
            PreferenceBody(behavior, scrollable = scrollable, hasSmallTitle = hasSmallTitle) { content(backdrop) }
        }
    }
}

/** 主题模式在界面上的名字。 */
private fun themeModeLabel(mode: ThemeMode): String = t(
    when (mode) {
        ThemeMode.SYSTEM -> "跟随系统"
        ThemeMode.LIGHT -> "浅色"
        ThemeMode.DARK -> "深色"
    },
)

/** 外观：主题模式、语言、材质与排列（材质另开一页，带底栏预览）、启动与操作。 */
@Composable
internal fun AppearanceSettingsScreen(
    onBack: () -> Unit,
    onOpenGuide: () -> Unit,
    onOpenMaterial: () -> Unit = {},
) {
    val context = LocalContext.current
    val columns = AppSettings.gridColumns
    val rowScale = AppSettings.gridRowScale
    SettingsSubScaffold(
        title = t("外观"),
        onBack = onBack,
        recordKey = listOf(
            AppSettings.themeMode,
            AppSettings.monetColor,
            AppSettings.haptic,
            AppSettings.startTab,
            columns,
            rowScale,
            AppMaterialSettings.level,
            AppMaterialSettings.trueProgressiveBlur,
            AppSettings.disablePredictiveBack,
        ),
    ) { backdrop ->
        SettingsGroup(title = t("主题与语言")) {
            OptionDropdownMenu(
                entries = listOf(
                    DropdownEntry(
                        items = ThemeMode.entries.map { mode ->
                            DropdownItem(
                                text = themeModeLabel(mode),
                                selected = AppSettings.themeMode == mode,
                                onClick = { AppSettings.updateThemeMode(mode) },
                            )
                        },
                    ),
                ),
                title = t("主题模式"),
                summary = themeModeLabel(AppSettings.themeMode),
                renderInRootScaffold = false,
                liquidGlassBackdrop = backdrop,
                modifier = Modifier.preferenceClip(RowPosition.First),
            )
            OptionDropdownMenu(
                entries = listOf(
                    DropdownEntry(
                        items = AppLanguage.entries.map { lang ->
                            DropdownItem(
                                text = lang.nativeLabel,
                                selected = LangSettings.current == lang,
                                onClick = {
                                    LangSettings.select(context.applicationContext, lang)
                                },
                            )
                        },
                    ),
                ),
                title = t("语言"),
                summary = LangSettings.current.nativeLabel,
                renderInRootScaffold = false,
                liquidGlassBackdrop = backdrop,
                modifier = Modifier.preferenceClip(RowPosition.Middle),
            )
            SwitchPreference(
                checked = AppSettings.monetColor,
                onCheckedChange = { AppSettings.updateMonetColor(it) },
                title = t("莫奈取色"),
                summary = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    "跟着系统壁纸取色，Android 12 以上才会动"
                } else {
                    "需要 Android 12 及以上"
                },
                enabled = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S,
                modifier = Modifier.preferenceClip(RowPosition.Last),
            )
        }
        SettingsGroup(title = t("材质与排列")) {
            val materialLocked = !AppMaterialSettings.isMaterialSelectable()
            val softTierAvailable = AppMaterialSettings.isGlassCapable()
            ArrowPreference(
                title = t("应用材质效果"),
                summary = when {
                    materialLocked -> "当前系统版本不支持其他效果"
                    !softTierAvailable -> "当前系统版本仅支持清透磨砂"
                    else -> AppMaterialSettings.labelOf(AppMaterialSettings.level)
                },
                onClick = onOpenMaterial,
                modifier = Modifier.preferenceClip(RowPosition.First),
            )
            BlurStyleEntryPage(backdrop = backdrop)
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
                title = t("排列列数"),
                summary = when (columns) {
                    1 -> "单列大卡"
                    2 -> "两列"
                    3 -> "三列"
                    4 -> "四列"
                    else -> "五列"
                },
                renderInRootScaffold = false,
                liquidGlassBackdrop = backdrop,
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
                title = t("排列行高"),
                summary = when (rowScale) {
                    0 -> "紧凑"
                    2 -> "宽松"
                    else -> "标准"
                },
                renderInRootScaffold = false,
                liquidGlassBackdrop = backdrop,
                modifier = Modifier.preferenceClip(RowPosition.Last),
            )
        }
        SettingsGroup(title = t("启动与操作")) {
            SwitchPreference(
                checked = AppSettings.haptic,
                onCheckedChange = { AppSettings.updateHaptic(it) },
                title = t("触感反馈"),
                summary = t("拖底栏、按卡片的时候轻轻震一下喵"),
                modifier = Modifier.preferenceClip(RowPosition.First),
            )
            SwitchPreference(
                checked = AppSettings.disablePredictiveBack,
                onCheckedChange = { AppSettings.updateDisablePredictiveBack(it) },
                title = t("关闭预测性返回"),
                summary = t("返回时不再跟手预览页面；返回键和侧滑照常可用喵"),
                modifier = Modifier.preferenceClip(RowPosition.Middle),
            )
            OptionDropdownMenu(
                entries = listOf(
                    DropdownEntry(
                        items = HomeTab.entries.map { page ->
                            DropdownItem(
                                text = t(page.label),
                                selected = page == AppSettings.startTab,
                                onClick = { AppSettings.updateStartTab(page) },
                            )
                        },
                    ),
                ),
                title = t("默认启动页"),
                summary = t("下次启动时生效喵"),
                renderInRootScaffold = false,
                liquidGlassBackdrop = backdrop,
                modifier = Modifier.preferenceClip(RowPosition.Middle),
            )
            ArrowPreference(
                title = t("使用引导"),
                summary = t("重选启动页，顺便练练收藏手势喵"),
                onClick = onOpenGuide,
                modifier = Modifier.preferenceClip(RowPosition.Last),
            )
        }
    }
}

/** 浏览与内容：内容过滤、图片加载与详情页默认展开。 */
@Composable
internal fun BrowseSettingsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    /** AI 展示走 App API 的 ai-show-settings，和网页同一套设置，直接写。 */
    fun pushShowAi() {
        if (!AuthManager.isLoggedIn) return
        scope.launch {
            AccountSettings.setShowAi(AppSettings.showAi)
        }
    }
    /** R-18 / R-18G 开关也一样同步到账号的浏览设置（user_x_restrict：0 隐藏 / 1 显示 R-18 / 2 连 R-18G 也显示）。 */
    fun pushViewingRestrict() {
        if (!AuthManager.isLoggedIn) return
        val level = when {
            AppSettings.r18gEnabled -> 2
            AppSettings.r18Enabled -> 1
            else -> 0
        }
        scope.launch {
            val result = runCatching { AccountSettings.setViewingRestrict(level) }.getOrNull()
            val text = when {
                result?.isSuccess == true -> "已同步到账号的浏览设置喵"
                else -> {
                    val why = result?.exceptionOrNull()?.message
                    if (why.isNullOrBlank()) "账号浏览设置没同步，晚点再试喵" else "账号浏览设置没同步：$why"
                }
            }
            Toast.makeText(context, text, Toast.LENGTH_SHORT).show()
        }
    }
    SettingsSubScaffold(
        title = t("浏览与内容"),
        onBack = onBack,
        recordKey = listOf(
            AppSettings.r18Enabled,
            AppSettings.r18gEnabled,
            AppSettings.showAi,
            AppSettings.masterImage,
            AppSettings.detailDefaultExpanded,
            AppSettings.bookmarkQuickAction,
        ),
    ) { backdrop ->
        SettingsGroup(title = t("内容过滤")) {
            SwitchPreference(
                checked = AppSettings.r18Enabled,
                onCheckedChange = {
                    AppSettings.updateR18Enabled(it)
                    // 关 R-18 会连带关掉 R-18G，一起同步到账号
                    pushViewingRestrict()
                },
                title = t("R-18 作品"),
                summary = if (AuthManager.isLoggedIn) {
                    "允许显示 R-18 内容和 R-18 排行，切换会同步到账号的浏览设置喵"
                } else {
                    "先登录才有得看喵"
                },
                enabled = AuthManager.isLoggedIn,
                modifier = Modifier.preferenceClip(RowPosition.First),
            )
            SwitchPreference(
                checked = AppSettings.r18gEnabled,
                onCheckedChange = {
                    AppSettings.updateR18GEnabled(it)
                    pushViewingRestrict()
                },
                title = t("R-18G 作品"),
                summary = t("比 R-18 更重一档，打开会顺手把 R-18 也开上，同样同步到账号喵"),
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
                title = t("AI 作品"),
                summary = t("关掉就把 AI 生成的家伙筛掉"),
                modifier = Modifier.preferenceClip(RowPosition.Last),
            )
        }
        SettingsGroup(title = t("收藏按钮")) {
            OptionDropdownMenu(
                entries = listOf(
                    DropdownEntry(
                        items = BookmarkQuick.all.map { value ->
                            DropdownItem(
                                text = bookmarkQuickLabel(value),
                                selected = AppSettings.bookmarkQuickAction == value,
                                onClick = { AppSettings.updateBookmarkQuickAction(value) },
                            )
                        },
                    ),
                ),
                title = t("点按收藏按钮的快捷动作"),
                summary = bookmarkQuickLabel(AppSettings.bookmarkQuickAction),
                renderInRootScaffold = false,
                liquidGlassBackdrop = backdrop,
                modifier = Modifier.preferenceClip(RowPosition.Single),
            )
        }
        SettingsGroup(title = t("浏览")) {
            SwitchPreference(
                checked = AppSettings.masterImage,
                onCheckedChange = { AppSettings.updateMasterImage(it) },
                title = t("加载大图"),
                summary = t("列表用 1200px 的长边大图，关掉就退回 540px 小图喵～"),
                modifier = Modifier.preferenceClip(RowPosition.First),
            )
            SwitchPreference(
                checked = AppSettings.detailDefaultExpanded,
                onCheckedChange = { AppSettings.updateDetailDefaultExpanded(it) },
                title = t("详情页默认展开"),
                summary = t("进作品详情就把标签和简介摊开，不用再点「展开」喵"),
                modifier = Modifier.preferenceClip(RowPosition.Middle),
            )
            ArrowPreference(
                title = t("pixiv 网页版浏览设置"),
                summary = t("和上面的 R-18 / R-18G 开关是账号里的同一份设置，点了打开网页版喵"),
                onClick = {
                    ExternalOpen.open(context, "https://www.pixiv.net/settings/viewing")
                },
                modifier = Modifier.preferenceClip(RowPosition.Middle),
            )
            BasicComponent(
                title = t("排行来源"),
                summary = t("pixiv.net 的 ranking.php 呀"),
                modifier = Modifier.preferenceClip(RowPosition.Last),
            )
        }
    }
}

/** 动态：显示哪些标签（好P友 / 最新）与动态页列数。 */
@Composable
internal fun DynamicSettingsScreen(onBack: () -> Unit) {
    val columns = AppSettings.feedColumns
    SettingsSubScaffold(
        title = t("动态"),
        onBack = onBack,
        recordKey = listOf(AppSettings.feedShowShelf, AppSettings.feedShowUsers, AppSettings.feedShowNew, columns),
    ) { backdrop ->
        SettingsGroup(title = t("动态页标签")) {
            SwitchPreference(
                checked = AppSettings.feedShowShelf,
                onCheckedChange = { AppSettings.updateFeedShowShelf(it) },
                title = t("追更列表"),
                summary = t("追的漫画和小说连载有没有新篇，关掉就不显示这一栏喵"),
                modifier = Modifier.preferenceClip(RowPosition.First),
            )
            SwitchPreference(
                checked = AppSettings.feedShowUsers,
                onCheckedChange = { AppSettings.updateFeedShowUsers(it) },
                title = t("好P友"),
                summary = t("好P友（互关好友）的新作品，关掉就不显示这一栏喵"),
                modifier = Modifier.preferenceClip(RowPosition.Middle),
            )
            SwitchPreference(
                checked = AppSettings.feedShowNew,
                onCheckedChange = { AppSettings.updateFeedShowNew(it) },
                title = t("最新"),
                summary = t("全站最新投稿的插画、漫画和小说，关掉就不显示这一栏喵"),
                modifier = Modifier.preferenceClip(RowPosition.Last),
            )
        }
        SettingsGroup(title = t("动态页排列")) {
            OptionDropdownMenu(
                entries = listOf(
                    DropdownEntry(
                        items = listOf(
                            "1" to "单列",
                            "2" to "两列",
                            "3" to "三列",
                            "4" to "四列",
                        ).map { (value, name) ->
                            DropdownItem(
                                text = name,
                                selected = value == columns.toString(),
                                onClick = { AppSettings.updateFeedColumns(value.toInt()) },
                            )
                        },
                    ),
                ),
                title = t("动态页列数"),
                summary = when (columns) {
                    2 -> "两列"
                    3 -> "三列"
                    4 -> "四列"
                    else -> "单列"
                },
                renderInRootScaffold = false,
                liquidGlassBackdrop = backdrop,
                modifier = Modifier.preferenceClip(RowPosition.First),
            )
        }
    }
}

/** 保存与缓存：命名、分类文件夹与缓存管理入口。 */
@Composable
internal fun StorageSettingsScreen(onBack: () -> Unit, onOpenCache: () -> Unit) {
    val context = LocalContext.current
    var cacheSummary by remember { mutableStateOf(t("正在数喵…")) }
    val googleState by GoogleAuth.state.collectAsState()
    // 缓存页清完会 bump revision，回到这里时摘要跟着刷新
    LaunchedEffect(CacheStore.revision) {
        val report = withContext(Dispatchers.IO) {
            CacheStore.scan(context.applicationContext)
        }
        cacheSummary = "${cacheSizeLabel(report.totalBytes)} · ${t("点进去按分类清理喵")}"
    }
    SettingsSubScaffold(
        title = t("保存与缓存"),
        onBack = onBack,
        recordKey = listOf(
            AppSettings.renameOnSave,
            AppSettings.saveByType,
            AppSettings.driveAutoUpload,
            googleState,
            cacheSummary,
        ),
    ) { _ ->
        SettingsGroup(title = t("保存")) {
            SwitchPreference(
                checked = AppSettings.renameOnSave,
                onCheckedChange = { AppSettings.updateRenameOnSave(it) },
                title = t("保存时用标题命名"),
                summary = t("存成 画师 - 标题 - id_p页，关掉只剩 pixiv_id_p页 哦"),
                modifier = Modifier.preferenceClip(RowPosition.First),
            )
            SwitchPreference(
                checked = AppSettings.saveByType,
                onCheckedChange = { AppSettings.updateSaveByType(it) },
                title = t("按类型分文件夹"),
                summary = t("插画、漫画各自归到同名子文件夹，小说进 小说 那一格，找起来方便喵"),
                modifier = Modifier.preferenceClip(RowPosition.Last),
            )
        }
        SettingsGroup(title = t("谷歌云盘")) {
            when (val drive = googleState) {
                GoogleAuthState.Unconfigured -> {
                    SwitchPreference(
                        checked = false,
                        onCheckedChange = {},
                        enabled = false,
                        title = t("连接到谷歌云盘"),
                        summary = bookmarkText(
                            "这个版本没内置 Google 登录配置，云盘上传用不了喵",
                            "這個版本沒內建 Google 登入設定，雲盤上傳用不了喵",
                            "This build has no Google sign-in client configured, so Drive upload is unavailable.",
                            "このビルドには Google ログイン設定が組み込まれていないため、Drive へのアップロードは使えません。",
                        ),
                        modifier = Modifier.preferenceClip(RowPosition.Single),
                    )
                }
                is GoogleAuthState.Connected -> {
                    ArrowPreference(
                        title = t("断开谷歌云盘"),
                        summary = (if (drive.email.isBlank()) {
                            t("已连接谷歌云盘")
                        } else {
                            "${drive.email} · ${t("已连接谷歌云盘")}"
                        }) + " · " + t("点这里断开并撤销授权喵"),
                        onClick = { GoogleAuth.disconnect() },
                        modifier = Modifier.preferenceClip(RowPosition.First),
                    )
                    HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                    SwitchPreference(
                        checked = AppSettings.driveAutoUpload,
                        onCheckedChange = { AppSettings.updateDriveAutoUpload(it) },
                        title = t("保存后自动上传到谷歌云盘"),
                        summary = bookmarkText(
                            "原图、动图 GIF、小说 TXT 存好后自动传一份到 我的云端硬盘 / Pexiov / 类型目录喵",
                            "原圖、動圖 GIF、小說 TXT 存好後自動傳一份到 我的雲端硬碟 / Pexiov / 類型目錄喵",
                            "After saving, upload a copy to My Drive / Pexiov / type folder.",
                            "保存した原画・GIF・小説TXTを マイドライブ / Pexiov / 種類フォルダ に自動アップロードします。",
                        ),
                        modifier = Modifier.preferenceClip(RowPosition.Last),
                    )
                }
                else -> {
                    val connecting = drive is GoogleAuthState.Connecting
                    val summary = when (drive) {
                        is GoogleAuthState.Connecting ->
                            t("在浏览器里选好谷歌账号并点允许，回到这里就连接好了喵")
                        is GoogleAuthState.Failed -> drive.message
                        else -> t("用浏览器登录谷歌账号，只授权 Pexiov 自己上传的文件喵")
                    }
                    val title = when {
                        connecting -> t("等待浏览器授权…")
                        drive is GoogleAuthState.Failed -> t("重新连接谷歌云盘")
                        else -> t("连接谷歌云盘")
                    }
                    ArrowPreference(
                        title = title,
                        summary = summary,
                        onClick = { GoogleAuth.authorize(context) },
                        modifier = Modifier.preferenceClip(RowPosition.Single),
                    )
                }
            }
        }
        SettingsGroup(title = t("缓存")) {
            ArrowPreference(
                title = t("缓存管理"),
                summary = cacheSummary,
                onClick = onOpenCache,
                modifier = Modifier.preferenceClip(RowPosition.Single),
            )
        }
    }
}

/** 外部链接与跳转：划词菜单、响应外链与默认打开设置。 */
@Composable
internal fun LinkSettingsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    SettingsSubScaffold(
        title = t("外部链接与跳转"),
        onBack = onBack,
        recordKey = listOf(AppSettings.linkProcessText, AppSettings.linkHandleExternal),
    ) { _ ->
        SettingsGroup(title = t("外部链接")) {
            SwitchPreference(
                checked = AppSettings.linkProcessText,
                onCheckedChange = { AppSettings.updateLinkProcessText(it) },
                title = t("划词菜单显示「用 Pexiov 打开」"),
                summary = t("在别的应用里长按选中 pixiv 链接或 PID 时，菜单里会冒出这个入口喵"),
                modifier = Modifier.preferenceClip(RowPosition.First),
            )
            SwitchPreference(
                checked = AppSettings.linkHandleExternal,
                onCheckedChange = { AppSettings.updateLinkHandleExternal(it) },
                title = t("响应外部 pixiv 链接"),
                summary = t("从浏览器点到 pixiv、FANBOX、pixiv.me、pixivision 的链接，直接钻进应用里打开喵"),
                modifier = Modifier.preferenceClip(RowPosition.Middle),
            )
            ArrowPreference(
                title = t("默认打开 pixiv 链接"),
                summary = t("得去系统「默认打开 → 添加链接」里勾上 Pexiov 的域名哦，不然点网页链接会先跑浏览器"),
                onClick = {
                    SystemSettings.openAppLinkSettings(context.applicationContext)
                },
                modifier = Modifier.preferenceClip(RowPosition.Last),
            )
        }
    }
}

/** 收藏按钮快捷动作的显示名。 */
internal fun bookmarkQuickLabel(value: Int): String = when (value) {
    BookmarkQuick.PUBLIC -> t("点按直接收藏为公开")
    BookmarkQuick.PRIVATE -> t("点按直接收藏为私密")
    BookmarkQuick.REMOVE -> t("点按直接取消收藏")
    else -> t("默认（点按切换星标）")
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
                        text = t("默认样式"),
                        selected = defaultStyle,
                        onClick = { AppMaterialSettings.persistProgressiveBlurStyle(true) },
                    ),
                    DropdownItem(
                        text = t("COUI 样式"),
                        selected = !defaultStyle,
                        onClick = { AppMaterialSettings.persistProgressiveBlurStyle(false) },
                    ),
                ),
            ),
        ),
        title = t("渐进模糊样式"),
        summary = if (blurDisabled) "无材质档下不可用" else if (defaultStyle) "默认样式" else "COUI 样式",
        enabled = !blurDisabled,
        renderInRootScaffold = false,
        liquidGlassBackdrop = backdrop,
        modifier = Modifier.preferenceClip(RowPosition.Middle),
    )
}
