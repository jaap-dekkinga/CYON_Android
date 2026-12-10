package com.dekidea.cyon.domain

import java.io.File
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

/*
 * Ports (hexagonal architecture). The UI and the player depend on these
 * interfaces only; `data/` and `tuneurl/` provide the adapters and
 * `AppContainer` wires them. Swapping an adapter (for example a future SDK
 * file-scan API in place of NativeTriggerScanner) touches one line there.
 */

/** Podcast directory and episode feeds (iOS `API`). Never throws: failures return empty lists. */
interface PodcastCatalog {
    suspend fun search(term: String): List<Podcast>
    suspend fun episodes(podcast: Podcast): List<Episode>
    fun clearCache()
}

/** CYOA branches registered for a TuneURL (iOS `API.getCYOAOptions`). Empty on any failure. */
interface CyoaSource {
    suspend fun options(tuneUrlId: Int): List<CyoaOption>

    /** Start loading [tuneUrlId]'s options ahead of its choice sheet. Optional. */
    fun prefetch(tuneUrlId: Int) {}
}

/** Podcast listening analytics (iOS `Reporting`). Fire-and-forget. */
interface ListeningReporter {
    fun report(item: PlayerItem, action: ReportAction, timeSeconds: Double = 0.0)
}

/**
 * Finds TuneURL moments in a downloaded audio file
 * (iOS `TuneURL.Detector.processAudio(for:)`).
 *
 * Emits each moment as soon as it is resolved, in file order, so playback can
 * start at once while the scan runs ahead of the playhead. Completes at end of file.
 */
interface TriggerScanner {
    fun scan(file: File): Flow<TuneUrlMoment>
}

interface FavoritesStore {
    val favorites: StateFlow<List<Favorite>>
    fun add(podcast: Podcast)
    fun remove(podcast: Podcast)
    fun isFavorite(podcast: Podcast): Boolean
}

interface BookmarksStore {
    val bookmarks: StateFlow<List<Bookmark>>
    fun add(item: PlayerItem, timeSeconds: Double)
    fun removeAt(index: Int)
}

/**
 * Episode file cache plus user downloads (iOS `DownloadCache`).
 * Keeps the last [maxCachedItems] streamed episodes; user downloads are kept until removed.
 */
interface EpisodeCache {
    val userDownloads: StateFlow<List<PlayerItem>>

    /** Local file for [item], downloading it into the rolling cache if needed. Null on failure. */
    suspend fun cachedFile(item: PlayerItem, onProgress: (Double) -> Unit = {}): File?

    /** Download [item] as a user download. Returns true on success. */
    suspend fun download(item: PlayerItem, onProgress: (Double) -> Unit = {}): Boolean

    fun isUserDownloaded(item: PlayerItem): Boolean
    fun remove(item: PlayerItem)
}
