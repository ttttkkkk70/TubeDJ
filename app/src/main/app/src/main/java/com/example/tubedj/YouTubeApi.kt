package com.example.tubedj

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

data class Track(
    val id: String,
    val title: String,
    val channel: String,
    val durationSec: Int,
)

/** YouTube Data API v3 を使った曲検索 */
object YouTubeApi {

    private const val BASE = "https://www.googleapis.com/youtube/v3"

    suspend fun search(query: String, apiKey: String, allowLong: Boolean): List<Track> =
        withContext(Dispatchers.IO) {
            val ids = mutableListOf<String>()
            var pageToken: String? = null
            // 最大2ページ（約100件）まで候補を集める
            for (page in 0 until 2) {
                val url = buildString {
                    append("$BASE/search?part=snippet&type=video&videoCategoryId=10")
                    append("&maxResults=50&regionCode=JP&relevanceLanguage=ja&safeSearch=none")
                    append("&q=").append(enc(query))
                    append("&key=").append(enc(apiKey))
                    if (pageToken != null) append("&pageToken=").append(pageToken)
                }
                val json = get(url)
                val items = json.getJSONArray("items")
                for (i in 0 until items.length()) {
                    val id = items.getJSONObject(i).optJSONObject("id")?.optString("videoId")
                    if (!id.isNullOrBlank() && id !in ids) ids += id
                }
                pageToken = json.optString("nextPageToken").ifBlank { null }
                if (pageToken == null) break
            }
            if (ids.isEmpty()) return@withContext emptyList()
            details(ids, apiKey).filter {
                // Shorts（60秒以下）を除外、必要なら長尺も除外
                it.durationSec > 60 && (allowLong || it.durationSec <= 600)
            }
        }

    /** 再生時間などの詳細を取得 */
    private fun details(ids: List<String>, apiKey: String): List<Track> {
        val result = mutableListOf<Track>()
        ids.chunked(50).forEach { chunk ->
            val url = "$BASE/videos?part=snippet,contentDetails&id=${chunk.joinToString(",")}" +
                "&key=${enc(apiKey)}"
            val items = get(url).getJSONArray("items")
            for (i in 0 until items.length()) {
                val o = items.getJSONObject(i)
                val sn = o.getJSONObject("snippet")
                result += Track(
                    id = o.getString("id"),
                    title = sn.optString("title"),
                    channel = sn.optString("channelTitle"),
                    durationSec = parseDuration(o.getJSONObject("contentDetails").optString("duration")),
                )
            }
        }
        return result
    }

    private fun get(url: String): JSONObject {
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.connectTimeout = 15000
        conn.readTimeout = 15000
        try {
            val code = conn.responseCode
            val body = (if (code in 200..299) conn.inputStream else conn.errorStream)
                ?.bufferedReader()?.use { it.readText() } ?: ""
            if (code !in 200..299) {
                val msg = runCatching {
                    JSONObject(body).getJSONObject("error").getString("message")
                }.getOrDefault("HTTP $code")
                throw RuntimeException(msg)
            }
            return JSONObject(body)
        } finally {
            conn.disconnect()
        }
    }

    /** ISO 8601 (例: PT1H3M20S) を秒に変換 */
    fun parseDuration(iso: String): Int {
        val m = Regex("""PT(?:(\d+)H)?(?:(\d+)M)?(?:(\d+)S)?""").find(iso) ?: return 0
        val (h, mi, s) = m.destructured
        return (h.toIntOrNull() ?: 0) * 3600 + (mi.toIntOrNull() ?: 0) * 60 + (s.toIntOrNull() ?: 0)
    }

    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")
}
