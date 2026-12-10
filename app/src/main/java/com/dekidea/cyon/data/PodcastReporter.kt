package com.dekidea.cyon.data

import android.util.Log
import com.dekidea.cyon.domain.ListeningReporter
import com.dekidea.cyon.domain.PlayerItem
import com.dekidea.cyon.domain.ReportAction
import com.dekidea.cyon.util.formatDuration
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request

/**
 * Podcast analytics (iOS `Reporting`): form POST to `createPodcastReport`.
 * "started" is reported once per episode per install, as on iOS.
 */
class PodcastReporter(
    private val http: OkHttpClient,
    private val deviceId: String,
    private val startedLog: JsonListFile<StartedKey>,
    private val scope: CoroutineScope,
) : ListeningReporter {

    data class StartedKey(val title: String?, val artist: String?, val episode: String?)

    override fun report(item: PlayerItem, action: ReportAction, timeSeconds: Double) {
        if (action == ReportAction.STARTED) {
            val key = StartedKey(item.podcast.title, item.podcast.author, item.episode.title)
            val previous = startedLog.read()
            if (key in previous) return
            startedLog.write(previous + key)
        }
        val body = FormBody.Builder()
            .add("action", action.wire)
            .add("title", item.podcast.title)
            .add("artist", item.podcast.author)
            .add("episode", item.episode.title)
            .add("season", "none")
            .add("UUID", deviceId)
            .add("timestamp", timeSeconds.formatDuration())
            .build()
        scope.launch {
            try {
                http.newCall(Request.Builder().url(ENDPOINT).post(body).build()).await().close()
            } catch (e: Exception) {
                Log.w("CYON-Report", "report failed: ${action.wire}", e)
            }
        }
    }

    companion object {
        const val ENDPOINT = "https://pnz3vadc52.execute-api.us-east-2.amazonaws.com/dev/createPodcastReport"
    }
}
