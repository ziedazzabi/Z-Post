package com.zied.zpost.platforms

import com.zied.zpost.data.PlatformInfo
import com.zied.zpost.data.Store
import com.zied.zpost.data.Token
import com.zied.zpost.net.Http
import org.json.JSONArray
import org.json.JSONObject

/** YouTube Data API v3 with a resumable upload from the phone. Vertical videos up to 3 minutes become Shorts. */
object YouTubeApi : PlatformApi {
    override val info = PlatformInfo.YOUTUBE
    private const val TOKEN_URL = "https://oauth2.googleapis.com/token"
    private const val SCOPES = "https://www.googleapis.com/auth/youtube.upload https://www.googleapis.com/auth/youtube.readonly"

    override fun authUrl(state: String, codeChallenge: String) =
        "https://accounts.google.com/o/oauth2/v2/auth?" + Http.query(
            "client_id" to Store.key("google_client_id"),
            "redirect_uri" to Store.REDIRECT_URI,
            "response_type" to "code",
            "scope" to SCOPES,
            "access_type" to "offline",
            "prompt" to "consent",
            "include_granted_scopes" to "true",
            "state" to state,
        )

    override fun exchange(code: String, codeVerifier: String): Token {
        val r = Http.postForm(
            TOKEN_URL,
            mapOf(
                "code" to code,
                "client_id" to Store.key("google_client_id"),
                "client_secret" to Store.key("google_client_secret"),
                "redirect_uri" to Store.REDIRECT_URI,
                "grant_type" to "authorization_code",
            ),
        )
        val access = r.getString("access_token")
        val refresh = r.optString("refresh_token").ifEmpty {
            throw Exception("لم يُرجع Google رمز التحديث — أزل صلاحية التطبيق من حساب Google وأعد الربط")
        }
        val ch = Http.get(
            "https://www.googleapis.com/youtube/v3/channels?part=snippet&mine=true",
            mapOf("Authorization" to "Bearer $access"),
        ).optJSONArray("items")?.optJSONObject(0) ?: throw Exception("لا توجد قناة يوتيوب على هذا الحساب")
        val snippet = ch.getJSONObject("snippet")
        return Token(
            accessToken = access,
            refreshToken = refresh,
            expiresAt = System.currentTimeMillis() + r.optLong("expires_in", 3600) * 1000,
            accountId = ch.getString("id"),
            name = snippet.optString("title", "YouTube"),
            username = snippet.optString("customUrl").ifEmpty { null }?.removePrefix("@"),
        )
    }

    override fun refreshIfNeeded(t: Token): Token? {
        if (t.expiresAt - System.currentTimeMillis() > 5 * 60_000) return null
        val r = Http.postForm(
            TOKEN_URL,
            mapOf(
                "grant_type" to "refresh_token",
                "refresh_token" to (t.refreshToken ?: ""),
                "client_id" to Store.key("google_client_id"),
                "client_secret" to Store.key("google_client_secret"),
            ),
        )
        return t.copy(
            accessToken = r.getString("access_token"),
            expiresAt = System.currentTimeMillis() + r.optLong("expires_in", 3600) * 1000,
        )
    }

    override fun publish(job: PublishJob): PublishResult {
        val auth = mapOf("Authorization" to "Bearer ${job.token.accessToken}")
        val description = if (job.text.contains("#Shorts")) job.text else "${job.text}\n\n#Shorts"
        val meta = JSONObject()
            .put(
                "snippet",
                JSONObject()
                    .put("title", title(job.post.youtubeTitle, job.post.caption))
                    .put("description", description.take(5000))
                    .put("tags", JSONArray(job.post.hashtags.map { it.removePrefix("#") }.take(30)))
                    .put("categoryId", "17"), // Sports
            )
            .put(
                "status",
                JSONObject()
                    .put("privacyStatus", "public")
                    .put("selfDeclaredMadeForKids", false)
                    .put("containsSyntheticMedia", job.post.aiGenerated),
            )

        val start = Http.postJson(
            "https://www.googleapis.com/upload/youtube/v3/videos?uploadType=resumable&part=snippet,status&notifySubscribers=true",
            meta,
            auth + mapOf(
                "X-Upload-Content-Type" to "video/mp4",
                "X-Upload-Content-Length" to job.video.length().toString(),
            ),
        )
        val uploadUrl = start.headers["Location"] ?: throw Exception("يوتيوب لم يُرجع رابط الرفع")
        val video = Http.sendFile(uploadUrl, job.video, method = "PUT", contentType = "video/mp4", headers = auth).json()
        val id = video.getString("id")
        val private = video.optJSONObject("status")?.optString("privacyStatus") == "private"
        return PublishResult(
            "published",
            url = "https://youtube.com/shorts/$id",
            note = if (private) "رُفع خاصاً: مشروع Google لم يجتز تدقيق YouTube API بعد" else null,
        )
    }

    private fun title(explicit: String, caption: String): String {
        val base = explicit.trim().ifEmpty { caption.lineSequence().firstOrNull { it.isNotBlank() }?.trim() ?: "Short" }
        val tagged = if (base.contains("#Shorts")) base else "$base #Shorts"
        return if (tagged.length <= 100) tagged else base.take(91).trim() + " #Shorts"
    }
}
