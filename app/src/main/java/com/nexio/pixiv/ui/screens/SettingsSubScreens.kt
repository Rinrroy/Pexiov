package com.nexio.pixiv.ui.screens

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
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
import com.haooz.nexioui.button.ButtonDefaults
import com.haooz.nexioui.button.FlatTextButton
import com.haooz.nexioui.dropdown.DropdownEntry
import com.haooz.nexioui.dropdown.DropdownItem
import com.haooz.nexioui.dropdown.OptionDropdownMenu
import com.haooz.nexioui.overlaydialog.NexioPopupHost
import com.haooz.nexioui.overlaydialog.OverlayDialog
import com.haooz.nexioui.overlaydialog.overlayDialogBackdrop
import com.haooz.nexioui.scaffold.Scaffold
import com.haooz.nexioui.textfield.TextField
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.softglass.backdrop.GlassBackdrop
import com.nexio.pixiv.R
import com.nexio.pixiv.data.AccountSettings
import com.nexio.pixiv.data.AppIconManager
import com.nexio.pixiv.data.AppIconStyle
import com.nexio.pixiv.data.AppLanguage
import com.nexio.pixiv.data.AppSettings
import com.nexio.pixiv.data.AuthManager
import com.nexio.pixiv.data.BookmarkQuick
import com.nexio.pixiv.data.ExternalOpen
import com.nexio.pixiv.data.GallerySaveOrder
import com.nexio.pixiv.data.HomeTab
import com.nexio.pixiv.data.I18n.t
import com.nexio.pixiv.data.LangSettings
import com.nexio.pixiv.data.NovelReaderSettings
import com.nexio.pixiv.data.ReaderPageAnimation
import com.nexio.pixiv.data.SystemSettings
import com.nexio.pixiv.data.ThemeMode
import com.nexio.pixiv.ui.components.NexioSubPage
import com.nexio.pixiv.ui.components.SettingsGroup
import com.nexio.pixiv.ui.components.switches.SwitchPreference
import com.nexio.pixiv.ui.glass.AppMaterialSettings
import kotlinx.coroutines.launch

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
internal fun themeModeLabel(mode: ThemeMode): String = t(
    when (mode) {
        ThemeMode.SYSTEM -> R.string.follow_system
        ThemeMode.LIGHT -> R.string.light
        ThemeMode.DARK -> R.string.dark
    },
)

