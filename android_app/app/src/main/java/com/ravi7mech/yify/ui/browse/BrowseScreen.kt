package com.ravi7mech.yify.ui.browse

import com.ravi7mech.yify.ui.components.TvInitialFocus
import androidx.compose.runtime.remember
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.paging.PagingData
import androidx.paging.cachedIn
import androidx.paging.compose.collectAsLazyPagingItems
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ravi7mech.yify.data.MovieQuery
import com.ravi7mech.yify.data.MovieRepository
import com.ravi7mech.yify.data.SortBy
import com.ravi7mech.yify.data.remote.Movie
import com.ravi7mech.yify.ui.appViewModel
import com.ravi7mech.yify.ui.components.StatusBarIcons
import com.ravi7mech.yify.ui.components.PagedMovieGrid
import com.ravi7mech.yify.ui.navigation.BrowseRoute
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flatMapLatest

class BrowseViewModel(repository: MovieRepository, initial: MovieQuery) : ViewModel() {
    private val _query = MutableStateFlow(initial)
    val query: StateFlow<MovieQuery> = _query

    @OptIn(ExperimentalCoroutinesApi::class)
    val movies: Flow<PagingData<Movie>> = _query
        .flatMapLatest { repository.pager(it) }
        .cachedIn(viewModelScope)

    fun setSort(sort: SortBy) {
        _query.value = _query.value.copy(sortBy = sort)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BrowseScreen(
    route: BrowseRoute,
    onBack: () -> Unit,
    onMovieClick: (Movie, String) -> Unit,
) {
    val vm = appViewModel(key = route.toString()) { BrowseViewModel(it.movieRepository, route.toQuery()) }
    val query by vm.query.collectAsStateWithLifecycle()
    val items = vm.movies.collectAsLazyPagingItems()
    StatusBarIcons()
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    var sortMenu by rememberSaveable { mutableStateOf(false) }
    val gridFocus = remember { FocusRequester() }
    TvInitialFocus(gridFocus, ready = items.itemCount > 0)

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            LargeTopAppBar(
                title = { Text(route.title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") }
                },
                actions = {
                    IconButton(onClick = { sortMenu = true }) { Icon(Icons.AutoMirrored.Rounded.Sort, "Sort") }
                    DropdownMenu(expanded = sortMenu, onDismissRequest = { sortMenu = false }) {
                        SortBy.entries.forEach { sort ->
                            DropdownMenuItem(
                                text = { Text(sort.label) },
                                leadingIcon = { RadioButton(selected = query.sortBy == sort, onClick = null) },
                                onClick = { vm.setSort(sort); sortMenu = false },
                            )
                        }
                    }
                },
                scrollBehavior = scrollBehavior,
                // The grid scrolls under the bar, so D-pad "down" wouldn't find it on its own.
                modifier = Modifier.focusProperties { down = gridFocus },
                colors = TopAppBarDefaults.topAppBarColors(scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainer),
            )
        },
    ) { padding ->
        val dir = LocalLayoutDirection.current
        PagedMovieGrid(
            items = items,
            origin = "browse",
            onMovieClick = onMovieClick,
            firstItemFocus = gridFocus,
            contentPadding = PaddingValues(
                start = padding.calculateStartPadding(dir) + 16.dp,
                end = padding.calculateEndPadding(dir) + 16.dp,
                top = padding.calculateTopPadding() + 8.dp,
                bottom = padding.calculateBottomPadding() + 16.dp,
            ),
        )
    }
}
