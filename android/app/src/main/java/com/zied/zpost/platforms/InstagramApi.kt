package com.zied.zpost.platforms

import com.zied.zpost.data.PlatformInfo
import com.zied.zpost.data.Store
import com.zied.zpost.data.Token
import com.zied.zpost.net.Http

/**
 * Instagram API with Instagram Login (professional accounts).
 * The video is sent straight from the phone with a resumable upload, so no public URL is needed.
 */
object InstagramApi : PlatformApi {
    override val info = PlatformInfo.INSTAGRAM
    private const val GRAPH = "https://graph.instagram.com/$GRAPH_VERSION"
    private const val SCOPES = "instagram_business_basic,instagram_business_content_publish,instagram_business_manage_insights"

    override fun authUrl(state: String, codeChallenge: String) =
        "https://www.instagram.com/oauth/authorize?" + Http.query(
            "client_id" to Store.key("ig_app_id"),
            "redirect_uri" to Store.REDIRECT_URI,
            "response_type" to "code",
            "scope" to SCOPES,
            "state" to state,
            "enable_fb_login" to "0",
        )

    override fun exchange(code: String, codeVerifier: String): Token {
        val short = Http.postForm(
            "https://api.instagram.com/oauth/access_token",
            mapOf(
                "client_id" to Store.key("ig_app_id"),
                "client_secret" to Store.key("ig_app_secret"),
                "grant_type" to "authorization_code",
                "redirect_uri" to Store.REDIRECT_URI,
                "code" to code.removeSuffix("#_"),
            ),
        )
        val shortToken = short.optString("access_token").ifEmpty {
            short.getJSONArray("data").getJSONObject(0).getString("access_token")
        }
        val long = Http.get(
            "https://graph.instagram.com/access_token?" + Http.query(
                "grant_type" to "ig_exchange_token",
                "client_secret" to Store.key("ig_app_secret"),
                "access_token" to shortToken,
            ),
        )
        val token = long.getString("access_token")
        val me = Http.get("$GRAPH/me?" + Http.query("fields" to "user_id,username,name", "access_token" to token))
        return Token(
            accessToken = token,
            refreshToken = null,
            expiresAt = System.currentTimeMillis() + long.optLong("expires_in", 60 * 86400) * 1000,
            accountId = me.optString("user_id").ifEmpty { me.getString("id") },
            name = me.optString("name").ifEmpty { me.optString("username") },
            username = me.optString("username").ifEmpty { null },
        )
    }

    /** Long-lived tokens last 60 days; refresh when fewer than 10 remain. */
    override fun refreshIfNeeded(t: Token): Token? {
        if (t.expiresAt - System.currentTimeMillis() > 10 * DAY_MS) return null
        val r = Http.get(
            "https://graph.instagram.com/refresh_access_token?" +
                Http.query("grant_type" to "ig_refresh_token", "access_token" to t.accessToken),
        )
        return t.copy(
            accessToken = r.getString("access_token"),
            expiresAt = System.currentTimeMillis() + r.optLong("expires_in", 60 * 86400) * 1000,
        )
    }

    override fun publish(job: PublishJob): PublishResult {
        val token = job.token.accessToken
        val igId = job.token.accountId
        val container = Http.postForm(
            "$GRAPH/$igId/media",
            mapOf(
                "media_type" to "REELS",
                "upload_type" to "resumable",
                "caption" to job.text,
                "share_to_feed" to "true",
                "access_token" to token,
            ),
        ).getString("id")

        Http.sendFile(
            "https://rupload.facebook.com/ig-api-upload/$GRAPH_VERSION/$container",
            job.video,
            headers = mapOf(
                "Authorization" to "OAuth $token",
                "offset" to "0",
                "file_size" to job.video.length().toString(),
            ),
        )

        Http.poll(5_000, 8 * 60_000, "معالجة إنستغرام للفيديو") {
            val s = Http.get("$GRAPH/$container?" + Http.query("fields" to "status_code,status", "access_token" to token))
            when (s.optString("status_code")) {
                "FINISHED" -> true
                "ERROR", "EXPIRED" -> throw Exception("إنستغرام رفض الفيديو: ${s.optString("status")}")
                else -> null
            }
        }

        val mediaId = Http.postForm("$GRAPH/$igId/media_publish", mapOf("creation_id" to container, "access_token" to token))
            .getString("id")
        val link = runCatching {
            Http.get("$GRAPH/$mediaId?" + Http.query("fields" to "permalink", "access_token" to token)).optString("permalink")
        }.getOrNull()
        return PublishResult("published", url = link)
    }
}
