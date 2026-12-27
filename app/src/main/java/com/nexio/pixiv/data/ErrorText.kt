package com.nexio.pixiv.data

import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import javax.net.ssl.SSLException

/** 统一的失败提示：按失败类型给不同的一句话，语气放软一点。 */
object ErrorText {

    /** 兼容旧文案。 */
    val HINT: String get() = I18n.t("连不上喵，检查下代理？")

    private val httpPattern = Regex("HTTP\\s*(\\d{3})")
    private val pixshaftPattern = Regex("PixShaft\\s*HTTP\\s*(\\d{3})")

    private fun httpCode(message: String?): Int? =
        httpPattern.find(message.orEmpty())?.groupValues?.getOrNull(1)?.toIntOrNull()

    private fun pixshaftCode(message: String?): Int? =
        pixshaftPattern.find(message.orEmpty())?.groupValues?.getOrNull(1)?.toIntOrNull()

    fun of(error: Throwable?): String {
        val message = error?.message

        // PixShaft 数据接口（open.pixshaft.com）的错误单独说，不套 pixiv 的提示
        pixshaftCode(message)?.let { code ->
            return when (code) {
                401 -> I18n.t("PixShaft 接口认证没过喵（HTTP 401），等会儿再试或看看有没有新版本")
                403 -> I18n.t("PixShaft 接口被 Cloudflare 拦了喵（HTTP 403），当前网络的出口可能被限，换个网络（比如切到流量）试试？")
                429 -> I18n.t("PixShaft 接口请求太快了喵（HTTP 429），歇一会儿再来")
                in 500..599 -> I18n.t("PixShaft 那边打喷嚏了喵（HTTP %d），等会儿再试").format(code)
                else -> I18n.t("PixShaft 接口没成功喵（HTTP %d），等会儿再试").format(code)
            }
        }

        httpCode(message)?.let { code ->
            return when {
                code == 401 || code == 403 ->
                    I18n.t("被 pixiv 拦住啦喵（HTTP %d），换个代理节点试试？").format(code)
                code == 404 ->
                    I18n.t("这个页面找不到喵（HTTP 404），可能被删掉了")
                code == 429 ->
                    I18n.t("请求太快被限流了喵（HTTP 429），歇一会儿再来")
                code in 500..599 ->
                    I18n.t("pixiv 那边打喷嚏了喵（HTTP %d），等会儿再试").format(code)
                else ->
                    I18n.t("这次没成功喵（HTTP %d），看看代理还正常吗").format(code)
            }
        }

        return when (error) {
            is UnknownHostException -> I18n.t("找不到 pixiv 的地址喵…代理开了吗？")
            is ConnectException -> I18n.t("连不上喵，代理是不是没启动？")
            is SocketTimeoutException -> I18n.t("等太久啦喵…代理有点慢，换一个试试？")
            is SSLException -> I18n.t("握手失败喵，这个节点好像不太行")
            is IOException -> I18n.t("网络出小差喵，检查下代理和网络")
            else -> I18n.t("出了点小状况喵，待会儿再试试")
        }
    }

    /** 只有文案、没有异常时用。 */
    fun of(message: String?): String = HINT
}
