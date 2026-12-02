package com.ravi7mech.yify.ui.home

import com.ravi7mech.yify.ui.components.headerGradient
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ravi7mech.yify.data.Catalog
import com.ravi7mech.yify.data.remote.Movie
import com.ravi7mech.yify.ui.appViewModel
import com.ravi7mech.yify.ui.components.ErrorState
import com.ravi7mech.yify.ui.components.MoviePosterCard
import com.ravi7mech.yify.ui.components.PosterImage
import com.ravi7mech.yify.ui.components.PosterPlaceholder
import com.ravi7mech.yify.ui.components.RatingPill
import com.ravi7mech.yify.ui.components.ShimmerBox
import com.ravi7mech.yify.ui.components.StatusBarIcons
import com.ravi7mech.yify.ui.components.posterKey
import com.ravi7mech.yify.ui.components.sharedPoster
import com.ravi7mech.yify.ui.navigation.BrowseRoute
import com.ravi7mech.yify.ui.theme.YtsGreen
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DiscoverScreen(
    onMovieClick: (Movie, String) -> Unit,
    onBrowse: (BrowseRoute) -> Unit,
    onSearch: () -> Unit,
) {
    val vm = appViewModel { DiscoverViewModel(it.movieRepository) }
    val state by vm.state.collectAsStateWithLifecycle()
    val listState = rememberLazyListState()

    val topBarAlpha by animateFloatAsState(
        targetValue = if (listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 600) 1f else 0f,
        label = "topbar",
    )
    StatusBarIcons(overImage = topBarAlpha < 0.5f && !state.allFailed)

    PullToRefreshBox(
        isRefreshing = state.refreshing,
        onRefresh = vm::refresh,
        modifier = Modifier.fillMaxSize(),
    ) {
        if (state.allFailed) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                ErrorState(state.hero.error!!, onRetry = vm::refresh)
            }
        } else {
            LazyColumn(state = listState, contentPadding = PaddingValues(bottom = 24.dp)) {
                item(key = "hero") {
                    HeroCarousel(state.hero.movies, state.hero.loading, onMovieClick)
                }
                item(key = "genres") {
                    GenreChips(onGenre = { onBrowse(BrowseRoute(title = it, genre = it)) })
                }
                items(state.shelves, key = { it.id }) { shelf ->
                    ShelfRow(
                        shelf = shelf,
                        onMovieClick = onMovieClick,
                        onSeeAll = { onBrowse(BrowseRoute.from(shelf.title, shelf.query)) },
                        onRetry = vm::refresh,
                    )
                }
            }
        }

        DiscoverTopBar(alpha = topBarAlpha, onSearch = onSearch)
    }
}

@Composable
private fun DiscoverTopBar(alpha: Float, onSearch: () -> Unit) {
    Box(
        Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface.copy(alpha = alpha))
            .windowInsetsPadding(WindowInsets.statusBars)
            .height(56.dp)
            .padding(horizontal = 16.dp),
    ) {
        val onBar = if (alpha > 0.5f) MaterialTheme.colorScheme.onSurface else Color.White
        Text(
            text = buildAnnotatedString {
                withStyle(SpanStyle(color = YtsGreen, fontWeight = FontWeight.Black)) { append("YIFY") }
                withStyle(SpanStyle(color = onBar, fontWeight = FontWeight.Light)) { append(" Browser") }
            },
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.align(Alignment.CenterStart),
        )
        IconButton(onClick = onSearch, modifier = Modifier.align(Alignment.CenterEnd)) {
            Icon(Icons.Rounded.Search, contentDescription = "Search", tint = onBar)
        }
    }
}

