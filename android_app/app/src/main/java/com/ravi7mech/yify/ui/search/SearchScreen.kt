package com.ravi7mech.yify.ui.search

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FilterAltOff
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.paging.compose.collectAsLazyPagingItems
import com.ravi7mech.yify.data.Catalog
import com.ravi7mech.yify.data.MovieQuery
import com.ravi7mech.yify.data.OrderBy
import com.ravi7mech.yify.data.SortBy
import com.ravi7mech.yify.data.remote.Movie
import com.ravi7mech.yify.ui.appViewModel
import com.ravi7mech.yify.ui.components.StatusBarIcons
import com.ravi7mech.yify.ui.components.PagedMovieGrid

private enum class FilterSheet { GENRE, QUALITY, RATING, SORT }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SearchScreen(
    initialGenre: String?,
    onMovieClick: (Movie, String) -> Unit,
) {
    val vm = appViewModel(key = "search-$initialGenre") {
        SearchViewModel(it.movieRepository, it.settingsRepository, initialGenre)
    }
    val text by vm.text.collectAsStateWithLifecycle()
    val filters by vm.filters.collectAsStateWithLifecycle()
    val idle by vm.isIdle.collectAsStateWithLifecycle()
    val recent by vm.recent.collectAsStateWithLifecycle()
    val results = vm.results.collectAsLazyPagingItems()
    StatusBarIcons()
    val focusManager = LocalFocusManager.current
    val focusRequester = remember { FocusRequester() }
    var autoFocused by rememberSaveable { mutableStateOf(false) }
    var openSheet by rememberSaveable { mutableStateOf<FilterSheet?>(null) }

    LaunchedEffect(Unit) {
        if (!autoFocused && initialGenre == null) {
            autoFocused = true
            focusRequester.requestFocus()
        }
    }

    Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars)) {
        TextField(
            value = text,
            onValueChange = vm::onTextChange,
            placeholder = { Text("Search movies, e.g. Inception") },
            leadingIcon = { Icon(Icons.Rounded.Search, null) },
            trailingIcon = {
                if (text.isNotEmpty()) {
                    IconButton(onClick = { vm.onTextChange(""); vm.submit("") }) {
                        Icon(Icons.Rounded.Close, "Clear")
                    }
                }
            },
            singleLine = true,
            shape = CircleShape,
            colors = TextFieldDefaults.colors(
                focusedIndicatorColor = Color.Transparent,
                unfocusedIndicatorColor = Color.Transparent,
                focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            ),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { vm.submit(); focusManager.clearFocus() }),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp)
                .focusRequester(focusRequester),
        )

        FilterBar(
            filters = filters,
            onOpen = { openSheet = it },
            onToggleOrder = {
                vm.updateFilters { q -> q.copy(orderBy = if (q.orderBy == OrderBy.DESC) OrderBy.ASC else OrderBy.DESC) }
            },
            onClear = vm::clearFilters,
        )

        if (idle) {
            IdleContent(
                recent = recent,
                onRecent = { vm.submit(it); focusManager.clearFocus() },
                onRemoveRecent = { vm.removeRecent(it) },
                onClearRecent = { vm.clearRecent() },
                onGenre = { g -> vm.updateFilters { it.copy(genre = g) }; focusManager.clearFocus() },
            )
        } else {
            PagedMovieGrid(
                items = results,
                origin = "search",
                onMovieClick = { movie, key ->
                    vm.rememberCurrentSearch()
                    onMovieClick(movie, key)
                },
                contentPadding = PaddingValues(16.dp),
            )
        }
    }

    openSheet?.let { sheet ->
        val state = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        val close = { openSheet = null }
        ModalBottomSheet(onDismissRequest = close, sheetState = state) {
            when (sheet) {
                FilterSheet.GENRE -> OptionList(
                    title = "Genre",
                    options = listOf(null) + Catalog.genres,
                    selected = filters.genre,
                    label = { it ?: "All genres" },
                    onSelect = { g -> vm.updateFilters { it.copy(genre = g) }; close() },
                )
                FilterSheet.QUALITY -> OptionList(
                    title = "Quality",
                    options = listOf(null) + Catalog.qualities,
                    selected = filters.quality,
                    label = { it?.let(Catalog::qualityLabel) ?: "Any quality" },
                    onSelect = { q -> vm.updateFilters { it.copy(quality = q) }; close() },
                )
                FilterSheet.RATING -> OptionList(
                    title = "Minimum IMDb rating",
                    options = listOf(0) + Catalog.ratings,
                    selected = filters.minimumRating,
                    label = { if (it == 0) "Any rating" else "$it+" },
                    onSelect = { r -> vm.updateFilters { it.copy(minimumRating = r) }; close() },
                )
                FilterSheet.SORT -> OptionList(
                    title = "Sort by",
                    options = SortBy.entries,
                    selected = filters.sortBy,
                    label = { it.label },
                    onSelect = { s -> vm.updateFilters { it.copy(sortBy = s) }; close() },
                )
            }
        }
    }
}

