package com.nexio.pixiv.data

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** 全局开关（持久化）。 */
object AppSettings {
    private lateinit var prefs: SharedPreferences

    var masterImage by mutableStateOf(false)
    var haptic by mutableStateOf(true)
    var r18Enabled by mutableStateOf(false)
    /** 1 = 单列大卡；2 ~ 5 = 非对称瀑布流列数。 */
    var gridColumns by mutableStateOf(2)
    /** 瀑布流格子的行高系数：0 紧凑 / 1 标准 / 2 宽松。 */
    var gridRowScale by mutableStateOf(1)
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
    /** 搜索是否按热度排序；关掉就退回日期序。 */
    var popularSearch by mutableStateOf(true)
    /** 漫画阅读方向：0 = 横向翻页，1 = 纵向连续滚动。 */
    var readMode by mutableStateOf(0)
    /** 莫奈取色：跟随系统壁纸配色（Android 12+ 才有实际效果）。默认关，不盖应用自己的配色。 */
    var monetColor by mutableStateOf(false)

    /** 材质档由 AppMaterialSettings 持有（字符串键 best/liquid/balanced/none），这里只提供落盘入口。 */
    fun prefs(): SharedPreferences = prefs

    fun persistString(key: String, value: String) {
        prefs.edit().putString(key, value).apply()
    }

    fun persistBoolean(key: String, value: Boolean) {
        prefs.edit().putBoolean(key, value).apply()
    }

    fun init(context: Context) {
        prefs = context.getSharedPreferences(PrefsKeys.FILE_SETTINGS, Context.MODE_PRIVATE)
        masterImage = prefs.getBoolean(PrefsKeys.MASTER_IMAGE, false)
        haptic = prefs.getBoolean(PrefsKeys.HAPTIC, true)
        r18Enabled = prefs.getBoolean(PrefsKeys.R18_ENABLED, false)
        gridColumns = prefs.getInt(PrefsKeys.GRID_COLUMNS, 2)
        gridRowScale = prefs.getInt(PrefsKeys.GRID_ROW_SCALE, 1)
        minBookmarks = prefs.getInt(PrefsKeys.MIN_BOOKMARKS, 0)
        minViews = prefs.getInt(PrefsKeys.MIN_VIEWS, 0)
        searchSort = prefs.getInt(PrefsKeys.SEARCH_SORT, 0).coerceIn(0, 2)
        searchPeriod = prefs.getInt(PrefsKeys.SEARCH_PERIOD, 0).coerceIn(0, 3)
        renameOnSave = prefs.getBoolean(PrefsKeys.RENAME_ON_SAVE, true)
        popularSearch = prefs.getBoolean(PrefsKeys.POPULAR_SEARCH, true)
        readMode = prefs.getInt(PrefsKeys.READ_MODE, 0).coerceIn(0, 1)
        monetColor = prefs.getBoolean(PrefsKeys.MONET_COLOR, false)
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

    fun updatePopularSearch(value: Boolean) {
        popularSearch = value
        prefs.edit().putBoolean(PrefsKeys.POPULAR_SEARCH, value).apply()
    }

    fun updateSearchSort(value: Int) {
        searchSort = value.coerceIn(0, 2)
        prefs.edit().putInt(PrefsKeys.SEARCH_SORT, searchSort).apply()
    }

    fun updateRenameOnSave(value: Boolean) {
        renameOnSave = value
        prefs.edit().putBoolean(PrefsKeys.RENAME_ON_SAVE, value).apply()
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

    fun updateR18Enabled(value: Boolean) {
        r18Enabled = value
        prefs.edit().putBoolean(PrefsKeys.R18_ENABLED, value).apply()
    }
}
