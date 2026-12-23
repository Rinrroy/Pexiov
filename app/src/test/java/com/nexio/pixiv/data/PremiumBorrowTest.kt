package com.nexio.pixiv.data

import ceui.pixiv.nana7mi.session.PixivOAuthFailureMatcher
import ceui.pixiv.nana7mi.session.SearchCacheProtocol
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 借号库纯逻辑接线的轻量单测：OAuth 失败识别、翻页游标域名校验（不发真实网络）。 */
class PremiumBorrowTest {

    private val classifier = PixivOAuthFailureMatcher.classifier(
        httpStatus = { (it as? PixivAppHttpException)?.statusCode },
        errorBody = { (it as? PixivAppHttpException)?.errorBody },
    )

    @Test
    fun oauthExpiredBodyIsClassifiedAsExpired() {
        val expired = PixivAppHttpException(
            400,
            """{"errors":{"system":{"message":"Error occurred at the OAuth process."}}}""",
        )
        assertTrue(classifier.isAccessTokenExpired(expired))
        // 包一层 cause 也能顺着 cause 链认出来
        assertTrue(classifier.isAccessTokenExpired(RuntimeException("wrapped", expired)))
    }

    @Test
    fun nonOAuthFailuresAreNotClassifiedAsExpired() {
        assertFalse(classifier.isAccessTokenExpired(PixivAppHttpException(404, "not found")))
        assertFalse(classifier.isAccessTokenExpired(PixivAppHttpException(500, "server error")))
        assertFalse(classifier.isAccessTokenExpired(PixivAppHttpException(400, """{"error":"bad_request"}""")))
        assertFalse(classifier.isAccessTokenExpired(IllegalStateException("plain")))
    }

    @Test
    fun safePixivNextUrlOnlyAllowsOfficialHost() {
        assertTrue(
            SearchCacheProtocol.isSafePixivNextUrl(
                "https://app-api.pixiv.net/v1/search/illust?word=test&sort=popular_desc&offset=30",
            ),
        )
        assertTrue(SearchCacheProtocol.isSafePixivNextUrl(null))
        assertFalse(SearchCacheProtocol.isSafePixivNextUrl("https://evil.example.com/v1/search/illust"))
        assertFalse(SearchCacheProtocol.isSafePixivNextUrl("http://app-api.pixiv.net/v1/search/illust"))
        assertFalse(SearchCacheProtocol.isSafePixivNextUrl("https://app-api.pixiv.net.evil.com/v1/search"))
    }

    @Test
    fun cachedSearchBatchParsesIllustsAndNextUrl() {
        val batch = PixivParsers.parseCachedAppSearchBatch(
            """
            {"illusts":[{"id":123,"title":"t","user":{"id":7,"name":"u"}}],
             "next_url":"https://app-api.pixiv.net/v1/search/illust?word=test&offset=30"}
            """.trimIndent(),
        )
        assertEquals(1, batch!!.items.size)
        assertEquals(123L, batch.items[0].id)
        assertEquals("https://app-api.pixiv.net/v1/search/illust?word=test&offset=30", batch.nextUrl)
    }

    @Test
    fun cachedSearchBatchReturnsNullOnBrokenOrUnsafePayload() {
        // 缺 illusts 数组：不能当成「命中了一页空结果」，要交给 SDK 降级走实时请求
        assertNull(PixivParsers.parseCachedAppSearchBatch("""{"next_url":null}"""))
        assertNull(PixivParsers.parseCachedAppSearchBatch("not json"))
        assertNull(
            PixivParsers.parseCachedAppSearchBatch(
                """{"illusts":[],"next_url":"https://evil.example.com/v1/search/illust?offset=30"}""",
            ),
        )
        // 最后一页没有 next_url 属于正常结构，仍算命中
        val last = PixivParsers.parseCachedAppSearchBatch("""{"illusts":[]}""")
        assertTrue(last != null && last.nextUrl == null)
    }
}
