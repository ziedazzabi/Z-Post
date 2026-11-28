package com.zied.zpost.data

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * Everything the app keeps, stored privately on this phone:
 * developer keys, connected-account tokens, and the post history.
 */
object Store {
    /** The page that returns the browser to the app after signing in (served by GitHub Pages from /docs). */
    const val REDIRECT_URI = "https://ziedazzabi.github.io/Z-Post/callback.html"

    private lateinit var prefs: SharedPreferences
    private lateinit var postsFile: File
    lateinit var videosDir: File
        private set

    private val _tokens = MutableStateFlow<Map<String, Token>>(emptyMap())
    val tokens: StateFlow<Map<String, Token>> = _tokens.asStateFlow()

    private val _posts = MutableStateFlow<List<LocalPost>>(emptyList())
    val posts: StateFlow<List<LocalPost>> = _posts.asStateFlow()

    fun init(ctx: Context) {
        if (::prefs.isInitialized) return
        prefs = ctx.getSharedPreferences("zpost", Context.MODE_PRIVATE)
        postsFile = File(ctx.filesDir, "posts.json")
        videosDir = File(ctx.filesDir, "videos").apply { mkdirs() }
        _tokens.value = PlatformInfo.entries.mapNotNull { p ->
            prefs.getString("token_${p.id}", null)?.let { p.id to Token.fromJson(JSONObject(it)) }
        }.toMap()
        _posts.value = runCatching {
            val arr = JSONArray(postsFile.readText())
            (0 until arr.length()).map { LocalPost.fromJson(arr.getJSONObject(it)) }
        }.getOrDefault(emptyList())
    }

    // ── Developer keys ──
    fun key(name: String): String = prefs.getString("key_$name", "") ?: ""
    fun setKey(name: String, value: String) = prefs.edit().putString("key_$name", value.trim()).apply()

    var tiktokDirect: Boolean
        get() = prefs.getBoolean("tiktok_direct", false)
        set(v) = prefs.edit().putBoolean("tiktok_direct", v).apply()

    // ── Tokens ──
    fun token(platform: String): Token? = _tokens.value[platform]

    fun saveToken(platform: String, t: Token) {
        prefs.edit().putString("token_$platform", t.toJson().toString()).apply()
        _tokens.value = _tokens.value + (platform to t)
    }

    fun removeToken(platform: String) {
        prefs.edit().remove("token_$platform").apply()
        _tokens.value = _tokens.value - platform
    }

    // ── Sign-in in progress ──
    fun savePending(state: String, platform: String, verifier: String) {
        prefs.edit().putString("oauth_state", state).putString("oauth_platform", platform)
            .putString("oauth_verifier", verifier).apply()
    }

    /** (state, platform, verifier) of the sign-in started last, or null */
    fun pending(): Triple<String, String, String>? {
        val s = prefs.getString("oauth_state", null) ?: return null
        return Triple(s, prefs.getString("oauth_platform", "")!!, prefs.getString("oauth_verifier", "")!!)
    }

    fun clearPending() = prefs.edit().remove("oauth_state").remove("oauth_platform").remove("oauth_verifier").apply()

    // ── Posts ──
    fun post(id: String): LocalPost? = _posts.value.firstOrNull { it.id == id }

    @Synchronized
    fun addPost(p: LocalPost) {
        _posts.value = listOf(p) + _posts.value
        persist()
    }

    @Synchronized
    fun updateTarget(postId: String, platform: String, state: TargetState) {
        _posts.value = _posts.value.map {
            if (it.id == postId) it.copy(targets = it.targets + (platform to state)) else it
        }
        persist()
    }

    @Synchronized
    fun deletePost(postId: String) {
        post(postId)?.let { File(it.videoPath).delete() }
        _posts.value = _posts.value.filterNot { it.id == postId }
        persist()
    }

    private fun persist() {
        val arr = JSONArray()
        _posts.value.take(200).forEach { arr.put(it.toJson()) }
        val tmp = File(postsFile.parentFile, "posts.json.tmp")
        tmp.writeText(arr.toString())
        tmp.renameTo(postsFile)
    }
}
