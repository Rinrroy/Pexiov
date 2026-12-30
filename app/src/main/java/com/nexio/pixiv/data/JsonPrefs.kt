package com.nexio.pixiv.data

import android.content.SharedPreferences
import androidx.core.content.edit
import com.google.gson.JsonArray
import com.google.gson.JsonParser
import com.google.gson.reflect.TypeToken
import java.lang.reflect.Type

/**
 * 偏好里存的 JSON 字符串列表的纯编解码（无 Android 依赖，可直接 JVM 单测）。
 *
 * 写入保持纯数组 `[...]`，旧版本也能照常读；读取同时认两种形状：
 * - 旧版 / 当前：`[...]`
 * - 带版本信封：`{"v":1,"items":[...]}`（以后要迁格式时用）
 * 坏数据一律当空列表返回，不删原值。
 */
internal object JsonList {
    private val STRING_LIST: Type = object : TypeToken<List<String>>() {}.type

    fun decodeStrings(raw: String?): List<String> = decode(raw, STRING_LIST)

    fun encode(items: List<*>): String = AppJson.gson.toJson(items)

    fun <T> decode(raw: String?, type: Type): List<T> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val root = JsonParser.parseString(raw)
            val array: JsonArray = when {
                root.isJsonArray -> root.asJsonArray
                root.isJsonObject ->
                    root.asJsonObject.get("items")?.takeIf { it.isJsonArray }?.asJsonArray ?: JsonArray()

                else -> JsonArray()
            }
            AppJson.gson.fromJson<List<T>>(array, type) ?: emptyList()
        }.getOrDefault(emptyList())
    }
}

/** SharedPreferences 里的 JSON 字符串列表读写：SearchHistory / TagFavorites 共用这一处。 */
internal object JsonPrefs {
    fun readStrings(prefs: SharedPreferences, key: String): List<String> =
        JsonList.decodeStrings(prefs.getString(key, null))

    fun writeStrings(prefs: SharedPreferences, key: String, items: List<String>) {
        prefs.edit { putString(key, JsonList.encode(items)) }
    }
}
