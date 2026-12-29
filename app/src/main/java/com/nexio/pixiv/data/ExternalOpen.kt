package com.nexio.pixiv.data

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.net.toUri
import com.nexio.pixiv.MainActivity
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
        // 0) 先挑一个能开 https 的浏览器（需要 manifest 里的 queries 声明）
        val pm = context.packageManager
        val probe = Intent(Intent.ACTION_VIEW, uri).addCategory(Intent.CATEGORY_BROWSABLE)
        val browserPackages = pm.queryIntentActivities(probe, 0)
            .map { it.activityInfo.packageName }
            .filter { it != context.packageName }
            .distinct()
        browserPackages.forEach { pkg ->
            val explicit = Intent(probe).setPackage(pkg).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (pm.resolveActivity(explicit, 0) != null) {
                runCatching {
                    context.startActivity(explicit)
                    return true
                }
            }
        }

        // 1) 再试：排除自己让系统自己选
        val base = Intent(Intent.ACTION_VIEW, uri).addCategory(Intent.CATEGORY_BROWSABLE)
        base.putExtra(
            Intent.EXTRA_EXCLUDE_COMPONENTS,
            arrayOf(ComponentName(context, MainActivity::class.java)),
        )
        runCatching {
            context.startActivity(base.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            return true
        }

        return false
    }
}
