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
}