@Composable
private fun HeroCarousel(movies: List<Movie>, loading: Boolean, onMovieClick: (Movie, String) -> Unit) {
    val heroHeight = 520.dp
    if (movies.isEmpty()) {
        if (loading) ShimmerBox(Modifier.fillMaxWidth().height(heroHeight), RoundedCornerShape(0.dp))
        else Spacer(Modifier.windowInsetsPadding(WindowInsets.statusBars).height(64.dp))
        return
    }
    val pager = rememberPagerState { movies.size }
    LaunchedEffect(pager, movies.size) {
        while (true) {
            delay(6000)
            if (!pager.isScrollInProgress) {
                pager.animateScrollToPage((pager.currentPage + 1) % movies.size)
            }
        }
    }
    Box {
        HorizontalPager(state = pager, modifier = Modifier.fillMaxWidth().height(heroHeight)) { page ->
            val movie = movies[page]
            val key = posterKey("hero", movie.id)
            HeroPage(movie, key, onClick = { onMovieClick(movie, key) })
        }
        Row(
            Modifier.align(Alignment.BottomCenter).padding(bottom = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            repeat(movies.size) { i ->
                val selected = pager.currentPage == i
                val width by animateFloatAsState(if (selected) 20f else 6f, label = "dot")
                Box(
                    Modifier
                        .height(6.dp)
                        .width(width.dp)
                        .clip(CircleShape)
                        .background(
                            if (selected) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.3f)
                        )
                )
            }
        }
    }
}

@Composable
private fun HeroPage(movie: Movie, sharedKey: String, onClick: () -> Unit) {
    Box(Modifier.fillMaxSize().clickable(onClick = onClick)) {
        PosterImage(url = movie.backdrop, contentDescription = null, modifier = Modifier.fillMaxSize())
        Box(Modifier.fillMaxSize().headerGradient(fadeStart = 0.55f))
        Row(
            Modifier.align(Alignment.BottomStart).padding(start = 20.dp, end = 20.dp, bottom = 28.dp),
            verticalAlignment = Alignment.Bottom,
        ) {
            PosterImage(
                url = movie.poster,
                contentDescription = movie.title,
                modifier = Modifier
                    .width(110.dp)
                    .aspectRatio(2f / 3f)
                    .sharedPoster(sharedKey)
                    .clip(RoundedCornerShape(12.dp)),
            )
            Column(Modifier.padding(start = 16.dp).weight(1f)) {
                RatingPill(movie.rating)
                Text(
                    movie.title,
                    style = MaterialTheme.typography.headlineSmall,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 8.dp),
                )
                Text(
                    listOfNotNull(movie.year.takeIf { it > 0 }?.toString(), movie.runtimeText)
                        .plus(movie.genres.take(2)).joinToString(" • "),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Button(
                    onClick = onClick,
                    modifier = Modifier.padding(top = 12.dp),
                    contentPadding = ButtonDefaults.ButtonWithIconContentPadding,
                ) {
                    Icon(Icons.Rounded.Info, null, Modifier.size(ButtonDefaults.IconSize))
                    Text("Details", Modifier.padding(start = 8.dp))
                }
            }
        }
    }
}

@Composable
private fun GenreChips(onGenre: (String) -> Unit) {
    LazyRow(
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.padding(top = 4.dp, bottom = 4.dp),
    ) {
        items(Catalog.genres) { genre ->
            SuggestionChip(onClick = { onGenre(genre) }, label = { Text(genre) }, shape = CircleShape)
        }
    }
}

@Composable
private fun ShelfRow(
    shelf: Shelf,
    onMovieClick: (Movie, String) -> Unit,
    onSeeAll: () -> Unit,
    onRetry: () -> Unit,
) {
    if (!shelf.loading && shelf.error == null && shelf.movies.isEmpty()) return
    Column(Modifier.padding(top = 16.dp)) {
        Row(
            Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(shelf.title, style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
            TextButton(onClick = onSeeAll) {
                Text("See all")
                Icon(Icons.AutoMirrored.Rounded.ArrowForward, null, Modifier.padding(start = 4.dp).size(18.dp))
            }
        }
        when {
            shelf.loading && shelf.movies.isEmpty() -> LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                userScrollEnabled = false,
            ) {
                items(5) { PosterPlaceholder(width = 128.dp) }
            }
            shelf.error != null -> TextButton(onClick = onRetry, modifier = Modifier.padding(horizontal = 8.dp)) {
                Text("Couldn't load this row • Retry")
            }
            else -> LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                items(shelf.movies, key = { it.id }) { movie ->
                    val key = posterKey(shelf.id, movie.id)
                    MoviePosterCard(movie, key, onClick = { onMovieClick(movie, key) }, width = 128.dp)
                }
            }
        }
    }
}
