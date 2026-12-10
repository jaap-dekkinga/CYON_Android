package com.dekidea.cyon.data

import com.dekidea.cyon.domain.Bookmark
import com.dekidea.cyon.domain.BookmarksStore
import com.dekidea.cyon.domain.Favorite
import com.dekidea.cyon.domain.FavoritesStore
import com.dekidea.cyon.domain.PlayerItem
import com.dekidea.cyon.domain.Podcast
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** iOS `Favorites`: the user's saved shows. */
class FileFavoritesStore(private val file: JsonListFile<Favorite>) : FavoritesStore {
    private val state = MutableStateFlow(file.read())
    override val favorites: StateFlow<List<Favorite>> = state.asStateFlow()

    override fun add(podcast: Podcast) {
        if (isFavorite(podcast)) return
        update(state.value + Favorite(podcast))
    }

    override fun remove(podcast: Podcast) = update(state.value.filterNot { it.podcast.sameAs(podcast) })

    override fun isFavorite(podcast: Podcast): Boolean = state.value.any { it.podcast.sameAs(podcast) }

    private fun update(list: List<Favorite>) {
        state.value = list
        file.write(list)
    }
}

/** iOS `Bookmarks`: moments the listener saved, with the episode and time. */
class FileBookmarksStore(private val file: JsonListFile<Bookmark>) : BookmarksStore {
    private val state = MutableStateFlow(file.read())
    override val bookmarks: StateFlow<List<Bookmark>> = state.asStateFlow()

    override fun add(item: PlayerItem, timeSeconds: Double) {
        if (!item.isValid || timeSeconds < 0.0) return
        update(state.value + Bookmark(item.episode, item.podcast, timeSeconds))
    }

    override fun removeAt(index: Int) {
        if (index !in state.value.indices) return
        update(state.value.toMutableList().apply { removeAt(index) })
    }

    private fun update(list: List<Bookmark>) {
        state.value = list
        file.write(list)
    }
}
