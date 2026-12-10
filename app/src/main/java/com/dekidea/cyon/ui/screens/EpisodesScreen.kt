package com.dekidea.cyon.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material.icons.filled.Download
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dekidea.cyon.domain.EpisodeCache
import com.dekidea.cyon.domain.PlayerItem
import com.dekidea.cyon.domain.Podcast
import com.dekidea.cyon.domain.PodcastCatalog
import com.dekidea.cyon.ui.components.Artwork
import com.dekidea.cyon.ui.components.EmptyMessage
import com.dekidea.cyon.util.sanitizeHtml
import kotlinx.coroutines.launch

class EpisodesViewModel(
    private val catalog: PodcastCatalog,
    private val cache: EpisodeCache,
) : ViewModel() {
    var podcast by mutableStateOf<Podcast?>(null); private set
    var items by mutableStateOf<List<PlayerItem>>(emptyList()); private set
    var isLoading by mutableStateOf(true); private set
    /** Episode URL -> download fraction while a user download runs. */
    val downloading = mutableStateMapOf<String, Double>()
    var event by mutableStateOf<String?>(null)

    fun load(p: Podcast) {
        if (podcast?.sameAs(p) == true) return
        podcast = p
        isLoading = true
        viewModelScope.launch {
            items = catalog.episodes(p).map { PlayerItem(it, p) }
            isLoading = false
        }
    }

    fun download(item: PlayerItem) {
        val key = item.episode.url ?: return
        if (key in downloading || cache.isUserDownloaded(item)) return
        downloading[key] = 0.0
        viewModelScope.launch {
            val ok = cache.download(item) { downloading[key] = it }
            downloading.remove(key)
            event = if (ok) "Episode Downloaded" else "Something went wrong while trying to download the episode."
        }
    }
}

@Composable
fun EpisodesScreen(
    vm: EpisodesViewModel,
    podcast: Podcast,
    onPlay: (List<PlayerItem>, Int) -> Unit,
    onMessage: (String) -> Unit,
    userDownloads: List<PlayerItem>,
) {
    LaunchedEffect(podcast) { vm.load(podcast) }
    LaunchedEffect(vm.event) { vm.event?.let { onMessage(it); vm.event = null } }
    when {
        vm.isLoading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        vm.items.isEmpty() -> EmptyMessage("No episodes found for this podcast.")
        else -> LazyColumn(Modifier.fillMaxSize()) {
            itemsIndexed(vm.items, key = { i, it -> (it.episode.url ?: "") + i }) { index, item ->
                EpisodeRow(
                    item = item,
                    downloadProgress = item.episode.url?.let { vm.downloading[it] },
                    downloaded = userDownloads.any { it.sameAs(item) },
                    onClick = { onPlay(vm.items, index) },
                    onDownload = { vm.download(item) },
                )
                HorizontalDivider()
            }
        }
    }
}

@Composable
fun EpisodeRow(
    item: PlayerItem,
    onClick: () -> Unit,
    downloadProgress: Double? = null,
    downloaded: Boolean? = null,
    onDownload: (() -> Unit)? = null,
) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Artwork(item.displayArtwork, Modifier.size(64.dp), corner = 5.dp)
        Column(Modifier.weight(1f)) {
            if (item.episode.date.isNotEmpty()) Text(
                item.episode.date.uppercase(), style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(item.displayTitle, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            val description = item.episode.description.sanitizeHtml()
            if (description.isNotEmpty()) Text(
                description, style = MaterialTheme.typography.bodySmall, maxLines = 2,
                overflow = TextOverflow.Ellipsis, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (onDownload != null) {
            when {
                downloadProgress != null -> CircularProgressIndicator(
                    progress = { downloadProgress.toFloat() }, modifier = Modifier.size(24.dp).padding(2.dp),
                )
                downloaded == true -> Icon(Icons.Default.DownloadDone, "Downloaded", tint = MaterialTheme.colorScheme.primary)
                else -> IconButton(onClick = onDownload, modifier = Modifier.size(32.dp)) {
                    Icon(Icons.Default.Download, "Download episode")
                }
            }
        }
    }
}
