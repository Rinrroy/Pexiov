package com.nexio.pixiv.data

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** 主题模式：跟随系统 / 固定浅色 / 固定深色。 */
enum class ThemeMode(val id: String) {
    SYSTEM("system"),
    LIGHT("light"),
    DARK("dark"),
    ;

    /** 按主题模式把系统深浅换成实际是否深色。 */
    fun isDark(systemDark: Boolean): Boolean = when (this) {
        SYSTEM -> systemDark
        LIGHT -> false
        DARK -> true
    }

    companion object {
        fun fromId(id: String?): ThemeMode = entries.firstOrNull { it.id == id } ?: SYSTEM
    }
}

/** 冷启动时 [AppSettings] 还没 init：直接从偏好读主题模式（窗口底色、冷启动遮罩用）。 */
fun themeModeFromPrefs(context: Context): ThemeMode {
    val prefs = context.getSharedPreferences(PrefsKeys.FILE_SETTINGS, Context.MODE_PRIVATE)
    return ThemeMode.fromId(prefs.getString(PrefsKeys.THEME_MODE, null))
}

/** 全局开关（持久化）。 */
object AppSettings {
    private lateinit var prefs: SharedPreferences

    var startTab by mutableStateOf(HomeTab.RECOMMEND)
        private set
    internal var guideState by mutableStateOf(GuideState.PENDING)
        private set

    fun updateStartTab(value: HomeTab) {
        startTab = value
        persistString(PrefsKeys.START_TAB, value.id)
    }

    internal fun completeGuide() {
        persistString(PrefsKeys.GUIDE_STATE, GuideState.COMPLETE.name)
        guideState = GuideState.COMPLETE
    }

    var autoUpdateCheck by mutableStateOf(true)
        private set

    fun updateAutoCheck(enabled: Boolean) {
        persistBoolean(PrefsKeys.AUTO_UPDATE_CHECK, enabled)
        autoUpdateCheck = enabled
    }

    /** 发现新版本时弹出更新提醒（关掉后只在更新页里看到新版本）。 */
    var updateReminder by mutableStateOf(true)
        private set

    fun updateUpdateReminder(enabled: Boolean) {
        persistBoolean(PrefsKeys.UPDATE_REMINDER, enabled)
        updateReminder = enabled
    }

    var masterImage by mutableStateOf(false)
    var haptic by mutableStateOf(true)
    /** 三态过滤：R-18 与 R-18G 是「允许显示」，默认都关；AI 是「显示 AI 作品」，默认开。 */
    var r18Enabled by mutableStateOf(false)
    var r18gEnabled by mutableStateOf(false)
    var showAi by mutableStateOf(true)
    /** 1 = 单列大卡；2 ~ 5 = 非对称瀑布流列数。 */
    var gridColumns by mutableStateOf(2)
    /** 瀑布流格子的行高系数：0 紧凑 / 1 标准 / 2 宽松。 */
    var gridRowScale by mutableStateOf(1)
    /** 动态页自己的列数：1 = 单列，2–4 = 多列（与排列列数分开）。 */
    var feedColumns by mutableStateOf(1)
    /** 动态页是否显示「好P友」标签。 */
    var feedShowUsers by mutableStateOf(true)
        private set
    /** 动态页是否显示「最新」标签。 */
    var feedShowNew by mutableStateOf(true)
        private set
    /** 动态页是否显示「追更列表」标签。 */
    var feedShowShelf by mutableStateOf(true)
        private set
    /** 瀑布流卡片长按进入批量选择模式（默认关，在设置里开启）。 */
    var bulkLongPress by mutableStateOf(false)
        private set
    /** 长按批量操作可选的动作。 */
    var bulkActionFavorite by mutableStateOf(true)
        private set
    var bulkActionPrivate by mutableStateOf(true)
        private set
    var bulkActionDownload by mutableStateOf(true)
        private set
    /** 搜索时的最低收藏数筛选，0 = 不限。 */
    var minBookmarks by mutableStateOf(0)
    /** 搜索时的最低浏览量筛选，0 = 不限。 */
    var minViews by mutableStateOf(0)
    /** 搜索排序：0 = 热门（服务端收藏序前 30），1 = 日期递减（最新），2 = 日期递增（最早）。 */
    var searchSort by mutableStateOf(0)
    /** 搜索时间范围：0 = 全部，1 = 最近一周，2 = 最近一月，3 = 最近一年。 */
    var searchPeriod by mutableStateOf(0)
    /** 保存原图时用「画师 - 标题 - id_p页」命名；关掉退回 pixiv_{id}_p{页}。 */
    var renameOnSave by mutableStateOf(true)

