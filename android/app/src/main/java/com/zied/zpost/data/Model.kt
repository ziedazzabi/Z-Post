package com.zied.zpost.data

import androidx.compose.ui.graphics.Color
import org.json.JSONArray
import org.json.JSONObject

/**
 * The platforms, in the order they appear in the app. `limit` = max caption length.
 * `keyFields` = developer keys the user pastes in Settings (stored only on this phone).
 */
enum class PlatformInfo(
    val id: String,
    val label: String,
    val limit: Int,
    val color: Color,
    val hint: String,
    val keyFields: List<Pair<String, String>>,
) {
    INSTAGRAM(
        "instagram", "إنستغرام", 2200, Color(0xFFE1306C),
        "يتطلب حساباً احترافياً (صانع محتوى أو أعمال)",
        listOf("ig_app_id" to "Instagram App ID", "ig_app_secret" to "Instagram App Secret"),
    ),
    YOUTUBE(
        "youtube", "يوتيوب", 5000, Color(0xFFFF0000),
        "قبل اجتياز تدقيق YouTube API تُرفع الفيديوهات خاصة",
        listOf("google_client_id" to "Google Client ID", "google_client_secret" to "Google Client Secret"),
    ),
    TIKTOK(
        "tiktok", "تيك توك", 2200, Color(0xFF25F4EE),
        "قبل موافقة تيك توك يصل الفيديو كمسودة في صندوق تطبيق تيك توك",
        listOf("tiktok_client_key" to "TikTok Client Key", "tiktok_client_secret" to "TikTok Client Secret"),
    ),
    X(
        "x", "X", 280, Color(0xFF1D9BF0),
        "يُخصم كل منشور من رصيد X API",
        listOf("x_client_id" to "X Client ID", "x_client_secret" to "X Client Secret"),
    ),
    FACEBOOK(
        "facebook", "فيسبوك", 2200, Color(0xFF1877F2),
        "ينشر على أول صفحة تديرها",
        listOf("fb_app_id" to "Facebook App ID", "fb_app_secret" to "Facebook App Secret"),
    );

    companion object {
        fun of(id: String): PlatformInfo? = entries.firstOrNull { it.id == id }
    }
}

/** A connected account and its access token. Saved only on this phone. */
data class Token(
    val accessToken: String,
    val refreshToken: String?,
    /** ms since epoch; 0 = never expires */
    val expiresAt: Long,
    /** id used in API paths (Instagram user id, Page id, channel id, open_id, X user id) */
    val accountId: String,
    val name: String,
    val username: String?,
) {
    fun toJson(): JSONObject = JSONObject()
        .put("accessToken", accessToken)
        .put("refreshToken", refreshToken ?: JSONObject.NULL)
        .put("expiresAt", expiresAt)
        .put("accountId", accountId)
        .put("name", name)
        .put("username", username ?: JSONObject.NULL)

    companion object {
        fun fromJson(o: JSONObject) = Token(
            accessToken = o.getString("accessToken"),
            refreshToken = o.optStringOrNull("refreshToken"),
            expiresAt = o.optLong("expiresAt", 0),
            accountId = o.getString("accountId"),
            name = o.optString("name"),
            username = o.optStringOrNull("username"),
        )
    }
}

data class TargetState(
    val status: String,
    val url: String? = null,
    val note: String? = null,
    val error: String? = null,
) {
    fun toJson(): JSONObject = JSONObject().put("status", status)
        .put("url", url ?: JSONObject.NULL).put("note", note ?: JSONObject.NULL).put("error", error ?: JSONObject.NULL)

    companion object {
        fun fromJson(o: JSONObject) = TargetState(
            o.getString("status"), o.optStringOrNull("url"), o.optStringOrNull("note"), o.optStringOrNull("error"),
        )
    }
}

data class LocalPost(
    val id: String,
    val createdAt: Long,
    val caption: String,
    val captions: Map<String, String>,
    val youtubeTitle: String,
    val hashtags: List<String>,
    val aiGenerated: Boolean,
    val videoPath: String,
    val targets: Map<String, TargetState>,
) {
    /** processing · done · partial · failed */
    val status: String
        get() {
            val s = targets.values.map { it.status }
            if (s.any { it == "queued" || it == "processing" }) return "processing"
            val ok = s.count { it == "published" || it == "draft" }
            return when (ok) {
                s.size -> "done"
                0 -> "failed"
                else -> "partial"
            }
        }

    fun toJson(): JSONObject = JSONObject()
        .put("id", id).put("createdAt", createdAt).put("caption", caption)
        .put("captions", JSONObject(captions as Map<*, *>))
        .put("youtubeTitle", youtubeTitle)
        .put("hashtags", JSONArray(hashtags))
        .put("aiGenerated", aiGenerated)
        .put("videoPath", videoPath)
        .put("targets", JSONObject().also { o -> targets.forEach { (k, v) -> o.put(k, v.toJson()) } })

    companion object {
        fun fromJson(o: JSONObject): LocalPost {
            val caps = o.optJSONObject("captions") ?: JSONObject()
            val tg = o.optJSONObject("targets") ?: JSONObject()
            val tags = o.optJSONArray("hashtags") ?: JSONArray()
            return LocalPost(
                id = o.getString("id"),
                createdAt = o.getLong("createdAt"),
                caption = o.optString("caption"),
                captions = caps.keys().asSequence().associateWith { caps.getString(it) },
                youtubeTitle = o.optString("youtubeTitle"),
                hashtags = (0 until tags.length()).map { tags.getString(it) },
                aiGenerated = o.optBoolean("aiGenerated", true),
                videoPath = o.getString("videoPath"),
                targets = tg.keys().asSequence().associateWith { TargetState.fromJson(tg.getJSONObject(it)) },
            )
        }
    }
}

fun JSONObject.optStringOrNull(key: String): String? =
    if (isNull(key)) null else optString(key).ifEmpty { null }

fun targetStatusLabel(status: String): String = when (status) {
    "queued" -> "في الانتظار"
    "processing" -> "جارٍ النشر"
    "published" -> "منشور"
    "draft" -> "مسودة"
    "failed" -> "فشل"
    else -> status
}

fun postStatusLabel(status: String): String = when (status) {
    "processing" -> "جارٍ النشر"
    "done" -> "نُشر على الكل"
    "partial" -> "نُشر جزئياً"
    "failed" -> "فشل"
    else -> status
}
