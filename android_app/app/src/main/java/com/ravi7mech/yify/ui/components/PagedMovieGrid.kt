package com.ravi7mech.yify.ui.components

import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.SearchOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.TextButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.paging.LoadState
import androidx.paging.compose.LazyPagingItems
import androidx.paging.compose.itemKey
import com.ravi7mech.yify.data.remote.Movie

@Composable
fun PagedMovieGrid(
    items: LazyPagingItems<Movie>,
    origin: String,
    onMovieClick: (movie: Movie, sharedKey: String) -> Unit,
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(16.dp),
    state: LazyGridState = rememberLazyGridState(),
    header: (@Composable () -> Unit)? = null,
    emptyTitle: String = "No movies found",
    emptyMessage: String = "Try a different search or loosen the filters.",
    /** Attached to the first movie, e.g. for D-pad focus on TV. */
    firstItemFocus: FocusRequester? = null,
) {
    val refresh = items.loadState.refresh
    LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = 112.dp),
        state = state,
        modifier = modifier.fillMaxSize(),
        contentPadding = contentPadding,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (header != null) {
            item(span = { GridItemSpan(maxLineSpan) }, contentType = "header") { header() }
        }
        when {
            refresh is LoadState.Loading && items.itemCount == 0 -> {
                items(12, contentType = { "placeholder" }) { PosterPlaceholder() }
            }
            refresh is LoadState.Error && items.itemCount == 0 -> {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    ErrorState(refresh.error, onRetry = items::retry)
                }
            }
            refresh is LoadState.NotLoading && items.itemCount == 0 -> {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    MessageState(Icons.Rounded.SearchOff, emptyTitle, emptyMessage)
                }
            }
            else -> {
                items(
                    count = items.itemCount,
                    key = items.itemKey { it.id },
                    contentType = { "movie" },
                ) { index ->
                    val movie = items[index] ?: return@items
                    val key = posterKey(origin, movie.id)
                    MoviePosterCard(
                        movie = movie,
                        sharedKey = key,
                        onClick = { onMovieClick(movie, key) },
                        modifier = if (index == 0 && firstItemFocus != null) Modifier.focusRequester(firstItemFocus) else Modifier,
                    )
                }
                when (val append = items.loadState.append) {
                    is LoadState.Loading -> item(span = { GridItemSpan(maxLineSpan) }) {
                        Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator()
                        }
                    }
                    is LoadState.Error -> item(span = { GridItemSpan(maxLineSpan) }) {
                        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                            TextButton(onClick = items::retry) { Text("Couldn't load more • Retry") }
                        }
                    }
                    else -> Unit
                }
            }
        }
    }
}
