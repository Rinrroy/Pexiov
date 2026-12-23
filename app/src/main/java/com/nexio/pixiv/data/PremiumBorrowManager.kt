package com.nexio.pixiv.data

import android.content.Context
import ceui.pixiv.nana7mi.session.BorrowSource
import ceui.pixiv.nana7mi.session.BorrowedSession
import ceui.pixiv.nana7mi.session.PixShaftAccountPayload
import ceui.pixiv.nana7mi.session.PixShaftBorrowClient
import ceui.pixiv.nana7mi.session.PixShaftHttpRequest
import ceui.pixiv.nana7mi.session.PixShaftHttpResponse
import ceui.pixiv.nana7mi.session.PixShaftHttpTransport
import ceui.pixiv.nana7mi.session.PixShaftQuotaResult
import ceui.pixiv.nana7mi.session.PixivOAuthFailureMatcher
import com.nexio.pixiv.BuildConfig
import java.io.File
import java.io.IOException
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.Call
import okhttp3.Callback
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response

/** 上游 Pixiv app-api 的非 2xx 响应：带上状态码和错误体，交给借号库识别 OAuth 过期并刷新重放。 */
internal class PixivAppHttpException(
    val statusCode: Int,
    val errorBody: String,
) : IOException("Pixiv HTTP $statusCode")

/** 把 Pexiov 统一 OkHttp 实例桥接给 pixiv-premium-session，不新建 OkHttpClient。 */
private class OkHttpBorrowTransport(
    private val clientProvider: () -> OkHttpClient,
) : PixShaftHttpTransport {
    override suspend fun execute(request: PixShaftHttpRequest): PixShaftHttpResponse =
        suspendCancellableCoroutine { cont ->
            val builder = Request.Builder().url(request.url)
            request.headers.forEach { (name, value) ->
                builder.header(name, value)
            }
            val bytes = request.bodyBytes()
            val mediaType = request.contentType?.toMediaTypeOrNull()
            when (request.method) {
                "GET" -> builder.get()
                "HEAD" -> builder.head()
                "DELETE" -> if (bytes != null) builder.delete(bytes.toRequestBody(mediaType)) else builder.delete()
                else -> builder.method(request.method, (bytes ?: ByteArray(0)).toRequestBody(mediaType))
            }
            val call = clientProvider().newCall(builder.build())
            cont.invokeOnCancellation { call.cancel() }
            call.enqueue(
                object : Callback {
                    override fun onFailure(call: Call, e: IOException) {
                        if (cont.isActive) cont.resumeWithException(e)
                    }

                    override fun onResponse(call: Call, response: Response) {
                        response.use { resp ->
                            val respBody = try {
                                resp.body?.string().orEmpty()
                            } catch (io: IOException) {
                                if (cont.isActive) cont.resumeWithException(io)
                                return
                            }
                            val headerMap = LinkedHashMap<String, String>()
                            for (i in 0 until resp.headers.size) {
                                headerMap[resp.headers.name(i)] = resp.headers.value(i)
                            }
                            if (cont.isActive) {
                                cont.resume(
                                    PixShaftHttpResponse(
                                        statusCode = resp.code,
                                        body = respBody,
                                        headers = headerMap,
                                    ),
                                )
                            }
                        }
                    }
                },
            )
        }
}

/** 进程级 PixShaft 借号客户端，供用户主动发起的热度搜索按次创建隔离的 BorrowedSession。 */
internal object PremiumBorrowManager {
    private val bgScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile
    private var appContext: Context? = null

    @Volatile
    private var clientInstance: PixShaftBorrowClient? = null

    /** 当前客户端是用哪份凭据建的：服务端轮换凭据后据此重建。 */
    @Volatile
    private var clientCredential: BorrowCredential? = null

    /** 是否已拿到可用的 PixShaft 凭据（服务端下发或本机缓存）；没有时热度搜索照旧只走 popular-preview。 */
    val isConfigured: Boolean
        get() = BorrowCredentials.peek()?.isUsable == true

    fun init(context: Context) {
        appContext = context.applicationContext
        BorrowCredentials.init(context)
        BorrowCredentials.warmUp()
    }

    /** 同一份凭据复用客户端；凭据变了（服务端轮换）就关掉旧的再建。 */
    @Synchronized
    private fun clientFor(credential: BorrowCredential): PixShaftBorrowClient? {
        if (!credential.isUsable) return null
        val ctx = appContext ?: return null
        clientInstance?.let { current ->
            if (!current.isClosed && clientCredential == credential) return current
            try {
                current.close()
            } catch (_: Exception) {
                // 旧客户端关不掉也不影响换用新凭据
            }
        }
        val variant = if (BuildConfig.DEBUG) "debug" else "release"
        return PixShaftBorrowClient.create {
            clientId = credential.clientId
            clientSecret = credential.clientSecret
            borrowSource = BorrowSource.variant("pexiov", variant)
            storageDirectory = File(ctx.noBackupFilesDir, "pixshaft-borrow")
            // 访问 pixshaft.com 用普通客户端；刷新 Pixiv OAuth 跟随 ECH 直连开关
            httpTransport = OkHttpBorrowTransport { AppHttp.base }
            pixivHttpTransport = OkHttpBorrowTransport { AppHttp.client }
            authFailureClassifier = PixivOAuthFailureMatcher.classifier(
                httpStatus = { (it as? PixivAppHttpException)?.statusCode },
                errorBody = { (it as? PixivAppHttpException)?.errorBody },
            )
        }.also {
            clientInstance = it
            clientCredential = credential
        }
    }

    /** 每次新搜索创建一份隔离的会话：翻页复用同一份，取消 / 重置时随搜索一起丢弃。 */
    suspend fun newSession(): BorrowedSession<PixShaftAccountPayload>? {
        val credential = BorrowCredentials.resolve() ?: return null
        return clientFor(credential)?.newSession()
    }

    suspend fun queryQuota(uid: Long): PixShaftQuotaResult? {
        if (uid <= 0L) return null
        val credential = BorrowCredentials.resolve() ?: return null
        return clientFor(credential)?.queryQuota(uid)
    }

    /** Pixiv 退出登录时清理受限借号会话（后台 best-effort）。 */
    fun logoutAsync() {
        val current = clientInstance ?: return
        bgScope.launch {
            runCatching { current.logout() }
        }
    }
}
