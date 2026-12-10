package com.dekidea.cyon.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Podcasts
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.SubcomposeAsyncImage

/** Podcast / episode artwork with the iOS "blankPodcast" fallback. */
@Composable
fun Artwork(url: String?, modifier: Modifier = Modifier, corner: Dp = 8.dp) {
    val shape = RoundedCornerShape(corner)
    SubcomposeAsyncImage(
        model = url?.takeIf { it.isNotEmpty() },
        contentDescription = null,
        contentScale = ContentScale.Crop,
        modifier = modifier.clip(shape),
        loading = { Placeholder() },
        error = { Placeholder() },
    )
}

@Composable
private fun Placeholder() {
    Box(
        Modifier.fillMaxSize().background(MaterialTheme.colorScheme.primary.copy(alpha = 0.15f)),
        contentAlignment = Alignment.Center,
    ) {
        Icon(Icons.Default.Podcasts, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(32.dp))
    }
}

/** Download progress over artwork (iOS `DownloadProgressOverlay`). */
@Composable
fun DownloadOverlay(progress: Double?, failed: Boolean, modifier: Modifier = Modifier, compact: Boolean = false) {
    if (progress == null && !failed) return
    Box(modifier.background(Color.Black.copy(alpha = 0.45f)), contentAlignment = Alignment.Center) {
        if (failed) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(Icons.Default.ErrorOutline, "Download failed", tint = Color.White)
                if (!compact) Text("Couldn't download this episode", color = Color.White, style = MaterialTheme.typography.bodySmall)
            }
        } else {
            val p = progress ?: 0.0
            if (p <= 0.0) CircularProgressIndicator(color = Color.White, modifier = Modifier.size(if (compact) 24.dp else 48.dp))
            else CircularProgressIndicator(
                progress = { p.toFloat() }, color = Color.White,
                modifier = Modifier.size(if (compact) 24.dp else 48.dp),
            )
        }
    }
}

/** Centered message for empty lists (iOS `TextTableViewHeader`). */
@Composable
fun EmptyMessage(text: String, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
        Text(
            text, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth(),
            style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
