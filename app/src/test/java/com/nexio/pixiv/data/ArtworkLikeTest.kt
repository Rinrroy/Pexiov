package com.nexio.pixiv.data

import com.google.gson.JsonParser
import com.nexio.pixiv.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ArtworkLikeTest : LocalizedTest() {
    private fun added(response: String) = PixivWeb.artworkLikeAdded(JsonParser.parseString(response).asJsonObject)

    @Test
    fun onlyNewLikesIncreaseTheCount() {
        assertTrue(added("""{"body":{"is_liked":false}}"""))
        assertFalse(added("""{"body":{"is_liked":true}}"""))
    }

    @Test
    fun missingOrMalformedStatusCannotCountAsSuccess() {
        for (raw in listOf("{}", """{"body":null}""", """{"body":{"is_liked":"false"}}""")) {
            val failure = runCatching { added(raw) }.exceptionOrNull()
            assertTrue(failure is CommentFailure && !failure.needLogin)
            assertEquals(I18n.t(R.string.pixiv_unknown_response), failure?.message)
        }
    }
}
