package com.nexio.pixiv.data

/**
 * UA 收口：网页接口、登录 WebView 各一份口径，别再散在调用点里各写一遍。
 *
 * 桌面 UA 给排行 / 搜索 / 作品页用；移动 UA 只给登录 WebView，
 * 换安卓系统邮件式的原生 UA 会被 pixiv 判成可疑客户端。
 * 移动 UA 的设备型号 / 系统版本必须用本机真实值（取自 Build），
 * 以前写死 Pixel 8，WebView 里登 Google 账号会被认成 Pixel 8。
 */
internal object UserAgents {

    /** 桌面 Chrome：网页接口统一口径。 */
    const val DESKTOP = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 " +
        "(KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36"

    /** 取不到系统 WebView 默认 UA 的 Chrome 版本时兜底。 */
    const val FALLBACK_CHROME_VERSION = "120.0.0.0"

    private val chromeVersionRegex = Regex("Chrome/([0-9][0-9.]*)")

    /**
     * Android Chrome UA：登录 WebView 用。
     *
     * [model] / [androidVersion] 传本机 `Build.MODEL` / `Build.VERSION.RELEASE`；
     * [chromeVersion] 从系统 WebView 默认 UA 里取 `Chrome/x.y.z.w`，取不到用 [FALLBACK_CHROME_VERSION]。
     * 括号里的型号字符做清洗，避免 `)` 之类破坏 UA 结构。
     */
    fun mobile(
        model: String,
        androidVersion: String,
        chromeVersion: String = FALLBACK_CHROME_VERSION,
    ): String {
        val cleanModel = model.replace("(", "").replace(")", "").trim()
        val cleanVersion = androidVersion.replace("(", "").replace(")", "").trim()
        val device = when {
            cleanVersion.isNotEmpty() && cleanModel.isNotEmpty() -> "Android $cleanVersion; $cleanModel"
            cleanModel.isNotEmpty() -> cleanModel
            cleanVersion.isNotEmpty() -> "Android $cleanVersion"
            else -> "Android"
        }
        val chrome = chromeVersion.takeIf { it.isNotBlank() } ?: FALLBACK_CHROME_VERSION
        return "Mozilla/5.0 (Linux; $device) AppleWebKit/537.36 " +
            "(KHTML, like Gecko) Chrome/$chrome Mobile Safari/537.36"
    }

    /** 从系统 WebView 默认 UA（如 `... Chrome/132.0.6834.163 Mobile Safari/537.36`）取 Chrome 版本。 */
    fun chromeVersionFrom(defaultUserAgent: String?): String? =
        chromeVersionRegex.find(defaultUserAgent.orEmpty())?.groupValues?.get(1)
}
