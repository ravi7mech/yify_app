package com.ravi7mech.yify.ui.tv

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.FilterAltOff
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SearchOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.paging.LoadState
import androidx.paging.compose.LazyPagingItems
import androidx.paging.compose.collectAsLazyPagingItems
import androidx.paging.compose.itemKey
import com.ravi7mech.yify.data.Catalog
import com.ravi7mech.yify.data.MovieQuery
import com.ravi7mech.yify.data.OrderBy
import com.ravi7mech.yify.data.SortBy
import com.ravi7mech.yify.data.remote.Movie
import com.ravi7mech.yify.ui.appViewModel
import com.ravi7mech.yify.ui.browse.BrowseViewModel
import com.ravi7mech.yify.ui.navigation.BrowseRoute
import com.ravi7mech.yify.ui.search.SearchViewModel

@Composable
fun TvSearchScreen(navigator: TvNavigator) {
    val vm = appViewModel(key = "tv-search") { SearchViewModel(it.movieRepository, it.settingsRepository, null) }
    val text by vm.text.collectAsStateWithLifecycle()
    val idle by vm.isIdle.collectAsStateWithLifecycle()
    val recent by vm.recent.collectAsStateWithLifecycle()
    val results = vm.results.collectAsLazyPagingItems()
    val focusManager = LocalFocusManager.current
    var fieldFocused by remember { mutableStateOf(false) }
    val filters by vm.filters.collectAsStateWithLifecycle()
    var picker by remember { mutableStateOf<SearchFilter?>(null) }

    Column(Modifier.fillMaxSize()) {
        // Search box: OK opens the TV keyboard; results update as you type.
        Row(
            Modifier
                .padding(top = 8.dp, bottom = 8.dp)
                .align(Alignment.CenterHorizontally)
                .width(640.dp)
                .height(56.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(if (fieldFocused) Color.White else TvColors.Glass)
                .padding(horizontal = 20.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val fg = if (fieldFocused) TvColors.OnFocus else Color.White
            Icon(Icons.Rounded.Search, null, tint = fg)
            Box(Modifier.weight(1f).padding(start = 14.dp)) {
                if (text.isEmpty()) Text("Movies, actors, years…", color = fg.copy(alpha = 0.5f), fontSize = 18.sp)
                BasicTextField(
                    value = text,
                    onValueChange = vm::onTextChange,
                    singleLine = true,
                    textStyle = TvType.Body.copy(fontSize = 18.sp, color = fg),
                    cursorBrush = SolidColor(fg),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = {
                        vm.submit()
                        focusManager.clearFocus()
                    }),
                    modifier = Modifier
                        .fillMaxWidth()
                        .onFocusChanged { fieldFocused = it.isFocused }
                        // A text field keeps D-pad keys for its cursor; Down should reach the filters.
                        .onPreviewKeyEvent {
                            if (it.key == Key.DirectionDown && it.type == KeyEventType.KeyDown) {
                                focusManager.moveFocus(FocusDirection.Down)
                                true
                            } else {
                                false
                            }
                        }
                        .tvFocusKey("search-field"),
                )
            }
        }

        SearchFilterRow(
            filters = filters,
            onOpen = { picker = it },
            onToggleOrder = { vm.updateFilters { q -> q.copy(orderBy = if (q.orderBy == OrderBy.DESC) OrderBy.ASC else OrderBy.DESC) } },
            onReset = vm::clearFilters,
        )

        if (idle) {
            Column(verticalArrangement = Arrangement.spacedBy(20.dp), modifier = Modifier.padding(top = 12.dp)) {
                if (recent.isNotEmpty()) {
                    TvRow("Recent searches", spacing = 12.dp) {
                        items(recent) { term -> TvPillButton(term, onClick = { vm.submit(term) }) }
                    }
                }
                TvRow("Browse by genre", spacing = 12.dp) {
                    items(Catalog.genres) { genre ->
                        TvPillButton(genre, onClick = { navigator.browse(BrowseRoute(title = genre, genre = genre)) })
                    }
                }
            }
        } else {
            TvMovieGrid(results, focusPrefix = "search", onOpen = { movie ->
                vm.rememberCurrentSearch()
                navigator.openMovie(movie.id)
            })
        }
    }

    when (picker) {
        SearchFilter.GENRE -> TvOptionDialog(
            title = "Genre",
            options = listOf<String?>(null) + Catalog.genres,
            selected = filters.genre,
            label = { it ?: "All genres" },
            onSelect = { g -> vm.updateFilters { it.copy(genre = g) } },
            onDismiss = { picker = null },
        )
        SearchFilter.QUALITY -> TvOptionDialog(
            title = "Quality",
            options = listOf<String?>(null) + Catalog.qualities,
            selected = filters.quality,
            label = { it?.let(Catalog::qualityLabel) ?: "Any quality" },
            onSelect = { q -> vm.updateFilters { it.copy(quality = q) } },
            onDismiss = { picker = null },
        )
        SearchFilter.RATING -> TvOptionDialog(
            title = "IMDb rating",
            options = listOf(0) + Catalog.ratings,
            selected = filters.minimumRating,
            label = { if (it == 0) "Any rating" else "★ $it+" },
            onSelect = { r -> vm.updateFilters { it.copy(minimumRating = r) } },
            onDismiss = { picker = null },
        )
        SearchFilter.SORT -> TvOptionDialog(
            title = "Sort by",
            options = SortBy.entries,
            selected = filters.sortBy,
            label = { it.label },
            onSelect = { s -> vm.updateFilters { it.copy(sortBy = s) } },
            onDismiss = { picker = null },
        )
        null -> Unit
    }
}

private enum class SearchFilter { GENRE, QUALITY, RATING, SORT }

/** The phone's search filters as pills: each opens a list; a filled pill shows an active filter. */
@Composable
private fun SearchFilterRow(
    filters: MovieQuery,
    onOpen: (SearchFilter) -> Unit,
    onToggleOrder: () -> Unit,
    onReset: () -> Unit,
) {
    TvRow(title = null, spacing = 12.dp) {
        item { TvFilterPill(filters.genre ?: "Genre", active = filters.genre != null) { onOpen(SearchFilter.GENRE) } }
        item {
            TvFilterPill(filters.quality?.let(Catalog::qualityLabel) ?: "Quality", active = filters.quality != null) {
                onOpen(SearchFilter.QUALITY)
            }
        }
        item {
            TvFilterPill(
                if (filters.minimumRating > 0) "★ ${filters.minimumRating}+" else "IMDb rating",
                active = filters.minimumRating > 0,
            ) { onOpen(SearchFilter.RATING) }
        }
        item { TvFilterPill(filters.sortBy.label, active = filters.sortBy != SortBy.DATE_ADDED) { onOpen(SearchFilter.SORT) } }
        item {
            TvPillButton(
                filters.orderBy.label,
                icon = if (filters.orderBy == OrderBy.DESC) Icons.Rounded.ArrowDownward else Icons.Rounded.ArrowUpward,
                onClick = onToggleOrder,
            )
        }
        if (filters.hasFilters) {
            item { TvPillButton("Reset", icon = Icons.Rounded.FilterAltOff, onClick = onReset) }
        }
    }
}

/** Filter pill with a drop-down arrow; active filters get a green dot. */
@Composable
private fun TvFilterPill(text: String, active: Boolean, onClick: () -> Unit) {
    Box {
        TvPillButton(text, icon = Icons.Rounded.ArrowDropDown, onClick = onClick)
        if (active) {
            Box(
                Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 6.dp, end = 8.dp)
                    .size(9.dp)
                    .clip(CircleShape)
                    .background(TvColors.Accent),
            )
        }
    }
}

