package com.zied.zpost.net

import okhttp3.Headers
import okhttp3.MediaType
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okio.BufferedSink
import org.json.JSONObject
import java.io.File
import java.io.RandomAccessFile
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

class HttpException(val code: Int, val body: String, host: String) :
    Exception("HTTP $code من $host: ${body.take(400)}")

class HttpResult(val code: Int, val body: String, val headers: Headers) {
    fun json(): JSONObject = if (body.isBlank()) JSONObject() else JSONObject(body)
}

/** Blocking HTTP helpers — call them from a background thread. */
object Http {
    private val client = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(5, TimeUnit.MINUTES)
        .writeTimeout(15, TimeUnit.MINUTES)
        .build()

    private val JSON = "application/json; charset=utf-8".toMediaType()
    private val EMPTY = ByteArray(0).toRequestBody(null)

    fun call(req: Request): HttpResult {
        client.newCall(req).execute().use { res ->
            val body = res.body?.string() ?: ""
            if (!res.isSuccessful) throw HttpException(res.code, body, req.url.host)
            return HttpResult(res.code, body, res.headers)
        }
    }

    fun get(url: String, headers: Map<String, String> = emptyMap()): JSONObject =
        call(Request.Builder().url(url).headers(headersOf(headers)).build()).json()

    fun postForm(url: String, form: Map<String, String>, headers: Map<String, String> = emptyMap()): JSONObject {
        val body = query(form).toRequestBody("application/x-www-form-urlencoded".toMediaType())
        return call(Request.Builder().url(url).headers(headersOf(headers)).post(body).build()).json()
    }

    fun postJson(url: String, json: JSONObject, headers: Map<String, String> = emptyMap()): HttpResult =
        call(Request.Builder().url(url).headers(headersOf(headers)).post(json.toString().toRequestBody(JSON)).build())

    fun postEmpty(url: String, headers: Map<String, String> = emptyMap()): JSONObject =
        call(Request.Builder().url(url).headers(headersOf(headers)).post(EMPTY).build()).json()

    /** Sends part of a file (or all of it) as the request body. */
    fun sendFile(
        url: String,
        file: File,
        method: String = "POST",
        contentType: String = "application/octet-stream",
        offset: Long = 0,
        length: Long = file.length(),
        headers: Map<String, String> = emptyMap(),
    ): HttpResult {
        val body = FileRangeBody(file, offset, length, contentType.toMediaType())
        return call(Request.Builder().url(url).headers(headersOf(headers)).method(method, body).build())
    }

    fun query(params: Map<String, String>): String =
        params.entries.joinToString("&") { "${enc(it.key)}=${enc(it.value)}" }

    fun query(vararg params: Pair<String, String>): String = query(params.toMap())

    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")

    private fun headersOf(map: Map<String, String>): Headers =
        Headers.Builder().apply { map.forEach { (k, v) -> add(k, v) } }.build()

    /** Polls `check` until it returns non-null, or throws when time runs out. */
    fun <T> poll(everyMs: Long, timeoutMs: Long, what: String, check: () -> T?): T {
        val start = System.currentTimeMillis()
        while (System.currentTimeMillis() - start < timeoutMs) {
            check()?.let { return it }
            Thread.sleep(everyMs)
        }
        throw Exception("انتهت مهلة انتظار $what")
    }
}

/** Streams [length] bytes of [file] starting at [offset], without loading the video into memory. */
class FileRangeBody(
    private val file: File,
    private val offset: Long,
    private val length: Long,
    private val type: MediaType,
) : RequestBody() {
    override fun contentType(): MediaType = type
    override fun contentLength(): Long = length
    override fun writeTo(sink: BufferedSink) {
        RandomAccessFile(file, "r").use { raf ->
            raf.seek(offset)
            val buf = ByteArray(64 * 1024)
            var remaining = length
            while (remaining > 0) {
                val n = raf.read(buf, 0, minOf(buf.size.toLong(), remaining).toInt())
                if (n < 0) break
                sink.write(buf, 0, n)
                remaining -= n
            }
        }
    }
}
