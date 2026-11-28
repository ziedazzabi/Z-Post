package com.zied.zpost.platforms

import android.util.Base64
import com.zied.zpost.data.PlatformInfo
import com.zied.zpost.data.Store
import com.zied.zpost.data.Token
import com.zied.zpost.net.FileRangeBody
import com.zied.zpost.net.Http
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject

/** X API v2: OAuth 2.0 with PKCE, chunked video upload, then a post. Each call uses paid X API credits. */
object XApi : PlatformApi {
    override val info = PlatformInfo.X
    private const val API = "https://api.x.com/2"
    private const val SCOPES = "tweet.read tweet.write users.read media.write offline.access"
    private const val CHUNK = 4L * 1024 * 1024

    private fun basic(): String {
        val raw = "${Store.key("x_client_id")}:${Store.key("x_client_secret")}"
        return "Basic " + Base64.encodeToString(raw.toByteArray(), Base64.NO_WRAP)
    }

    override fun authUrl(state: String, codeChallenge: String) =
        "https://x.com/i/oauth2/authorize?" + Http.query(
            "response_type" to "code",
            "client_id" to Store.key("x_client_id"),
            "redirect_uri" to Store.REDIRECT_URI,
            "scope" to SCOPES,
            "state" to state,
            "code_challenge" to codeChallenge,
            "code_challenge_method" to "S256",
        )

    override fun exchange(code: String, codeVerifier: String): Token {
        val r = Http.postForm(
            "$API/oauth2/token",
            mapOf(
                "code" to code,
                "grant_type" to "authorization_code",
                "redirect_uri" to Store.REDIRECT_URI,
                "code_verifier" to codeVerifier,
                "client_id" to Store.key("x_client_id"),
            ),
            mapOf("Authorization" to basic()),
        )
        val access = r.getString("access_token")
        val me = Http.get("$API/users/me", mapOf("Authorization" to "Bearer $access")).getJSONObject("data")
        return Token(
            accessToken = access,
            refreshToken = r.optString("refresh_token").ifEmpty { null },
            expiresAt = System.currentTimeMillis() + r.optLong("expires_in", 7200) * 1000,
            accountId = me.getString("id"),
            name = me.optString("name"),
            username = me.optString("username").ifEmpty { null },
        )
    }

    override fun refreshIfNeeded(t: Token): Token? {
        if (t.expiresAt - System.currentTimeMillis() > 5 * 60_000) return null
        val r = Http.postForm(
            "$API/oauth2/token",
            mapOf(
                "grant_type" to "refresh_token",
                "refresh_token" to (t.refreshToken ?: ""),
                "client_id" to Store.key("x_client_id"),
            ),
            mapOf("Authorization" to basic()),
        )
        return t.copy(
            accessToken = r.getString("access_token"),
            refreshToken = r.optString("refresh_token").ifEmpty { t.refreshToken },
            expiresAt = System.currentTimeMillis() + r.optLong("expires_in", 7200) * 1000,
        )
    }

    override fun publish(job: PublishJob): PublishResult {
        val bearer = "Bearer ${job.token.accessToken}"
        val auth = mapOf("Authorization" to bearer)
        val size = job.video.length()

        val mediaId = Http.postJson(
            "$API/media/upload/initialize",
            JSONObject().put("media_type", "video/mp4").put("total_bytes", size).put("media_category", "tweet_video"),
            auth,
        ).json().getJSONObject("data").getString("id")

        var offset = 0L
        var segment = 0
        while (offset < size) {
            val len = minOf(CHUNK, size - offset)
            val body = MultipartBody.Builder().setType(MultipartBody.FORM)
                .addFormDataPart("segment_index", segment.toString())
                .addFormDataPart("media", "chunk.mp4", FileRangeBody(job.video, offset, len, "video/mp4".toMediaType()))
                .build()
            Http.call(Request.Builder().url("$API/media/upload/$mediaId/append").header("Authorization", bearer).post(body).build())
            offset += len
            segment++
        }

        var info = Http.postEmpty("$API/media/upload/$mediaId/finalize", auth).optJSONObject("data")?.optJSONObject("processing_info")
        if (info != null && info.optString("state") != "succeeded") {
            Http.poll(maxOf(3, info.optInt("check_after_secs", 5)) * 1000L, 5 * 60_000, "معالجة X للفيديو") {
                info = Http.get("$API/media/upload?" + Http.query("command" to "STATUS", "media_id" to mediaId), auth)
                    .optJSONObject("data")?.optJSONObject("processing_info")
                when (info?.optString("state")) {
                    null, "succeeded" -> true
                    "failed" -> throw Exception("X رفض الفيديو: ${info?.optJSONObject("error")}")
                    else -> null
                }
            }
        }

        val post = Http.postJson(
            "$API/tweets",
            JSONObject().put("text", job.text).put("media", JSONObject().put("media_ids", JSONArray(listOf(mediaId)))),
            auth,
        ).json().getJSONObject("data")
        val user = job.token.username ?: "i"
        return PublishResult("published", url = "https://x.com/$user/status/${post.getString("id")}")
    }
}
