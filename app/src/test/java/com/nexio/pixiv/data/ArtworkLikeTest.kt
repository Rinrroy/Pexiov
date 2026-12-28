package com.nexio.pixiv.data

import com.google.gson.JsonParser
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
            assertTrue(runCatching { added(raw) }.exceptionOrNull() is CommentFailure)
        }
    }
}
