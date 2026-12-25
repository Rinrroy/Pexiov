package com.nexio.pixiv.data

import java.net.URI

/**
 * 应用内浏览器（内置网页容器）的导航规则：哪些页面留在应用内，哪些交给外部浏览器。
 *
 * - pixiv 及附属网站（FANBOX、BOOTH、pixivision、pixivFACTORY 等）留在应用内；
 * - 登录、注册、支付、订购等敏感页面一律转交外部浏览器（或系统浏览器），不在内置容器里填敏感信息；
 * - 其它站点也交给外部浏览器。
 */
internal object WebBrowserPolicy {

    enum class Decision {
        /** 留在应用内 WebView 打开。 */
        IN_APP,

        /** 交给外部浏览器（登录 / 支付等敏感页面，或非 pixiv 关联网站）。 */
        EXTERNAL,

        /** 不支持的协议（如 javascript:、file:）：拦下不打开。 */
        BLOCKED,
    }

    /** 应用内浏览器承载的 pixiv 关联网站域名（含子域）。 */
    private val affiliatedHosts = listOf(
        "pixiv.net",
        "fanbox.cc",
        "booth.pm",
        "pixivision.net",
        "pixiv.me",
        "pixivfactory.jp",
    )

    /** 登录 / 注册 / 支付相关路径片段：命中就交给外部浏览器。 */
    private val sensitivePathMarkers = listOf(
        "/login",
        "/signup",
        "/sign_up",
        "/register",
        "/password",
        "/oauth",
        "/authorize",
        "/payment",
        "/checkout",
        "/purchase",
        "/credit",
        "/billing",
        "/subscription",
        "/subscribe",
        "/order",
        "/wallet",
        "/donate",
        "/cart",
    )

    /** 账号中心域名整站敏感（登录、注册、找回密码都在这里）。 */
    private val sensitiveHosts = listOf(
        "accounts.pixiv.net",
    )

    fun hostOf(url: String?): String? {
        if (url.isNullOrBlank()) return null
        return runCatching { URI(url).host?.lowercase() }.getOrNull()?.takeIf { it.isNotBlank() }
    }

    fun isAffiliated(url: String): Boolean {
        val host = hostOf(url) ?: return false
        return affiliatedHosts.any { host == it || host.endsWith(".$it") }
    }

    fun isSensitive(url: String?): Boolean {
        if (url.isNullOrBlank()) return false
        val uri = runCatching { URI(url) }.getOrNull() ?: return false
        val host = uri.host?.lowercase().orEmpty()
        if (sensitiveHosts.any { host == it || host.endsWith(".$it") }) return true
        val path = uri.path?.lowercase().orEmpty()
        if (sensitivePathMarkers.any { marker ->
                path == marker || path.startsWith("$marker/") || path.endsWith(marker) ||
                    path.contains("$marker/") || path.contains("$marker-") || path.contains("${marker}_")
            }
        ) {
            return true
        }
        // login.php / signup.html 这类以敏感词开头加扩展名的路径
        val firstSegment = path.trimStart('/').substringBefore('/').substringBefore('.')
        return firstSegment in setOf(
            "login", "signup", "sign_up", "register", "password", "oauth", "authorize",
            "payment", "checkout", "purchase", "billing", "subscription", "subscribe", "order", "cart",
        )
    }

    fun decide(url: String?): Decision {
        if (url.isNullOrBlank()) return Decision.BLOCKED
        val uri = runCatching { URI(url) }.getOrNull() ?: return Decision.BLOCKED
        val scheme = uri.scheme?.lowercase().orEmpty()
        if (scheme != "https" && scheme != "http") return Decision.BLOCKED
        if (!isAffiliated(url)) return Decision.EXTERNAL
        if (isSensitive(url)) return Decision.EXTERNAL
        return Decision.IN_APP
    }
}