/** 外观：主题模式、语言、材质与排列（材质另开一页，带底栏预览）。 */
@Composable
internal fun AppearanceSettingsScreen(
    onBack: () -> Unit,
    onOpenMaterial: () -> Unit = {},
) {
    val context = LocalContext.current
    val columns = AppSettings.gridColumns
    val rowScale = AppSettings.gridRowScale
    SettingsSubScaffold(
        title = t(R.string.appearance),
        onBack = onBack,
        recordKey = listOf(
            AppSettings.themeMode,
            AppSettings.monetColor,
            columns,
            rowScale,
            AppMaterialSettings.level,
            AppMaterialSettings.trueProgressiveBlur,
            AppSettings.appIcon,
        ),
    ) { backdrop ->
        SettingsGroup(title = t(R.string.theme_language)) {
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
                title = t(R.string.theme_mode),
                renderInRootScaffold = false,
                liquidGlassBackdrop = backdrop,
                modifier = Modifier.preferenceClip(RowPosition.First),
            )
            OptionDropdownMenu(
                entries = listOf(
                    DropdownEntry(
                        items = AppLanguage.entries.map { lang ->
                            DropdownItem(
                                text = t(lang.label),
                                selected = LangSettings.current == lang,
                                onClick = {
                                    LangSettings.select(context.applicationContext, lang)
                                },
                            )
                        },
                    ),
                ),
                title = t(R.string.language),
                renderInRootScaffold = false,
                liquidGlassBackdrop = backdrop,
                modifier = Modifier.preferenceClip(RowPosition.Middle),
            )
            SwitchPreference(
                checked = AppSettings.monetColor,
                onCheckedChange = { AppSettings.updateMonetColor(it) },
                title = t(R.string.monet_colors),
                summary = t(R.string.wallpaper_color_hint),
                modifier = Modifier.preferenceClip(RowPosition.Last),
            )
        }
        SettingsGroup(title = t(R.string.material)) {
            val materialLocked = !AppMaterialSettings.isMaterialSelectable()
            val softTierAvailable = AppMaterialSettings.isGlassCapable()
            ArrowPreference(
                title = t(R.string.app_material_effect),
                summary = when {
                    materialLocked -> t(R.string.material_unsupported)
                    !softTierAvailable -> t(R.string.material_frosted_only)
                    else -> AppMaterialSettings.labelOf(AppMaterialSettings.level)
                },
                onClick = onOpenMaterial,
                modifier = Modifier.preferenceClip(RowPosition.First),
            )
            BlurStyleEntryPage(backdrop = backdrop)
        }
        SettingsGroup(title = t(R.string.settings_grid)) {
            OptionDropdownMenu(
                entries = listOf(
                    DropdownEntry(
                        items = listOf(
                            "1" to t(R.string.single_column_large_cards),
                            "2" to t(R.string.two_columns),
                            "3" to t(R.string.three_columns),
                            "4" to t(R.string.four_columns),
                            "5" to t(R.string.five_columns),
                        ).map { (value, name) ->
                            DropdownItem(
                                text = name,
                                selected = value == columns.toString(),
                                onClick = { AppSettings.updateGridColumns(value.toInt()) },
                            )
                        },
                    ),
                ),
                title = t(R.string.grid_columns),
                renderInRootScaffold = false,
                liquidGlassBackdrop = backdrop,
                modifier = Modifier.preferenceClip(RowPosition.First),
            )
            OptionDropdownMenu(
                entries = listOf(
                    DropdownEntry(
                        items = listOf(
                            "0" to t(R.string.tight),
                            "1" to t(R.string.standard),
                            "2" to t(R.string.loose),
                        ).map { (value, name) ->
                            DropdownItem(
                                text = name,
                                selected = value == rowScale.toString(),
                                onClick = { AppSettings.updateGridRowScale(value.toInt()) },
                            )
                        },
                    ),
                ),
                title = t(R.string.row_height),
                renderInRootScaffold = false,
                liquidGlassBackdrop = backdrop,
                modifier = Modifier.preferenceClip(RowPosition.Last),
            )
        }
        SettingsGroup(title = t(R.string.app_icon)) {
            val currentIcon = AppIconManager.current()
            OptionDropdownMenu(
                entries = listOf(
                    DropdownEntry(
                        items = AppIconStyle.entries.map { style ->
                            DropdownItem(
                                text = t(style.label),
                                selected = currentIcon == style,
                                onClick = {
                                    val changed = AppIconManager.apply(context, style)
                                    Toast.makeText(
                                        context,
                                        t(if (changed) R.string.app_icon_changed else R.string.app_icon_failed),
                                        Toast.LENGTH_SHORT,
                                    ).show()
                                },
                            )
                        },
                    ),
                ),
                title = t(R.string.app_icon),
                renderInRootScaffold = false,
                liquidGlassBackdrop = backdrop,
                modifier = Modifier.preferenceClip(RowPosition.Single),
            )
        }
    }
}

