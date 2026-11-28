package com.zied.zpost.data

import androidx.compose.ui.graphics.Color
import java.util.Date

/** The six platforms, in the order they appear in the app. `limit` = max caption length. */
enum class PlatformInfo(val id: String, val label: String, val limit: Int, val color: Color, val hint: String? = null) {
    INSTAGRAM("instagram", "إنستغرام", 2200, Color(0xFFE1306C), "يتطلب حساباً احترافياً (صانع محتوى أو أعمال)"),
    YOUTUBE("youtube", "يوتيوب", 5000, Color(0xFFFF0000), "قبل توثيق مشروع Google يُرفع الفيديو خاصاً"),
    TIKTOK("tiktok", "تيك توك", 2200, Color(0xFF25F4EE), "قبل موافقة تيك توك يصل الفيديو كمسودة في صندوق التطبيق"),
    X("x", "X", 280, Color(0xFF1D9BF0), "يُخصم كل منشور من رصيد X API"),
    FACEBOOK("facebook", "فيسبوك", 2200, Color(0xFF1877F2), "ينشر على أول صفحة تديرها"),
    THREADS("threads", "ثريدز", 500, Color(0xFF9CA3AF));

    companion object {
        fun of(id: String): PlatformInfo? = entries.firstOrNull { it.id == id }
    }
}

data class Account(
    val platform: String,
    val name: String,
    val username: String?,
    val needsReconnect: Boolean,
)

data class Post(
    val id: String,
    val caption: String,
    val createdAt: Date?,
    val status: String,
    val platforms: List<String>,
)

data class Target(
    val platform: String,
    val status: String,
    val url: String?,
    val note: String?,
    val error: String?,
)

/** Arabic label for a target status written by the server. */
fun targetStatusLabel(status: String): String = when (status) {
    "queued" -> "في الانتظار"
    "processing" -> "جارٍ النشر"
    "published" -> "منشور"
    "draft" -> "مسودة"
    "failed" -> "فشل"
    else -> status
}

fun postStatusLabel(status: String): String = when (status) {
    "uploaded", "processing" -> "جارٍ النشر"
    "done" -> "نُشر على الكل"
    "partial" -> "نُشر جزئياً"
    "failed" -> "فشل"
    else -> status
}
