package com.dekidea.cyon.data

import android.util.Log
import android.util.LruCache
import com.dekidea.cyon.domain.Episode
import com.dekidea.cyon.domain.Podcast
import com.dekidea.cyon.domain.PodcastCatalog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject

/**
 * Apple podcast directory search + RSS episode feeds (iOS `API`).
 *
 * `media=podcast` is required: without it iTunes returns music and apps, which
 * the `kind == "podcast"` filter would then reject entirely.
 */
class ITunesPodcastCatalog(private val http: OkHttpClient) : PodcastCatalog {

    private val feedCache = LruCache<String, List<Episode>>(20)

    override suspend fun search(term: String): List<Podcast> = withContext(Dispatchers.IO) {
        try {
            val url = SEARCH_URL.toHttpUrl().newBuilder()
                .addQueryParameter("term", term)
                .addQueryParameter("media", "podcast")
                .build()
            http.newCall(Request.Builder().url(url).build()).await().use { response ->
                if (!response.isSuccessful) return@withContext emptyList()
                parseSearchResponse(response.body?.string().orEmpty())
            }
        } catch (e: Exception) {
            Log.w(TAG, "search failed", e)
            emptyList()
        }
    }

    override suspend fun episodes(podcast: Podcast): List<Episode> = withContext(Dispatchers.IO) {
        if (podcast.feedUrl.isEmpty()) return@withContext emptyList()
        val raw = feedCache.get(podcast.feedUrl) ?: try {
            http.newCall(Request.Builder().url(podcast.feedUrl).build()).await().use { response ->
                if (!response.isSuccessful) return@withContext emptyList()
                val body = response.body ?: return@withContext emptyList()
                RssFeedParser.parse(body.byteStream())
            }.also { feedCache.put(podcast.feedUrl, it) }
        } catch (e: Exception) {
            Log.w(TAG, "RSS feed parse failed for ${podcast.feedUrl}", e)
            return@withContext emptyList()
        }
        raw.map { if (it.artwork.isNullOrEmpty()) it.copy(artwork = podcast.artwork) else it }
    }

    override fun clearCache() = feedCache.evictAll()

    companion object {
        private const val TAG = "CYON-API"
        private const val SEARCH_URL = "https://itunes.apple.com/search"

        /** Parse an iTunes Search API response; keeps `kind == podcast` rows only. */
        fun parseSearchResponse(json: String): List<Podcast> = try {
            val results = JSONObject(json).optJSONArray("results") ?: return emptyList()
            (0 until results.length()).mapNotNull { i ->
                val item = results.optJSONObject(i) ?: return@mapNotNull null
                if (!item.optString("kind").equals("podcast", ignoreCase = true)) return@mapNotNull null
                Podcast(
                    author = item.optString("artistName"),
                    title = item.optString("trackName"),
                    trackCount = item.optInt("trackCount"),
                    artwork = item.optString("artworkUrl100"),
                    feedUrl = item.optString("feedUrl"),
                    largeArtwork = item.optString("artworkUrl600"),
                )
            }
        } catch (e: Exception) {
            emptyList()
        }
    }
}
