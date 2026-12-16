package com.nexio.pixiv.data

/**
 * UA 收口：网页接口、登录 WebView 各一份口径，别再散在调用点里各写一遍。
 *
 * 桌面 UA 给排行 / 搜索 / 作品页用；移动 UA 只给登录 WebView，
 * 换安卓系统邮件式的原生 UA 会被 pixiv 判成可疑客户端。
 */
internal object UserAgents {

    /** 桌面 Chrome：网页接口统一口径。 */
    const val DESKTOP = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 " +
        "(KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36"

    /** Android Chrome：登录 WebView 用。 */
    const val MOBILE = "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 " +
        "(KHTML, like Gecko) Chrome/120.0.0.0 Mobile Safari/537.36"
}