/** A list of options in a dialog; the current one is ticked and focused first. */
@Composable
fun <T> TvOptionDialog(
    title: String,
    options: List<T>,
    selected: T,
    label: (T) -> String,
    onSelect: (T) -> Unit,
    onDismiss: () -> Unit,
) {
    val initial = remember { FocusRequester() }
    Dialog(onDismissRequest = onDismiss) {
        Column(
            Modifier
                .width(440.dp)
                .heightIn(max = 520.dp)
                .background(TvColors.Surface, RoundedCornerShape(28.dp))
                .padding(vertical = 24.dp),
        ) {
            Text(title, style = TvType.Title.copy(fontSize = 26.sp), color = Color.White, modifier = Modifier.padding(start = 28.dp, bottom = 12.dp))
            LazyColumn(
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(options.size) { i ->
                    val option = options[i]
                    val isSelected = option == selected
                    TvFocusCard(
                        onClick = {
                            onSelect(option)
                            onDismiss()
                        },
                        focusedScale = 1.03f,
                        modifier = Modifier.fillMaxWidth().then(if (isSelected) Modifier.focusRequester(initial) else Modifier),
                    ) { focused ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .background(if (focused) Color.White else Color.Transparent)
                                .padding(horizontal = 18.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            val fg = if (focused) TvColors.OnFocus else Color.White
                            Text(label(option), color = fg, style = TvType.Label.copy(fontSize = 18.sp), modifier = Modifier.weight(1f))
                            if (isSelected) Icon(Icons.Rounded.Check, null, tint = if (focused) TvColors.OnFocus else TvColors.Accent)
                        }
                    }
                }
            }
        }
    }
    LaunchedEffect(Unit) { initial.requestFocusWhenReady() }
}

