package com.nexio.pixiv.data

import com.google.gson.JsonParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AccountInfoTest {
    private fun read(json: String, previous: AccountInfo? = null) =
        AccountInfo.read(JsonParser.parseString(json).asJsonObject, 123L, "web", previous)

    @Test
    fun masksEmailAndParsesFlags() {
        val info = read(
            """{"account":"@demo","mail_address":"demo@example.org","is_mail_authorized":1,"is_premium":false,"x_restrict":"2"}""",
        )
        assertEquals("demo", info.handle)
        assertEquals("••••••••@example.org", info.maskedEmail)
        assertEquals(true, info.verified)
        assertEquals(false, info.premium)
        assertEquals(2, info.rating)
    }

    @Test
    fun missingFieldsDoNotAssertPermissions() {
        val info = read("""{"mail_address":null,"x_restrict":9999}""")
        assertNull(info.verified)
        assertNull(info.premium)
        assertNull(info.rating)
        assertEquals("", info.maskedEmail)
    }

    @Test
    fun changedEmailDoesNotReusePreviousVerification() {
        val old = read("""{"mail_address":"a@example.org","is_mail_authorized":true}""")
        assertEquals(true, read("{}", old).verified)
        assertNull(read("""{"mail_address":"b@example.org"}""", old).verified)
        assertEquals("", read("{}").email)
    }

    @Test
    fun readsPremiumFromUserDetailProfileInsteadOfStaleCache() {
        val previousPremium = read("""{"account":"demo","is_premium":true}""")
        val detail = JsonParser.parseString(
            """{"user":{"id":42,"account":"demo"},"profile":{"is_premium":false}}""",
        ).asJsonObject
        assertEquals(false, AccountInfo.readDetailPremium(detail))
        val updated = AccountInfo.read(
            user = detail.getAsJsonObject("user"),
            expiresAt = 456L,
            method = "web",
            previous = previousPremium,
            profile = detail.getAsJsonObject("profile"),
        )
        assertEquals(false, updated.premium)

        // 响应缺少 is_premium 时，readDetailPremium 返回 null，不能把旧缓存冒充本次刷新结果
        val missing = JsonParser.parseString("""{"user":{"id":42,"account":"demo"},"profile":{}}""").asJsonObject
        assertNull(AccountInfo.readDetailPremium(missing))
    }

    @Test
    fun readDetailPremiumSupportsWrappedResponseAndUserFallback() {
        val wrapped = JsonParser.parseString(
            """{"response":{"user":{"id":42},"profile":{"is_premium":true}}}""",
        ).asJsonObject
        assertEquals(true, AccountInfo.readDetailPremium(wrapped))

        val userOnly = JsonParser.parseString(
            """{"user":{"id":42,"is_premium":false}}""",
        ).asJsonObject
        assertEquals(false, AccountInfo.readDetailPremium(userOnly))
    }
}
