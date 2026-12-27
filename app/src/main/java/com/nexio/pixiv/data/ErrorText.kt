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
    val HINT: String get() = I18n.t(R.string.cant_connect_check_proxy)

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
                401 -> I18n.t(R.string.pixshaft_auth_error)
                403 -> I18n.t(R.string.pixshaft_cloudflare_block)
                429 -> I18n.t(R.string.pix_shaft_rate_limiting_requests)
                in 500..599 -> I18n.t(R.string.pixshaft_server_error, code)
                else -> I18n.t(R.string.pix_shaft_request_failed_http, code)
            }
        }

        httpCode(message)?.let { code ->
            return when {
                code == 401 || code == 403 ->
                    I18n.t(R.string.pixiv_blocked, code)
                code == 404 ->
                    I18n.t(R.string.page_not_found_http_404)
                code == 429 ->
                    I18n.t(R.string.too_many_requests_http_429)
                code in 500..599 ->
                    I18n.t(R.string.pixiv_hiccuped_http_try_again, code)
                else ->
                    I18n.t(R.string.that_didnt_work_http_proxy, code)
            }
        }

        return when (error) {
            is UnknownHostException -> I18n.t(R.string.pixiv_dns_error)
            is ConnectException -> I18n.t(R.string.cant_connect_proxy_running)
            is SocketTimeoutException -> I18n.t(R.string.connection_timed_out_try_another)
            is SSLException -> I18n.t(R.string.proxy_handshake_error)
            is IOException -> I18n.t(R.string.proxy_connection_error)
            else -> I18n.t(R.string.something_went_wrong_try_again)
        }
    }

    /** 只有文案、没有异常时用。 */
    fun of(message: String?): String = HINT
}
