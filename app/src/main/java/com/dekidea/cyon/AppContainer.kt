package com.dekidea.cyon

import android.content.Context
import com.dekidea.cyon.data.CyoaApiClient
import com.dekidea.cyon.data.PrefetchingCyoaSource
import com.dekidea.cyon.data.FileBookmarksStore
import com.dekidea.cyon.data.FileEpisodeCache
import com.dekidea.cyon.data.FileFavoritesStore
import com.dekidea.cyon.data.ITunesPodcastCatalog
import com.dekidea.cyon.data.JsonListFile
import com.dekidea.cyon.data.PodcastReporter
import com.dekidea.cyon.domain.Bookmark
import com.dekidea.cyon.domain.BookmarksStore
import com.dekidea.cyon.domain.CyoaSource
import com.dekidea.cyon.domain.Download
import com.dekidea.cyon.domain.EpisodeCache
import com.dekidea.cyon.domain.Favorite
import com.dekidea.cyon.domain.FavoritesStore
import com.dekidea.cyon.domain.ListeningReporter
import com.dekidea.cyon.domain.PodcastCatalog
import com.dekidea.cyon.domain.TriggerScanner
import com.dekidea.cyon.player.PlayerController
import com.dekidea.cyon.tuneurl.FileTriggerScanner
import com.dekidea.cyon.tuneurl.SdkFingerprintEngine
import com.dekidea.cyon.tuneurl.SdkMatchResolver
import com.dekidea.cyon.tuneurl.TriggerSound
import com.dekidea.tuneurl.api.TuneUrlApi
import com.dekidea.tuneurl.api.TuneUrlEndpoints
import com.google.gson.Gson
import java.io.File
import java.util.UUID
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.SupervisorJob
import okhttp3.OkHttpClient

/**
 * Composition root: the only place that knows which adapter implements which
 * port. Manual wiring instead of Hilt keeps the graph explicit and the build
 * free of annotation processing (docs/adr/0002-manual-dependency-injection.md).
 */
class AppContainer(context: Context) {

    private val app = context.applicationContext
    private val gson = Gson()
    private val files: File = app.filesDir
    private val mainScope = MainScope()
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val http: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .build()

    /** Anonymous install id sent with reports (iOS `AppDelegate.uniqueID`). */
    val deviceId: String = app.getSharedPreferences("cyon", Context.MODE_PRIVATE).let { prefs ->
        prefs.getString("unique_id", null) ?: UUID.randomUUID().toString().uppercase().also {
            prefs.edit().putString("unique_id", it).apply()
        }
    }

    val catalog: PodcastCatalog = ITunesPodcastCatalog(http)
    val cyoa: CyoaSource = PrefetchingCyoaSource(CyoaApiClient(http), mainScope)

    val favorites: FavoritesStore =
        FileFavoritesStore(JsonListFile(File(files, "Favorites.json"), gson, Favorite::class.java))
    val bookmarks: BookmarksStore =
        FileBookmarksStore(JsonListFile(File(files, "Bookmarks.json"), gson, Bookmark::class.java))
    val episodes: EpisodeCache = FileEpisodeCache(
        http = http,
        folder = File(files, "Downloads"),
        index = JsonListFile(File(files, "Downloads.json"), gson, Download::class.java),
    )
    val reporter: ListeningReporter = PodcastReporter(
        http = http,
        deviceId = deviceId,
        startedLog = JsonListFile(File(files, "Reporting.json"), gson, PodcastReporter.StartedKey::class.java),
        scope = ioScope,
    )

    /** TuneURL server endpoints: the same ones the TuneURL Radio app uses. */
    private val tuneUrlApi = TuneUrlApi(
        TuneUrlEndpoints(
            "https://pnz3vadc52.execute-api.us-east-2.amazonaws.com/dev/search-fingerprint",
            "https://65neejq3c9.execute-api.us-east-2.amazonaws.com/interests",
            "http://pollapiwebservice.us-east-2.elasticbeanstalk.com/api/pollapi",
            CyoaApiClient.ENDPOINT,
        ),
        http,
    )

    private val triggerSound = TriggerSound(app)

    val scanner: TriggerScanner = FileTriggerScanner(
        triggerPcm = triggerSound::pcm,
        engine = SdkFingerprintEngine(),
        resolver = SdkMatchResolver(tuneUrlApi),
    )

    val playerController = PlayerController(
        context = app,
        scope = mainScope,
        cache = episodes,
        scanner = scanner,
        reporter = reporter,
        bookmarks = bookmarks,
        cyoa = cyoa,
        showScanStatus = BuildConfig.DEBUG,
    )
}
