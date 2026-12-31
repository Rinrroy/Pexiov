package com.nexio.pixiv.data

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.core.net.toUri
import com.nexio.pixiv.WebViewActivity

/**
 * 把链接交给「外部」。
 *
 * 应用自己声明了 pixiv 域名的 VIEW 过滤器，直接 ACTION_VIEW 会被自己接住，
 * 表现就是「点了没反应」。这里先排除本应用，实在找不到浏览器再用系统 WebView 打开。
 */
object ExternalOpen {

    /**
     * 探测浏览器用的通用 HTTPS 地址。不能拿目标 pixiv 链接来探测：当 Pexiov 被设为该域名的
     * 默认处理者时，带域名的查询可能只返回 Pexiov。通用地址也不会命中只认特定域名的深链应用。
     */
    internal const val BROWSER_PROBE_URL = "https://example.com/"

    /**
     * FANBOX 原生页面打开器（由 Compose 层注入，识别 fanbox.cc 链接后压一页原生 FANBOX 页面）。
     * 未注入或不是 FANBOX 链接时退回外部浏览器，行为与旧版一致。
     */
    @Volatile
    var fanboxOpener: ((String) -> Boolean)? = null

    /**
     * 打开一个网页链接：FANBOX 链接优先交给应用内的原生 FANBOX 页面，其余交给外部浏览器。
     */
    fun open(context: Context, url: String): Boolean {
        if (FanboxLink.parse(url) != null) {
            val opened = fanboxOpener?.let { runCatching { it(url) }.getOrDefault(false) } == true
            if (opened) return true
        }
        val uri = runCatching { url.toUri() }.getOrNull() ?: return false
        if (browser(context, uri)) return true
        return runCatching {
            context.startActivity(
                Intent(context, WebViewActivity::class.java)
                    .putExtra(WebViewActivity.EXTRA_URL, url)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
            true
        }.getOrDefault(false)
    }

    /** 只交给真正的浏览器（找不到就返回 false，不退回内置 WebView）——浏览器登录用。 */
    fun openBrowser(context: Context, url: String): Boolean {
        val uri = runCatching { url.toUri() }.getOrNull() ?: return false
        return browser(context, uri)
    }

    private fun browser(context: Context, uri: Uri): Boolean {
        val target = Intent(Intent.ACTION_VIEW, uri).addCategory(Intent.CATEGORY_BROWSABLE)
        val web = uri.scheme.equals("https", true) || uri.scheme.equals("http", true)
        // 通用地址只做本地探测；非网页协议仍交给原协议的处理程序。
        val probe = if (web) Intent(target).setData(BROWSER_PROBE_URL.toUri()) else target
        val handlers = resolveHandlers(context, probe)
        val targetHandlers = if (web) resolveHandlers(context, target) else handlers
        val plan = planBrowserChoice(handlers, targetHandlers, context.packageName)
        if (!plan.hasExternalBrowser) return false

        // 如果再次让系统按目标域名筛选，已关联的深链应用仍可能挤掉所有浏览器。
        // 每个浏览器只提供一个原网址的候选，由同一个系统选择器展示，绝不直接启动首项。
        val choices = plan.externalPackages.map { pkg -> Intent(target).setPackage(pkg) }
        val chooser = Intent.createChooser(choices.first(), null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (choices.size > 1) {
            chooser.putExtra(Intent.EXTRA_ALTERNATE_INTENTS, choices.drop(1).toTypedArray())
        }
        if (plan.ownHandlers.isNotEmpty()) {
            chooser.putExtra(
                Intent.EXTRA_EXCLUDE_COMPONENTS,
                plan.ownHandlers.map { ComponentName(it.packageName, it.activityName) }.toTypedArray(),
            )
        }
        return runCatching {
            context.startActivity(chooser)
            true
        }.getOrDefault(false)
    }

    private fun resolveHandlers(context: Context, intent: Intent): List<ResolvedViewHandler> =
        runCatching {
            // MATCH_ALL 保留非默认浏览器，MATCH_DEFAULT_ONLY 只匹配可以隐式启动的 Activity。
            context.packageManager.queryIntentActivities(intent, PackageManager.MATCH_DEFAULT_ONLY or PackageManager.MATCH_ALL)
        }.getOrDefault(emptyList()).map {
            ResolvedViewHandler(it.activityInfo.packageName, it.activityInfo.name)
        }
}

/** 系统解析出的 VIEW 处理组件（只保留包名/Activity 名，便于纯 JVM 测试选择策略）。 */
internal data class ResolvedViewHandler(val packageName: String, val activityName: String)

/** 弹系统浏览器选择器所需的决策；ownHandlers 仅用于从选择器中排除自身。 */
internal data class BrowserChoice(
    /** 通用 HTTPS 探测确认的第三方浏览器；不受目标 pixiv 域名的默认处理设置影响。 */
    val externalPackages: List<String>,
    /** 通用探测与目标地址探测发现的自身组件，全部从选择器排除。 */
    val ownHandlers: List<ResolvedViewHandler>,
) {
    val hasExternalBrowser: Boolean get() = externalPackages.isNotEmpty()
}

/**
 * 不凭目标深链地址判断浏览器是否存在：externalPackages 只取普通 HTTPS 探测到的第三方处理者。
 * targetHandlers 只额外用于收集要排除的自身组件；普通深链应用不会出现在通用探测里。
 * 同一组件被 PackageManager 返回多次时只计一次。
 */
internal fun planBrowserChoice(
    browserHandlers: List<ResolvedViewHandler>,
    targetHandlers: List<ResolvedViewHandler>,
    ownPackage: String,
): BrowserChoice {
    val browsers = browserHandlers.filterValid().distinct()
    val targets = targetHandlers.filterValid().distinct()
    return BrowserChoice(
        externalPackages = browsers
            .asSequence()
            .map { it.packageName }
            .filter { it != ownPackage }
            .distinct()
            .toList(),
        ownHandlers = (browsers + targets).filter { it.packageName == ownPackage }.distinct(),
    )
}

private fun List<ResolvedViewHandler>.filterValid(): List<ResolvedViewHandler> =
    filter { it.packageName.isNotBlank() && it.activityName.isNotBlank() }
