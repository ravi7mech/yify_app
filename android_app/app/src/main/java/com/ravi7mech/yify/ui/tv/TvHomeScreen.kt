package com.ravi7mech.yify.ui.tv

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ravi7mech.yify.YifyApp
import com.ravi7mech.yify.data.remote.Movie
import com.ravi7mech.yify.ui.appViewModel
import com.ravi7mech.yify.ui.components.ShimmerBox
import com.ravi7mech.yify.ui.home.DiscoverViewModel
import com.ravi7mech.yify.ui.navigation.BrowseRoute
import kotlinx.coroutines.delay

/** What the home screen shows full-screen behind everything: the featured movie and how far you've scrolled. */
data class HomeBackdrop(val blurred: String, val sharp: String?, val dim: Float)

/** Full-screen background for "For you": the featured movie, crossfading as the hero changes. */
@Composable
fun TvHomeBackground(backdrop: HomeBackdrop) {
    val dim by animateFloatAsState(backdrop.dim, tween(350), label = "homeDim")
    Box(Modifier.fillMaxSize()) {
        Crossfade(backdrop.blurred to backdrop.sharp, animationSpec = tween(600), label = "homeBackdrop") { (blurred, sharp) ->
            TvBackdrop(blurred, sharp, Modifier.fillMaxSize())
        }
        Box(Modifier.fillMaxSize().tvScrim())
        // Darkens as the shelves scroll up over the picture, so posters stay the focus.
        Box(Modifier.fillMaxSize().background(TvColors.Background.copy(alpha = dim)))
    }
}

/** "For you": a full-screen featured movie, then the same shelves as the phone's Discover. */
@Composable
fun TvHomeScreen(navigator: TvNavigator, onBackdrop: (HomeBackdrop?) -> Unit) {
    val vm = appViewModel { DiscoverViewModel(it.movieRepository) }
    val state by vm.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val repo = remember { (context.applicationContext as YifyApp).container.movieRepository }
    // List results only carry YTS's blurred backdrop; the details call has sharp stills (and warms the cache).
    val sharpImage: suspend (Int) -> String? = { id -> runCatching { repo.details(id).largeScreenshot1 }.getOrNull() }
    val listState = rememberLazyListState()
    val scrolled by remember { derivedStateOf { listState.canScrollBackward } }
    val movies = state.hero.movies
    var page by rememberSaveable { mutableIntStateOf(0) }
    val current = movies.getOrNull(page.coerceIn(0, (movies.size - 1).coerceAtLeast(0)))
    val sharp by produceState<String?>(null, current?.id) {
        value = current?.largeScreenshot1?.ifBlank { null } ?: current?.let { sharpImage(it.id) }
    }

    LaunchedEffect(current?.id, sharp, scrolled) {
        onBackdrop(current?.let { HomeBackdrop(it.backdrop, sharp, if (scrolled) 0.78f else 0f) })
    }
    DisposableEffect(Unit) { onDispose { onBackdrop(null) } }

    if (state.allFailed) {
        TvEmpty(Icons.Rounded.CloudOff, "Can't load movies", "Check the TV's internet connection.") {
            TvPillButton("Retry", onClick = vm::refresh)
        }
        return
    }

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize().then(if (scrolled) Modifier.tvFadeTop() else Modifier),
        contentPadding = PaddingValues(bottom = 48.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        item(key = "hero") {
            HomeHero(
                movies = movies,
                page = page,
                loading = state.hero.loading,
                onPage = { page = it },
                onOpen = { navigator.openMovie(it.id) },
                modifier = Modifier.fillParentMaxHeight(0.74f),
            )
        }
        items(state.shelves, key = { it.id }) { shelf ->
            when {
                shelf.loading -> TvRow(shelf.title) {
                    items(6) { ShimmerBox(Modifier.width(150.dp).height(225.dp), RoundedCornerShape(16.dp)) }
                }
                shelf.movies.isNotEmpty() -> TvRow(shelf.title) {
                    items(shelf.movies, key = { it.id }) { movie ->
                        TvPosterCard(movie, onClick = { navigator.openMovie(movie.id) }, focusKey = "home-${shelf.id}-${movie.id}")
                    }
                    item(key = "more") {
                        SeeAllCard { navigator.browse(BrowseRoute.from(shelf.title, shelf.query)) }
                    }
                }
            }
        }
    }
}

/**
 * The featured movie's title, facts and buttons over the full-screen picture. It's one focus stop:
 * left/right switch movies (with arrows as a hint while focused), OK opens the movie page.
 */
