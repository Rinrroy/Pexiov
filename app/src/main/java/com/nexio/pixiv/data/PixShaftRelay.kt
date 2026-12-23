package com.nexio.pixiv.data

import com.nexio.pixiv.BuildConfig

/**
 * PixShaft 接入地址：
 * - 借号接口（v1/borrow、v1/account）直连 pixshaft.com；
 * - 数据接口（榜单 / 检索 / 推荐）直连 open.pixshaft.com（client_credentials 令牌）；
 * - 凭据随包内嵌（已与作者确认）；没有内嵌凭据的开发构建退回 VPS 中转占位。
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

    /** 借号凭据：优先用打包进 BuildConfig 的真实凭据。 */
    val borrowClientId: String
        get() = BuildConfig.PIXSHAFT_CLIENT_ID.ifBlank { PLACEHOLDER_CLIENT_ID }

    val borrowClientSecret: String
        get() = BuildConfig.PIXSHAFT_CLIENT_SECRET.ifBlank { PLACEHOLDER_CLIENT_SECRET }

    /** 有真实凭据就直连 pixshaft.com；没有就退回 VPS 中转（占位凭据由中转替换）。 */
    val borrowBaseUrl: String
        get() = if (hasBundledCredential) BORROW_DIRECT_URL else BASE_URL

    val hasBundledCredential: Boolean
        get() = BuildConfig.PIXSHAFT_CLIENT_ID.isNotBlank() && BuildConfig.PIXSHAFT_CLIENT_SECRET.isNotBlank()

    /** 有内嵌凭据就直连 open.pixshaft.com，没有就退回 VPS 中转。 */
    val dataBaseUrl: String
        get() = if (hasBundledCredential) DATA_DIRECT_URL else BASE_URL

    /** 数据接口地址（榜单 / 检索 / 推荐等）。 */
    fun dataUrl(path: String): String = dataBaseUrl + path.trimStart('/')
}
