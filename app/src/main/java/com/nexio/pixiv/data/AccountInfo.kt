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
        private fun value(obj: JsonObject, key: String): String? =
            obj.get(key)?.takeIf { it.isJsonPrimitive }?.asString?.trim()

        private fun flag(obj: JsonObject, key: String): Boolean? = when (value(obj, key)?.lowercase()) {
            "true", "1" -> true
            "false", "0" -> false
            else -> null
        }

        /** 从 `/v1/user/detail` 响应里提取本次权威会员状态：`profile.is_premium` 优先，缺省才回退 `user.is_premium`。 */
        fun readDetailPremium(root: JsonObject): Boolean? {
            val container = root.get("response")?.takeIf { it.isJsonObject }?.asJsonObject ?: root
            val profile = container.get("profile")?.takeIf { it.isJsonObject }?.asJsonObject
            val user = container.get("user")?.takeIf { it.isJsonObject }?.asJsonObject
            return profile?.let { flag(it, "is_premium") } ?: user?.let { flag(it, "is_premium") }
        }

        fun read(
            user: JsonObject,
            expiresAt: Long,
            method: String,
            previous: AccountInfo? = null,
            profile: JsonObject? = null,
        ): AccountInfo {
            val mail = (value(user, "mail_address") ?: value(user, "email") ?: previous?.email).orEmpty()
            val verified = flag(user, "is_mail_authorized") ?: flag(user, "is_email_verified")
            val freshPremium = profile?.let { flag(it, "is_premium") } ?: flag(user, "is_premium")
            return AccountInfo(
                handle = (value(user, "account") ?: previous?.handle).orEmpty().removePrefix("@"),
                email = mail,
                verified = verified ?: previous?.takeIf { it.email == mail }?.verified,
                rating = if (user.has("x_restrict")) {
                    value(user, "x_restrict")?.toIntOrNull()?.takeIf { it in 0..2 }
                } else {
                    previous?.rating
                },
                premium = freshPremium ?: previous?.premium,
                expiresAt = expiresAt,
                method = method,
            )
        }
    }
}