@Composable
internal fun StartupSettingsScreen(onBack: () -> Unit, onOpenGuide: () -> Unit) {
    SettingsSubScaffold(
        title = t(R.string.startup_controls),
        onBack = onBack,
        recordKey = listOf(AppSettings.startTab, AppSettings.haptic, AppSettings.searchBackToHome, AppSettings.disablePredictiveBack),
    ) { backdrop ->
        SettingsGroup(title = t(R.string.settings_start)) {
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
                title = t(R.string.start_page),
                summary = t(R.string.applies_next_launch),
                renderInRootScaffold = false,
                liquidGlassBackdrop = backdrop,
                modifier = Modifier.preferenceClip(RowPosition.First),
            )
            ArrowPreference(
                title = t(R.string.setup_guide),
                onClick = onOpenGuide,
                modifier = Modifier.preferenceClip(RowPosition.Last),
            )
        }
        SettingsGroup(title = t(R.string.settings_gestures)) {
            SwitchPreference(
                checked = AppSettings.haptic,
                onCheckedChange = { AppSettings.updateHaptic(it) },
                title = t(R.string.haptic_feedback),
                summary = t(R.string.haptics_summary),
                modifier = Modifier.preferenceClip(RowPosition.First),
            )
            SwitchPreference(
                checked = AppSettings.searchBackToHome,
                onCheckedChange = { AppSettings.updateSearchBackToHome(it) },
                title = t(R.string.search_back_to_home),
                summary = t(R.string.search_back_to_home_summary),
                modifier = Modifier.preferenceClip(RowPosition.Middle),
            )
            SwitchPreference(
                checked = AppSettings.disablePredictiveBack,
                onCheckedChange = { AppSettings.updateDisablePredictiveBack(it) },
                title = t(R.string.turn_off_predictive_back),
                summary = t(R.string.no_follow_finger_preview_when),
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
                result?.isSuccess == true -> t(R.string.browsing_settings_synced)
                else -> {
                    val why = result?.exceptionOrNull()?.message
                    if (why.isNullOrBlank()) t(R.string.sync_settings_failed) else t(R.string.sync_settings_error).format(why)
                }
            }
            Toast.makeText(context, text, Toast.LENGTH_SHORT).show()
        }
    }
    SettingsSubScaffold(
        title = t(R.string.browsing_content),
        onBack = onBack,
        recordKey = listOf(
            AppSettings.r18Enabled,
            AppSettings.r18gEnabled,
            AppSettings.r18Scope,
            AppSettings.showAi,
            AppSettings.masterImage,
            AppSettings.detailDefaultExpanded,
            AppSettings.detailCommentsCollapsed,
            AppSettings.bookmarkQuickAction,
            AppSettings.localFeaturesEnabled,
            AppSettings.localSeriesEnabled,
            AppSettings.bookmarkSkipLocal,
            AppSettings.favoritesHideLocal,
            AppSettings.bookmarkHideSyncLocal,
            AppSettings.hideLocalHistory,
            AppSettings.longPressBookmark,
            AppSettings.readMode,
            NovelReaderSettings.style.pageAnimation,
        ),
    ) { backdrop ->
        SettingsGroup(title = t(R.string.settings_filters)) {
            SwitchPreference(
                checked = AppSettings.r18Enabled,
                onCheckedChange = {
                    AppSettings.updateR18Enabled(it)
                    // 关 R-18 会连带关掉 R-18G，一起同步到账号
                    pushViewingRestrict()
                },
                title = t(R.string.r_18_works),
                summary = if (AuthManager.isLoggedIn) {
                    t(R.string.allow_r_18_content_r)
                } else {
                    t(R.string.sign_first_view)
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
                title = t(R.string.r_18g_works),
                summary = t(R.string.one_level_above_r_18),
                enabled = AuthManager.isLoggedIn && AppSettings.r18Enabled,
                modifier = Modifier.preferenceClip(RowPosition.Middle),
            )
            OptionDropdownMenu(
                entries = listOf(
                    DropdownEntry(
                        items = com.nexio.pixiv.data.R18Scope.entries.map { scope ->
                            DropdownItem(
                                text = scope.label(),
                                selected = AppSettings.r18Scope == scope.id,
                                onClick = { AppSettings.updateR18Scope(scope.id) },
                            )
                        },
                    ),
                ),
                title = t(R.string.r18_restriction),
                renderInRootScaffold = false,
                liquidGlassBackdrop = backdrop,
                modifier = Modifier.preferenceClip(RowPosition.Middle),
            )
            SwitchPreference(
                checked = AppSettings.showAi,
                onCheckedChange = {
                    AppSettings.updateShowAi(it)
                    // 不用开关：AI 展示直接同步到账号
                    pushShowAi()
                },
                title = t(R.string.ai_works),
                summary = t(R.string.turn_off_filter_out_ai),
                modifier = Modifier.preferenceClip(RowPosition.Middle),
            )
            ArrowPreference(
                title = t(R.string.pixiv_web_browsing_settings),
                onClick = {
                    ExternalOpen.open(context, "https://www.pixiv.net/settings/viewing")
                },
                modifier = Modifier.preferenceClip(RowPosition.Last),
            )
        }
        SettingsGroup(title = t(R.string.browse)) {
            SwitchPreference(
                checked = AppSettings.masterImage,
                onCheckedChange = { AppSettings.updateMasterImage(it) },
                title = t(R.string.load_larger_images),
                summary = t(R.string.lists_load_1200px_long_edge),
                modifier = Modifier.preferenceClip(RowPosition.First),
            )
            SwitchPreference(
                checked = AppSettings.topBarScrollToTop,
                onCheckedChange = AppSettings::updateTopBarScrollToTop,
                title = t(R.string.top_bar_scroll_to_top),
                modifier = Modifier.preferenceClip(RowPosition.Middle),
            )
            SwitchPreference(
                checked = AppSettings.detailDefaultExpanded,
                onCheckedChange = { AppSettings.updateDetailDefaultExpanded(it) },
                title = t(R.string.expand_details_by_default),
                summary = t(R.string.local_ui_0041),
                modifier = Modifier.preferenceClip(RowPosition.Middle),
            )
            SwitchPreference(
                checked = AppSettings.detailCommentsCollapsed,
                onCheckedChange = { AppSettings.updateDetailCommentsCollapsed(it) },
                title = t(R.string.collapse_comments_by_default),
                modifier = Modifier.preferenceClip(RowPosition.Last),
            )
        }
        SettingsGroup(title = t(R.string.viewing_reading_group)) {
            OptionDropdownMenu(
                entries = listOf(
                    DropdownEntry(
                        items = listOf(
                            "0" to t(R.string.viewing_mode_paged),
                            "1" to t(R.string.viewing_mode_scroll),
                        ).map { (value, name) ->
                            DropdownItem(
                                text = name,
                                selected = value == AppSettings.readMode.toString(),
                                onClick = { AppSettings.updateReadMode(value.toInt()) },
                            )
                        },
                    ),
                ),
                title = t(R.string.viewing_mode),
                renderInRootScaffold = false,
                liquidGlassBackdrop = backdrop,
                modifier = Modifier.preferenceClip(RowPosition.First),
            )
            OptionDropdownMenu(
                entries = listOf(
                    DropdownEntry(
                        items = listOf(
                            "0" to t(R.string.novel_page_paged),
                            "1" to t(R.string.novel_page_scroll),
                        ).map { (value, name) ->
                            DropdownItem(
                                text = name,
                                selected = (value == "1") == (NovelReaderSettings.style.pageAnimation == ReaderPageAnimation.SCROLL),
                                onClick = {
                                    NovelReaderSettings.update {
                                        it.copy(
                                            pageAnimation = if (value == "1") {
                                                ReaderPageAnimation.SCROLL
                                            } else {
                                                ReaderPageAnimation.SLIDE
                                            },
                                        )
                                    }
                                },
                            )
                        },
                    ),
                ),
                title = t(R.string.novel_page_mode),
                renderInRootScaffold = false,
                liquidGlassBackdrop = backdrop,
                modifier = Modifier.preferenceClip(RowPosition.Last),
            )
        }
        SettingsGroup(title = t(R.string.bookmark_button)) {
            // 关闭本地功能后「本地喜欢」不再可用，列表里隐藏，实际动作按公开收藏（pixiv 云端收藏）处理。
            val quickOptions = if (AppSettings.localFeaturesEnabled) {
                BookmarkQuick.all
            } else {
                BookmarkQuick.all - BookmarkQuick.DEFAULT
            }
            OptionDropdownMenu(
                entries = listOf(
                    DropdownEntry(
                        items = quickOptions.map { value ->
                            DropdownItem(
                                text = bookmarkQuickLabel(value),
                                selected = AppSettings.effectiveBookmarkQuickAction == value,
                                onClick = { AppSettings.updateBookmarkQuickAction(value) },
                            )
                        },
                    ),
                ),
                title = t(R.string.bookmark_quick_action),
                renderInRootScaffold = false,
                liquidGlassBackdrop = backdrop,
                modifier = Modifier.preferenceClip(RowPosition.First),
            )
            SwitchPreference(
                checked = AppSettings.longPressBookmark,
                onCheckedChange = { AppSettings.updateLongPressBookmark(it) },
                title = t(R.string.long_press_bookmark),
                summary = t(R.string.long_press_bookmark_summary),
                modifier = Modifier.preferenceClip(RowPosition.Last),
            )
        }
        SettingsGroup(title = t(R.string.local_features_group)) {
            // 总开关关掉后，下面这些本地相关选项都按「不走本地」生效，这里也不再展开。
            val localEnabled = AppSettings.localFeaturesEnabled
            val localRows = if (localEnabled) 6 else 1
            SwitchPreference(
                checked = localEnabled,
                onCheckedChange = { AppSettings.updateLocalFeaturesEnabled(it) },
                title = t(R.string.local_features),
                summary = t(R.string.local_features_summary),
                modifier = Modifier.preferenceClip(rowPositionOf(0, localRows)),
            )
            if (localEnabled) {
                SwitchPreference(
                    checked = AppSettings.localSeriesEnabled,
                    onCheckedChange = { AppSettings.updateLocalSeriesEnabled(it) },
                    title = t(R.string.local_series_enabled),
                    summary = t(R.string.local_series_enabled_summary),
                    modifier = Modifier.preferenceClip(rowPositionOf(1, localRows)),
                )
                SwitchPreference(
                    checked = AppSettings.bookmarkSkipLocal,
                    onCheckedChange = { AppSettings.updateBookmarkSkipLocal(it) },
                    title = t(R.string.bookmark_skip_local),
                    summary = t(R.string.bookmark_skip_local_summary),
                    modifier = Modifier.preferenceClip(rowPositionOf(2, localRows)),
                )
                SwitchPreference(
                    checked = AppSettings.favoritesHideLocal,
                    onCheckedChange = { AppSettings.updateFavoritesHideLocal(it) },
                    title = t(R.string.favorites_hide_local),
                    summary = t(R.string.favorites_hide_local_summary),
                    modifier = Modifier.preferenceClip(rowPositionOf(3, localRows)),
                )
                SwitchPreference(
                    checked = AppSettings.bookmarkHideSyncLocal,
                    onCheckedChange = { AppSettings.updateBookmarkHideSyncLocal(it) },
                    title = t(R.string.bookmark_hide_sync_local),
                    summary = t(R.string.bookmark_hide_sync_local_summary),
                    modifier = Modifier.preferenceClip(rowPositionOf(4, localRows)),
                )
                SwitchPreference(
                    checked = AppSettings.hideLocalHistory,
                    onCheckedChange = { AppSettings.updateHideLocalHistory(it) },
                    title = t(R.string.hide_local_history),
                    summary = t(R.string.hide_local_history_summary),
                    modifier = Modifier.preferenceClip(rowPositionOf(5, localRows)),
                )
            }
        }
    }
}

