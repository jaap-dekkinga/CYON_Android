package com.dekidea.cyon.data

import android.util.Log
import com.dekidea.cyon.domain.CyoaOption
import com.dekidea.cyon.domain.CyoaSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject

/**
 * `GET get-cyoa-mp3?tuneurl_id=` (iOS `CYOA.swift`). The dev backend answers
 * 400 both with `{"message":"Error in processing your request"}` and, for some
 * ids, with the valid options array, so the body decides, not the status. Retry
 * up to 3 times when no options came back, except on 404.
 */
class CyoaApiClient(private val http: OkHttpClient) : CyoaSource {

    override suspend fun options(tuneUrlId: Int): List<CyoaOption> = withContext(Dispatchers.IO) {
        repeat(ATTEMPTS) { attempt ->
            var status = -1
            val options = try {
                val url = ENDPOINT.toHttpUrl().newBuilder()
                    .addQueryParameter("tuneurl_id", tuneUrlId.toString()).build()
                http.newCall(Request.Builder().url(url).build()).await().use { r ->
                    status = r.code
                    // The dev backend sometimes sends a valid options array with HTTP 400,
                    // so read the body whatever the status; an error body parses to nothing.
                    parseOptions(r.body?.string().orEmpty())
                }
            } catch (e: Exception) {
                emptyList()
            }
            Log.d(TAG, "get-cyoa-mp3 id=$tuneUrlId status=$status options=${options.size} attempt=${attempt + 1}")
            if (options.isNotEmpty() || status == 404) return@withContext options
            if (attempt < ATTEMPTS - 1) delay(750)
        }
        emptyList()
    }

    companion object {
        private const val TAG = "CYON-CYOA"
        private const val ATTEMPTS = 3
        const val ENDPOINT = "https://pnz3vadc52.execute-api.us-east-2.amazonaws.com/dev/get-cyoa-mp3"

        /** Accepts a bare array or `{ "data": [...] }`; drops rows without an https mp3_url. */
        fun parseOptions(json: String): List<CyoaOption> {
            val rows: JSONArray = try {
                val trimmed = json.trim()
                if (trimmed.startsWith("[")) JSONArray(trimmed)
                else JSONObject(trimmed).optJSONArray("data") ?: return emptyList()
            } catch (e: Exception) {
                return emptyList()
            }
            return (0 until rows.length()).mapNotNull { i ->
                val row = rows.optJSONObject(i) ?: return@mapNotNull null
                val url = row.optString("mp3_url").trim()
                if (!url.lowercase().startsWith("https://")) return@mapNotNull null
                val id = row.opt("tuneurl_id")?.let { if (it is Number) it.toLong().toString() else it.toString() }.orEmpty()
                val rawLabel = row.optString("options").trim()
                val label = rawLabel.ifEmpty { url.substringAfterLast('/').substringBeforeLast('.') }
                CyoaOption(tuneUrlId = id, label = label, mp3Url = url)
            }
        }
    }
}
