package com.dekidea.cyon.player

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import com.dekidea.cyon.domain.BookmarksStore
import com.dekidea.cyon.domain.Episode
import com.dekidea.cyon.domain.EpisodeCache
import com.dekidea.cyon.domain.ListeningReporter
import com.dekidea.cyon.domain.PlayerItem
import com.dekidea.cyon.domain.Podcast
import com.dekidea.cyon.domain.ReportAction
import com.dekidea.cyon.domain.TriggerScanner
import com.dekidea.cyon.domain.TuneUrlMoment
import com.dekidea.cyon.util.formatDuration
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/** What the player screens render. */
data class PlayerState(
    val item: PlayerItem? = null,
    val isPlaying: Boolean = false,
    val positionSeconds: Double = 0.0,
    val durationSeconds: Double = 0.0,
    /** 0.0–1.0 while the episode downloads, null otherwise. */
    val downloadProgress: Double? = null,
    val downloadFailed: Boolean = false,
    /** Debug-only scan status line (iOS shows it as a pill on the artwork). */
    val scanStatus: String? = null,
    val isExpanded: Boolean = false,
    val reactionLocked: Boolean = false,
    val bookmarkLocked: Boolean = false,
)

/** A TuneURL moment on screen, and whether the listener has touched it. */
data class PresentedMoment(val moment: TuneUrlMoment, val userInteracted: Boolean)

/**
 * The app's single player (iOS `Player.shared`). Owns ExoPlayer; the
 * [PlaybackService] wraps the same instance in a MediaSession for the
 * notification, lock screen and Bluetooth controls.
 *
 * Flow per episode, as on iOS: download to the cache (progress shown on the
 * artwork) → play the local file → scan the same file for TuneURL moments →
 * open each moment's sheet while the playhead is inside its
 * [MOMENT_WINDOW_SECONDS] window.
 */