/** 动态：显示哪些标签（好P友 / 最新）与动态页列数。 */
@Composable
internal fun DynamicSettingsScreen(onBack: () -> Unit) {
    val columns = AppSettings.feedColumns
    SettingsSubScaffold(
        title = t(R.string.feed),
        onBack = onBack,
        recordKey = listOf(
            AppSettings.feedShowShelf,
            AppSettings.feedShowUsers,
            AppSettings.feedShowNew,
            columns,
            AppSettings.feedNovelFirst,
        ),
    ) { backdrop ->
        SettingsGroup(title = t(R.string.feed_tabs)) {
            SwitchPreference(
                checked = AppSettings.feedShowShelf,
                onCheckedChange = { AppSettings.updateFeedShowShelf(it) },
                title = t(R.string.followed_series_list),
                summary = t(R.string.series_tab_summary),
                modifier = Modifier.preferenceClip(RowPosition.First),
            )
            SwitchPreference(
                checked = AppSettings.feedShowUsers,
                onCheckedChange = { AppSettings.updateFeedShowUsers(it) },
                title = t(R.string.my_pixiv),
                summary = t(R.string.new_works_from_my_pixiv),
                modifier = Modifier.preferenceClip(RowPosition.Middle),
            )
            SwitchPreference(
                checked = AppSettings.feedShowNew,
                onCheckedChange = { AppSettings.updateFeedShowNew(it) },
                title = t(R.string.label_new),
                summary = t(R.string.new_works_summary),
                modifier = Modifier.preferenceClip(RowPosition.Last),
            )
        }
        SettingsGroup(title = t(R.string.feed_layout)) {
            OptionDropdownMenu(
                entries = listOf(
                    DropdownEntry(
                        items = listOf(
                            "1" to t(R.string.single_column),
                            "2" to t(R.string.two_columns),
                            "3" to t(R.string.three_columns),
                            "4" to t(R.string.four_columns),
                        ).map { (value, name) ->
                            DropdownItem(
                                text = name,
                                selected = value == columns.toString(),
                                onClick = { AppSettings.updateFeedColumns(value.toInt()) },
                            )
                        },
                    ),
                ),
                title = t(R.string.feed_columns),
                renderInRootScaffold = false,
                liquidGlassBackdrop = backdrop,
                modifier = Modifier.preferenceClip(RowPosition.First),
            )
            OptionDropdownMenu(
                entries = listOf(
                    DropdownEntry(
                        items = listOf(
                            false to t(R.string.feed_kind_order_default),
                            true to t(R.string.feed_kind_order_novel_first),
                        ).map { (novelFirst, label) ->
                            DropdownItem(
                                text = label,
                                selected = AppSettings.feedNovelFirst == novelFirst,
                                onClick = { AppSettings.updateFeedNovelFirst(novelFirst) },
                            )
                        },
                    ),
                ),
                title = t(R.string.feed_kind_order),
                renderInRootScaffold = false,
                liquidGlassBackdrop = backdrop,
                modifier = Modifier.preferenceClip(RowPosition.Last),
            )
        }
    }
}