    /** 保存时按类型分目录：插画 \/ 漫画 \/ 动图 \/ 小说。 */
    // 允许应用接管外部 pixiv 链接；关掉就一律交给浏览器
    var linkHandleExternal by mutableStateOf(true)

    // 划词菜单里显示「用 Pexiov 打开」
    var linkProcessText by mutableStateOf(true)

    var saveByType by mutableStateOf(true)
    /** 漫画阅读方向：0 = 横向翻页，1 = 纵向连续滚动。 */
    var readMode by mutableStateOf(0)
    /** 莫奈取色：跟随系统壁纸配色（Android 12+ 才有实际效果）。默认关，不盖应用自己的配色。 */
    var monetColor by mutableStateOf(false)

    /** 主题模式：默认跟随系统；也可手动固定浅色或深色。 */
    var themeMode by mutableStateOf(ThemeMode.SYSTEM)
        private set

    /** 作品详情页信息卡默认展开：打开后标签、PID 和简介直接摊开。 */
    var detailDefaultExpanded by mutableStateOf(false)
        private set

    /** 关闭预测性返回：返回手势不再实时跟手预览（页面转场 / 弹层 / 形变详情页统一降级为直接返回）。 */
    var disablePredictiveBack by mutableStateOf(false)
        private set

    fun updateDisablePredictiveBack(value: Boolean) {
        disablePredictiveBack = value
        persistBoolean(PrefsKeys.DISABLE_PREDICTIVE_BACK, value)
    }

    /** 匿名使用统计：只记事件名和分类属性（搜索类型、作品类型等），不记搜索词与账号。 */
    var analyticsEnabled by mutableStateOf(true)
        private set

    fun updateAnalyticsEnabled(enabled: Boolean) {
        analyticsEnabled = enabled
        persistBoolean(PrefsKeys.ANALYTICS_ENABLED, enabled)
        if (!enabled) Analytics.clear()
    }

    fun updateThemeMode(value: ThemeMode) {
        themeMode = value
        persistString(PrefsKeys.THEME_MODE, value.id)
    }

    fun updateDetailDefaultExpanded(value: Boolean) {
        detailDefaultExpanded = value
        persistBoolean(PrefsKeys.DETAIL_DEFAULT_EXPANDED, value)
    }

    /** 材质档由 AppMaterialSettings 持有（字符串键 best/liquid/balanced/none），这里只提供落盘入口。 */
    fun prefs(): SharedPreferences = prefs

    fun persistString(key: String, value: String) {
        prefs.edit().putString(key, value).apply()
    }

    fun persistBoolean(key: String, value: Boolean) {
        prefs.edit().putBoolean(key, value).apply()
    }

    fun persistInt(key: String, value: Int) {
        prefs.edit().putInt(key, value).apply()
    }

