package com.nexio.pixiv.data

/**
 * PixShaft 接入统一走自建 VPS 中转（与反馈接口同一台 VPS、同一张自签 CA）：
 * 开发者凭据只在服务端注入，客户端不持有。
 */
internal object PixShaftRelay {
    /** 中转根地址，末尾带 /：借号库会直接拼 `v1/...`。 */
    const val BASE_URL = "https://103.236.70.241:23533/api/pixshaft/"

    /** 借号库要求 clientId/clientSecret 非空；真实凭据在 VPS 上，客户端只放占位值。 */
    const val PLACEHOLDER_CLIENT_ID = "pexiov-relay"
    const val PLACEHOLDER_CLIENT_SECRET = "pexiov-relay"

    /** 数据接口地址（榜单 / 检索 / 推荐等）。 */
    fun dataUrl(path: String): String = BASE_URL + path.trimStart('/')
}
