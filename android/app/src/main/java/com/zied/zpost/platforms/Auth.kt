package com.zied.zpost.platforms

import android.net.Uri
import android.util.Base64
import com.zied.zpost.data.PlatformInfo
import com.zied.zpost.data.Store
import com.zied.zpost.data.Token
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.security.MessageDigest
import java.security.SecureRandom

/** Connecting accounts: builds the sign-in link, then finishes sign-in when the browser returns to the app. */
object Auth {
    val apis: Map<String, PlatformApi> =
        listOf(InstagramApi, YouTubeApi, TikTokApi, XApi, FacebookApi).associateBy { it.info.id }

    fun missingKeys(p: PlatformInfo): Boolean = p.keyFields.any { Store.key(it.first).isBlank() }

    /** Returns the platform's sign-in page; the app opens it in a browser tab. */
    fun start(platform: String): String {
        val state = random(24)
        val verifier = random(48)
        val challenge = b64(MessageDigest.getInstance("SHA-256").digest(verifier.toByteArray()))
        Store.savePending(state, platform, verifier)
        return apis.getValue(platform).authUrl(state, challenge)
    }

    /** Handles zpost://callback?code=…&state=… and saves the account. Returns the platform. */
    suspend fun complete(uri: Uri): Pair<PlatformInfo, Token> = withContext(Dispatchers.IO) {
        val (state, platform, verifier) = Store.pending() ?: throw Exception("لا يوجد طلب ربط مفتوح، ابدأ من جديد")
        val info = PlatformInfo.of(platform) ?: throw Exception("منصة غير معروفة")
        if (uri.getQueryParameter("state") != state) throw Exception("انتهت صلاحية الطلب، ابدأ من جديد")
        uri.getQueryParameter("error")?.let {
            Store.clearPending()
            throw Exception(uri.getQueryParameter("error_description") ?: it)
        }
        val code = uri.getQueryParameter("code") ?: throw Exception("أُلغي الربط")
        val token = apis.getValue(platform).exchange(code, verifier)
        Store.saveToken(platform, token)
        Store.clearPending()
        info to token
    }

    /** The account's token, refreshed first when it is about to expire. Call from a background thread. */
    fun validToken(platform: String): Token {
        val t = Store.token(platform) ?: throw Exception("الحساب غير مربوط — اربطه من شاشة الحسابات")
        val fresh = apis.getValue(platform).refreshIfNeeded(t) ?: return t
        Store.saveToken(platform, fresh)
        return fresh
    }

    private fun random(bytes: Int): String = b64(ByteArray(bytes).also { SecureRandom().nextBytes(it) })

    private fun b64(b: ByteArray): String = Base64.encodeToString(b, Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP)
}
