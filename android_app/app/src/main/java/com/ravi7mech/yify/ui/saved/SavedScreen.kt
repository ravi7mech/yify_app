package com.ravi7mech.yify.ui.saved

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.ravi7mech.yify.data.MovieRepository
import com.ravi7mech.yify.data.remote.Movie
import com.ravi7mech.yify.ui.appViewModel
import com.ravi7mech.yify.ui.components.StatusBarIcons
import com.ravi7mech.yify.ui.components.MessageState
import com.ravi7mech.yify.ui.components.MoviePosterCard
import com.ravi7mech.yify.ui.components.posterKey
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn

class SavedViewModel(repository: MovieRepository) : ViewModel() {
    val movies: StateFlow<List<Movie>?> = repository.saved
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SavedScreen(onMovieClick: (Movie, String) -> Unit) {
    val vm = appViewModel { SavedViewModel(it.movieRepository) }
    val movies by vm.movies.collectAsStateWithLifecycle()
    StatusBarIcons()
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        contentWindowInsets = WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal),
        topBar = {
            LargeTopAppBar(
                title = { Text(if (movies.isNullOrEmpty()) "Saved" else "Saved • ${movies!!.size}") },
                scrollBehavior = scrollBehavior,
            )
        },
    ) { padding ->
        val list = movies
        when {
            list == null -> Unit
            list.isEmpty() -> Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                MessageState(
                    icon = Icons.Rounded.BookmarkBorder,
                    title = "Nothing saved yet",
                    message = "Tap the bookmark on any movie to keep it here — it'll be available even offline.",
                )
            }
            else -> LazyVerticalGrid(
                columns = GridCells.Adaptive(112.dp),
                contentPadding = PaddingValues(
                    start = 16.dp, end = 16.dp, top = padding.calculateTopPadding() + 8.dp, bottom = 16.dp,
                ),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                items(list, key = { it.id }) { movie ->
                    val key = posterKey("saved", movie.id)
                    MoviePosterCard(
                        movie = movie,
                        sharedKey = key,
                        onClick = { onMovieClick(movie, key) },
                        modifier = Modifier.animateItem(),
                    )
                }
            }
        }
    }
}