/** 保存设置：命名、相册位置与顺序、分类文件夹，以及喜欢 / 下载联动开关。 */
@Composable
internal fun StorageSettingsScreen(onBack: () -> Unit) {
    val folder = AppSettings.galleryFolder
    var editFolder by remember { mutableStateOf(false) }
    SettingsSubScaffold(
        title = t(R.string.local_ui_0014),
        onBack = onBack,
        recordKey = listOf(
            AppSettings.renameOnSave,
            AppSettings.saveOrder,
            AppSettings.saveByType,
            folder,
            AppSettings.autoFollowOnLike,
            AppSettings.autoDownloadOnLike,
            AppSettings.autoLikeOnDownload,
        ),
    ) { backdrop ->
        SettingsGroup(title = t(R.string.settings_files)) {
            SwitchPreference(
                checked = AppSettings.renameOnSave,
                onCheckedChange = { AppSettings.updateRenameOnSave(it) },
                title = t(R.string.use_title_saved_file_names),
                summary = t(R.string.saves_as_artist_title_id),
                modifier = Modifier.preferenceClip(RowPosition.First),
            )
            SwitchPreference(
                checked = AppSettings.saveByType,
                onCheckedChange = { AppSettings.updateSaveByType(it) },
                title = t(R.string.sort_into_folders_by_type),
                summary = t(R.string.save_by_type_summary),
                modifier = Modifier.preferenceClip(RowPosition.Last),
            )
        }
        SettingsGroup(title = t(R.string.settings_album)) {
            ArrowPreference(
                title = t(R.string.gallery_save_location),
                summary = "Pictures/$folder",
                onClick = { editFolder = true },
                modifier = Modifier.preferenceClip(RowPosition.First),
            )
            OptionDropdownMenu(
                entries = listOf(
                    DropdownEntry(
                        items = listOf(
                            GallerySaveOrder.PAGE_ORDER to t(R.string.forward_matches_app_page_order),
                            GallerySaveOrder.REVERSE to t(R.string.reverse_last_page_first),
                        ).map { (value, label) ->
                            DropdownItem(
                                text = label,
                                selected = AppSettings.saveOrder == value,
                                onClick = { AppSettings.updateSaveOrder(value) },
                            )
                        },
                    ),
                ),
                title = t(R.string.gallery_save_order),
                summary = if (AppSettings.saveOrder == GallerySaveOrder.PAGE_ORDER) {
                    t(R.string.first_page_top_when_gallery)
                } else {
                    t(R.string.last_page_top_when_gallery)
                },
                renderInRootScaffold = false,
                liquidGlassBackdrop = backdrop,
                modifier = Modifier.preferenceClip(RowPosition.Last),
            )
        }
        SettingsGroup(title = t(R.string.like_download_actions)) {
            SwitchPreference(
                checked = AppSettings.autoFollowOnLike,
                onCheckedChange = { AppSettings.updateAutoFollowOnLike(it) },
                title = t(R.string.auto_follow_artist_on_like),
                summary = t(R.string.auto_follow_artist_on_like_summary),
                modifier = Modifier.preferenceClip(RowPosition.First),
            )
            SwitchPreference(
                checked = AppSettings.autoDownloadOnLike,
                onCheckedChange = { AppSettings.updateAutoDownloadOnLike(it) },
                title = t(R.string.auto_download_on_like),
                summary = t(R.string.auto_download_on_like_summary),
                modifier = Modifier.preferenceClip(RowPosition.Middle),
            )
            SwitchPreference(
                checked = AppSettings.autoLikeOnDownload,
                onCheckedChange = { AppSettings.updateAutoLikeOnDownload(it) },
                title = t(R.string.auto_like_on_download),
                summary = t(R.string.auto_like_on_download_summary),
                modifier = Modifier.preferenceClip(RowPosition.Last),
            )
        }
        if (editFolder) {
            GalleryFolderDialog(folder, backdrop) { editFolder = false }
        }
    }
}

