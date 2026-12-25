package com.nexio.pixiv.data

import com.nexio.pixiv.BuildConfig

/**
 * PixShaft 接入地址：借号接口直连 pixshaft.com，数据接口直连 open.pixshaft.com。
 * 凭据随包内嵌（已与作者确认）；VPS 中转只保留监控用途（/stats），不再作为客户端保底。
 */
internal object PixShaftRelay {
    /** 数据接口中转根地址，末尾带 `/`。 */
    const val BASE_URL = "https://103.236.70.241:23533/api/pixshaft/"

    /** 借号直连根地址。 */
    const val BORROW_DIRECT_URL = "https://pixshaft.com/"

    /** 数据接口直连根地址（open.pixshaft.com，client_credentials 令牌）。 */
    const val DATA_DIRECT_URL = "https://open.pixshaft.com/"

    /** 构建时没有注入凭据（如无 local.properties 的开发构建）时退回中转占位值。 */
    const val PLACEHOLDER_CLIENT_ID = "pexiov-relay"
    const val PLACEHOLDER_CLIENT_SECRET = "pexiov-relay"

    /** 是否已打包真实借号凭据；缺凭据的开发构建不应拿占位值直打生产 pixshaft.com 撞 401。 */
    val hasEmbeddedBorrowCredentials: Boolean
        get() = BuildConfig.PIXSHAFT_CLIENT_ID.isNotBlank() && BuildConfig.PIXSHAFT_CLIENT_SECRET.isNotBlank()

    /** 借号凭据：优先用打包进 BuildConfig 的真实凭据。 */
    val borrowClientId: String
        get() = BuildConfig.PIXSHAFT_CLIENT_ID.ifBlank { PLACEHOLDER_CLIENT_ID }

    val borrowClientSecret: String
        get() = BuildConfig.PIXSHAFT_CLIENT_SECRET.ifBlank { PLACEHOLDER_CLIENT_SECRET }

    /** 借号一律直连 pixshaft.com（不再经 VPS 中转）。 */
    val borrowBaseUrl: String
        get() = BORROW_DIRECT_URL

    /** 数据接口一律直连 open.pixshaft.com（不再经 VPS 中转）。 */
    val dataBaseUrl: String
        get() = DATA_DIRECT_URL

    /** 数据接口地址（榜单 / 检索 / 推荐等）。 */
    fun dataUrl(path: String): String = dataBaseUrl + path.trimStart('/')
}