    fun init(context: Context) {
        prefs = context.getSharedPreferences(PrefsKeys.FILE_SETTINGS, Context.MODE_PRIVATE)
        NovelReaderSettings.init(prefs)
        val previous = prefs.getString(PrefsKeys.GUIDE_STATE, null)
        val existing = previous == null && (
            prefs.all.isNotEmpty() || AuthManager.isLoggedIn ||
                context.getSharedPreferences(PrefsKeys.FILE_HISTORY, Context.MODE_PRIVATE).contains(PrefsKeys.HISTORY_ENTRIES) ||
                context.getSharedPreferences(PrefsKeys.FILE_FAVORITES, Context.MODE_PRIVATE).contains(PrefsKeys.ITEMS)
            )
        val info = context.packageManager.getPackageInfo(context.packageName, android.content.pm.PackageManager.PackageInfoFlags.of(0L))
        val install = prefs.getLong(PrefsKeys.GUIDE_INSTALL, 0L)
        guideState = GuideState.forInstall(previous, install, info.firstInstallTime, info.lastUpdateTime, existing)
        if (previous != guideState.name || install != info.firstInstallTime) {
            prefs.edit().putString(PrefsKeys.GUIDE_STATE, guideState.name).putLong(PrefsKeys.GUIDE_INSTALL, info.firstInstallTime).apply()
        }
        startTab = HomeTab.fromId(prefs.getString(PrefsKeys.START_TAB, null))
        autoUpdateCheck = prefs.getBoolean(PrefsKeys.AUTO_UPDATE_CHECK, true)
        updateReminder = prefs.getBoolean(PrefsKeys.UPDATE_REMINDER, true)
        masterImage = prefs.getBoolean(PrefsKeys.MASTER_IMAGE, false)
        haptic = prefs.getBoolean(PrefsKeys.HAPTIC, true)
        r18Enabled = prefs.getBoolean(PrefsKeys.R18_ENABLED, false)
        r18gEnabled = prefs.getBoolean(PrefsKeys.R18G_ENABLED, false)
        // R-18G 必须依托 R-18：旧数据里只开了 G 的，补开 R-18
        if (r18gEnabled) r18Enabled = true
        showAi = prefs.getBoolean(PrefsKeys.SHOW_AI, true)
        gridColumns = prefs.getInt(PrefsKeys.GRID_COLUMNS, 2)
        gridRowScale = prefs.getInt(PrefsKeys.GRID_ROW_SCALE, 1)
        feedColumns = prefs.getInt(PrefsKeys.FEED_COLUMNS, 1).coerceIn(1, 4)
        feedShowUsers = prefs.getBoolean(PrefsKeys.FEED_SHOW_USERS, true)
        feedShowNew = prefs.getBoolean(PrefsKeys.FEED_SHOW_NEW, true)
        feedShowShelf = prefs.getBoolean(PrefsKeys.FEED_SHOW_SHELF, true)
        bulkLongPress = prefs.getBoolean(PrefsKeys.BULK_LONG_PRESS, false)
        bulkActionFavorite = prefs.getBoolean(PrefsKeys.BULK_ACTION_FAVORITE, true)
        bulkActionPrivate = prefs.getBoolean(PrefsKeys.BULK_ACTION_PRIVATE, true)
        bulkActionDownload = prefs.getBoolean(PrefsKeys.BULK_ACTION_DOWNLOAD, true)
        minBookmarks = prefs.getInt(PrefsKeys.MIN_BOOKMARKS, 0)
        minViews = prefs.getInt(PrefsKeys.MIN_VIEWS, 0)
        searchSort = prefs.getInt(PrefsKeys.SEARCH_SORT, 0).coerceIn(0, 2)
        searchPeriod = prefs.getInt(PrefsKeys.SEARCH_PERIOD, 0).coerceIn(0, 3)
        renameOnSave = prefs.getBoolean(PrefsKeys.RENAME_ON_SAVE, true)
        saveByType = prefs.getBoolean(PrefsKeys.SAVE_BY_TYPE, true)
        linkHandleExternal = prefs.getBoolean(PrefsKeys.LINK_HANDLE, true)
        linkProcessText = prefs.getBoolean(PrefsKeys.LINK_PROCESS_TEXT, true)
        readMode = prefs.getInt(PrefsKeys.READ_MODE, 0).coerceIn(0, 1)
        monetColor = prefs.getBoolean(PrefsKeys.MONET_COLOR, false)
        themeMode = ThemeMode.fromId(prefs.getString(PrefsKeys.THEME_MODE, null))
        detailDefaultExpanded = prefs.getBoolean(PrefsKeys.DETAIL_DEFAULT_EXPANDED, false)
        disablePredictiveBack = prefs.getBoolean(PrefsKeys.DISABLE_PREDICTIVE_BACK, false)
        analyticsEnabled = prefs.getBoolean(PrefsKeys.ANALYTICS_ENABLED, true)
        PrivacyConsent.refresh()
        // 材质档：走 AppMaterialSettings（含能力降级与 NexioMaterial 同步），旧版序号键自动迁移
        com.nexio.pixiv.ui.glass.AppMaterialSettings.load()
        AiSettings.init(context)
    }

    fun updateMasterImage(value: Boolean) {
        masterImage = value
        prefs.edit().putBoolean(PrefsKeys.MASTER_IMAGE, value).apply()
    }

    fun updateHaptic(value: Boolean) {
        haptic = value
        prefs.edit().putBoolean(PrefsKeys.HAPTIC, value).apply()
    }

    fun updateGridColumns(value: Int) {
        gridColumns = value.coerceIn(1, 5)
        prefs.edit().putInt(PrefsKeys.GRID_COLUMNS, gridColumns).apply()
    }

    fun updateFeedColumns(value: Int) {
        feedColumns = value.coerceIn(1, 4)
        prefs.edit().putInt(PrefsKeys.FEED_COLUMNS, feedColumns).apply()
    }

    fun updateFeedShowUsers(value: Boolean) {
        feedShowUsers = value
        prefs.edit().putBoolean(PrefsKeys.FEED_SHOW_USERS, value).apply()
    }

