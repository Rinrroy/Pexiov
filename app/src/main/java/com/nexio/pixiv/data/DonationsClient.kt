package com.nexio.pixiv.data

import com.google.gson.JsonElement
import com.google.gson.JsonParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request

/** 一条公开的捐赠记录（服务端已把匿名项替换成「匿名」）。 */
data class DonationItem(
    val nickname: String,
    val amount: String,
    val time: String,
    val remark: String,
)

/** 捐赠名单一页；[failed] 用来区分「拉取失败」和「成功但为空」。 */
data class DonationsPage(
    val records: List<DonationItem>,
    val hasMore: Boolean = false,
    val failed: Boolean = false,
)

/**
 * 捐赠名单的数据层：接口与 VPS 上的 `/opt/pexiov-feedback/server.py` 对应。
 *
 * 与反馈同一台 VPS（自签 CA 已在 network_security_config 里信任），只读两个 GET：
 * `/api/donations`（按时间倒序分页）与 `/api/donations/top`（累计金额前三，匿名不进榜）。
 */
object DonationsClient {
    internal const val BASE_URL = "https://103.236.70.241:23533/api/donations"
    const val PAGE_SIZE = 10

    suspend fun fetch(offset: Int = 0, limit: Int = PAGE_SIZE): DonationsPage = withContext(Dispatchers.IO) {
        runCatching {
            val body = get("$BASE_URL?limit=$limit&offset=$offset")
            val root = JsonParser.parseString(body).asJsonObject
            DonationsPage(
                records = parse(root.get("records")),
                hasMore = root.get("has_more")?.takeIf { it.isJsonPrimitive }?.asBoolean == true,
            )
        }.getOrElse { DonationsPage(emptyList(), failed = true) }
    }

    /** 累计赞助前三；失败返回空列表（榜单直接不显示，不打扰页面）。 */
    suspend fun fetchTop(limit: Int = 3): List<DonationItem> = withContext(Dispatchers.IO) {
        runCatching {
            val body = get("$BASE_URL/top?limit=$limit")
            val root = JsonParser.parseString(body).asJsonObject
            parse(root.get("records"))
        }.getOrDefault(emptyList())
    }

    private fun get(url: String): String {
        val request = Request.Builder().url(url).header("Accept", "application/json").build()
        AppHttp.client.newCall(request).execute().use { response ->
            check(response.isSuccessful) { "HTTP ${response.code}" }
            return response.body?.string().orEmpty()
        }
    }

    private fun parse(raw: JsonElement?): List<DonationItem> {
        val array = raw?.takeIf { it.isJsonArray }?.asJsonArray ?: return emptyList()
        return array.mapNotNull { element ->
            element.takeIf { it.isJsonObject }?.asJsonObject?.let { obj ->
                fun str(name: String): String = obj.get(name)
                    ?.takeIf { it.isJsonPrimitive }
                    ?.asString
                    .orEmpty()
                DonationItem(
                    nickname = str("nickname"),
                    amount = str("amount"),
                    time = str("time"),
                    remark = str("remark"),
                )
            }
        }
    }
}
