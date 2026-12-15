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
    /** 搜索排序：0 = 热度（服务端收藏序前 30），1 = 最新。 */
    var searchSort by mutableStateOf(0)
    /** 搜索是否按热度排序；关掉就退回日期序。 */
    var popularSearch by mutableStateOf(true)

    /** 材质档由 AppMaterialSettings 持有（字符串键 best/liquid/balanced/none），这里只提供落盘入口。 */
    fun prefs(): SharedPreferences = prefs

    fun persistString(key: String, value: String) {
        prefs.edit().putString(key, value).apply()
    }

    fun persistBoolean(key: String, value: Boolean) {
        prefs.edit().putBoolean(key, value).apply()
    }

    fun init(context: Context) {
        prefs = context.getSharedPreferences("app_settings", Context.MODE_PRIVATE)
        masterImage = prefs.getBoolean("master_image", false)
        haptic = prefs.getBoolean("haptic", true)
        r18Enabled = prefs.getBoolean("r18_enabled", false)
        gridColumns = prefs.getInt("grid_columns", 2)
        gridRowScale = prefs.getInt("grid_row_scale", 1)
        minBookmarks = prefs.getInt("min_bookmarks", 0)
        minViews = prefs.getInt("min_views", 0)
        searchSort = prefs.getInt("search_sort", 0).coerceIn(0, 1)
        popularSearch = prefs.getBoolean("popular_search", true)
        // 材质档：走 AppMaterialSettings（含能力降级与 NexioMaterial 同步），旧版序号键自动迁移
        com.nexio.pixiv.ui.glass.AppMaterialSettings.load()
    }

    fun updateMasterImage(value: Boolean) {
        masterImage = value
        prefs.edit().putBoolean("master_image", value).apply()
    }

    fun updateHaptic(value: Boolean) {
        haptic = value
        prefs.edit().putBoolean("haptic", value).apply()
    }

    fun updateGridColumns(value: Int) {
        gridColumns = value.coerceIn(1, 5)
        prefs.edit().putInt("grid_columns", gridColumns).apply()
    }

    fun updateGridRowScale(value: Int) {
        gridRowScale = value.coerceIn(0, 2)
        prefs.edit().putInt("grid_row_scale", gridRowScale).apply()
    }

    fun updatePopularSearch(value: Boolean) {
        popularSearch = value
        prefs.edit().putBoolean("popular_search", value).apply()
    }

    fun updateSearchSort(value: Int) {
        searchSort = value.coerceIn(0, 1)
        prefs.edit().putInt("search_sort", searchSort).apply()
    }

    fun updateMinBookmarks(value: Int) {
        minBookmarks = value.coerceAtLeast(0)
        prefs.edit().putInt("min_bookmarks", minBookmarks).apply()
    }

    fun updateMinViews(value: Int) {
        minViews = value.coerceAtLeast(0)
        prefs.edit().putInt("min_views", minViews).apply()
    }

    fun updateR18Enabled(value: Boolean) {
        r18Enabled = value
        prefs.edit().putBoolean("r18_enabled", value).apply()
    }
}
