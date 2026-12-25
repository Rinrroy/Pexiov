package com.nexio.pixiv.data

import ceui.pixiv.nana7mi.session.BorrowSource
import ceui.pixiv.nana7mi.session.PixShaftBorrowClient
import ceui.pixiv.nana7mi.session.PixShaftHttpResponse
import ceui.pixiv.nana7mi.session.PixShaftHttpTransport
import ceui.pixiv.nana7mi.session.PixShaftSessionStore
import ceui.pixiv.nana7mi.session.PixivOAuthFailureMatcher
import ceui.pixiv.nana7mi.session.SearchCacheKind
import ceui.pixiv.nana7mi.session.SearchCacheProtocol
import ceui.pixiv.nana7mi.session.executeFirstPage
import ceui.pixiv.nana7mi.session.executeNextPage
import ceui.pixiv.nana7mi.session.firstPageHooks
import ceui.pixiv.nana7mi.session.nextPageHooks
import com.google.gson.JsonParser
import java.net.SocketTimeoutException
import java.util.concurrent.CopyOnWriteArrayList
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 借号库纯逻辑接线的轻量单测：OAuth 失败识别、翻页游标域名校验与借号遥测链路（不发真实网络）。 */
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
    fun telemetryErrorClassifierMapsPixivHttpAndTransportFailures() {
        val http = PremiumBorrowManager.telemetryErrorClassifier.classify(
            RuntimeException("wrapped", PixivAppHttpException(429, "rate limited")),
        )
        assertEquals("http", http.errorType)
        assertEquals(429, http.httpStatus)
        assertEquals("http_429", http.defaultReason)

        val timeout = PremiumBorrowManager.telemetryErrorClassifier.classify(SocketTimeoutException("timeout"))
        assertEquals("network_timeout", timeout.errorType)
        assertNull(timeout.httpStatus)
        assertEquals("network_failure", timeout.defaultReason)
    }

    @Test
    fun telemetryFlowReportsFirstAndNextPageUnderSameFlowId() = runBlocking {
        val batches = CopyOnWriteArrayList<String>()
        val now = System.currentTimeMillis()
        val transport = PixShaftHttpTransport { req ->
            when {
                req.url.endsWith("/v1/borrow/session") -> PixShaftHttpResponse(
                    statusCode = 201,
                    body =
                        """
                        {
                            "token_type":"Bearer",
                            "access_token":"ps_borrow_at_brw_test.sig",
                            "expires_in":600,
                            "access_expires_at":${now + 600_000L},
                            "refresh_token":"ps_borrow_rt_brw_test.sig",
                            "refresh_expires_in":2592000,
                            "refresh_expires_at":${now + 2_592_000_000L},
                            "uid":42,
                            "scope":"nana7mi:borrow",
                            "app":"pexiov"
                        }
                        """.trimIndent(),
                )
                req.url.endsWith("/v1/account/nana7mi") -> PixShaftHttpResponse(
                    statusCode = 200,
                    body =
                        """
                        {
                            "uid":1001,
                            "updatedAt":$now,
                            "expiresAt":${now + 3_300_000L},
                            "expired":false,
                            "account":{
                                "access_token":"pixiv-at-1001",
                                "refresh_token":"pixiv-rt-1001",
                                "expires_in":3600,
                                "token_type":"bearer",
                                "user":{"id":1001,"is_premium":true}
                            }
                        }
                        """.trimIndent(),
                )
                req.url.endsWith("/v1/account/nana7mi/telemetry/batch") -> {
                    batches.add(req.bodyBytes()?.toString(Charsets.UTF_8).orEmpty())
                    PixShaftHttpResponse(200, """{"ok":true,"accepted":4,"stored":4,"duplicate":0,"rejected":0}""")
                }
                else -> PixShaftHttpResponse(404, """{"error":"not_found"}""")
            }
        }
        val client = PixShaftBorrowClient.create {
            clientId = "ps_test_client"
            clientSecret = "test-secret-0123456789"
            borrowSource = BorrowSource.variant("pexiov", "release")
            appVersion = "1.6.129"
            appChannel = "release"
            sessionStore = PixShaftSessionStore.inMemory()
            httpTransport = transport
            telemetryErrorClassifier = PremiumBorrowManager.telemetryErrorClassifier
        }
        try {
            val session = client.newSession()
            val flow = client.beginTelemetryFlow(42L, SearchCacheKind.ILLUST, "miku")!!
            session.executeFirstPage {
                requesterUid(42L)
                hooks(flow.firstPageHooks())
                request { "p1" }
                fallback { "fallback" }
            }
            session.executeNextPage {
                requesterUid(42L)
                hooks(flow.nextPageHooks())
                directRequest { "direct" }
                endPagination { "end" }
                request { "p2" }
            }
            assertEquals(4, client.flushTelemetry())
            assertEquals(1, batches.size)
            val events = JsonParser.parseString(batches[0]).asJsonObject.getAsJsonArray("events")
            assertEquals(4, events.size())
            val nextEvent = events[3].asJsonObject
            assertEquals(flow.flowId, nextEvent["flowId"].asString)
            assertEquals("request", nextEvent["eventType"].asString)
            assertEquals("next", nextEvent["page"].asString)
            assertEquals("borrowed_official", nextEvent["route"].asString)
            assertEquals(1001L, nextEvent["borrowedUid"].asLong)
        } finally {
            client.close()
        }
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

    @Test
    fun illustFirstPageCacheKeyIncludesBookmarkMinInCanonicalOrder() {
        val keyWithoutBookmarks = SearchCacheProtocol.firstPageKey(
            kind = SearchCacheKind.ILLUST,
            params = PixivUrls.illustCacheParams("miku", "popular_desc", null, null, minBookmarks = 0),
        )
        val keyWithBookmarks = SearchCacheProtocol.firstPageKey(
            kind = SearchCacheKind.ILLUST,
            params = PixivUrls.illustCacheParams("miku", "popular_desc", null, null, minBookmarks = 1000),
        )
        val expectedWithBookmarks = SearchCacheProtocol.firstPageKey(
            kind = SearchCacheKind.ILLUST,
            params = listOf(
                "word" to "miku",
                "sort" to "popular_desc",
                "bookmark_num_min" to 1000,
                "search_ai_type" to 0,
            ),
        )
        assertEquals(expectedWithBookmarks, keyWithBookmarks)
        assertFalse(keyWithoutBookmarks == keyWithBookmarks)
    }
}
