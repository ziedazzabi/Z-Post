package com.zied.zpost.platforms

import com.zied.zpost.data.LocalPost
import com.zied.zpost.data.PlatformInfo
import com.zied.zpost.data.Token
import java.io.File

const val GRAPH_VERSION = "v24.0"
const val DAY_MS = 86_400_000L

class PublishJob(val post: LocalPost, val text: String, val video: File, val token: Token)

class PublishResult(val status: String, val url: String? = null, val note: String? = null)

/** One social platform: sign-in, token refresh and publishing. All calls are blocking. */
interface PlatformApi {
    val info: PlatformInfo
    fun authUrl(state: String, codeChallenge: String): String
    fun exchange(code: String, codeVerifier: String): Token
    /** A fresh token when the current one is close to expiry, otherwise null. */
    fun refreshIfNeeded(t: Token): Token? = null
    fun publish(job: PublishJob): PublishResult
}

/** Caption for one platform: its own text (or the shared one) + hashtags, fitted to the platform's limit. */
fun composeText(post: LocalPost, platform: PlatformInfo): String {
    val base = (post.captions[platform.id]?.takeIf { it.isNotBlank() } ?: post.caption).trim()
    val all = post.hashtags.map { it.trim() }.filter { it.isNotEmpty() }
        .map { if (it.startsWith("#")) it else "#$it" }
        .filterNot { base.contains(it) }
    // X is short: keep at most 3 hashtags there.
    val tags = (if (platform == PlatformInfo.X) all.take(3) else all).toMutableList()
    fun join() = if (tags.isEmpty()) base else "$base\n\n${tags.joinToString(" ")}"
    var text = join()
    while (text.codePointCount(0, text.length) > platform.limit && tags.isNotEmpty()) {
        tags.removeAt(tags.size - 1)
        text = join()
    }
    return cut(text, platform.limit)
}

private fun cut(s: String, n: Int): String {
    if (s.codePointCount(0, s.length) <= n) return s
    val end = s.offsetByCodePoints(0, n - 1)
    return s.substring(0, end).trimEnd() + "…"
}
