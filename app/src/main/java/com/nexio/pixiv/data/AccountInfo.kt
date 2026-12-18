package com.nexio.pixiv.data

import com.google.gson.JsonObject

/** 私有字段仅取自当前账号的 OAuth 响应。缺失时不猜测账号权限。 */
internal class AccountInfo(
    val handle: String = "",
    val email: String = "",
    val verified: Boolean? = null,
    val rating: Int? = null,
    val premium: Boolean? = null,
    val expiresAt: Long = 0L,
    val method: String = "",
) {
    val maskedEmail: String
        get() = if (email.contains('@')) "••••••••@${email.substringAfterLast('@')}" else ""

    companion object {
        fun read(user: JsonObject, expiresAt: Long, method: String, previous: AccountInfo? = null): AccountInfo {
            fun value(key: String) = user.get(key)?.takeIf { it.isJsonPrimitive }?.asString?.trim()
            fun flag(key: String) = when (value(key)?.lowercase()) {
                "true", "1" -> true
                "false", "0" -> false
                else -> null
            }
            val mail = (value("mail_address") ?: value("email") ?: previous?.email).orEmpty()
            val verified = flag("is_mail_authorized") ?: flag("is_email_verified")
            return AccountInfo(
                handle = (value("account") ?: previous?.handle).orEmpty().removePrefix("@"),
                email = mail,
                verified = verified ?: previous?.takeIf { it.email == mail }?.verified,
                rating = if (user.has("x_restrict")) value("x_restrict")?.toIntOrNull()?.takeIf { it in 0..2 } else previous?.rating,
                premium = flag("is_premium") ?: previous?.premium,
                expiresAt = expiresAt,
                method = method,
            )
        }
    }
}
