package com.nexio.pixiv.data

import com.google.gson.JsonParser
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** 谷歌云盘：OAuth 纯规则 + Drive 请求组装/错误映射 + 下载队列里的云盘字段。 */
class GoogleDriveTest {
    @get:Rule val folder = TemporaryFolder()

    private val clientId = "1234567890-abcdefghijklmnop.apps.googleusercontent.com"
    private val redirect = "http://127.0.0.1:53682/"

    @Test
    fun pkceChallengeMatchesRfc7636Vector() {
        val verifier = "dBjftJeZ4CVP-mB92K27uhbUJU1p1r_wW1gFWFOEjXk"
        assertEquals("E9Melhoa2OwvFrEMTJguCHaoeK1t8URWbuGJSstw-cM", GoogleOAuth.challenge(verifier))
        val generated = GoogleOAuth.newVerifier()
        assertTrue(generated.length in 43..128)
        assertFalse(generated.contains('='))
        assertFalse(generated.contains('+'))
        assertFalse(generated.contains('/'))
        assertEquals(43, GoogleOAuth.newVerifier().length)
    }

    @Test
    fun loopbackRedirectUsesRandomPortOnLocalhost() {
        assertEquals("http://127.0.0.1:53682/", GoogleOAuth.loopbackRedirect(53682))
        assertEquals("http://127.0.0.1:1/", GoogleOAuth.loopbackRedirect(1))
    }

    @Test
    fun authUrlCarriesOfflineConsentAndPkce() {
        val url = GoogleOAuth.buildAuthUrl(clientId, redirect, "st-1", "chal")
        assertTrue(url.startsWith(GoogleOAuth.AUTH_ENDPOINT + "?"))
        assertTrue(url.contains("client_id=$clientId"))
        assertTrue(url.contains("redirect_uri=http%3A%2F%2F127.0.0.1%3A53682%2F"))
        assertTrue(url.contains("response_type=code"))
        assertTrue(url.contains("scope=openid+email+https%3A%2F%2Fwww.googleapis.com%2Fauth%2Fdrive.file"))
        assertTrue(url.contains("code_challenge=chal"))
        assertTrue(url.contains("code_challenge_method=S256"))
        assertTrue(url.contains("access_type=offline"))
        assertTrue(url.contains("prompt=consent"))
        assertTrue(url.contains("state=st-1"))
    }

    @Test
    fun parsesLoopbackRequestCodeAndErrors() {
        val ok = GoogleOAuth.parseLoopbackRequest("GET /?state=s1&code=4%2F0Ac%20x&scope=drive.file HTTP/1.1") as
            GoogleOAuth.Callback.Code
        assertEquals("4/0Ac x", ok.code)
        assertEquals("s1", ok.state)
        assertTrue(
            GoogleOAuth.parseLoopbackRequest("GET /?error=access_denied HTTP/1.1") is GoogleOAuth.Callback.Failed,
        )
        assertTrue(GoogleOAuth.parseLoopbackRequest("GET /?state=s1 HTTP/1.1") is GoogleOAuth.Callback.Failed)
        assertEquals(GoogleOAuth.Callback.None, GoogleOAuth.parseLoopbackRequest("GET /favicon.ico HTTP/1.1"))
        assertEquals(GoogleOAuth.Callback.None, GoogleOAuth.parseLoopbackRequest("GET / HTTP/1.1"))
        assertEquals(GoogleOAuth.Callback.None, GoogleOAuth.parseLoopbackRequest("POST /?code=1 HTTP/1.1"))
        assertEquals(GoogleOAuth.Callback.None, GoogleOAuth.parseLoopbackRequest(""))
    }

    @Test
    fun tokenFormsAndResponses() {
        val exchange = GoogleOAuth.codeExchangeForm("4/abc", clientId, redirect, "ver")
        assertTrue(exchange.contains("grant_type=authorization_code"))
        assertTrue(exchange.contains("code=4%2Fabc"))
        assertTrue(exchange.contains("code_verifier=ver"))
        assertTrue(exchange.contains("redirect_uri=http%3A%2F%2F127.0.0.1%3A53682%2F"))
        assertFalse(exchange.contains("client_secret"))
        val withSecret = GoogleOAuth.codeExchangeForm("4/abc", clientId, redirect, "ver", "sec-1")
        assertTrue(withSecret.contains("client_secret=sec-1"))
        val refresh = GoogleOAuth.refreshForm("r-1", clientId)
        assertTrue(refresh.contains("grant_type=refresh_token"))
        assertTrue(refresh.contains("refresh_token=r-1"))
        assertFalse(refresh.contains("client_secret"))
        assertTrue(GoogleOAuth.refreshForm("r-1", clientId, "sec-1").contains("client_secret=sec-1"))

        val token = GoogleOAuth.parseToken(
            """{"access_token":"at","expires_in":3599,"refresh_token":"rt","token_type":"Bearer"}""",
        )
        assertNotNull(token)
        assertEquals("at", token?.accessToken)
        assertEquals("rt", token?.refreshToken)
        assertEquals(3599L, token?.expiresInSeconds)
        val noRefresh = GoogleOAuth.parseToken("""{"access_token":"at2"}""")
        assertEquals("at2", noRefresh?.accessToken)
        assertNull(noRefresh?.refreshToken)
        assertEquals(3600L, noRefresh?.expiresInSeconds)
        assertNull(GoogleOAuth.parseToken("""{"error":"invalid_grant"}"""))
        assertNull(GoogleOAuth.parseToken("not json"))
        assertEquals("invalid_grant", GoogleOAuth.tokenErrorCode("""{"error":"invalid_grant","error_description":"x"}"""))
        assertEquals("test@example.com", GoogleOAuth.parseUserEmail("""{"sub":"1","email":"test@example.com"}"""))
        assertNull(GoogleOAuth.parseUserEmail("{}"))
    }

