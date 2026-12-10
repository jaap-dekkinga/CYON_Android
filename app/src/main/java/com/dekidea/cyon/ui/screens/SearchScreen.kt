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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dekidea.cyon.BuildConfig
import com.dekidea.cyon.domain.Podcast
import com.dekidea.cyon.domain.PodcastCatalog
import com.dekidea.cyon.player.PlayerController
import com.dekidea.cyon.ui.components.Artwork
import com.dekidea.cyon.ui.components.EmptyMessage
import kotlinx.coroutines.launch

class SearchViewModel(
    private val catalog: PodcastCatalog,
    private val player: PlayerController,
) : ViewModel() {
    var query by mutableStateOf("")
    var results by mutableStateOf<List<Podcast>>(emptyList()); private set
    var isSearching by mutableStateOf(false); private set
    var message by mutableStateOf("Search podcasts by title or artist name."); private set

    fun search() {
        val term = query.trim()
        if (term.isEmpty()) return
        if (BuildConfig.DEBUG && term.equals(DEBUG_CYOA_SHORTCUT, ignoreCase = true)) {
            // debug shortcut: start the Ashford House Affair CYOA test story (TuneURLs 525–532)
            player.playCyoaBranch(CYOA_TEST_START_URL, "The Locked Room")
            player.expand()
            return
        }
        results = emptyList()
        isSearching = true
        viewModelScope.launch {
            var found = catalog.search(term)
            // searches containing "cyon" also list the CYON_Example show, so its feed can be
            // opened before Apple's directory indexes it
            if (term.contains("cyon", ignoreCase = true) && found.none { it.feedUrl == CYON_EXAMPLE.feedUrl }) {
                found = listOf(CYON_EXAMPLE) + found
            }
            results = found
            isSearching = false
            message = "We couldn't find any results for\n\n\"$term\".\n\nPlease try again."
        }
    }

    fun clear() {
        query = ""
        results = emptyList()
        message = "Search the largest library of podcasts by title or artist's name."
    }

    companion object {
        private const val DEBUG_CYOA_SHORTCUT = "ashford"
        private const val CYOA_TEST_START_URL =
            "https://tuneurl-choose-to-be-curious.s3.us-east-2.amazonaws.com/cyoa_v2/01_the_locked_room.mp3"
        val CYON_EXAMPLE = Podcast(
            title = "CYON_Example",
            author = "CYON",
            feedUrl = "https://media.rss.com/cyon-example/feed.xml",
        )
    }
}

@Composable
fun SearchScreen(vm: SearchViewModel, onOpenPodcast: (Podcast) -> Unit) {
    val focus = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    Column(Modifier.fillMaxSize()) {
        OutlinedTextField(
            value = vm.query,
            onValueChange = { vm.query = it },
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            placeholder = { Text("Podcasts") },
            leadingIcon = { Icon(Icons.Default.Search, null) },
            trailingIcon = {
                if (vm.query.isNotEmpty()) IconButton(onClick = vm::clear) { Icon(Icons.Default.Clear, "Clear") }
            },
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search, autoCorrectEnabled = false),
            keyboardActions = KeyboardActions(onSearch = {
                keyboard?.hide()
                focus.clearFocus()
                vm.search()
            }),
        )
        when {
            vm.isSearching -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            vm.results.isEmpty() -> EmptyMessage(vm.message)
            else -> LazyColumn(Modifier.fillMaxSize()) {
                items(vm.results, key = { it.feedUrl + it.title }) { podcast ->
                    PodcastRow(podcast) { onOpenPodcast(podcast) }
                    HorizontalDivider()
                }
            }
        }
    }
}

@Composable
private fun PodcastRow(podcast: Podcast, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Artwork(podcast.artwork, Modifier.size(64.dp), corner = 5.dp)
        Column(Modifier.weight(1f)) {
            Text(podcast.title, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (podcast.author.isNotEmpty()) Text(
                podcast.author, style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1,
            )
        }
    }
}
