package com.dekidea.cyon.ui.screens

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.dekidea.cyon.domain.Bookmark
import com.dekidea.cyon.domain.Favorite
import com.dekidea.cyon.domain.PlayerItem
import com.dekidea.cyon.domain.Podcast
import com.dekidea.cyon.ui.components.Artwork
import com.dekidea.cyon.ui.components.EmptyMessage
import com.dekidea.cyon.ui.theme.Cyon
import com.dekidea.cyon.util.formatDuration

/** iOS `OptionSheet` confirmation for removals. */
@Composable
fun ConfirmRemoval(title: String, message: String, action: String, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(message) },
        icon = { Icon(Icons.Default.Delete, null, tint = Cyon.colors.optionRed) },
        confirmButton = {
            TextButton(onClick = { onConfirm(); onDismiss() }) { Text(action, color = Cyon.colors.optionRed) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

/** Favorites grid; long-press removes (iOS `FavoritesViewController`). */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun FavoritesScreen(favorites: List<Favorite>, onOpen: (Podcast) -> Unit, onRemove: (Podcast) -> Unit) {
    var pending by remember { mutableStateOf<Podcast?>(null) }
    if (favorites.isEmpty()) {
        EmptyMessage("No favorites yet.\n\nOpen a podcast and tap the heart to add it here.")
    } else {
        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = 150.dp),
            contentPadding = PaddingValues(12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            itemsIndexed(favorites, key = { i, f -> f.podcast.feedUrl + i }) { _, favorite ->
                Column(
                    Modifier.combinedClickable(
                        onClick = { onOpen(favorite.podcast) },
                        onLongClick = { pending = favorite.podcast },
                    ),
                ) {
                    Artwork(
                        favorite.podcast.largeArtwork.ifEmpty { favorite.podcast.artwork },
                        Modifier.fillMaxWidth().aspectRatio(1f), corner = 10.dp,
                    )
                    Text(
                        favorite.podcast.title, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 6.dp),
                    )
                }
            }
        }
    }
    pending?.let { podcast ->
        ConfirmRemoval(
            title = "Remove from Favorites",
            message = "Are you sure that you want to remove \"${podcast.title}\" from your favorites library?",
            action = "Remove Podcast",
            onConfirm = { onRemove(podcast) },
            onDismiss = { pending = null },
        )
    }
}

/** User downloads (iOS `DownloadsViewController`). */
@Composable
fun DownloadsScreen(downloads: List<PlayerItem>, onPlay: (List<PlayerItem>, Int) -> Unit, onRemove: (PlayerItem) -> Unit) {
    var pending by remember { mutableStateOf<PlayerItem?>(null) }
    if (downloads.isEmpty()) {
        EmptyMessage("You have not downloaded any podcasts.")
    } else {
        LazyColumn(Modifier.fillMaxSize()) {
            itemsIndexed(downloads, key = { i, it -> (it.episode.url ?: "") + i }) { index, item ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) { EpisodeRow(item, onClick = { onPlay(downloads, index) }) }
                    IconButton(onClick = { pending = item }) {
                        Icon(Icons.Default.Delete, "Delete download", tint = Cyon.colors.optionRed)
                    }
                }
                HorizontalDivider()
            }
        }
    }
    pending?.let { item ->
        ConfirmRemoval(
            title = "Remove from Downloads",
            message = "Are you sure that you want to remove \"${item.displayTitle}\" from your downloads library? You will no longer have access to this podcast offline.",
            action = "Remove Episode",
            onConfirm = { onRemove(item) },
            onDismiss = { pending = null },
        )
    }
}

/** Saved moments (iOS `BookmarksViewController`). */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun BookmarksScreen(bookmarks: List<Bookmark>, onPlay: (Bookmark) -> Unit, onRemove: (Int) -> Unit) {
    var pending by remember { mutableStateOf<Int?>(null) }
    if (bookmarks.isEmpty()) {
        EmptyMessage("No bookmarks yet.\n\nTap the bookmark button in the player to save a moment.")
    } else {
        LazyColumn(Modifier.fillMaxSize()) {
            itemsIndexed(bookmarks) { index, bookmark ->
                Row(
                    Modifier.fillMaxWidth()
                        .combinedClickable(onClick = { onPlay(bookmark) }, onLongClick = { pending = index })
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Artwork(bookmark.playerItem.displayArtwork, Modifier.size(56.dp))
                    Column(Modifier.weight(1f)) {
                        Text(bookmark.podcast.title, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            bookmark.episode.title, style = MaterialTheme.typography.bodySmall, maxLines = 2,
                            overflow = TextOverflow.Ellipsis, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Text(bookmark.time.formatDuration(), color = Cyon.colors.buttonBookmark, style = MaterialTheme.typography.labelLarge)
                    Icon(Icons.Default.PlayCircle, "Play from bookmark", tint = MaterialTheme.colorScheme.primary)
                }
                HorizontalDivider()
            }
        }
    }
    pending?.let { index ->
        ConfirmRemoval(
            title = "Remove Bookmark",
            message = "Remove this bookmark?",
            action = "Remove",
            onConfirm = { onRemove(index) },
            onDismiss = { pending = null },
        )
    }
}
