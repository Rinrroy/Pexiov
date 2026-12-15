package com.nexio.pixiv.data

/** 统一的失败提示：连不上或接口报错时，直接告诉用户去连代理。 */
object ErrorText {

    const val HINT = "请连接代理喵！"

    fun of(error: Throwable?): String = HINT

    fun of(message: String?): String = HINT
}
