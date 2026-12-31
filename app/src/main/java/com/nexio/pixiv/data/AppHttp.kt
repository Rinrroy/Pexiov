package com.nexio.pixiv.data

import android.content.Context
import android.content.SharedPreferences
import android.net.ConnectivityManager
import android.net.LinkProperties
import android.net.Network
import android.net.NetworkCapabilities
import android.net.ProxyInfo
import android.os.Build
import android.os.SystemClock
import androidx.annotation.ChecksSdkIntAtLeast
import androidx.compose.runtime.mutableStateOf
import androidx.core.content.edit
import java.io.File
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import okhttp3.Cache
import okhttp3.ConnectionPool
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request

/** 普通请求、ECH 直连和 QUIC 直连各自复用连接。已发出的请求继续使用原客户端。 */
object AppHttp {
    private const val PROBE_API = "https://app-api.pixiv.net/v1/walkthrough/illusts"
    private const val PROBE_IMAGE =
        "https://i.pximg.net/c/768x1200_80/img-master/img/2026/09/09/09/53/30/149452453_p0_master1200.jpg"
    private const val PROBE_TTL_MS = 10 * 60_000L
    private const val FAILURE_THRESHOLD = 2
    private const val COOLDOWN_MS = 60_000L

    private lateinit var appContext: Context
    private lateinit var settings: SharedPreferences

    @Volatile
    private var appCacheDir: File? = null
    internal var connectivity: ConnectivityManager? = null
        private set

    /** 所有设备（minSdk 33）都可用的直连总开关。 */
    val supported: Boolean get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU

    /** ECH 直连依赖 Android 17（API 37）的 TLS ECH 类型。 */
    @get:ChecksSdkIntAtLeast(api = 37)
    val echSupported: Boolean get() = Build.VERSION.SDK_INT >= 37

    private val direct = mutableStateOf(false)
    val directEnabled: Boolean get() = direct.value

    private val preference = mutableStateOf(DirectPreference.AUTO)
    val directPreference: DirectPreference get() = preference.value

    private val latencies = mutableStateOf<Map<DirectChannel, DirectLatency?>>(emptyMap())
    val directLatencies: Map<DirectChannel, DirectLatency?> get() = latencies.value

    private val active = mutableStateOf<DirectChannel?>(null)
    val activeChannel: DirectChannel? get() = active.value

    private val probingState = mutableStateOf(false)
    val directProbing: Boolean get() = probingState.value

    private val probedState = mutableStateOf(false)
    val directProbed: Boolean get() = probedState.value

    /** 系统 VPN（VpnService 的 tun）是否在跑。 */
    private val vpnOn = mutableStateOf(false)

    /** 系统 HTTP 代理（Wi-Fi 代理 / 全局代理 / VPN 自带代理）是否配了。 */
    private val proxyOn = mutableStateOf(false)

    /** 免代理直连会被系统 VPN / 代理自动让路（开关开着也不会走直连）。 */
    val directBypassed: Boolean get() = vpnOn.value || proxyOn.value

    /** 这次请求实际是否走 ECH。 */
    val echActive: Boolean get() = active.value == DirectChannel.ECH

    private val dohProviderState = mutableStateOf(DohProvider.DNSPOD)
    val directDohProvider: DohProvider get() = dohProviderState.value

    private val dohCustomUrlState = mutableStateOf("")
    val directDohCustomUrl: String get() = dohCustomUrlState.value

    private val mirrorHostState = mutableStateOf("")
    val directMirrorHost: String get() = mirrorHostState.value

    private val customHostsState = mutableStateOf("")
    val directCustomHosts: String get() = customHostsState.value

    @Volatile
    private var quicBroken = false

    @Volatile
    private var dohBroken = false

    @Volatile
    private var lastProbeAt = 0L

    private val probing = AtomicBoolean(false)
    private val failCounts = ConcurrentHashMap<DirectChannel, Int>()
    private val coolingUntil = ConcurrentHashMap<DirectChannel, Long>()

