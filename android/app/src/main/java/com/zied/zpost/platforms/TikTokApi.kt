package com.zied.zpost.platforms

import com.zied.zpost.data.PlatformInfo
import com.zied.zpost.data.Store
import com.zied.zpost.data.Token
import com.zied.zpost.net.Http
import org.json.JSONObject

/**
 * TikTok Content Posting API.
 * Default: the video goes to the TikTok inbox as a draft (works before TikTok's audit).
 * With "direct" on in Settings: public post (needs the Content Posting audit).
 */
object TikTokApi : PlatformApi {
    override val info = PlatformInfo.TIKTOK
    private const val API = "https://open.tiktokapis.com/v2"
    private const val SCOPES = "user.info.basic,video.upload,video.publish,video.list"
    private const val MB = 1024L * 1024

    override fun authUrl(state: String, codeChallenge: String) =
        "https://www.tiktok.com/v2/auth/authorize/?" + Http.query(
            "client_key" to Store.key("tiktok_client_key"),
            "scope" to SCOPES,
            "response_type" to "code",
            "redirect_uri" to Store.REDIRECT_URI,
            "state" to state,
        )

    private fun tokenFrom(r: JSONObject, old: Token?): Token {
        if (r.has("error") && r.optString("error").isNotEmpty()) {
            throw Exception("تيك توك: ${r.optString("error_description", r.optString("error"))}")
        }
        return Token(
            accessToken = r.getString("access_token"),
            refreshToken = r.optString("refresh_token").ifEmpty { old?.refreshToken },
            expiresAt = System.currentTimeMillis() + r.optLong("expires_in", 86400) * 1000,
            accountId = r.optString("open_id").ifEmpty { old?.accountId ?: "" },
            name = old?.name ?: "TikTok",
            username = old?.username,
        )
    }

    override fun exchange(code: String, codeVerifier: String): Token {
        val r = Http.postForm(
            "$API/oauth/token/",
            mapOf(
                "client_key" to Store.key("tiktok_client_key"),
                "client_secret" to Store.key("tiktok_client_secret"),
                "code" to code,
                "grant_type" to "authorization_code",
                "redirect_uri" to Store.REDIRECT_URI,
            ),
        )
        val t = tokenFrom(r, null)
        val user = runCatching {
            Http.get("$API/user/info/?fields=open_id,display_name", mapOf("Authorization" to "Bearer ${t.accessToken}"))
                .getJSONObject("data").getJSONObject("user")
        }.getOrNull()
        return t.copy(name = user?.optString("display_name")?.ifEmpty { null } ?: "TikTok")
    }

    /** Access tokens last 24 hours; refresh when under one hour remains. */
    override fun refreshIfNeeded(t: Token): Token? {
        if (t.expiresAt - System.currentTimeMillis() > 3_600_000) return null
        val r = Http.postForm(
            "$API/oauth/token/",
            mapOf(
                "client_key" to Store.key("tiktok_client_key"),
                "client_secret" to Store.key("tiktok_client_secret"),
                "grant_type" to "refresh_token",
                "refresh_token" to (t.refreshToken ?: ""),
            ),
        )
        return tokenFrom(r, t)
    }

    override fun publish(job: PublishJob): PublishResult {
        val auth = mapOf("Authorization" to "Bearer ${job.token.accessToken}")
        val size = job.video.length()
        // One chunk up to 64 MB; larger files use 10 MB chunks with the remainder in the last one.
        val chunk = if (size <= 64 * MB) size else 10 * MB
        val count = if (size <= 64 * MB) 1 else (size / chunk).toInt()
        val source = JSONObject().put("source", "FILE_UPLOAD").put("video_size", size)
            .put("chunk_size", chunk).put("total_chunk_count", count)

        val init = if (Store.tiktokDirect) {
            val options = Http.postJson("$API/post/publish/creator_info/query/", JSONObject(), auth).json()
                .optJSONObject("data")?.optJSONArray("privacy_level_options")
            val public = (0 until (options?.length() ?: 0)).any { options!!.getString(it) == "PUBLIC_TO_EVERYONE" }
            Http.postJson(
                "$API/post/publish/video/init/",
                JSONObject()
                    .put(
                        "post_info",
                        JSONObject()
                            .put("title", job.text)
                            .put("privacy_level", if (public) "PUBLIC_TO_EVERYONE" else "SELF_ONLY")
                            .put("disable_comment", false)
                            .put("disable_duet", false)
                            .put("disable_stitch", false)
                            .put("is_aigc", job.post.aiGenerated),
                    )
                    .put("source_info", source),
                auth,
            ).json()
        } else {
            Http.postJson("$API/post/publish/inbox/video/init/", JSONObject().put("source_info", source), auth).json()
        }
        val err = init.optJSONObject("error")
        if (err != null && err.optString("code") !in listOf("", "ok")) {
            throw Exception("تيك توك: ${err.optString("message", err.optString("code"))}")
        }
        val data = init.getJSONObject("data")
        val publishId = data.getString("publish_id")
        val uploadUrl = data.getString("upload_url")

        for (i in 0 until count) {
            val start = i * chunk
            val end = if (i == count - 1) size else start + chunk // the last chunk takes the remainder
            Http.sendFile(
                uploadUrl, job.video, method = "PUT", contentType = "video/mp4",
                offset = start, length = end - start,
                headers = mapOf("Content-Range" to "bytes $start-${end - 1}/$size"),
            )
        }

        val final = Http.poll(5_000, 5 * 60_000, "معالجة تيك توك للفيديو") {
            val d = Http.postJson("$API/post/publish/status/fetch/", JSONObject().put("publish_id", publishId), auth).json()
                .optJSONObject("data")
            when (val st = d?.optString("status")) {
                "FAILED" -> throw Exception("تيك توك: ${d?.optString("fail_reason") ?: "فشل"}")
                "PUBLISH_COMPLETE", "SEND_TO_USER_INBOX" -> st
                else -> null
            }
        }
        return if (final == "SEND_TO_USER_INBOX") {
            PublishResult("draft", note = "في صندوق تيك توك — افتح تطبيق تيك توك واضغط نشر")
        } else {
            PublishResult("published")
        }
    }
}
