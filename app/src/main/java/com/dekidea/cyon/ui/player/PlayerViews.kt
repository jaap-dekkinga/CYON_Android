package com.dekidea.cyon.ui.player

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.outlined.ThumbDown
import androidx.compose.material.icons.outlined.ThumbUp
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.dekidea.cyon.domain.ReportAction
import com.dekidea.cyon.player.PlayerController
import com.dekidea.cyon.player.PlayerState
import com.dekidea.cyon.ui.components.Artwork
import com.dekidea.cyon.ui.components.DownloadOverlay
import com.dekidea.cyon.ui.theme.Cyon
import com.dekidea.cyon.util.formatDuration

/** iOS mini player: sits above the tab bar; tap or swipe up to open. */
@Composable
fun MiniPlayer(state: PlayerState, controller: PlayerController) {
    val item = state.item ?: return
    Surface(tonalElevation = 3.dp) {
        Column {
            Row(
                Modifier.fillMaxWidth().height(64.dp)
                    .clickable { controller.expand() }
                    .pointerInput(Unit) {
                        detectVerticalDragGestures { _, dy -> if (dy < -20) controller.expand() }
                    }
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(Modifier.size(48.dp).clip(RoundedCornerShape(8.dp))) {
                    Artwork(item.displayArtwork, Modifier.fillMaxSize())
                    DownloadOverlay(state.downloadProgress, state.downloadFailed, Modifier.fillMaxSize(), compact = true)
                }
                Column(Modifier.weight(1f)) {
                    Text(item.displayTitle, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.SemiBold)
                    Text(
                        item.displayAuthor, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(onClick = controller::togglePlaying) {
                    Icon(if (state.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow, "Play or pause")
                }
                IconButton(onClick = { controller.seekBy(10) }) { Icon(Icons.Default.Forward10, "Forward 10 seconds") }
            }
            HorizontalDivider()
        }
    }
}

/** iOS full player (`Player.xib`): artwork, scrubber, transport, reactions, bookmark. */
@Composable
fun FullPlayer(state: PlayerState, controller: PlayerController) {
    val item = state.item ?: return
    BackHandler { controller.collapse() }
    var scrubbing by remember { mutableStateOf<Float?>(null) }
    var dragTotal by remember { mutableStateOf(0f) }
    val artScale by animateFloatAsState(if (state.isPlaying) 1f else 0.75f, spring(dampingRatio = 0.5f), label = "art")

    Surface(Modifier.fillMaxSize()) {
        Column(
            Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()
                .pointerInput(Unit) {
                    detectVerticalDragGestures(
                        onDragStart = { dragTotal = 0f },
                        onDragEnd = { if (dragTotal > 200f) controller.collapse() },
                    ) { _, dy -> dragTotal += dy }
                }
                .padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            IconButton(onClick = controller::collapse) { Icon(Icons.Default.KeyboardArrowDown, "Minimize player") }
            Spacer(Modifier.height(8.dp))
            Box(Modifier.fillMaxWidth(0.85f).aspectRatio(1f).scale(artScale).clip(RoundedCornerShape(12.dp))) {
                Artwork(item.displayArtwork, Modifier.fillMaxSize(), corner = 12.dp)
                DownloadOverlay(state.downloadProgress, state.downloadFailed, Modifier.fillMaxSize())
                state.scanStatus?.let {
                    Text(
                        it, color = Color.White, style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center,
                        modifier = Modifier.align(Alignment.BottomCenter).padding(12.dp)
                            .background(Color.Black.copy(alpha = 0.6f), RoundedCornerShape(8.dp))
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                    )
                }
            }
            Spacer(Modifier.height(20.dp))
            if (item.episode.date.isNotEmpty()) Text(
                item.episode.date, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                item.displayTitle, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
            Text(item.displayAuthor, color = MaterialTheme.colorScheme.primary, maxLines = 1)
            Spacer(Modifier.height(12.dp))

            val duration = state.durationSeconds
            val fraction = scrubbing ?: if (duration > 0) (state.positionSeconds / duration).toFloat() else 0f
            Slider(
                value = fraction.coerceIn(0f, 1f),
                onValueChange = { scrubbing = it },
                onValueChangeFinished = {
                    scrubbing?.let { controller.seekTo(it * duration) }
                    scrubbing = null
                },
                enabled = duration > 0,
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                val shown = scrubbing?.let { it * duration } ?: state.positionSeconds
                Text(shown.formatDuration(), style = MaterialTheme.typography.labelSmall)
                Text(if (duration > 0) duration.formatDuration() else "--:--", style = MaterialTheme.typography.labelSmall)
            }

            Row(
                Modifier.fillMaxWidth().padding(vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = { controller.seekBy(-10) }, Modifier.size(56.dp)) {
                    Icon(Icons.Default.Replay10, "Back 10 seconds", Modifier.size(36.dp))
                }
                FilledIconButton(onClick = controller::togglePlaying, modifier = Modifier.size(72.dp)) {
                    Icon(if (state.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow, "Play or pause", Modifier.size(40.dp))
                }
                IconButton(onClick = { controller.seekBy(10) }, Modifier.size(56.dp)) {
                    Icon(Icons.Default.Forward10, "Forward 10 seconds", Modifier.size(36.dp))
                }
            }

            ReactionRow(state, controller)
        }
    }
}

@Composable
private fun ReactionRow(state: PlayerState, controller: PlayerController) {
    var last by remember { mutableStateOf<ReportAction?>(null) }
    val colors = Cyon.colors
    fun tint(action: ReportAction, active: Color) = if (state.reactionLocked && last == action) active else colors.buttonDisabled
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
        IconButton(onClick = { last = ReportAction.DISLIKED; controller.react(ReportAction.DISLIKED) }, enabled = !state.reactionLocked) {
            Icon(Icons.Outlined.ThumbDown, "Dislike", tint = tint(ReportAction.DISLIKED, colors.itemActive))
        }
        IconButton(onClick = { last = ReportAction.LIKED; controller.react(ReportAction.LIKED) }, enabled = !state.reactionLocked) {
            Icon(Icons.Outlined.ThumbUp, "Like", tint = tint(ReportAction.LIKED, colors.itemActive))
        }
        IconButton(onClick = { last = ReportAction.LOVED; controller.react(ReportAction.LOVED) }, enabled = !state.reactionLocked) {
            val loved = state.reactionLocked && last == ReportAction.LOVED
            Icon(if (loved) Icons.Default.Favorite else Icons.Default.FavoriteBorder, "Love", tint = tint(ReportAction.LOVED, colors.itemFavorite))
        }
        IconButton(
            onClick = controller::bookmark, enabled = !state.bookmarkLocked,
            colors = IconButtonDefaults.iconButtonColors(disabledContentColor = colors.buttonBookmark),
        ) {
            Icon(Icons.Default.BookmarkAdd, "Bookmark this moment", tint = if (state.bookmarkLocked) colors.buttonBookmark else colors.buttonDisabled)
        }
    }
}
