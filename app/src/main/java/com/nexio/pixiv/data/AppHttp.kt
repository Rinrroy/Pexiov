package com.nexio.pixiv.data

import android.content.Context
import android.content.SharedPreferences
import android.net.ConnectivityManager
import android.net.LinkProperties
import android.net.Network
import android.net.NetworkCapabilities
import android.net.ProxyInfo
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

    /** 系统 VPN（VpnService 的 tun）是否在跑。 */
    private val vpnOn = mutableStateOf(false)

    /** 系统 HTTP 代理（Wi-Fi 代理 / 全局代理 / VPN 自带代理）是否配了。 */
    private val proxyOn = mutableStateOf(false)

    /** 免代理直连会被系统 VPN / 代理自动让路（开关开着也不会走 ECH）。 */
    val directBypassed: Boolean get() = vpnOn.value || proxyOn.value

    /** 这次请求实际是否走 ECH：开关开了、系统支持，并且没有系统 VPN / 代理在抢路。 */
    val echActive: Boolean get() = EchPolicy.useEch(supported, directEnabled, vpnOn.value, proxyOn.value)

    private var watching = false
    private var watchedNetwork: Network? = null

    @Synchronized
    internal fun init(context: Context) {
        settings = context.getSharedPreferences(PrefsKeys.FILE_SETTINGS, Context.MODE_PRIVATE)
        connectivity = context.getSystemService(ConnectivityManager::class.java)
        direct.value = supported && settings.getBoolean(PrefsKeys.DIRECT_ECH, false)
        watchNetwork()
    }

    @Synchronized
    fun setDirect(enabled: Boolean) {
        val next = supported && enabled
        settings.edit().putBoolean(PrefsKeys.DIRECT_ECH, next).apply()
        direct.value = next
    }

    /**
     * 跟着默认网络走：VPN 起来了、代理改了、换成别的网络，都马上刷新。
     *
     * 需要 ACCESS_NETWORK_STATE（清单里已有）；注册失败就当作没有代理，ECH 照旧用开关状态。
     */
    private fun watchNetwork() {
        val manager = connectivity ?: return
        if (watching) return
        refresh(manager.activeNetwork)
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) = refresh(network)

            override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) = refresh(network)

            override fun onLinkPropertiesChanged(network: Network, linkProperties: LinkProperties) = refresh(network)

            override fun onLost(network: Network) {
                if (network == watchedNetwork) {
                    watchedNetwork = null
                    vpnOn.value = false
                    proxyOn.value = false
                }
            }
        }
        runCatching { manager.registerDefaultNetworkCallback(callback) }.onFailure { watching = false }
            .onSuccess { watching = true }
    }

    private fun refresh(network: Network?) {
        val manager = connectivity ?: return
        watchedNetwork = network
        if (network == null) {
            vpnOn.value = false
            proxyOn.value = false
            return
        }
        val caps = runCatching { manager.getNetworkCapabilities(network) }.getOrNull()
        val link = runCatching { manager.getLinkProperties(network) }.getOrNull()
        vpnOn.value = caps?.hasTransport(NetworkCapabilities.TRANSPORT_VPN) == true
        proxyOn.value = hasSystemProxy(link?.httpProxy)
    }

    private fun hasSystemProxy(info: ProxyInfo?): Boolean {
        if (info == null) return false
        return EchPolicy.hasProxy(info.host, info.pacFileUrl?.toString())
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

    val client: OkHttpClient get() = if (echActive) ech else base

    /** 派生带特殊超时（如云盘上传）的客户端；复用当前客户端的连接池与线程池。 */
    fun newBuilder(): OkHttpClient.Builder = client.newBuilder()
}
