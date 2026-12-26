package com.nexio.pixiv.data

import android.content.Context
import android.content.SharedPreferences
import android.net.ConnectivityManager
import android.os.Build
import androidx.annotation.ChecksSdkIntAtLeast
import androidx.compose.runtime.mutableStateOf
import java.util.concurrent.TimeUnit
import okhttp3.OkHttpClient

/** 普通请求和 Pixiv ECH 各自复用连接。已发出的请求继续使用原客户端。 */
object AppHttp {
    private lateinit var settings: SharedPreferences
    internal var connectivity: ConnectivityManager? = null
        private set

    @get:ChecksSdkIntAtLeast(api = 37)
    val supported: Boolean get() = Build.VERSION.SDK_INT >= 37

    private val direct = mutableStateOf(false)
    val directEnabled: Boolean get() = direct.value

    @Synchronized
    internal fun init(context: Context) {
        settings = context.getSharedPreferences(PrefsKeys.FILE_SETTINGS, Context.MODE_PRIVATE)
        connectivity = context.getSystemService(ConnectivityManager::class.java)
        direct.value = supported && settings.getBoolean(PrefsKeys.DIRECT_ECH, false)
    }

    @Synchronized
    fun setDirect(enabled: Boolean) {
        val next = supported && enabled
        settings.edit().putBoolean(PrefsKeys.DIRECT_ECH, next).apply()
        direct.value = next
    }

    /** AI、更新和 ECH 配置查询都从普通客户端派生，避免循环解析。 */
    internal val base: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .build()
    }

    private val ech by lazy {
        if (supported) EchTransport.build(base) else base
    }

    val client: OkHttpClient get() = if (directEnabled) ech else base

    /** 派生带特殊超时（如云盘上传）的客户端；复用当前客户端的连接池与线程池。 */
    fun newBuilder(): OkHttpClient.Builder = client.newBuilder()
}
