package com.nexio.pixiv.data

import android.content.Context
import androidx.core.content.edit
import ceui.pixiv.nana7mi.session.BorrowSource
import ceui.pixiv.nana7mi.session.BorrowTelemetryErrorClassifier
import ceui.pixiv.nana7mi.session.BorrowTelemetryFlow
import ceui.pixiv.nana7mi.session.BorrowedPageCache
import ceui.pixiv.nana7mi.session.BorrowedSession
import ceui.pixiv.nana7mi.session.PixShaftAccountPayload
import ceui.pixiv.nana7mi.session.PixShaftBorrowClient
import ceui.pixiv.nana7mi.session.PixShaftHttpRequest
import ceui.pixiv.nana7mi.session.PixShaftHttpResponse
import ceui.pixiv.nana7mi.session.PixShaftHttpTransport
import ceui.pixiv.nana7mi.session.PixShaftQuotaResult
import ceui.pixiv.nana7mi.session.PixivOAuthFailureMatcher
import ceui.pixiv.nana7mi.session.SearchCacheKind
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

    fun init(context: Context) {
        val app = context.applicationContext
        appContext = app
        clearLegacyCredentials(app)
    }

    /** 旧版把服务端下发的凭据加密缓存在本机；改走中转后清掉，客户端不再留凭据。 */
    private fun clearLegacyCredentials(context: Context) {
        runCatching {
            context.getSharedPreferences(PrefsKeys.FILE_SETTINGS, Context.MODE_PRIVATE)
                .edit {
                    remove(PrefsKeys.BORROW_CLIENT_ID)
                    remove(PrefsKeys.BORROW_CLIENT_SECRET)
                    remove(PrefsKeys.BORROW_FETCH_AT)
                }
        }
    }

    /** 借号接口直连 pixshaft.com（凭据随包内嵌，已与作者确认）；缺凭据时返回 null 自动降级回热门预览。 */
    @Synchronized
    private fun borrowClient(): PixShaftBorrowClient? {
        val ctx = appContext ?: return null
        if (!PixShaftRelay.hasEmbeddedBorrowCredentials) return null
        clientInstance?.let { current ->
            if (!current.isClosed) return current
        }
        val variant = if (BuildConfig.DEBUG) "debug" else "release"
        val versionName = if (BuildConfig.DEBUG) "${BuildConfig.VERSION_NAME}-debug" else BuildConfig.VERSION_NAME
        return PixShaftBorrowClient.create {
            clientId = PixShaftRelay.borrowClientId
            clientSecret = PixShaftRelay.borrowClientSecret
            borrowSource = BorrowSource.variant("pexiov", variant)
            appVersion = versionName
            appChannel = variant
            baseUrl = PixShaftRelay.borrowBaseUrl
            storageDirectory = File(ctx.noBackupFilesDir, "pixshaft-borrow")
            // 直连 pixshaft.com 或经 pexiov.top 中转都用系统 CA
            httpTransport = OkHttpBorrowTransport { AppHttp.base }
            pixivHttpTransport = OkHttpBorrowTransport { AppHttp.client }
            authFailureClassifier = PixivOAuthFailureMatcher.classifier(
                httpStatus = { (it as? PixivAppHttpException)?.statusCode },
                errorBody = { (it as? PixivAppHttpException)?.errorBody },
            )
            telemetryErrorClassifier = this@PremiumBorrowManager.telemetryErrorClassifier
        }.also { clientInstance = it }
    }

    internal val telemetryErrorClassifier: BorrowTelemetryErrorClassifier =
        BorrowTelemetryErrorClassifier.create(
            httpStatus = { (it as? PixivAppHttpException)?.statusCode },
        )

    /** 每次新搜索创建一份隔离的会话：翻页复用同一份，取消 / 重置时随搜索一起丢弃。 */
    suspend fun newSession(): BorrowedSession<PixShaftAccountPayload>? = borrowClient()?.newSession()

    /** 为单次热度搜索打开一条借号流程遥测：首屏与后续翻页共用同一 flowId，批量异步上报。 */
    fun beginTelemetryFlow(
        requesterUid: Long,
        contentType: SearchCacheKind,
        query: String,
    ): BorrowTelemetryFlow? {
        if (requesterUid <= 0L) return null
        return borrowClient()?.beginTelemetryFlow(
            requesterUid = requesterUid,
            contentType = contentType,
            query = query,
        )
    }

    suspend fun queryQuota(uid: Long): PixShaftQuotaResult? {
        if (uid <= 0L) return null
        return borrowClient()?.queryQuota(uid)
    }

    /** 跨客户端共享搜索缓存：透传给 SDK 的只读缓存适配器，客户端未初始化时返回 null（视为未命中）。 */
    fun <T : Any> searchCache(
        kind: SearchCacheKind,
        key: String,
        maxAgeMs: Long,
        parsePage: (pageJson: String) -> T?,
    ): BorrowedPageCache<T>? = borrowClient()?.searchCache(
        kind = kind,
        key = key,
        maxAgeMs = maxAgeMs,
        parsePage = parsePage,
    )

    /** Pixiv 退出登录时清理受限借号会话（后台 best-effort）。 */
    fun logoutAsync() {
        val current = clientInstance ?: return
        bgScope.launch {
            runCatching { current.logout() }
        }
    }
}
