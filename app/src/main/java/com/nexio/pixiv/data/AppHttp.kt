package com.nexio.pixiv.data

import java.util.concurrent.TimeUnit
import okhttp3.OkHttpClient

/**
 * 全应用唯一的 OkHttpClient 出处。
 *
 * 多个实例会各自维护连接池与 Dispatcher 线程池，丢掉 HTTP/2 与 TLS 复用；
 * 需要不同配置（CookieJar / 拦截器）时从 [newBuilder] 派生，共享底层连接池。
 * 机器检查见 tools/check_rules.sh 规则 2。
 */
object AppHttp {
    val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            // 免代理直连：固定 IP 解析 + pixiv 风控头 + 连接失败重试（见 PixivNet）
            .dns(PixivNet.dns)
            .addInterceptor(PixivNet.RetryInterceptor())
            .addInterceptor(PixivNet.ClientHeaderInterceptor())
            .build()
    }

    /** 在共享连接池的基础上派生定制客户端（如 Coil 的 Referer 拦截器）。 */
    fun newBuilder(): OkHttpClient.Builder = client.newBuilder()
}