@Composable
private fun FilterBar(
    filters: MovieQuery,
    onOpen: (FilterSheet) -> Unit,
    onToggleOrder: () -> Unit,
    onClear: () -> Unit,
) {
    LazyRow(
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (filters.hasFilters) {
            item {
                InputChip(
                    selected = false,
                    onClick = onClear,
                    label = { Text("Reset") },
                    leadingIcon = { Icon(Icons.Rounded.FilterAltOff, null, Modifier.size(18.dp)) },
                )
            }
        }
        item { DropChip(filters.genre ?: "Genre", filters.genre != null) { onOpen(FilterSheet.GENRE) } }
        item { DropChip(filters.quality?.let(Catalog::qualityLabel) ?: "Quality", filters.quality != null) { onOpen(FilterSheet.QUALITY) } }
        item {
            DropChip(
                if (filters.minimumRating > 0) "★ ${filters.minimumRating}+" else "Rating",
                filters.minimumRating > 0,
            ) { onOpen(FilterSheet.RATING) }
        }
        item { DropChip(filters.sortBy.label, filters.sortBy != SortBy.DATE_ADDED) { onOpen(FilterSheet.SORT) } }
        item {
            FilterChip(
                selected = filters.orderBy == OrderBy.ASC,
                onClick = onToggleOrder,
                label = { Text(filters.orderBy.label) },
                leadingIcon = {
                    Icon(
                        if (filters.orderBy == OrderBy.DESC) Icons.Rounded.ArrowDownward else Icons.Rounded.ArrowUpward,
                        null,
                        Modifier.size(18.dp),
                    )
                },
            )
        }
    }
}

@Composable
private fun DropChip(label: String, selected: Boolean, onClick: () -> Unit) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(label) },
        trailingIcon = { Icon(Icons.Rounded.ArrowDropDown, null, Modifier.size(18.dp)) },
    )
}

@Composable
private fun <T> OptionList(
    title: String,
    options: List<T>,
    selected: T,
    label: (T) -> String,
    onSelect: (T) -> Unit,
) {
    Column(Modifier.navigationBarsPadding()) {
        Text(title, style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp))
        LazyColumn(Modifier.fillMaxWidth()) {
            items(options) { option ->
                ListItem(
                    headlineContent = { Text(label(option)) },
                    leadingContent = { RadioButton(selected = option == selected, onClick = null) },
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    modifier = Modifier.clickable { onSelect(option) }.padding(horizontal = 8.dp),
                )
            }
        }
    }
}

private val genreGradients = listOf(
    listOf(Color(0xFFE53935), Color(0xFF8E24AA)),
    listOf(Color(0xFF43A047), Color(0xFF00897B)),
    listOf(Color(0xFF1E88E5), Color(0xFF3949AB)),
    listOf(Color(0xFFFB8C00), Color(0xFFE53935)),
    listOf(Color(0xFF8E24AA), Color(0xFF3949AB)),
    listOf(Color(0xFF00ACC1), Color(0xFF43A047)),
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun IdleContent(
    recent: List<String>,
    onRecent: (String) -> Unit,
    onRemoveRecent: (String) -> Unit,
    onClearRecent: () -> Unit,
    onGenre: (String) -> Unit,
) {
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
    ) {
        if (recent.isNotEmpty()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Recent searches", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                TextButton(onClick = onClearRecent) { Text("Clear") }
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                recent.forEach { term ->
                    InputChip(
                        selected = false,
                        onClick = { onRecent(term) },
                        label = { Text(term) },
                        leadingIcon = { Icon(Icons.Rounded.History, null, Modifier.size(18.dp)) },
                        trailingIcon = {
                            Icon(
                                Icons.Rounded.Close,
                                "Remove",
                                Modifier.size(18.dp).clip(CircleShape).clickable { onRemoveRecent(term) },
                            )
                        },
                    )
                }
            }
            Box(Modifier.height(16.dp))
        }
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(bottom = 12.dp)) {
            Icon(Icons.AutoMirrored.Rounded.TrendingUp, null, tint = MaterialTheme.colorScheme.primary)
            Text("Browse by genre", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(start = 8.dp))
        }
        Catalog.genres.chunked(2).forEachIndexed { row, pair ->
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(bottom = 12.dp)) {
                pair.forEachIndexed { col, genre ->
                    val colors = genreGradients[(row * 2 + col) % genreGradients.size]
                    Box(
                        Modifier
                            .weight(1f)
                            .height(72.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(Brush.linearGradient(colors))
                            .clickable { onGenre(genre) }
                            .padding(16.dp),
                        contentAlignment = Alignment.BottomStart,
                    ) {
                        Text(genre, style = MaterialTheme.typography.titleMedium, color = Color.White)
                    }
                }
                if (pair.size == 1) Box(Modifier.weight(1f))
            }
        }
    }
}
