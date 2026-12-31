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
        val probe = Intent(Intent.ACTION_VIEW, uri).addCategory(Intent.CATEGORY_BROWSABLE)
        // 不替用户按包名钦定第一个浏览器。先看系统实际能响应 VIEW 的组件：
        // 只有确认存在本应用之外的处理者才弹选择器；没有则返回 false 交给调用方回退。
        val handlers = runCatching {
            context.packageManager.queryIntentActivities(probe, PackageManager.MATCH_DEFAULT_ONLY)
        }.getOrDefault(emptyList()).map {
            ResolvedViewHandler(it.activityInfo.packageName, it.activityInfo.name)
        }
        val plan = planBrowserChoice(handlers, context.packageName)
        if (!plan.hasExternalBrowser) return false

        val chooser = Intent.createChooser(probe, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        // 本应用也声明了 pixiv 域名的 VIEW。把自己从选择器里排除，UC 等外部浏览器才会出现。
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
}

/** 系统解析出的 VIEW 处理组件（只保留包名/Activity 名，便于纯 JVM 测试选择策略）。 */
internal data class ResolvedViewHandler(val packageName: String, val activityName: String)

/** 弹系统浏览器选择器所需的决策；ownHandlers 仅用于从选择器中排除自身。 */
internal data class BrowserChoice(
    val externalPackages: List<String>,
    val ownHandlers: List<ResolvedViewHandler>,
) {
    val hasExternalBrowser: Boolean get() = externalPackages.isNotEmpty()
}

/**
 * 不再挑选第一个浏览器：保留所有第三方处理者供系统选择器展示，同时记录本应用自己的
 * VIEW Activity 以便排除。同一组件被 PackageManager 返回多次时只计一次。
 */
internal fun planBrowserChoice(
    handlers: List<ResolvedViewHandler>,
    ownPackage: String,
): BrowserChoice {
    val distinct = handlers
        .filter { it.packageName.isNotBlank() && it.activityName.isNotBlank() }
        .distinct()
    return BrowserChoice(
        externalPackages = distinct
            .asSequence()
            .map { it.packageName }
            .filter { it != ownPackage }
            .distinct()
            .toList(),
        ownHandlers = distinct.filter { it.packageName == ownPackage },
    )
}
