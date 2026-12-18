package com.nexio.pixiv.data

import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.nexio.pixiv.data.PixivParsers.obj
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

internal enum class FollowVisibility(val value: String) { PUBLIC("public"), PRIVATE("private") }

internal data class FollowedAuthor(val user: PixivUser, val account: String, val works: List<Illust>)

internal data class FollowingPage(val authors: List<FollowedAuthor>, val nextOffset: Int?) {
    fun append(page: FollowingPage): FollowingPage =
        FollowingPage((authors + page.authors).distinctBy { it.user.userId }, page.nextOffset)

    companion object {
        fun parse(body: String, owner: Long, visibility: FollowVisibility, offset: Int): FollowingPage {
            val root = JsonParser.parseString(body).asJsonObject
            val entries = root.get("user_previews")?.takeIf { it.isJsonArray }?.asJsonArray ?: error("Missing user_previews")
            val authors = entries.mapNotNull { item ->
                val preview = item.takeIf { it.isJsonObject }?.asJsonObject ?: return@mapNotNull null
                val user = preview.obj("user") ?: return@mapNotNull null
                val id = user.text("id").toLongOrNull()?.takeIf { it > 0 } ?: return@mapNotNull null
                val avatar = user.obj("profile_image_urls")
                val icon = avatar?.text("medium").orEmpty().ifBlank { avatar?.text("px_170x170").orEmpty() }
                val profile = PixivUser(id, user.text("name").ifBlank { "UID $id" }, icon)
                val works = if (preview.text("is_muted") == "true") {
                    emptyList()
                } else {
                    preview.get("illusts")?.takeIf { it.isJsonArray }?.asJsonArray?.mapNotNull { entry ->
                        entry.takeIf { it.isJsonObject }?.asJsonObject?.let { parseWork(it, profile) }
                    }.orEmpty().distinctBy { it.id }
                }
                FollowedAuthor(profile, user.text("account"), works)
            }.distinctBy { it.user.userId }
            check(entries.size() == 0 || authors.isNotEmpty()) { "Invalid author data" }
            val next = root.text("next_url").toHttpUrlOrNull()?.takeIf {
                it.isHttps && it.host == "app-api.pixiv.net" && it.port == 443 && it.encodedPath == "/v1/user/following" &&
                    it.queryParameter("user_id")?.let { uid -> uid.toLongOrNull() == owner } != false &&
                    it.queryParameter("restrict")?.let { mode -> mode == visibility.value } != false
            }?.queryParameter("offset")?.toIntOrNull()?.takeIf { it > offset && authors.isNotEmpty() }
            return FollowingPage(authors, next)
        }

        private fun JsonObject.text(name: String) = get(name)?.takeIf { it.isJsonPrimitive }?.asString.orEmpty()

        private fun parseWork(obj: JsonObject, user: PixivUser): Illust? {
            if (obj.text("visible") == "false" || obj.text("is_muted") == "true") return null
            val work = runCatching { PixivParsers.parseAppIllust(obj, 0) }.getOrNull() ?: return null
            if (work.id <= 0 || (work.userId != 0L && work.userId != user.userId)) return null
            val thumb = work.thumbUrl.ifBlank { obj.obj("image_urls")?.text("square_medium").orEmpty() }
            if (thumb.isBlank()) return null
            return work.copy(
                userId = user.userId,
                userName = user.name,
                thumbUrl = thumb,
                aiType = obj.text("illust_ai_type").toIntOrNull() ?: work.aiType,
                pageCount = obj.text("page_count").toIntOrNull()?.coerceAtLeast(1) ?: work.pageCount,
                type = when (obj.text("type")) {
                    "manga" -> 1
                    "ugoira" -> 2
                    else -> work.type
                },
            )
        }
    }
}
