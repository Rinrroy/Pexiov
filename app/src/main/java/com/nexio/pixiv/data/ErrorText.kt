package com.nexio.pixiv.data

import com.nexio.pixiv.R
import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import javax.net.ssl.SSLException

/** 统一的失败提示：按失败类型给不同的一句话，语气放软一点。 */
object ErrorText {

    /** 兼容旧文案。 */
    val HINT: String get() = I18n.t(R.string.local_ui_0052)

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
                401 -> I18n.t(R.string.local_ui_0003)
                403 -> I18n.t(R.string.local_ui_0001)
                429 -> I18n.t(R.string.local_ui_0006)
                in 500..599 -> I18n.t(R.string.local_ui_0004).format(code)
                else -> I18n.t(R.string.local_ui_0005).format(code)
            }
        }

        httpCode(message)?.let { code ->
            return when {
                code == 401 || code == 403 ->
                    I18n.t(R.string.local_ui_0007).format(code)
                code == 404 ->
                    I18n.t(R.string.local_ui_0019)
                code == 429 ->
                    I18n.t(R.string.local_ui_0110)
                code in 500..599 ->
                    I18n.t(R.string.local_ui_0008).format(code)
                else ->
                    I18n.t(R.string.local_ui_0109).format(code)
            }
        }

        return when (error) {
            is UnknownHostException -> I18n.t(R.string.local_ui_0050)
            is ConnectException -> I18n.t(R.string.local_ui_0051)
            is SocketTimeoutException -> I18n.t(R.string.local_ui_0137)
            is SSLException -> I18n.t(R.string.local_ui_0030)
            is IOException -> I18n.t(R.string.local_ui_0102)
            else -> I18n.t(R.string.local_ui_0054)
        }
    }

    /** 只有文案、没有异常时用。 */
    fun of(message: String?): String = HINT
}
