package com.nexio.pixiv.data

import com.google.gson.Gson

/**
 * 全应用唯一的 Gson 出处。
 *
 * Gson 线程安全且内部缓存反射 TypeAdapter，重复构造会丢失缓存并增加 GC。
 * Android Lint 规则 PexiovGson 检查直接构造调用。
 */
object AppJson {
    val gson: Gson by lazy { Gson() }
}
