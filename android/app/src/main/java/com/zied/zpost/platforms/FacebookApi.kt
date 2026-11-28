package com.zied.zpost.platforms

import com.zied.zpost.data.PlatformInfo
import com.zied.zpost.data.Store
import com.zied.zpost.data.Token
import com.zied.zpost.net.Http

/** Facebook Page Reels, uploaded straight from the phone. */
object FacebookApi : PlatformApi {
    override val info = PlatformInfo.FACEBOOK
    private const val GRAPH = "https://graph.facebook.com/$GRAPH_VERSION"
    private const val SCOPES = "pages_show_list,pages_manage_posts,pages_read_engagement,read_insights,business_management"

    override fun authUrl(state: String, codeChallenge: String) =
        "https://www.facebook.com/$GRAPH_VERSION/dialog/oauth?" + Http.query(
            "client_id" to Store.key("fb_app_id"),
            "redirect_uri" to Store.REDIRECT_URI,
            "state" to state,
            "scope" to SCOPES,
            "response_type" to "code",
        )

    override fun exchange(code: String, codeVerifier: String): Token {
        val short = Http.get(
            "$GRAPH/oauth/access_token?" + Http.query(
                "client_id" to Store.key("fb_app_id"),
                "client_secret" to Store.key("fb_app_secret"),
                "redirect_uri" to Store.REDIRECT_URI,
                "code" to code,
            ),
        )
        val long = Http.get(
            "$GRAPH/oauth/access_token?" + Http.query(
                "grant_type" to "fb_exchange_token",
                "client_id" to Store.key("fb_app_id"),
                "client_secret" to Store.key("fb_app_secret"),
                "fb_exchange_token" to short.getString("access_token"),
            ),
        )
        // A Page token obtained from a long-lived user token does not expire.
        val pages = Http.get(
            "$GRAPH/me/accounts?" + Http.query("fields" to "id,name,access_token", "access_token" to long.getString("access_token")),
        ).optJSONArray("data")
        val page = pages?.optJSONObject(0) ?: throw Exception("لا توجد صفحة فيسبوك تديرها بهذا الحساب")
        return Token(
            accessToken = page.getString("access_token"),
            refreshToken = null,
            expiresAt = 0,
            accountId = page.getString("id"),
            name = page.getString("name"),
            username = null,
        )
    }

    override fun publish(job: PublishJob): PublishResult {
        val token = job.token.accessToken
        val pageId = job.token.accountId
        val videoId = Http.postForm("$GRAPH/$pageId/video_reels", mapOf("upload_phase" to "start", "access_token" to token))
            .getString("video_id")

        Http.sendFile(
            "https://rupload.facebook.com/video-upload/$GRAPH_VERSION/$videoId",
            job.video,
            headers = mapOf(
                "Authorization" to "OAuth $token",
                "offset" to "0",
                "file_size" to job.video.length().toString(),
            ),
        )

        Http.postForm(
            "$GRAPH/$pageId/video_reels",
            mapOf(
                "upload_phase" to "finish",
                "video_id" to videoId,
                "video_state" to "PUBLISHED",
                "description" to job.text,
                "access_token" to token,
            ),
        )

        Http.poll(6_000, 8 * 60_000, "معالجة فيسبوك للفيديو") {
            val st = Http.get("$GRAPH/$videoId?" + Http.query("fields" to "status", "access_token" to token))
                .optJSONObject("status")
            when {
                st == null -> null
                st.optString("video_status") == "error" -> throw Exception("فيسبوك رفض الفيديو: $st")
                st.optJSONObject("publishing_phase")?.optString("status") == "complete" -> true
                st.optString("video_status") == "ready" -> true
                else -> null
            }
        }
        return PublishResult("published", url = "https://www.facebook.com/reel/$videoId")
    }
}