/** Every genre as a large colourful tile, like the design's "Categories". */
@Composable
fun TvCategoriesScreen(navigator: TvNavigator) {
    val palette = listOf(
        listOf(Color(0xFF6A11CB), Color(0xFF2575FC)),
        listOf(Color(0xFFD62F8C), Color(0xFFFF8A00)),
        listOf(Color(0xFF11998E), Color(0xFF38EF7D)),
        listOf(Color(0xFFFC466B), Color(0xFF3F5EFB)),
        listOf(Color(0xFF8E2DE2), Color(0xFFD62F8C)),
        listOf(Color(0xFFF7971E), Color(0xFFE94057)),
    )
    LazyVerticalGrid(
        columns = GridCells.Fixed(5),
        contentPadding = PaddingValues(start = TvGutter, end = TvGutter, top = 16.dp, bottom = 48.dp),
        horizontalArrangement = Arrangement.spacedBy(20.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        items(Catalog.genres.size) { i ->
            val genre = Catalog.genres[i]
            TvFocusCard(
                onClick = { navigator.browse(BrowseRoute(title = genre, genre = genre)) },
                focusKey = "category-$genre",
                modifier = Modifier.height(100.dp),
            ) {
                Box(
                    Modifier.fillMaxSize().background(Brush.linearGradient(palette[i % palette.size])),
                    contentAlignment = Alignment.BottomStart,
                ) {
                    Text(genre, style = TvType.Title, color = Color.White, modifier = Modifier.padding(16.dp))
                }
            }
        }
    }
}

/** "See all" / genre page: a full poster grid that pages in more movies as you move down. */
@Composable
fun TvBrowseScreen(route: BrowseRoute, navigator: TvNavigator) {
    val vm = appViewModel(key = "tv-$route") { BrowseViewModel(it.movieRepository, route.toQuery()) }
    val items = vm.movies.collectAsLazyPagingItems()
    Column(Modifier.fillMaxSize().background(TvColors.Background)) {
        Text(
            route.title,
            style = TvType.Display.copy(fontSize = 36.sp),
            color = Color.White,
            modifier = Modifier.padding(start = TvGutter, top = 36.dp, bottom = 8.dp),
        )
        TvMovieGrid(items, focusPrefix = "browse-${route.title}", autoFocus = true, onOpen = { navigator.openMovie(it.id) })
    }
}

@Composable
private fun TvMovieGrid(items: LazyPagingItems<Movie>, focusPrefix: String, onOpen: (Movie) -> Unit, autoFocus: Boolean = false) {
    val refresh = items.loadState.refresh
    when {
        refresh is LoadState.Loading && items.itemCount == 0 -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(color = Color.White)
        }
        refresh is LoadState.Error && items.itemCount == 0 ->
            TvEmpty(Icons.Rounded.SearchOff, "Couldn't load movies", refresh.error.message ?: "Check the connection.") {
                TvPillButton("Retry", onClick = items::retry)
            }
        items.itemCount == 0 -> TvEmpty(Icons.Rounded.SearchOff, "No movies found", "Try a different search.")
        else -> {
            val first = remember { FocusRequester() }
            val memory = LocalTvFocusMemory.current
            LazyVerticalGrid(
                columns = GridCells.Fixed(6),
                contentPadding = PaddingValues(start = TvGutter, end = TvGutter, top = 16.dp, bottom = 48.dp),
                horizontalArrangement = Arrangement.spacedBy(24.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                items(count = items.itemCount, key = items.itemKey { it.id }) { index ->
                    val movie = items[index] ?: return@items
                    TvPosterCard(
                        movie,
                        onClick = { onOpen(movie) },
                        focusKey = "$focusPrefix-${movie.id}",
                        width = 136.dp,
                        modifier = if (index == 0) Modifier.focusRequester(first) else Modifier,
                    )
                }
                if (items.loadState.append is LoadState.Loading) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(Modifier.size(32.dp), color = Color.White)
                        }
                    }
                }
            }
            if (autoFocus) {
                LaunchedEffect(Unit) {
                    if (memory.pendingRestore == null) first.requestFocusWhenReady()
                }
            }
        }
    }
}
