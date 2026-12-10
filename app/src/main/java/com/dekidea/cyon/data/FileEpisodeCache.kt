package com.dekidea.cyon.data

import android.util.Log
import com.dekidea.cyon.domain.Download
import com.dekidea.cyon.domain.EpisodeCache
import com.dekidea.cyon.domain.PlayerItem
import java.io.File
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request

/**
 * iOS `DownloadCache`. Episodes are played from a local file so the whole file can be
 * scanned for TuneURL moments before the listener reaches them. The newest
 * [maxCachedItems] streamed episodes are kept; user downloads are kept until removed.
 */
class FileEpisodeCache(
    private val http: OkHttpClient,
    private val folder: File,
    private val index: JsonListFile<Download>,
    private val maxCachedItems: Int = 5,
) : EpisodeCache {

    private var downloads: MutableList<Download> = index.read()
        .filter { File(folder, it.cacheFileName).exists() }
        .toMutableList()

    private val userDownloadsState = MutableStateFlow(currentUserDownloads())
    override val userDownloads: StateFlow<List<PlayerItem>> = userDownloadsState.asStateFlow()

    init {
        folder.mkdirs()
    }

    override suspend fun cachedFile(item: PlayerItem, onProgress: (Double) -> Unit): File? {
        synchronized(this) {
            indexOf(item)?.let { return File(folder, downloads[it].cacheFileName) }
            // make room in the rolling cache (oldest first)
            var cached = downloads.count { !it.isUserDownload }
            var i = downloads.lastIndex
            while (cached > maxCachedItems - 1 && i >= 0) {
                if (!downloads[i].isUserDownload) {
                    removeAt(i); cached--
                }
                i--
            }
            persist()
        }
        return fetch(item, userDownload = false, onProgress)?.let { File(folder, it.cacheFileName) }
    }

    override suspend fun download(item: PlayerItem, onProgress: (Double) -> Unit): Boolean {
        synchronized(this) {
            indexOf(item)?.let { i ->
                val existing = downloads[i]
                if (!existing.isUserDownload) {
                    downloads.removeAt(i)
                    downloads.add(0, existing.copy(isUserDownload = true))
                    persist()
                }
                onProgress(1.0)
                return true
            }
        }
        return fetch(item, userDownload = true, onProgress) != null
    }

    override fun isUserDownloaded(item: PlayerItem): Boolean =
        synchronized(this) { downloads.any { it.isUserDownload && it.playerItem.sameAs(item) } }

    override fun remove(item: PlayerItem) {
        synchronized(this) {
            indexOf(item)?.let { removeAt(it) }
            persist()
        }
    }

    // MARK: - private

    private suspend fun fetch(item: PlayerItem, userDownload: Boolean, onProgress: (Double) -> Unit): Download? {
        val aws = AwsFeed.feedFor(item.podcast)?.urlFor(item.episode)
        val candidates = listOfNotNull(aws, item.episode.url?.takeIf { it.isNotEmpty() })
        for (url in candidates) {
            val file = downloadTo(url, onProgress) ?: continue
            val download = Download(file.name, userDownload, item)
            synchronized(this) {
                downloads.add(0, download)
                persist()
            }
            return download
        }
        Log.w(TAG, "download failed: ${item.episode.url}")
        return null
    }

    private suspend fun downloadTo(url: String, onProgress: (Double) -> Unit): File? = withContext(Dispatchers.IO) {
        val tmp = File(folder, "${UUID.randomUUID()}.part")
        try {
            http.newCall(Request.Builder().url(url).build()).await().use { response ->
                if (!response.isSuccessful) return@withContext null
                val body = response.body ?: return@withContext null
                val total = body.contentLength()
                body.byteStream().use { input ->
                    tmp.outputStream().use { output ->
                        val buffer = ByteArray(64 * 1024)
                        var done = 0L
                        var lastReported = -1
                        while (true) {
                            val n = input.read(buffer)
                            if (n < 0) break
                            output.write(buffer, 0, n)
                            done += n
                            if (total > 0) {
                                val pct = (done * 100 / total).toInt()
                                if (pct != lastReported) {
                                    lastReported = pct
                                    withContext(Dispatchers.Main) { onProgress(done.toDouble() / total) }
                                }
                            }
                        }
                    }
                }
                // keep the original extension so the decoder can sniff the container
                val ext = response.request.url.pathSegments.lastOrNull()
                    ?.substringAfterLast('.', "")?.takeIf { it.length in 2..4 }
                val dest = File(folder, tmp.nameWithoutExtension + (ext?.let { ".$it" } ?: ""))
                if (!tmp.renameTo(dest)) return@withContext null
                dest
            }
        } catch (e: Exception) {
            Log.w(TAG, "download error $url", e)
            null
        } finally {
            tmp.delete()
        }
    }

    private fun indexOf(item: PlayerItem): Int? =
        downloads.indexOfFirst { it.playerItem.sameAs(item) }.takeIf { it >= 0 }

    private fun removeAt(i: Int) {
        File(folder, downloads[i].cacheFileName).delete()
        downloads.removeAt(i)
    }

    private fun persist() {
        index.write(downloads.toList())
        userDownloadsState.value = currentUserDownloads()
    }

    private fun currentUserDownloads() = downloads.filter { it.isUserDownload }.map { it.playerItem }

    companion object {
        private const val TAG = "CYON-Cache"
    }
}