@Composable
private fun HomeHero(
    movies: List<Movie>,
    page: Int,
    loading: Boolean,
    onPage: (Int) -> Unit,
    onOpen: (Movie) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (movies.isEmpty()) {
        Box(modifier.fillMaxWidth()) {
            if (loading) {
                ShimmerBox(
                    Modifier.align(Alignment.BottomStart).padding(start = TvGutter, bottom = 40.dp).width(480.dp).height(200.dp),
                    RoundedCornerShape(20.dp),
                )
            }
        }
        return
    }
    val index = page.coerceIn(0, movies.size - 1)
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()

    // Moves on by itself every few seconds, except while focused (you're reading it or choosing).
    LaunchedEffect(index, movies.size, focused) {
        if (focused) return@LaunchedEffect
        delay(AUTO_ADVANCE_MS)
        onPage((index + 1) % movies.size)
    }

    Box(
        modifier
            .fillMaxWidth()
            .tvFocusKey("home-banner")
            .onPreviewKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                val target = when (event.key) {
                    Key.DirectionLeft -> index - 1
                    Key.DirectionRight -> index + 1
                    else -> return@onPreviewKeyEvent false
                }
                if (target in movies.indices) onPage(target)
                true
            }
            .clickable(interactionSource = interaction, indication = null) { onOpen(movies[index]) },
    ) {
        AnimatedContent(
            targetState = movies[index],
            transitionSpec = { fadeIn(tween(450)) togetherWith fadeOut(tween(250)) },
            contentKey = { it.id },
            label = "heroText",
            modifier = Modifier.align(Alignment.BottomStart).padding(start = TvGutter, bottom = 28.dp),
        ) { movie ->
            Column(Modifier.width(560.dp)) {
                TvMovieTitle(movie)
                Text(movie.tvMetaLine(), style = TvType.Label.copy(fontSize = 17.sp), color = Color.White, modifier = Modifier.padding(top = 14.dp))
                if (movie.description.isNotBlank()) {
                    Text(
                        movie.description,
                        style = TvType.Body,
                        color = TvColors.TextDim,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }
                Row(Modifier.padding(top = 22.dp), verticalAlignment = Alignment.CenterVertically) {
                    // Visual only: the hero is a single focus stop; OK opens the movie page.
                    Row(
                        Modifier
                            .clip(RoundedCornerShape(16.dp))
                            .background(if (focused) Color.White else TvColors.Glass)
                            .padding(horizontal = 24.dp, vertical = 13.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        val fg = if (focused) TvColors.OnFocus else Color.White
                        Icon(Icons.Rounded.PlayArrow, null, tint = fg)
                        Text("Watch now", color = fg, style = TvType.Label.copy(fontSize = 18.sp), modifier = Modifier.padding(start = 8.dp))
                    }
                    if (movie.cast.isNotEmpty()) {
                        Text(
                            movie.cast.take(3).joinToString(", ") { it.name },
                            style = TvType.Small,
                            color = TvColors.TextFaint,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(start = 18.dp),
                        )
                    }
                }
            }
        }
        // Position in the featured list, bottom right; arrows hint at left/right while focused.
        Row(
            Modifier.align(Alignment.BottomEnd).padding(end = TvGutter, bottom = 40.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (focused) Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, null, tint = Color.White.copy(alpha = if (index > 0) 0.9f else 0.25f))
            movies.indices.forEach { i ->
                Box(
                    Modifier
                        .padding(horizontal = 3.dp)
                        .size(width = if (i == index) 20.dp else 6.dp, height = 6.dp)
                        .clip(CircleShape)
                        .background(if (i == index) Color.White else Color.White.copy(alpha = 0.35f)),
                )
            }
            if (focused) Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = Color.White.copy(alpha = if (index < movies.size - 1) 0.9f else 0.25f))
        }
    }
}

@Composable
private fun SeeAllCard(onClick: () -> Unit) {
    Column(Modifier.width(150.dp)) {
        TvFocusCard(onClick = onClick, modifier = Modifier.fillMaxWidth().height(225.dp)) { focused ->
            Box(
                Modifier.fillMaxSize().background(if (focused) Color.White else TvColors.Surface),
                contentAlignment = Alignment.Center,
            ) {
                Text("See all", style = TvType.Title, color = if (focused) TvColors.OnFocus else TvColors.Text)
            }
        }
    }
}

private const val AUTO_ADVANCE_MS = 8_000L
