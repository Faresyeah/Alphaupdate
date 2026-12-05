package com.alphaflix.app

import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.IOException
import java.util.LinkedHashMap
import java.util.concurrent.TimeUnit

/** Network access for catalog metadata and stream resolution. */
object ApiClient {
    private data class CachedResponse(val body: String, val savedAt: Long)

    private val cacheLock = Any()
    private val responseCache = LinkedHashMap<String, CachedResponse>(80, 0.75f, true)
    private const val CACHE_TTL_MS = 90_000L
    private const val CACHE_STALE_MS = 24 * 60 * 60 * 1000L
    private const val MAX_CACHE_ENTRIES = 80

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .writeTimeout(15, TimeUnit.SECONDS)
        .callTimeout(35, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build()

    private const val API = "https://wecima.bar/api.php"

    // Legacy server-compatibility headers only. These embedded constants are public,
    // shared by every installation, and are not credentials or a trustworthy device identity.
    private val headers = mapOf(
        "User-Agent" to "okhttp/4.12.0",
        "X-App-Key" to "sv_x9k2m7p4q8n3r6t1w5y0z",
        "X-App-Sig" to "0de08ec6cd0526dcc699041ed8e6dfb3",
        "X-App-Chk" to "cebe2159",
        "X-Device-ID" to "3b29c9ef4e872d8a",
        "X-Device-Name" to "Samsung SM-S901B"
    )

    @Throws(IOException::class)
    fun get(params: Map<String, String>): JSONObject {
        val key = cacheKey(params)
        val now = System.currentTimeMillis()
        val cached = synchronized(cacheLock) { responseCache[key] }
        if (params["action"] != "stream" && cached != null && now - cached.savedAt <= CACHE_TTL_MS) {
            return parse(cached.body)
        }

        val query = params.entries.joinToString("&") { (k, v) ->
            "${java.net.URLEncoder.encode(k, "UTF-8")}=${java.net.URLEncoder.encode(v, "UTF-8")}"
        }
        val requestBuilder = Request.Builder().url("$API?$query")
        headers.forEach { (k, v) -> requestBuilder.header(k, v) }
        try {
            client.newCall(requestBuilder.build()).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (!response.isSuccessful) throw IOException("API request failed (HTTP ${response.code})")
                if (body.isBlank()) throw IOException("API returned an empty response")
                val parsed = parse(body)
                if (params["action"] != "stream") putCache(key, body, System.currentTimeMillis())
                return parsed
            }
        } catch (error: IOException) {
            if (params["action"] != "stream" && cached != null && now - cached.savedAt <= CACHE_STALE_MS) {
                return parse(cached.body)
            }
            throw error
        }
    }

    private fun parse(body: String): JSONObject {
        val trimmed = body.trim()
        return try {
            if (trimmed.startsWith("[")) JSONObject().put("_array", JSONArray(trimmed))
            else JSONObject(trimmed)
        } catch (e: JSONException) {
            throw IOException("API returned invalid JSON", e)
        }
    }

    private fun cacheKey(params: Map<String, String>): String = params.toSortedMap().entries
        .joinToString("&") { (key, value) -> "$key=$value" }

    private fun putCache(key: String, body: String, savedAt: Long) = synchronized(cacheLock) {
        responseCache[key] = CachedResponse(body, savedAt)
        while (responseCache.size > MAX_CACHE_ENTRIES) {
            val oldestKey = responseCache.keys.firstOrNull() ?: break
            responseCache.remove(oldestKey)
        }
    }

    /** Clear only this process's short-lived metadata cache; image disk cache is managed by Glide. */
    fun clearMemoryCache() = synchronized(cacheLock) { responseCache.clear() }

    fun streamUrl(realid: String): Pair<String, String> {
        val st = get(mapOf("action" to "stream", "realid" to realid))
        return st.optString("url") to st.optString("user_agent", headers["User-Agent"]!!)
    }

    fun httpClient() = client
}
