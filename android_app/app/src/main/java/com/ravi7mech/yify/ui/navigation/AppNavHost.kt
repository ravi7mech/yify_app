package com.ravi7mech.yify.ui.navigation

import androidx.compose.animation.AnimatedContentScope
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.ravi7mech.yify.data.remote.Movie
import com.ravi7mech.yify.ui.browse.BrowseScreen
import com.ravi7mech.yify.ui.components.LocalNavAnimatedScope
import com.ravi7mech.yify.ui.components.LocalSharedTransitionScope
import com.ravi7mech.yify.ui.details.DetailsScreen
import com.ravi7mech.yify.ui.home.DiscoverScreen
import com.ravi7mech.yify.ui.player.PlayerScreen
import com.ravi7mech.yify.ui.saved.SavedScreen
import com.ravi7mech.yify.ui.search.SearchScreen
import com.ravi7mech.yify.ui.settings.SettingsScreen
import com.ravi7mech.yify.ui.streams.StreamsScreen

private fun NavHostController.navigateTopLevel(route: Any) = navigate(route) {
    popUpTo(graph.findStartDestination().id) { saveState = true }
    launchSingleTop = true
    restoreState = true
}

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun AppNavHost() {
    val nav = rememberNavController()
    val entry by nav.currentBackStackEntryAsState()
    val destination = entry?.destination
    val currentTop = TopLevel.entries.firstOrNull { top ->
        destination?.hierarchy?.any { it.hasRoute(top.route::class) } == true
    }
    val openMovie: (Movie, String) -> Unit = { movie, key -> nav.navigate(DetailsRoute(movie.id, key)) }

    Scaffold(
        contentWindowInsets = WindowInsets(0),
        bottomBar = {
            AnimatedVisibility(
                visible = currentTop != null,
                enter = slideInVertically { it },
                exit = slideOutVertically { it },
            ) {
                NavigationBar {
                    TopLevel.entries.forEach { top ->
                        val selected = top == currentTop
                        NavigationBarItem(
                            selected = selected,
                            onClick = { if (!selected) nav.navigateTopLevel(top.route) },
                            icon = { Icon(if (selected) top.selectedIcon else top.icon, contentDescription = null) },
                            label = { Text(top.label) },
                        )
                    }
                }
            }
        },
    ) { padding ->
        SharedTransitionLayout {
            CompositionLocalProvider(LocalSharedTransitionScope provides this) {
                NavHost(
                    navController = nav,
                    startDestination = DiscoverRoute,
                    modifier = Modifier.padding(bottom = padding.calculateBottomPadding()),
                    enterTransition = { fadeIn(tween(280)) },
                    exitTransition = { fadeOut(tween(200)) },
                    popEnterTransition = { fadeIn(tween(280)) },
                    popExitTransition = { fadeOut(tween(200)) },
                ) {
                    composable<DiscoverRoute> {
                        Animated {
                            DiscoverScreen(
                                onMovieClick = openMovie,
                                onBrowse = { nav.navigate(it) },
                                onSearch = { nav.navigateTopLevel(SearchRoute()) },
                            )
                        }
                    }
                    composable<SearchRoute> { backStack ->
                        val route = backStack.toRoute<SearchRoute>()
                        Animated { SearchScreen(initialGenre = route.genre, onMovieClick = openMovie) }
                    }
                    composable<SavedRoute> {
                        Animated { SavedScreen(onMovieClick = openMovie) }
                    }
                    composable<StreamsRoute> {
                        StreamsScreen(onPlay = { nav.navigate(it) })
                    }
                    composable<SettingsRoute> {
                        SettingsScreen(onPlayMagnet = { nav.navigate(it) })
                    }
                    composable<BrowseRoute> { backStack ->
                        val route = backStack.toRoute<BrowseRoute>()
                        Animated { BrowseScreen(route, onBack = { nav.popBackStack() }, onMovieClick = openMovie) }
                    }
                    composable<DetailsRoute> { backStack ->
                        val route = backStack.toRoute<DetailsRoute>()
                        Animated {
                            DetailsScreen(
                                movieId = route.movieId,
                                sharedKey = route.sharedKey,
                                onBack = { nav.popBackStack() },
                                onMovieClick = openMovie,
                                onPlay = { nav.navigate(it) },
                            )
                        }
                    }
                    composable<PlayerRoute> { backStack ->
                        PlayerScreen(backStack.toRoute<PlayerRoute>(), onBack = { nav.popBackStack() })
                    }
                }
            }
        }
    }
}

@Composable
private fun AnimatedContentScope.Animated(content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalNavAnimatedScope provides this, content = content)
}
