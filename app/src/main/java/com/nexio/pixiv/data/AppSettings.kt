package com.nexio.pixiv.data

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit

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
        prefs.edit {
            putString(PrefsKeys.GUIDE_STATE, GuideState.COMPLETE.name)
            putInt(PrefsKeys.GUIDE_VERSION, GuideState.CURRENT_GUIDE_VERSION)
        }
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

    /** 保存到相册的根目录（Pictures 下，默认 NexioPixiv）。 */
    var galleryFolder by mutableStateOf(SaveFileName.DEFAULT_GALLERY_FOLDER)
        private set

    fun updateGalleryFolder(raw: String) {
        val value = SaveFileName.galleryFolder(raw)
        persistString(PrefsKeys.GALLERY_FOLDER, value)
        galleryFolder = value
    }

    /** 点喜欢后自动关注作品画师。 */
    var autoFollowOnLike by mutableStateOf(false)
        private set

    fun updateAutoFollowOnLike(enabled: Boolean) {
        persistBoolean(PrefsKeys.AUTO_FOLLOW_ON_LIKE, enabled)
        autoFollowOnLike = enabled
    }

    /** 点喜欢时自动把作品原图加入下载队列。 */
    var autoDownloadOnLike by mutableStateOf(false)
        private set

    fun updateAutoDownloadOnLike(enabled: Boolean) {
        persistBoolean(PrefsKeys.AUTO_DOWNLOAD_ON_LIKE, enabled)
        autoDownloadOnLike = enabled
    }

    /** 下载作品时自动在 pixiv 上喜欢。 */
    var autoLikeOnDownload by mutableStateOf(false)
        private set

    fun updateAutoLikeOnDownload(enabled: Boolean) {
        persistBoolean(PrefsKeys.AUTO_LIKE_ON_DOWNLOAD, enabled)
        autoLikeOnDownload = enabled
    }

    /** 下载更新包时自动按延迟挑选最快的 GitHub 镜像，失败换下一个来源。 */
    var updateMirror by mutableStateOf(true)
        private set

    fun updateUpdateMirror(enabled: Boolean) {
        persistBoolean(PrefsKeys.UPDATE_MIRROR, enabled)
        updateMirror = enabled
    }

    // ── 更新检查时机与提醒时机（照 NexioSchedule 的 update_settings 一套）────────

    /** 最近一次成功检查更新的日期（yyyy-MM-dd）；没查过返回空串。 */
    fun updateLastCheckDate(): String = prefs.getString(PrefsKeys.UPDATE_LAST_CHECK_DATE, "").orEmpty()

    /** 记录今天已成功检查过一次（网络/解析失败不调用，留给下次前台重试）。 */
    fun markUpdateChecked() {
        persistString(PrefsKeys.UPDATE_LAST_CHECK_DATE, java.time.LocalDate.now().toString())
    }

    /** 用户点过「忽略本次」的版本 tag；空串表示没有忽略。 */
    fun updateIgnoredVersion(): String = prefs.getString(PrefsKeys.UPDATE_IGNORED_VERSION, "").orEmpty()

    /** 记住该版本不再弹启动提醒（更新页照样能更新它）。 */
    fun ignoreUpdateVersion(tag: String) {
        if (tag.isNotBlank()) persistString(PrefsKeys.UPDATE_IGNORED_VERSION, tag)
    }

    /** 回读缓存的待更新版本；没有则 null。 */
    internal fun cachedUpdateInfo(): UpdateInfo? {
        val tag = prefs.getString(PrefsKeys.UPDATE_LATEST_TAG, "").orEmpty()
        if (tag.isBlank()) return null
        val url = prefs.getString(PrefsKeys.UPDATE_LATEST_ASSET_URL, "").orEmpty()
        val asset = if (url.isBlank()) {
            null
        } else {
            UpdateAsset(
                url = url,
                size = prefs.getLong(PrefsKeys.UPDATE_LATEST_ASSET_SIZE, 0L),
                sha256 = prefs.getString(PrefsKeys.UPDATE_LATEST_ASSET_SHA, "").orEmpty().takeIf { it.isNotBlank() },
            )
        }
        return UpdateInfo(tag, prefs.getString(PrefsKeys.UPDATE_LATEST_NOTES, "").orEmpty(), asset)
    }

    /** 写入一次成功检查的结果：有新版本落缓存，没有则清掉旧缓存。 */
    internal fun storeUpdateCheckResult(info: UpdateInfo?) {
        prefs.edit {
            if (info == null) {
                remove(PrefsKeys.UPDATE_LATEST_TAG)
                remove(PrefsKeys.UPDATE_LATEST_NOTES)
                remove(PrefsKeys.UPDATE_LATEST_ASSET_URL)
                remove(PrefsKeys.UPDATE_LATEST_ASSET_SIZE)
                remove(PrefsKeys.UPDATE_LATEST_ASSET_SHA)
            } else {
                putString(PrefsKeys.UPDATE_LATEST_TAG, info.tag)
                putString(PrefsKeys.UPDATE_LATEST_NOTES, info.notes)
                putString(PrefsKeys.UPDATE_LATEST_ASSET_URL, info.asset?.url.orEmpty())
                putLong(PrefsKeys.UPDATE_LATEST_ASSET_SIZE, info.asset?.size ?: 0L)
                putString(PrefsKeys.UPDATE_LATEST_ASSET_SHA, info.asset?.sha256.orEmpty())
            }
        }
    }

    var masterImage by mutableStateOf(false)
    var haptic by mutableStateOf(true)
    /** 三态过滤：R-18 与 R-18G 是「允许显示」，默认都关；AI 是「显示 AI 作品」，默认开。 */
    var r18Enabled by mutableStateOf(false)
    var r18gEnabled by mutableStateOf(false)
    var showAi by mutableStateOf(true)
    /** 点按收藏按钮的快捷动作：见 [BookmarkQuick]。长按仍进编辑弹层。 */
    var bookmarkQuickAction by mutableIntStateOf(BookmarkQuick.DEFAULT)
    /** 轻点爱心设为公开 / 私密时只同步账号收藏，不写入本地喜欢。 */
    var bookmarkSkipLocal by mutableStateOf(false)
        private set
    /** 「我的喜欢」隐藏「本地」页签，只留公开 / 私密。 */
    var favoritesHideLocal by mutableStateOf(false)
        private set
    /** 「我的」页账号区隐藏「同步公开收藏」按键。 */
    var bookmarkHideSyncLocal by mutableStateOf(false)
        private set
    /** 「我的」页隐藏本地浏览历史入口。 */
    var hideLocalHistory by mutableStateOf(false)
        private set
    /** 本地功能总开关：关掉后所有本地相关选项都按关闭处理。 */
    var localFeaturesEnabled by mutableStateOf(true)
        private set
    /** 本地追更：关掉后追更列表改从 pixiv 云端追更获取，不再写本地追更架。 */
    var localSeriesEnabled by mutableStateOf(true)
        private set

    /** 实际生效值：总开关关掉时，本地相关选项一律按「不走本地」处理。 */
    val effectiveBookmarkSkipLocal: Boolean
        get() = !localFeaturesEnabled || bookmarkSkipLocal
    val effectiveLocalSeries: Boolean
        get() = localFeaturesEnabled && localSeriesEnabled
    /** 点按爱心的实际动作：关掉本地功能后「本地喜欢」改按公开收藏处理，喜欢直接同步到 pixiv 云端收藏。 */
    val effectiveBookmarkQuickAction: Int
        get() = if (!localFeaturesEnabled && bookmarkQuickAction == BookmarkQuick.DEFAULT) {
            BookmarkQuick.PUBLIC
        } else {
            bookmarkQuickAction
        }
    val effectiveFavoritesHideLocal: Boolean
        get() = !localFeaturesEnabled || favoritesHideLocal
    val effectiveBookmarkHideSyncLocal: Boolean
        get() = !localFeaturesEnabled || bookmarkHideSyncLocal
    val effectiveHideLocalHistory: Boolean
        get() = !localFeaturesEnabled || hideLocalHistory
    /** 详情页底栏长按收藏格是否打开标签编辑弹层；关掉后底栏长按无动作（点赞格本无长按）。 */
    var longPressBookmark by mutableStateOf(true)
        private set

    fun updateLongPressBookmark(value: Boolean) {
        longPressBookmark = value
        persistBoolean(PrefsKeys.LONG_PRESS_BOOKMARK, value)
    }

    fun updateBookmarkSkipLocal(value: Boolean) {
        bookmarkSkipLocal = value
        persistBoolean(PrefsKeys.BOOKMARK_SKIP_LOCAL, value)
    }

    fun updateFavoritesHideLocal(value: Boolean) {
        favoritesHideLocal = value
        persistBoolean(PrefsKeys.FAVORITES_HIDE_LOCAL, value)
    }

    fun updateBookmarkHideSyncLocal(value: Boolean) {
        bookmarkHideSyncLocal = value
        persistBoolean(PrefsKeys.BOOKMARK_HIDE_SYNC_LOCAL, value)
    }

    fun updateHideLocalHistory(value: Boolean) {
        hideLocalHistory = value
        persistBoolean(PrefsKeys.HIDE_LOCAL_HISTORY, value)
    }

    fun updateLocalFeaturesEnabled(value: Boolean) {
        localFeaturesEnabled = value
        persistBoolean(PrefsKeys.LOCAL_FEATURES_ENABLED, value)
    }

    fun updateLocalSeriesEnabled(value: Boolean) {
        localSeriesEnabled = value
        persistBoolean(PrefsKeys.LOCAL_SERIES_ENABLED, value)
    }
    /** 1 = 单列大卡；2 ~ 5 = 非对称瀑布流列数。 */
    var gridColumns by mutableIntStateOf(2)
    /** 瀑布流格子的行高系数：0 紧凑 / 1 标准 / 2 宽松。 */
    var gridRowScale by mutableIntStateOf(1)
    /** 动态页自己的列数：1 = 单列，2–4 = 多列（与排列列数分开）。 */
    var feedColumns by mutableIntStateOf(1)
    /** 动态页是否显示「好P友」标签。 */
    var feedShowUsers by mutableStateOf(true)
        private set
    /** 动态页是否显示「最新」标签。 */
    var feedShowNew by mutableStateOf(true)
        private set
    /** 动态页是否显示「追更列表」标签。 */
    var feedShowShelf by mutableStateOf(true)
        private set
    /** 动态页「关注者」分类顺序：true = 小说排最前，false = 插画 · 漫画 · 小说。 */
    var feedNovelFirst by mutableStateOf(false)
        private set
    /** 搜索时的最低收藏数筛选，0 = 不限。 */
    var minBookmarks by mutableIntStateOf(0)
    /** 搜索时的最低浏览量筛选，0 = 不限。 */
    var minViews by mutableIntStateOf(0)
    /** 搜索排序：0 = 热门（服务端收藏序前 30），1 = 日期递减（最新），2 = 日期递增（最早）。 */
    var searchSort by mutableIntStateOf(0)
    /** 搜索时间范围：0 = 全部，1 = 最近一周，2 = 最近一月，3 = 最近一年。 */
    var searchPeriod by mutableIntStateOf(0)
    /** 搜索「检索范围」（普通关键词匹配方式）：见 [SearchTarget]，默认 [SearchTarget.DEFAULT]（标签完全一致）。 */
    var searchTarget by mutableIntStateOf(SearchTarget.DEFAULT.id)
    /** 全局「R-18 限制」档位：见 [R18Scope]，默认 [R18Scope.DEFAULT]（跟随 R-18 / R-18G 开关）。 */
    var r18Scope by mutableIntStateOf(R18Scope.DEFAULT.id)
    /** 保存原图时用「画师 - 标题 - id_p页」命名；关掉退回 pixiv_{id}_p{页}。 */
    var renameOnSave by mutableStateOf(true)
    /** 保存到相册后的页序：见 [GallerySaveOrder]。只影响之后新入队的页，已经排队的任务不改。 */
    internal var saveOrder by mutableIntStateOf(GallerySaveOrder.PAGE_ORDER)
        private set

    /** 保存时按类型分目录：插画 \/ 漫画 \/ 动图 \/ 小说。 */
    // 允许应用接管外部 pixiv 链接；关掉就一律交给浏览器
    var linkHandleExternal by mutableStateOf(true)

    // 划词菜单里显示「用 Pexiov 打开」
    var linkProcessText by mutableStateOf(true)

    var saveByType by mutableStateOf(true)
    /** 漫画阅读方向：0 = 横向翻页，1 = 纵向连续滚动。 */
    var readMode by mutableIntStateOf(0)
        private set
    /** 系列目录展示顺序：true = 正序（第一话在前），false = 倒序（最新话在前）。 */
    var seriesAscending by mutableStateOf(true)
        private set
    /** 桌面应用图标，保存 [AppIconStyle.id]。 */
    var appIcon by mutableIntStateOf(AppIconStyle.DEFAULT.id)
        private set
    /** 莫奈取色：跟随系统壁纸配色（Android 12+ 才有实际效果）。默认关，不盖应用自己的配色。 */
    var monetColor by mutableStateOf(false)

    /** 主题模式：默认跟随系统；也可手动固定浅色或深色。 */
    var themeMode by mutableStateOf(ThemeMode.SYSTEM)
        private set

    /** 作品详情页默认收起说明和标签，轻点标题可展开。 */
    var detailDefaultExpanded by mutableStateOf(false)
        private set

    var topBarScrollToTop by mutableStateOf(true)
        private set

    /** 作品详情页评论区默认折叠：进详情先把评论区收起来，点开再看。 */
    var detailCommentsCollapsed by mutableStateOf(false)
        private set

    /** 关闭预测性返回：返回手势不再实时跟手预览（页面转场 / 弹层 / 形变详情页统一降级为直接返回）。 */
    var disablePredictiveBack by mutableStateOf(false)
        private set

    fun updateDisablePredictiveBack(value: Boolean) {
        disablePredictiveBack = value
        persistBoolean(PrefsKeys.DISABLE_PREDICTIVE_BACK, value)
    }

    /** 搜索页有结果时按返回先清空搜索、回到搜索首页，而不是直接退出搜索页。 */
    var searchBackToHome by mutableStateOf(false)
        private set

    fun updateSearchBackToHome(value: Boolean) {
        searchBackToHome = value
        persistBoolean(PrefsKeys.SEARCH_BACK_TO_HOME, value)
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

    fun updateTopBarScrollToTop(value: Boolean) {
        topBarScrollToTop = value
        persistBoolean(PrefsKeys.TOP_BAR_SCROLL_TO_TOP, value)
    }

    fun updateDetailCommentsCollapsed(value: Boolean) {
        detailCommentsCollapsed = value
        persistBoolean(PrefsKeys.DETAIL_COMMENTS_COLLAPSED, value)
    }

    /** 材质档由 AppMaterialSettings 持有（字符串键 best/liquid/balanced/none），这里只提供落盘入口。 */
    fun prefs(): SharedPreferences = prefs

    fun persistString(key: String, value: String) {
        prefs.edit { putString(key, value) }
    }

    fun persistBoolean(key: String, value: Boolean) {
        prefs.edit { putBoolean(key, value) }
    }

    fun persistInt(key: String, value: Int) {
        prefs.edit { putInt(key, value) }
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
        val previousGuideVersion = prefs.getInt(PrefsKeys.GUIDE_VERSION, 0)
        guideState = GuideState.forLaunch(
            previous,
            previousGuideVersion,
            install,
            info.firstInstallTime,
            info.lastUpdateTime,
            existing,
        )
        val guideVersion = maxOf(previousGuideVersion, GuideState.CURRENT_GUIDE_VERSION)
        if (previous != guideState.name || install != info.firstInstallTime || previousGuideVersion != guideVersion) {
            prefs.edit {
                putString(PrefsKeys.GUIDE_STATE, guideState.name)
                putLong(PrefsKeys.GUIDE_INSTALL, info.firstInstallTime)
                putInt(PrefsKeys.GUIDE_VERSION, guideVersion)
            }
        }
        startTab = HomeTab.fromId(prefs.getString(PrefsKeys.START_TAB, null))
        autoUpdateCheck = prefs.getBoolean(PrefsKeys.AUTO_UPDATE_CHECK, true)
        updateReminder = prefs.getBoolean(PrefsKeys.UPDATE_REMINDER, true)
        updateMirror = prefs.getBoolean(PrefsKeys.UPDATE_MIRROR, true)
        galleryFolder = SaveFileName.galleryFolder(prefs.getString(PrefsKeys.GALLERY_FOLDER, null).orEmpty())
        autoFollowOnLike = prefs.getBoolean(PrefsKeys.AUTO_FOLLOW_ON_LIKE, false)
        autoDownloadOnLike = prefs.getBoolean(PrefsKeys.AUTO_DOWNLOAD_ON_LIKE, false)
        autoLikeOnDownload = prefs.getBoolean(PrefsKeys.AUTO_LIKE_ON_DOWNLOAD, false)
        masterImage = prefs.getBoolean(PrefsKeys.MASTER_IMAGE, false)
        haptic = prefs.getBoolean(PrefsKeys.HAPTIC, true)
        r18Enabled = prefs.getBoolean(PrefsKeys.R18_ENABLED, false)
        r18gEnabled = prefs.getBoolean(PrefsKeys.R18G_ENABLED, false)
        // R-18G 必须依托 R-18：旧数据里只开了 G 的，补开 R-18
        if (r18gEnabled) r18Enabled = true
        bookmarkQuickAction = BookmarkQuick.normalize(prefs.getInt(PrefsKeys.BOOKMARK_QUICK_ACTION, BookmarkQuick.DEFAULT))
        showAi = prefs.getBoolean(PrefsKeys.SHOW_AI, true)
        gridColumns = prefs.getInt(PrefsKeys.GRID_COLUMNS, 2)
        gridRowScale = prefs.getInt(PrefsKeys.GRID_ROW_SCALE, 1)
        feedColumns = prefs.getInt(PrefsKeys.FEED_COLUMNS, 1).coerceIn(1, 4)
        feedShowUsers = prefs.getBoolean(PrefsKeys.FEED_SHOW_USERS, true)
        feedShowNew = prefs.getBoolean(PrefsKeys.FEED_SHOW_NEW, true)
        feedShowShelf = prefs.getBoolean(PrefsKeys.FEED_SHOW_SHELF, true)
        feedNovelFirst = prefs.getBoolean(PrefsKeys.FEED_NOVEL_FIRST, false)
        minBookmarks = prefs.getInt(PrefsKeys.MIN_BOOKMARKS, 0)
        minViews = prefs.getInt(PrefsKeys.MIN_VIEWS, 0)
        searchSort = prefs.getInt(PrefsKeys.SEARCH_SORT, 0).coerceIn(0, 2)
        searchPeriod = prefs.getInt(PrefsKeys.SEARCH_PERIOD, 0).coerceIn(0, 3)
        searchTarget = SearchTarget.fromId(prefs.getInt(PrefsKeys.SEARCH_TARGET, SearchTarget.DEFAULT.id)).id
        r18Scope = R18Scope.fromId(prefs.getInt(PrefsKeys.R18_SCOPE, R18Scope.DEFAULT.id)).id
        renameOnSave = prefs.getBoolean(PrefsKeys.RENAME_ON_SAVE, true)
        saveOrder = GallerySaveOrder.normalize(prefs.getInt(PrefsKeys.SAVE_ORDER, GallerySaveOrder.PAGE_ORDER))
        saveByType = prefs.getBoolean(PrefsKeys.SAVE_BY_TYPE, true)
        linkHandleExternal = prefs.getBoolean(PrefsKeys.LINK_HANDLE, true)
        linkProcessText = prefs.getBoolean(PrefsKeys.LINK_PROCESS_TEXT, true)
        readMode = prefs.getInt(PrefsKeys.READ_MODE, 0).coerceIn(0, 1)
        seriesAscending = prefs.getBoolean(PrefsKeys.SERIES_ASCENDING, true)
        appIcon = AppIconStyle.load(prefs).id
        monetColor = prefs.getBoolean(PrefsKeys.MONET_COLOR, false)
        themeMode = ThemeMode.fromId(prefs.getString(PrefsKeys.THEME_MODE, null))
        detailDefaultExpanded = prefs.getBoolean(PrefsKeys.DETAIL_DEFAULT_EXPANDED, false)
        topBarScrollToTop = prefs.getBoolean(PrefsKeys.TOP_BAR_SCROLL_TO_TOP, true)
        detailCommentsCollapsed = prefs.getBoolean(PrefsKeys.DETAIL_COMMENTS_COLLAPSED, false)
        longPressBookmark = prefs.getBoolean(PrefsKeys.LONG_PRESS_BOOKMARK, true)
        bookmarkSkipLocal = prefs.getBoolean(PrefsKeys.BOOKMARK_SKIP_LOCAL, false)
        favoritesHideLocal = prefs.getBoolean(PrefsKeys.FAVORITES_HIDE_LOCAL, false)
        bookmarkHideSyncLocal = prefs.getBoolean(PrefsKeys.BOOKMARK_HIDE_SYNC_LOCAL, false)
        hideLocalHistory = prefs.getBoolean(PrefsKeys.HIDE_LOCAL_HISTORY, false)
        localFeaturesEnabled = prefs.getBoolean(PrefsKeys.LOCAL_FEATURES_ENABLED, true)
        localSeriesEnabled = prefs.getBoolean(PrefsKeys.LOCAL_SERIES_ENABLED, true)
        disablePredictiveBack = prefs.getBoolean(PrefsKeys.DISABLE_PREDICTIVE_BACK, false)
        searchBackToHome = prefs.getBoolean(PrefsKeys.SEARCH_BACK_TO_HOME, false)
        analyticsEnabled = prefs.getBoolean(PrefsKeys.ANALYTICS_ENABLED, true)
        PrivacyConsent.refresh()
        // 材质档：走 AppMaterialSettings（含能力降级与 NexioMaterial 同步），旧版序号键自动迁移
        com.nexio.pixiv.ui.glass.AppMaterialSettings.load()
        AiSettings.init(context)
    }

    fun updateMasterImage(value: Boolean) {
        masterImage = value
        prefs.edit { putBoolean(PrefsKeys.MASTER_IMAGE, value) }
    }

    fun updateHaptic(value: Boolean) {
        haptic = value
        prefs.edit { putBoolean(PrefsKeys.HAPTIC, value) }
    }

    fun updateGridColumns(value: Int) {
        gridColumns = value.coerceIn(1, 5)
        prefs.edit { putInt(PrefsKeys.GRID_COLUMNS, gridColumns) }
    }

    fun updateFeedColumns(value: Int) {
        feedColumns = value.coerceIn(1, 4)
        prefs.edit { putInt(PrefsKeys.FEED_COLUMNS, feedColumns) }
    }

    fun updateFeedShowUsers(value: Boolean) {
        feedShowUsers = value
        prefs.edit { putBoolean(PrefsKeys.FEED_SHOW_USERS, value) }
    }

    fun updateFeedShowNew(value: Boolean) {
        feedShowNew = value
        prefs.edit { putBoolean(PrefsKeys.FEED_SHOW_NEW, value) }
    }

    fun updateFeedShowShelf(value: Boolean) {
        feedShowShelf = value
        prefs.edit { putBoolean(PrefsKeys.FEED_SHOW_SHELF, value) }
    }

    fun updateFeedNovelFirst(value: Boolean) {
        feedNovelFirst = value
        prefs.edit { putBoolean(PrefsKeys.FEED_NOVEL_FIRST, value) }
    }

    fun updateGridRowScale(value: Int) {
        gridRowScale = value.coerceIn(0, 2)
        prefs.edit { putInt(PrefsKeys.GRID_ROW_SCALE, gridRowScale) }
    }

    fun updateMonetColor(value: Boolean) {
        monetColor = value
        prefs.edit { putBoolean(PrefsKeys.MONET_COLOR, value) }
    }

    fun updateReadMode(value: Int) {
        readMode = value.coerceIn(0, 1)
        prefs.edit { putInt(PrefsKeys.READ_MODE, readMode) }
    }

    fun updateSeriesAscending(value: Boolean) {
        seriesAscending = value
        prefs.edit { putBoolean(PrefsKeys.SERIES_ASCENDING, value) }
    }

    fun updateAppIcon(value: Int) {
        appIcon = AppIconStyle.fromId(value).id
        prefs.edit { putInt(PrefsKeys.APP_ICON, appIcon) }
    }

    fun updateSearchSort(value: Int) {
        searchSort = value.coerceIn(0, 2)
        prefs.edit { putInt(PrefsKeys.SEARCH_SORT, searchSort) }
    }

    fun updateRenameOnSave(value: Boolean) {
        renameOnSave = value
        prefs.edit { putBoolean(PrefsKeys.RENAME_ON_SAVE, value) }
    }

    fun updateSaveOrder(value: Int) {
        saveOrder = GallerySaveOrder.normalize(value)
        prefs.edit { putInt(PrefsKeys.SAVE_ORDER, saveOrder) }
    }

    fun updateLinkHandleExternal(value: Boolean) {
        linkHandleExternal = value
        prefs.edit { putBoolean(PrefsKeys.LINK_HANDLE, value) }
    }

    fun updateLinkProcessText(value: Boolean) {
        linkProcessText = value
        prefs.edit { putBoolean(PrefsKeys.LINK_PROCESS_TEXT, value) }
    }

    fun updateSaveByType(value: Boolean) {
        saveByType = value
        prefs.edit { putBoolean(PrefsKeys.SAVE_BY_TYPE, value) }
    }

    fun updateSearchPeriod(value: Int) {
        searchPeriod = value.coerceIn(0, 3)
        prefs.edit { putInt(PrefsKeys.SEARCH_PERIOD, searchPeriod) }
    }

    fun updateSearchTarget(value: Int) {
        searchTarget = SearchTarget.fromId(value).id
        prefs.edit { putInt(PrefsKeys.SEARCH_TARGET, searchTarget) }
    }

    fun updateR18Scope(value: Int) {
        r18Scope = R18Scope.fromId(value).id
        prefs.edit { putInt(PrefsKeys.R18_SCOPE, r18Scope) }
    }

    fun updateMinBookmarks(value: Int) {
        minBookmarks = value.coerceAtLeast(0)
        prefs.edit { putInt(PrefsKeys.MIN_BOOKMARKS, minBookmarks) }
    }

    fun updateMinViews(value: Int) {
        minViews = value.coerceAtLeast(0)
        prefs.edit { putInt(PrefsKeys.MIN_VIEWS, minViews) }
    }

    /** 关掉 R-18 时连带关掉 R-18G，避免出现「只开 G 不开 R」的错位状态。 */
    fun updateR18Enabled(value: Boolean) {
        r18Enabled = value
        if (!value) r18gEnabled = false
        prefs.edit {
            putBoolean(PrefsKeys.R18_ENABLED, r18Enabled)
            putBoolean(PrefsKeys.R18G_ENABLED, r18gEnabled)
        }
    }

    /** 开 R-18G 时默认把 R-18 一起打开。 */
    fun updateR18GEnabled(value: Boolean) {
        r18gEnabled = value
        if (value) r18Enabled = true
        prefs.edit {
            putBoolean(PrefsKeys.R18_ENABLED, r18Enabled)
            putBoolean(PrefsKeys.R18G_ENABLED, r18gEnabled)
        }
    }

    fun updateBookmarkQuickAction(value: Int) {
        bookmarkQuickAction = BookmarkQuick.normalize(value)
        prefs.edit { putInt(PrefsKeys.BOOKMARK_QUICK_ACTION, bookmarkQuickAction) }
    }

    fun updateShowAi(value: Boolean) {
        showAi = value
        prefs.edit { putBoolean(PrefsKeys.SHOW_AI, value) }
    }
}