    private val probeExecutor = Executors.newFixedThreadPool(3) { runnable ->
        Thread(runnable, "direct-probe").apply { isDaemon = true }
    }
    private val probeCollector = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "direct-probe-collector").apply { isDaemon = true }
    }

    private var watching = false
    private var watchedNetwork: Network? = null

    @Synchronized
    internal fun init(context: Context) {
        appContext = context.applicationContext
        settings = appContext.getSharedPreferences(PrefsKeys.FILE_SETTINGS, Context.MODE_PRIVATE)
        appCacheDir = appContext.cacheDir
        connectivity = appContext.getSystemService(ConnectivityManager::class.java)
        direct.value = supported && settings.getBoolean(PrefsKeys.DIRECT_ECH, false)
        preference.value = DirectPreference.fromId(settings.getString(PrefsKeys.DIRECT_MODE, null))
        dohProviderState.value = DohProvider.fromId(settings.getString(PrefsKeys.DIRECT_DOH_PROVIDER, null))
        dohCustomUrlState.value = settings.getString(PrefsKeys.DIRECT_DOH_URL, "").orEmpty()
        mirrorHostState.value = settings.getString(PrefsKeys.DIRECT_MIRROR_HOST, "").orEmpty()
        customHostsState.value = settings.getString(PrefsKeys.DIRECT_HOSTS, "").orEmpty()
        syncDohSettings()
        watchNetwork()
        refreshActive()
        if (directEnabled) scheduleProbe()
    }

    @Synchronized
    fun setDirect(enabled: Boolean) {
        val next = supported && enabled
        settings.edit { putBoolean(PrefsKeys.DIRECT_ECH, next) }
        direct.value = next
        refreshActive()
        if (next) scheduleProbe()
    }

    fun setDirectPreference(value: DirectPreference) {
        settings.edit { putString(PrefsKeys.DIRECT_MODE, value.id) }
        preference.value = value
        refreshActive()
        if (value == DirectPreference.AUTO && directEnabled && !directBypassed) scheduleProbe(force = false)
    }

    /** 保存 DoH / 图片镜像 / 自定义 Hosts 配置；变更后清空 DoH 缓存并在使用时重新测速。 */
    fun setDohSettings(
        provider: DohProvider,
        customUrl: String,
        mirrorHost: String,
        customHosts: String,
    ) {
        val url = customUrl.trim()
        val mirror = DohRules.normalizeMirrorHost(mirrorHost)
        val hosts = customHosts.trim()
        dohProviderState.value = provider
        dohCustomUrlState.value = url
        mirrorHostState.value = mirror
        customHostsState.value = hosts
        settings.edit {
            putString(PrefsKeys.DIRECT_DOH_PROVIDER, provider.id)
            putString(PrefsKeys.DIRECT_DOH_URL, url)
            putString(PrefsKeys.DIRECT_MIRROR_HOST, mirror)
            putString(PrefsKeys.DIRECT_HOSTS, hosts)
        }
        syncDohSettings()
        refreshActive()
        if (directEnabled && !directBypassed) scheduleProbe(force = true)
    }

    private fun syncDohSettings() {
        DohSettings.update(
            provider = dohProviderState.value,
            customUrl = dohCustomUrlState.value,
            mirrorHost = mirrorHostState.value,
            customHostsRaw = customHostsState.value,
        )
    }

    private fun dohAvailable(): Boolean = supported && DohRules.hasEndpoint(
        dohProviderState.value,
        dohCustomUrlState.value,
    )

    private fun refreshActive() {
        active.value = DirectSelector.choose(
            enabled = directEnabled,
            bypassed = directBypassed,
            preference = directPreference,
            echSupported = echSupported,
            quicAvailable = supported && !quicBroken,
            dohAvailable = dohAvailable() && !dohBroken,
            latencies = latencies.value,
            cooling = coolingChannels(),
        )
    }

    private fun coolingChannels(): Set<DirectChannel> {
        val now = SystemClock.elapsedRealtime()
        return coolingUntil.filterValues { until -> until > now }.keys
    }

    internal fun reportChannelFailure(channel: DirectChannel) {
        val count = failCounts.merge(channel, 1, Int::plus) ?: 1
        if (count < FAILURE_THRESHOLD) return
        failCounts[channel] = 0
        coolingUntil[channel] = SystemClock.elapsedRealtime() + COOLDOWN_MS
        refreshActive()
        scheduleProbe(force = true)
    }

    internal fun reportChannelSuccess(channel: DirectChannel) {
        val hadFailure = failCounts.remove(channel) != null
        val hadCooling = coolingUntil.remove(channel) != null
        if (hadFailure || hadCooling) refreshActive()
    }

    /**
     * 跟着默认网络走：VPN 起来了、代理改了、换成别的网络，都马上刷新。
     *
     * 需要 ACCESS_NETWORK_STATE（清单里已有）；注册失败就当作没有代理，直连照旧用开关状态。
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
                    refreshActive()
                }
            }
        }
        runCatching { manager.registerDefaultNetworkCallback(callback) }.onFailure { watching = false }
            .onSuccess { watching = true }
    }

    private fun refresh(network: Network?) {
        val manager = connectivity ?: return
        val networkChanged = watchedNetwork != network
        watchedNetwork = network
        if (network == null) {
            val changed = networkChanged || vpnOn.value || proxyOn.value
            vpnOn.value = false
            proxyOn.value = false
            if (changed) {
                QuicTransport.onNetworkChanged()
                refreshActive()
            }
            return
        }
        val caps = runCatching { manager.getNetworkCapabilities(network) }.getOrNull()
        val link = runCatching { manager.getLinkProperties(network) }.getOrNull()
        val nextVpn = caps?.hasTransport(NetworkCapabilities.TRANSPORT_VPN) == true
        val nextProxy = hasSystemProxy(link?.httpProxy)
        val changed = networkChanged || nextVpn != vpnOn.value || nextProxy != proxyOn.value
        vpnOn.value = nextVpn
        proxyOn.value = nextProxy
        if (!changed) return
        if (networkChanged) QuicTransport.onNetworkChanged()
        refreshActive()
        if (directEnabled && !directBypassed) scheduleProbe(force = true)
    }

    private fun hasSystemProxy(info: ProxyInfo?): Boolean {
        if (info == null) return false
        return EchPolicy.hasProxy(info.host, info.pacFileUrl?.toString())
    }

    /** API 的 HTTP 磁盘缓存（20MB）：排行、详情等 GET 在服务端缓存有效期内直接复用。 */
    private val httpCache: Cache? by lazy {
        appCacheDir?.let { Cache(File(it, "http_cache"), 20L * 1024 * 1024) }
    }

    /**
     * 默认 ConnectionPool 只保留 5 条空闲连接；图片 Dispatcher 放宽到每 host 12 并发后，
     * 多出来的连接用完就被回收，下一屏缩略图又得重新握手。放宽到 20 条让图片并发连接可以复用。
     */
    private val connectionPool = ConnectionPool(20, 5, TimeUnit.MINUTES)

    /** AI、更新和 ECH 配置查询都从普通客户端派生，避免循环解析。 */
    internal val base: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .connectionPool(connectionPool)
            // 遵循服务端缓存头的 HTTP 缓存：排行、详情等 GET 在有效期内直接复用，减少重复请求。
            .apply { httpCache?.let { cache(it) } }
            .build()
    }

    /** 退出登录 / 换号后清空 API 缓存，别把上一个账号上下文下的响应留给下一个账号。 */
    fun clearCache() {
        // init 之前不碰 httpCache：它按 appCacheDir 懒创建，提前读会把 null 记死
        if (appCacheDir == null) return
        runCatching { httpCache?.evictAll() }
    }

    private fun channelWatch(channel: DirectChannel): Interceptor = Interceptor { chain ->
        try {
            val response = chain.proceed(chain.request())
            reportChannelSuccess(channel)
            response
        } catch (error: IOException) {
            reportChannelFailure(channel)
            throw error
        }
    }

    private fun buildQuicClient(baseClient: OkHttpClient, watch: DirectChannel? = null): OkHttpClient {
        val builder = baseClient.newBuilder()
        NoSniTransport.apply(builder, baseClient)
        // 图片无 SNI 直连固定走 HTTP/1.1，避免多图复用同一连接被一起干扰（移植自 Pixiv-Shaft）。
        builder.protocols(listOf(Protocol.HTTP_1_1))
        if (watch != null) builder.addInterceptor(channelWatch(watch))
        builder.addInterceptor(QuicTransport.interceptor(appContext))
        return builder.build()
    }

    /** 给网络自检、测速用：按通道构造客户端，不挂失败计数。 */
    internal fun buildChannelClient(baseClient: OkHttpClient, channel: DirectChannel): OkHttpClient = when (channel) {
        DirectChannel.ECH -> if (echSupported) EchTransport.build(baseClient) else baseClient
        DirectChannel.QUIC -> buildQuicClient(baseClient)
        DirectChannel.DOH -> DohTransport.buildClient(baseClient)
    }

    private val ech: OkHttpClient by lazy {
        if (!echSupported) {
            base
        } else {
            EchTransport.build(base.newBuilder().addInterceptor(channelWatch(DirectChannel.ECH)).build())
        }
    }

    private val quic: OkHttpClient? by lazy {
        if (!supported) {
            null
        } else {
            runCatching { buildQuicClient(base, DirectChannel.QUIC) }.onFailure {
                quicBroken = true
                refreshActive()
            }.getOrNull()
        }
    }

    private val doh: OkHttpClient? by lazy {
        if (!supported) {
            null
        } else {
            runCatching { DohTransport.buildClient(base.newBuilder().addInterceptor(channelWatch(DirectChannel.DOH)).build()) }
                .onFailure {
                    dohBroken = true
                    refreshActive()
                }.getOrNull()
        }
    }

    /**
     * 图片请求（Coil）专用：API 与图片共用默认每 host 5 并发会限制 i.pximg.net 的缩略图加载，
     * 单独放宽 Dispatcher 上限；仍复用同一连接池，并跟随直连通道切换。
     *
     * 图片不吃 API 的 HTTP 缓存（cache(null)）：Coil 自己有磁盘缓存，别让缩略图把 20MB 的 API 条目挤掉。
     */
    private val imageDispatcher = okhttp3.Dispatcher().apply {
        maxRequests = 64
        maxRequestsPerHost = 12
    }

    private val imageBase: OkHttpClient by lazy {
        base.newBuilder().cache(null).dispatcher(imageDispatcher).addInterceptor(ShaftImg.interceptor).build()
    }

    private val imageEch: OkHttpClient by lazy {
        ech.newBuilder().cache(null).dispatcher(imageDispatcher).addInterceptor(ShaftImg.interceptor).build()
    }

    private val imageQuic: OkHttpClient? by lazy {
        quic?.newBuilder()?.cache(null)?.dispatcher(imageDispatcher)?.addInterceptor(ShaftImg.interceptor)?.build()
    }

    private val imageDoh: OkHttpClient? by lazy {
        doh?.newBuilder()?.cache(null)?.dispatcher(imageDispatcher)?.addInterceptor(ShaftImg.interceptor)?.build()
    }

    val client: OkHttpClient get() = when (active.value) {
        DirectChannel.ECH -> ech
        DirectChannel.QUIC -> quic ?: activeFallback()
        DirectChannel.DOH -> doh ?: activeFallback()
        null -> base
    }

    private fun activeFallback(): OkHttpClient {
        refreshActive()
        return when (active.value) {
            DirectChannel.ECH -> ech
            DirectChannel.QUIC -> quic ?: base
            DirectChannel.DOH -> doh ?: base
            null -> base
        }
    }

    val imageClient: OkHttpClient get() = when (active.value) {
        DirectChannel.ECH -> imageEch
        DirectChannel.QUIC -> imageQuic ?: imageBase
        DirectChannel.DOH -> imageDoh ?: imageBase
        null -> imageBase
    }

    /**
     * 并发测 ECH / QUIC / DoH 的接口和图片耗时，完后自动按延迟重选通道。
     * 测速期间不发正在运行的 App 请求；每轮最多 25 秒。
     */
    fun scheduleProbe(force: Boolean = true) {
        if (!supported || !directEnabled || directBypassed) return
        if (!force && latencies.value.isNotEmpty() && SystemClock.elapsedRealtime() - lastProbeAt < PROBE_TTL_MS) return
        if (!probing.compareAndSet(false, true)) return
        probingState.value = true
        val channels = buildList {
            if (echSupported) add(DirectChannel.ECH)
            add(DirectChannel.QUIC)
            if (dohAvailable() && !dohBroken) add(DirectChannel.DOH)
        }
        val results = ConcurrentHashMap<DirectChannel, DirectLatency>()
        val latch = CountDownLatch(channels.size)
        for (channel in channels) {
            probeExecutor.execute {
                try {
                    results[channel] = measureChannel(channel)
                } catch (_: Throwable) {
                    // 这个通道当前不可用，不记录延迟。
                } finally {
                    latch.countDown()
                }
            }
        }
        probeCollector.execute {
            try {
                latch.await(25, TimeUnit.SECONDS)
                latencies.value = channels.associateWith { results[it] }
                probedState.value = true
                lastProbeAt = SystemClock.elapsedRealtime()
            } finally {
                probing.set(false)
                probingState.value = false
                refreshActive()
            }
        }
    }

    private fun measureChannel(channel: DirectChannel): DirectLatency {
        val probeBase = base.newBuilder()
            .cache(null)
            .connectionPool(ConnectionPool())
            .callTimeout(8, TimeUnit.SECONDS)
            .connectTimeout(5, TimeUnit.SECONDS)
            .readTimeout(8, TimeUnit.SECONDS)
            .build()
        val client = buildChannelClient(probeBase, channel)
        try {
            val apiMs = timed(client, Request.Builder().url(PROBE_API).build()) { code -> code in 200..399 }
            val imageRequest = Request.Builder()
                .url(PROBE_IMAGE)
                .header("Referer", "https://www.pixiv.net/")
                .build()
            val imageMs = timed(client, imageRequest) { code -> code == 200 }
            return DirectLatency(apiMs, imageMs)
        } finally {
            client.connectionPool.evictAll()
        }
    }

    private inline fun timed(client: OkHttpClient, request: Request, accept: (Int) -> Boolean): Long {
        val start = SystemClock.elapsedRealtime()
        client.newCall(request).execute().use { response ->
            if (!accept(response.code)) throw IOException("HTTP ${response.code}")
        }
        return (SystemClock.elapsedRealtime() - start).coerceAtLeast(1L)
    }
}