class PlayerController(
    context: Context,
    private val scope: CoroutineScope,
    private val cache: EpisodeCache,
    private val scanner: TriggerScanner,
    private val reporter: ListeningReporter,
    private val bookmarks: BookmarksStore,
    private val showScanStatus: Boolean,
) {
    val player: ExoPlayer = ExoPlayer.Builder(context.applicationContext)
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(C.USAGE_MEDIA)
                .setContentType(C.AUDIO_CONTENT_TYPE_SPEECH)
                .build(),
            /* handleAudioFocus = */ true,
        )
        .setHandleAudioBecomingNoisy(true)
        .build()

    private val _state = MutableStateFlow(PlayerState())
    val state: StateFlow<PlayerState> = _state.asStateFlow()

    private val _presented = MutableStateFlow<PresentedMoment?>(null)
    val presentedMoment: StateFlow<PresentedMoment?> = _presented.asStateFlow()

    private var playlist: List<PlayerItem> = emptyList()
    private var playlistIndex = 0
    private var moments: List<TuneUrlMoment> = emptyList()
    private var activeMomentId: Int? = null
    private var currentFile: File? = null
    private var loadJob: Job? = null
    private var scanJob: Job? = null
    private var reactionJob: Job? = null
    private var bookmarkJob: Job? = null

    init {
        player.addListener(object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                _state.update { it.copy(isPlaying = isPlaying) }
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_READY) {
                    val d = player.duration
                    if (d != C.TIME_UNSET) _state.update { it.copy(durationSeconds = d / 1000.0) }
                }
            }
        })
        scope.launch {
            while (isActive) {
                tick()
                delay(TICK_MS)
            }
        }
    }

    // MARK: - Commands

    /** Play [items][index] (iOS: set `playList`, `currentPlaylistIndex`, then `setPlayerItem`). */
    fun play(items: List<PlayerItem>, index: Int, startSeconds: Double = 0.0) {
        if (index !in items.indices) return
        playlist = items
        playlistIndex = index
        setItem(items[index], startSeconds)
        expand()
    }

    fun togglePlaying() {
        if (player.isPlaying) player.pause() else player.play()
    }

    fun seekBy(deltaSeconds: Int) {
        player.seekTo((player.currentPosition + deltaSeconds * 1000L).coerceAtLeast(0))
    }

    fun seekTo(seconds: Double) {
        player.seekTo((seconds * 1000).toLong().coerceAtLeast(0))
        _state.update { it.copy(positionSeconds = seconds) }
    }

    fun next() {
        if (playlist.isEmpty()) return
        playlistIndex = (playlistIndex + 1) % playlist.size
        setItem(playlist[playlistIndex])
    }

    fun previous() {
        if (playlist.isEmpty()) return
        playlistIndex = if (playlistIndex - 1 < 0) playlist.size - 1 else playlistIndex - 1
        setItem(playlist[playlistIndex])
    }

    fun expand() = _state.update { it.copy(isExpanded = true) }
    fun collapse() = _state.update { it.copy(isExpanded = false) }

    /** Bookmark this moment, 10 s back so the listener hears the lead-in (iOS). */
    fun bookmark() {
        val item = _state.value.item ?: return
        if (_state.value.bookmarkLocked) return
        val time = (player.currentPosition / 1000.0 - BOOKMARK_REWIND_SECONDS).coerceAtLeast(0.0)
        bookmarks.add(item, time)
        reporter.report(item, ReportAction.BOOKMARKED, time)
        _state.update { it.copy(bookmarkLocked = true) }
        bookmarkJob?.cancel()
        bookmarkJob = scope.launch {
            delay(BOOKMARK_LOCK_MS)
            _state.update { it.copy(bookmarkLocked = false) }
        }
    }

    /** Like / dislike / love: reported once per [REACTION_LOCK_MS] window. */
    fun react(action: ReportAction) {
        val item = _state.value.item ?: return
        if (_state.value.reactionLocked) return
        reporter.report(item, action, player.currentPosition / 1000.0)
        _state.update { it.copy(reactionLocked = true) }
        reactionJob?.cancel()
        reactionJob = scope.launch {
            delay(REACTION_LOCK_MS)
            _state.update { it.copy(reactionLocked = false) }
        }
    }

    // MARK: - TuneURL moments

    /** The listener touched the sheet: keep it open after the moment's window ends. */
    fun markMomentInteracted() = _presented.update { it?.copy(userInteracted = true) }

    fun dismissMoment() {
        _presented.value = null
    }

    /**
     * Switch playback to the CYOA branch the listener chose (or the default on
     * timeout). The branch becomes a normal PlayerItem on the current show, so
     * download, reporting and scanning all apply; scanning the branch for its own
     * choice moment is what chains the story forward.
     */
    fun playCyoaBranch(url: String, title: String?) {
        Log.d(TAG_CYOA, "playing branch ${url.substringAfterLast('/')}")
        val current = _state.value.item
        val podcast = current?.podcast ?: Podcast(title = "Choose Your Own Adventure")
        val episode = (current?.episode ?: Episode()).copy(
            url = url,
            title = title ?: url.substringAfterLast('/').substringBeforeLast('.'),
        )
        moments = emptyList()
        activeMomentId = null
        _presented.value = null
        val item = PlayerItem(episode, podcast)
        playlist = listOf(item)
        playlistIndex = 0
        setItem(item)
    }

    // MARK: - Private

    private fun setItem(item: PlayerItem, startSeconds: Double = 0.0) {
        if (item.sameAs(_state.value.item) && currentFile != null) {
            // same item: skip to the time and resume, like selecting any other item
            seekTo(startSeconds)
            player.play()
            return
        }
        player.pause()
        loadJob?.cancel()
        scanJob?.cancel()
        moments = emptyList()
        activeMomentId = null
        _presented.value = null
        currentFile = null
        _state.update {
            it.copy(
                item = item, positionSeconds = startSeconds, durationSeconds = 0.0,
                downloadProgress = 0.0, downloadFailed = false, scanStatus = null,
            )
        }
        reporter.report(item, ReportAction.STARTED, startSeconds)

        loadJob = scope.launch {
            val file = cache.cachedFile(item) { fraction ->
                if (_state.value.item?.sameAs(item) == true) _state.update { it.copy(downloadProgress = fraction) }
            }
            if (_state.value.item?.sameAs(item) != true) return@launch
            if (file == null) {
                Log.w(TAG, "episode download failed: ${item.episode.url}")
                _state.update { it.copy(downloadProgress = null, downloadFailed = true) }
                return@launch
            }
            _state.update { it.copy(downloadProgress = null) }
            startPlaying(item, file, startSeconds)
        }
    }

    private fun startPlaying(item: PlayerItem, file: File, startSeconds: Double) {
        currentFile = file
        val metadata = MediaMetadata.Builder()
            .setTitle(item.displayTitle)
            .setArtist(item.displayAuthor)
            .setAlbumTitle(item.podcast.title)
            .setArtworkUri(item.displayArtwork?.let(Uri::parse))
            .build()
        player.setMediaItem(
            MediaItem.Builder().setUri(Uri.fromFile(file)).setMediaMetadata(metadata).build(),
            (startSeconds * 1000).toLong(),
        )
        player.prepare()
        player.play()
        startScan(file)
    }

    private fun startScan(file: File) {
        scanJob?.cancel()
        setScanStatus("Looking for choice moments…")
        val started = System.currentTimeMillis()
        scanJob = scope.launch {
            val found = mutableListOf<TuneUrlMoment>()
            try {
                scanner.scan(file).collect { moment ->
                    if (currentFile != file) return@collect
                    Log.d(TAG_TURL, "moment id=${moment.id} time=${moment.timeSeconds}s type=${moment.type} match=${moment.matchPercentage}")
                    found += moment
                    moments = found.toList()
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG_TURL, "scan failed", e)
            }
            if (currentFile != file) return@launch
            Log.d(TAG_TURL, "scan DONE matches=${found.size} elapsed=${System.currentTimeMillis() - started}ms")
            reportScanResult(found)
        }
    }

    private fun reportScanResult(found: List<TuneUrlMoment>) {
        val choices = found.filter { it.isCyoa }
        val text = when {
            choices.isNotEmpty() -> {
                val more = if (choices.size > 1) " (+${choices.size - 1} more)" else ""
                "Choice moment at ${choices[0].timeSeconds.toDouble().formatDuration()}, match ${choices[0].matchPercentage}%$more"
            }
            found.isEmpty() -> "No choice moments found in this episode"
            else -> {
                val best = found.maxBy { it.matchPercentage }
                "No choice moment matched (best: ${best.type} ${best.matchPercentage}%)"
            }
        }
        setScanStatus(text, hideAfterMs = 8_000)
    }

    private fun setScanStatus(text: String, hideAfterMs: Long? = null) {
        Log.d(TAG_TURL, "scan status: $text")
        // test aid only: match percentages are not meant for listeners
        if (!showScanStatus) return
        _state.update { it.copy(scanStatus = text) }
        if (hideAfterMs != null) scope.launch {
            delay(hideAfterMs)
            _state.update { if (it.scanStatus == text) it.copy(scanStatus = null) else it }
        }
    }

    private fun tick() {
        if (_state.value.item == null || currentFile == null) return
        val seconds = player.currentPosition / 1000.0
        _state.update { it.copy(positionSeconds = seconds) }

        // the moment whose presentation window contains the playhead
        val active = moments.firstOrNull { seconds >= it.timeSeconds && seconds < it.timeSeconds + MOMENT_WINDOW_SECONDS }
        if (active?.id != activeMomentId) {
            activeMomentId = active?.id
            if (active != null) {
                if (_presented.value == null) {
                    Log.d(TAG_TURL, "WINDOW OPEN id=${active.id} time=${active.timeSeconds}s type=${active.type}")
                    // CYOA sheets are governed by their own countdown, not this window
                    _presented.value = PresentedMoment(active, userInteracted = active.isCyoa)
                }
            } else {
                val presented = _presented.value
                if (presented != null && !presented.userInteracted) {
                    Log.d(TAG_TURL, "WINDOW CLOSE id=${presented.moment.id}")
                    _presented.value = null
                }
            }
        }
    }

    fun release() {
        player.release()
    }

    companion object {
        private const val TAG = "CYON"
        private const val TAG_TURL = "CYON-TURL"
        private const val TAG_CYOA = "CYON-CYOA"
        private const val TICK_MS = 200L
        const val MOMENT_WINDOW_SECONDS = 10f
        private const val BOOKMARK_REWIND_SECONDS = 10.0
        private const val BOOKMARK_LOCK_MS = 5_000L
        private const val REACTION_LOCK_MS = 3_000L
    }
}
