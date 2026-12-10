package com.dekidea.cyon.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Bookmarks
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.foundation.focusable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.dekidea.cyon.AppContainer
import com.dekidea.cyon.domain.Podcast
import com.dekidea.cyon.ui.moment.MomentHost
import com.dekidea.cyon.ui.player.FullPlayer
import com.dekidea.cyon.ui.player.MiniPlayer
import com.dekidea.cyon.ui.screens.BookmarksScreen
import com.dekidea.cyon.ui.screens.DownloadsScreen
import com.dekidea.cyon.ui.screens.EpisodesScreen
import com.dekidea.cyon.ui.screens.EpisodesViewModel
import com.dekidea.cyon.ui.screens.FavoritesScreen
import com.dekidea.cyon.ui.screens.SearchScreen
import com.dekidea.cyon.ui.screens.SearchViewModel
import kotlinx.coroutines.launch

/**
 * Tabs as on iOS: Search, Favorites, Downloads, Bookmarks. (iOS hides its
 * Settings tab until its switches work, so it is left out here too.)
 */
private enum class Tab(val route: String, val label: String, val icon: ImageVector) {
    Search("search", "Search", Icons.Default.Search),
    Favorites("favorites", "Favorites", Icons.Default.Favorite),
    Downloads("downloads", "Downloads", Icons.Default.Download),
    Bookmarks("bookmarks", "Bookmarks", Icons.Default.Bookmarks),
}

private const val EPISODES = "episodes"

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CyonApp(container: AppContainer) {
    val nav = rememberNavController()
    val controller = container.playerController
    val playerState by controller.state.collectAsStateWithLifecycle()
    val presented by controller.presentedMoment.collectAsStateWithLifecycle()
    val favorites by container.favorites.favorites.collectAsStateWithLifecycle()
    val downloads by container.episodes.userDownloads.collectAsStateWithLifecycle()
    val bookmarks by container.bookmarks.bookmarks.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var openPodcast by remember { mutableStateOf<Podcast?>(null) }
    var downloadsBadge by remember { mutableStateOf(false) }

    val searchVm: SearchViewModel = viewModel(factory = viewModelFactory {
        initializer { SearchViewModel(container.catalog, controller) }
    })
    val episodesVm: EpisodesViewModel = viewModel(factory = viewModelFactory {
        initializer { EpisodesViewModel(container.catalog, container.episodes) }
    })

    val backStack by nav.currentBackStackEntryAsState()
    val route = backStack?.destination?.route
    val showMini = playerState.item != null && !playerState.isExpanded

    // Closing the keyboard must also take focus off the search field. Hiding alone
    // (or clearFocus) left the field focused or let Compose hand focus straight back
    // to it, and a focused field reopens the keyboard. A focusable root takes it.
    val keyboard = LocalSoftwareKeyboardController.current
    val focusSink = remember { FocusRequester() }
    val dismissKeyboard: () -> Unit = remember(keyboard) {
        {
            runCatching { focusSink.requestFocus() }
            keyboard?.hide()
        }
    }
    // the full player covers the screen: never leave the keyboard on top of it
    LaunchedEffect(playerState.isExpanded, presented) {
        if (playerState.isExpanded || presented != null) dismissKeyboard()
    }

    CompositionLocalProvider(LocalDismissKeyboard provides dismissKeyboard) {
    Box(Modifier.fillMaxSize().focusRequester(focusSink).focusable()) {
        Scaffold(
            topBar = {
                val podcast = openPodcast
                if (route == EPISODES && podcast != null) {
                    val isFavorite = favorites.any { it.podcast.sameAs(podcast) }
                    TopAppBar(
                        title = { Text(podcast.title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        navigationIcon = {
                            IconButton(onClick = { nav.popBackStack() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }
                        },
                        actions = {
                            IconButton(onClick = {
                                if (isFavorite) container.favorites.remove(podcast) else container.favorites.add(podcast)
                            }) {
                                Icon(
                                    if (isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                                    if (isFavorite) "Remove from favorites" else "Add to favorites",
                                    tint = if (isFavorite) com.dekidea.cyon.ui.theme.Cyon.colors.itemFavorite
                                    else com.dekidea.cyon.ui.theme.Cyon.colors.itemPrimary,
                                )
                            }
                        },
                    )
                } else {
                    TopAppBar(title = { Text(Tab.entries.firstOrNull { it.route == route }?.label ?: "CYON") })
                }
            },
            bottomBar = {
                Column {
                    if (showMini) MiniPlayer(playerState, controller)
                    NavigationBar {
                        Tab.entries.forEach { tab ->
                            val selected = route == tab.route || (route == EPISODES && tab == Tab.Search)
                            NavigationBarItem(
                                selected = selected,
                                onClick = {
                                    if (tab == Tab.Downloads) downloadsBadge = false
                                    nav.navigate(tab.route) {
                                        popUpTo(nav.graph.findStartDestination().id) { saveState = true }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                },
                                icon = {
                                    if (tab == Tab.Downloads && downloadsBadge) {
                                        BadgedBox(badge = { Badge { Text("new") } }) { Icon(tab.icon, null) }
                                    } else Icon(tab.icon, null)
                                },
                                label = { Text(tab.label) },
                            )
                        }
                    }
                }
            },
            snackbarHost = { SnackbarHost(snackbar) },
        ) { padding ->
            NavHost(nav, startDestination = Tab.Search.route, modifier = Modifier.padding(padding)) {
                composable(Tab.Search.route) {
                    SearchScreen(searchVm) { openPodcast = it; nav.navigate(EPISODES) }
                }
                composable(EPISODES) {
                    openPodcast?.let { podcast ->
                        EpisodesScreen(
                            vm = episodesVm,
                            podcast = podcast,
                            onPlay = { items, index -> controller.play(items, index) },
                            onMessage = { message ->
                                if (message == "Episode Downloaded") downloadsBadge = true
                                scope.launch { snackbar.showSnackbar(message) }
                            },
                            userDownloads = downloads,
                        )
                    }
                }
                composable(Tab.Favorites.route) {
                    FavoritesScreen(
                        favorites = favorites,
                        onOpen = { openPodcast = it; nav.navigate(EPISODES) },
                        onRemove = container.favorites::remove,
                    )
                }
                composable(Tab.Downloads.route) {
                    DownloadsScreen(
                        downloads = downloads,
                        onPlay = { items, index -> controller.play(items, index) },
                        onRemove = {
                            container.episodes.remove(it)
                            scope.launch { snackbar.showSnackbar("Episode Deleted") }
                        },
                    )
                }
                composable(Tab.Bookmarks.route) {
                    BookmarksScreen(
                        bookmarks = bookmarks,
                        onPlay = { controller.play(listOf(it.playerItem), 0, it.time) },
                        onRemove = container.bookmarks::removeAt,
                    )
                }
            }
        }

        AnimatedVisibility(
            visible = playerState.isExpanded && playerState.item != null,
            enter = slideInVertically { it },
            exit = slideOutVertically { it },
        ) {
            FullPlayer(playerState, controller)
        }

        MomentHost(presented, controller, container.cyoa)
    }
    }
}

/** Closes the keyboard and takes focus off any text field (see CyonApp). */
val LocalDismissKeyboard = staticCompositionLocalOf<() -> Unit> { {} }