    @Test
    fun driveQueriesAndMetadata() {
        assertEquals("O\\'Brien", GoogleDriveApi.escapeQuery("O'Brien"))
        assertEquals(
            "name = 'O\\'Brien' and mimeType = 'application/vnd.google-apps.folder' and trashed = false and 'root' in parents",
            GoogleDriveApi.folderQuery("O'Brien", "root"),
        )
        val listUrl = GoogleDriveApi.folderListUrl("Pexiov", "root")
        assertTrue(listUrl.startsWith("https://www.googleapis.com/drive/v3/files?q="))
        assertTrue(listUrl.contains("spaces=drive"))
        assertTrue(GoogleDriveApi.multipartUploadUrl().contains("uploadType=multipart"))
        assertTrue(GoogleDriveApi.resumableUploadUrl().contains("uploadType=resumable"))

        val meta = JsonParser.parseString(GoogleDriveApi.metadataJson("a.jpg", "image/jpeg", "folder1")).asJsonObject
        assertEquals("a.jpg", meta.get("name").asString)
        assertEquals("image/jpeg", meta.get("mimeType").asString)
        assertEquals("folder1", meta.getAsJsonArray("parents")[0].asString)

        assertEquals("f1", GoogleDriveApi.parseFolderId("""{"files":[{"id":"f1","name":"Pexiov"}]}"""))
        assertNull(GoogleDriveApi.parseFolderId("""{"files":[]}"""))
        assertEquals("file1", GoogleDriveApi.parseFileId("""{"id":"file1","name":"a.jpg"}"""))
        assertNull(GoogleDriveApi.parseFileId("""{"error":{"code":400}}"""))

        val cache = mapOf("Pexiov" to "id0", "Pexiov/插画" to "id1")
        assertEquals(cache, GoogleDriveApi.folderCacheDecode(GoogleDriveApi.folderCacheEncode(cache)))
        assertTrue(GoogleDriveApi.folderCacheDecode("").isEmpty())
        assertTrue(GoogleDriveApi.folderCacheDecode("{broken").isEmpty())
    }

    @Test
    fun multipartEnvelopeIsWellFormed() {
        val header = GoogleDriveApi.multipartHeader("b1", """{"name":"a"}""", "image/jpeg")
        val footer = GoogleDriveApi.multipartFooter("b1")
        assertTrue(header.startsWith("--b1\r\nContent-Type: application/json; charset=UTF-8\r\n\r\n"))
        assertTrue(header.contains("--b1\r\nContent-Type: image/jpeg\r\n\r\n"))
        assertEquals("\r\n--b1--\r\n", footer)
    }

    @Test
    fun driveErrorsMapToReadableReasons() {
        assertTrue(driveFailure(401, "").needReconnect)
        val rate = driveFailure(403, """{"error":{"errors":[{"reason":"userRateLimitExceeded"}]}}""")
        assertTrue(rate.retryable)
        assertFalse(rate.needReconnect)
        val quota = driveFailure(403, """{"error":{"errors":[{"reason":"storageQuotaExceeded"}]}}""")
        assertFalse(quota.retryable)
        assertTrue(quota.message.contains("空间不够"))
        val gone = driveFailure(404, """{"error":{"message":"File not found"}}""")
        assertTrue(gone.folderMissing)
        assertTrue(driveFailure(429, "").retryable)
        assertTrue(driveFailure(503, "").retryable)
        val bad = driveFailure(400, """{"error":{"message":"Invalid Value"}}""")
        assertFalse(bad.retryable)
        assertTrue(bad.message.contains("HTTP 400"))
        assertTrue(bad.message.contains("Invalid Value"))
    }

    @Test
    fun queueKeepsPendingDriveUploadsAndPersistsFlags() {
        val target = File(folder.root, "queue.json")
        val page = DownloadPage(
            id = 42,
            index = 0,
            title = "天空",
            url = "https://i.pximg.net/42_p0.jpg",
            base = "42_p0",
            dir = "插画",
            saved = true,
            localUri = "content://media/external/images/media/5",
            driveRequested = true,
        )
        val clean = DownloadState(listOf(page))
        DownloadStore(target).save(clean)
        assertEquals(clean, DownloadStore(target).load())
        assertTrue(page.uploadPending)
        assertFalse(page.driveOnly)
        // 云盘还没传完的已保存记录不能被「清理已完成」删掉
        assertEquals(listOf(page), DownloadState(listOf(page)).clearCompleted().pages)
        val done = DownloadState(listOf(page.copy(driveDone = true)))
        assertEquals(emptyList<DownloadPage>(), done.clearCompleted().pages)
        val failed = DownloadState(listOf(page.copy(driveFailure = "超时喵")))
        assertEquals(1, failed.pages.size)
        assertNull(failed.retryDrive(page.key).pages[0].driveFailure)
        assertTrue(failed.retry(page.key).pages[0].uploadPending)
        // 只传云盘的小说条目：key 用 url 去重，不占下载进度
        val novel = DownloadPage(
            id = 0,
            index = 0,
            title = "pixiv_novel_7.txt",
            url = DriveUploadUrlPrefix + "content://media/external/downloads/9",
            base = "pixiv_novel_7",
            dir = "小说",
            saved = true,
            localUri = "content://media/external/downloads/9",
            driveRequested = true,
        )
        assertTrue(novel.driveOnly)
        assertTrue(novel.uploadPending)
        val queued = DownloadState().enqueue(listOf(novel, novel))
        assertEquals(listOf(novel), queued.pages)
        assertEquals(1, queued.pages.size)
    }
}