    fun updateFeedShowNew(value: Boolean) {
        feedShowNew = value
        prefs.edit().putBoolean(PrefsKeys.FEED_SHOW_NEW, value).apply()
    }

    fun updateFeedShowShelf(value: Boolean) {
        feedShowShelf = value
        prefs.edit().putBoolean(PrefsKeys.FEED_SHOW_SHELF, value).apply()
    }

    fun updateBulkLongPress(value: Boolean) {
        bulkLongPress = value
        prefs.edit().putBoolean(PrefsKeys.BULK_LONG_PRESS, value).apply()
    }

    fun updateBulkActionFavorite(value: Boolean) {
        bulkActionFavorite = value
        prefs.edit().putBoolean(PrefsKeys.BULK_ACTION_FAVORITE, value).apply()
    }

    fun updateBulkActionPrivate(value: Boolean) {
        bulkActionPrivate = value
        prefs.edit().putBoolean(PrefsKeys.BULK_ACTION_PRIVATE, value).apply()
    }

    fun updateBulkActionDownload(value: Boolean) {
        bulkActionDownload = value
        prefs.edit().putBoolean(PrefsKeys.BULK_ACTION_DOWNLOAD, value).apply()
    }

    fun updateGridRowScale(value: Int) {
        gridRowScale = value.coerceIn(0, 2)
        prefs.edit().putInt(PrefsKeys.GRID_ROW_SCALE, gridRowScale).apply()
    }

    fun updateMonetColor(value: Boolean) {
        monetColor = value
        prefs.edit().putBoolean(PrefsKeys.MONET_COLOR, value).apply()
    }

    fun updateReadMode(value: Int) {
        readMode = value.coerceIn(0, 1)
        prefs.edit().putInt(PrefsKeys.READ_MODE, readMode).apply()
    }

    fun updateSearchSort(value: Int) {
        searchSort = value.coerceIn(0, 2)
        prefs.edit().putInt(PrefsKeys.SEARCH_SORT, searchSort).apply()
    }

    fun updateRenameOnSave(value: Boolean) {
        renameOnSave = value
        prefs.edit().putBoolean(PrefsKeys.RENAME_ON_SAVE, value).apply()
    }

    fun updateLinkHandleExternal(value: Boolean) {
        linkHandleExternal = value
        prefs.edit().putBoolean(PrefsKeys.LINK_HANDLE, value).apply()
    }

    fun updateLinkProcessText(value: Boolean) {
        linkProcessText = value
        prefs.edit().putBoolean(PrefsKeys.LINK_PROCESS_TEXT, value).apply()
    }

    fun updateSaveByType(value: Boolean) {
        saveByType = value
        prefs.edit().putBoolean(PrefsKeys.SAVE_BY_TYPE, value).apply()
    }

    fun updateSearchPeriod(value: Int) {
        searchPeriod = value.coerceIn(0, 3)
        prefs.edit().putInt(PrefsKeys.SEARCH_PERIOD, searchPeriod).apply()
    }

    fun updateMinBookmarks(value: Int) {
        minBookmarks = value.coerceAtLeast(0)
        prefs.edit().putInt(PrefsKeys.MIN_BOOKMARKS, minBookmarks).apply()
    }

    fun updateMinViews(value: Int) {
        minViews = value.coerceAtLeast(0)
        prefs.edit().putInt(PrefsKeys.MIN_VIEWS, minViews).apply()
    }

    /** 关掉 R-18 时连带关掉 R-18G，避免出现「只开 G 不开 R」的错位状态。 */
    fun updateR18Enabled(value: Boolean) {
        r18Enabled = value
        if (!value) r18gEnabled = false
        prefs.edit()
            .putBoolean(PrefsKeys.R18_ENABLED, r18Enabled)
            .putBoolean(PrefsKeys.R18G_ENABLED, r18gEnabled)
            .apply()
    }

    /** 开 R-18G 时默认把 R-18 一起打开。 */
    fun updateR18GEnabled(value: Boolean) {
        r18gEnabled = value
        if (value) r18Enabled = true
        prefs.edit()
            .putBoolean(PrefsKeys.R18_ENABLED, r18Enabled)
            .putBoolean(PrefsKeys.R18G_ENABLED, r18gEnabled)
            .apply()
    }

    fun updateShowAi(value: Boolean) {
        showAi = value
        prefs.edit().putBoolean(PrefsKeys.SHOW_AI, value).apply()
    }
}