/** 输入相册保存位置：Pictures 下的相对目录；保存时按 [SaveFileName.galleryFolder] 规范化。 */
@Composable
private fun GalleryFolderDialog(folder: String, backdrop: GlassBackdrop, onDismiss: () -> Unit) {
    var draft by remember(folder) { mutableStateOf(folder) }
    OverlayDialog(
        show = true,
        title = t(R.string.gallery_save_location),
        summary = t(R.string.gallery_save_location_hint),
        liquidGlassBackdrop = overlayDialogBackdrop(backdrop),
        onDismissRequest = onDismiss,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            TextField(
                value = draft,
                onValueChange = { draft = it.take(120) },
                label = "Pictures/",
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                FlatTextButton(text = t(R.string.cancel), onClick = onDismiss, modifier = Modifier.weight(1f))
                FlatTextButton(
                    text = t(R.string.save),
                    onClick = {
                        AppSettings.updateGalleryFolder(draft)
                        onDismiss()
                    },
                    colors = ButtonDefaults.textButtonColorsPrimary(),
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

/** 外部链接与跳转：划词菜单、响应外链与默认打开设置。 */
@Composable
internal fun LinkSettingsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    SettingsSubScaffold(
        title = t(R.string.links_opening),
        onBack = onBack,
        recordKey = listOf(AppSettings.linkProcessText, AppSettings.linkHandleExternal),
    ) { _ ->
        SettingsGroup(title = t(R.string.external_links)) {
            SwitchPreference(
                checked = AppSettings.linkProcessText,
                onCheckedChange = { AppSettings.updateLinkProcessText(it) },
                title = t(R.string.show_open_with_pexiov_text),
                summary = t(R.string.selection_menu_hint),
                modifier = Modifier.preferenceClip(RowPosition.First),
            )
            SwitchPreference(
                checked = AppSettings.linkHandleExternal,
                onCheckedChange = { AppSettings.updateLinkHandleExternal(it) },
                title = t(R.string.handle_external_pixiv_links),
                summary = t(R.string.links_pixiv_fanbox_pixiv_me),
                modifier = Modifier.preferenceClip(RowPosition.Last),
            )
        }
        SettingsGroup(title = t(R.string.settings_system)) {
            ArrowPreference(
                title = t(R.string.default_app_pixiv_links),
                summary = t(R.string.default_links_hint),
                onClick = {
                    SystemSettings.openAppLinkSettings(context.applicationContext)
                },
                modifier = Modifier.preferenceClip(RowPosition.Single),
            )
        }
    }
}

/** 收藏按钮快捷动作的显示名。 */
internal fun bookmarkQuickLabel(value: Int): String = when (value) {
    BookmarkQuick.PUBLIC -> t(R.string.bookmark_publicly)
    BookmarkQuick.PRIVATE -> t(R.string.bookmark_privately)
    BookmarkQuick.REMOVE -> t(R.string.remove_bookmark)
    else -> t(R.string.default_tap_toggle_bookmark)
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
                        text = t(R.string.default_style),
                        selected = defaultStyle,
                        onClick = { AppMaterialSettings.persistProgressiveBlurStyle(true) },
                    ),
                    DropdownItem(
                        text = t(R.string.coui_style),
                        selected = !defaultStyle,
                        onClick = { AppMaterialSettings.persistProgressiveBlurStyle(false) },
                    ),
                ),
            ),
        ),
        title = t(R.string.progressive_blur_style),
        summary = if (blurDisabled) t(R.string.blur_unavailable) else null,
        enabled = !blurDisabled,
        renderInRootScaffold = false,
        liquidGlassBackdrop = backdrop,
        modifier = Modifier.preferenceClip(RowPosition.Last),
    )
}
