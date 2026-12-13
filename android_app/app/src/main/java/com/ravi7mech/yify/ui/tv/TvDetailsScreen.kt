package com.ravi7mech.yify.ui.tv

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SmartDisplay
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import kotlinx.coroutines.delay
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ravi7mech.yify.YifyApp
import com.ravi7mech.yify.data.remote.Movie
import com.ravi7mech.yify.data.remote.Torrent
import com.ravi7mech.yify.ui.appViewModel
import com.ravi7mech.yify.ui.components.PosterImage
import com.ravi7mech.yify.ui.details.DetailsViewModel
import com.ravi7mech.yify.ui.details.playerRoute
import com.ravi7mech.yify.ui.player.formatDuration
import com.ravi7mech.yify.util.Links
import com.ravi7mech.yify.util.openExternal
import com.ravi7mech.yify.util.openInBrowser

/**
 * Full-screen movie page from the design: the backdrop fills the screen with the title, facts and
 * Watch now / + buttons; scrolling down shows scenes, the trailer and "You might also like".
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun TvDetailsScreen(movieId: Int, navigator: TvNavigator) {
    val vm = appViewModel(key = "tv-details-$movieId") { DetailsViewModel(it.movieRepository, movieId) }
    val state by vm.state.collectAsStateWithLifecycle()
    val saved by vm.isSaved.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val library = remember { (context.applicationContext as YifyApp).container.streamLibrary }
    val streamed by library.byHash.collectAsStateWithLifecycle(initialValue = emptyMap())
    val movie = state.movie
    var picker by rememberSaveable { mutableStateOf(false) }
    val watchFocus = remember { FocusRequester() }
    var focusedOnce by rememberSaveable(movieId) { mutableStateOf(false) }
    val listState = rememberLazyListState()
    // Back on the hero's buttons (or Up on them): show the whole hero again, as when the page opened.
    // Runs just after Compose's own bring-into-view scroll, which would otherwise cancel it.
    var heroFocused by remember { mutableStateOf(false) }
    var scrollRequests by remember { mutableIntStateOf(0) }
    val scrollToTop = { scrollRequests++ }
    LaunchedEffect(scrollRequests) {
        if (scrollRequests == 0) return@LaunchedEffect
        delay(60)
        if (heroFocused && listState.canScrollBackward) listState.animateScrollToItem(0)
    }

    if (movie == null) {
        if (state.error != null) {
            TvEmpty(Icons.Rounded.CloudOff, "Couldn't load this movie", "Check the TV's internet connection.") {
                TvPillButton("Retry", onClick = vm::load)
            }
        }
        return
    }

    LaunchedEffect(movie.id) {
        if (!focusedOnce) {
            focusedOnce = watchFocus.requestFocusWhenReady()
        }
    }

    // A version that was already started: "Watch now" resumes it directly.
    val resumable = movie.torrents
        .mapNotNull { t -> streamed[t.hash.lowercase()]?.takeIf { it.positionMs > 10_000 }?.let { t to it.positionMs } }
        .maxByOrNull { it.second }
    val play: (Torrent) -> Unit = { navigator.play(movie.playerRoute(it)) }

    Box(Modifier.fillMaxSize().background(TvColors.Background)) {
        TvBackdrop(movie.backdrop, movie.sharpBackdrop, Modifier.fillMaxSize())
        Box(Modifier.fillMaxSize().tvScrim())

        // Compose on TV centres the focused item ("pivot" scrolling), which would push the hero up;
        // here we only scroll as far as needed to show it.
        CompositionLocalProvider(LocalBringIntoViewSpec provides MinimalScroll) {
        LazyColumn(state = listState, modifier = Modifier.fillMaxSize()) {
            item(key = "hero") {
                // Slightly shorter than the screen so the next section peeks in, hinting there's more below.
                Box(Modifier.fillMaxWidth().fillParentMaxHeight(0.9f)) {
                    Column(
                        Modifier
                            .align(Alignment.BottomStart)
                            .padding(start = 64.dp, bottom = 40.dp)
                            .width(560.dp),
                    ) {
                        TvMovieTitle(movie)
                        Text(movie.tvMetaLine(), style = TvType.Label.copy(fontSize = 17.sp), color = Color.White, modifier = Modifier.padding(top = 16.dp))
                        if (movie.description.isNotBlank()) {
                            Text(
                                movie.description,
                                style = TvType.Body,
                                color = TvColors.TextDim,
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(top = 8.dp),
                            )
                        }
                        // The buttons may be wider than the text column (Resume + Other versions + Trailer).
                        Row(
                            Modifier
                                .padding(top = 24.dp)
                                .wrapContentWidth(Alignment.Start, unbounded = true)
                                .onFocusChanged {
                                    heroFocused = it.hasFocus
                                    if (it.hasFocus) scrollToTop()
                                }
                                .onPreviewKeyEvent {
                                    if (it.key == Key.DirectionUp && it.type == KeyEventType.KeyDown) scrollToTop()
                                    false
                                },
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            TvPillButton(
                                text = when {
                                    movie.torrents.isEmpty() -> if (state.loadingDetails) "Loading…" else "Not available"
                                    resumable != null -> "Resume ${formatDuration(resumable.second)}"
                                    else -> "Watch now"
                                },
                                icon = Icons.Rounded.PlayArrow,
                                enabled = movie.torrents.isNotEmpty(),
                                onClick = {
                                    when {
                                        resumable != null -> play(resumable.first)
                                        movie.torrents.size == 1 -> play(movie.torrents.first())
                                        else -> picker = true
                                    }
                                },
                                modifier = Modifier.focusRequester(watchFocus).tvFocusKey("details-watch-$movieId"),
                            )
                            if (resumable != null && movie.torrents.size > 1) {
                                TvPillButton("Other versions", onClick = { picker = true })
                            }
                            TvPillButton(
                                text = null,
                                icon = if (saved) Icons.Rounded.Check else Icons.Rounded.Add,
                                contentDescription = if (saved) "Remove from Yours" else "Add to Yours",
                                onClick = vm::toggleSaved,
                            )
                            if (movie.ytTrailerCode.isNotBlank()) {
                                TvPillButton(
                                    "Trailer",
                                    icon = Icons.Rounded.SmartDisplay,
                                    onClick = {
                                        val url = Links.youtube(movie.ytTrailerCode)
                                        if (!context.openExternal(url)) context.openInBrowser(url)
                                    },
                                )
                            }
                        }
                        if (movie.torrents.isNotEmpty()) {
                            Text(
                                "Available in " + movie.torrents.map { it.quality }.distinct().joinToString(" · "),
                                style = TvType.Small,
                                color = TvColors.TextFaint,
                                modifier = Modifier.padding(top = 14.dp),
                            )
                        }
                    }
                    if (movie.cast.isNotEmpty()) {
                        Text(
                            "Cast: " + movie.cast.take(4).joinToString(", ") { it.name },
                            style = TvType.Label,
                            color = TvColors.TextDim,
                            modifier = Modifier.align(Alignment.BottomEnd).padding(end = 64.dp, bottom = 48.dp).width(280.dp),
                        )
                    }
                }
            }
            item(key = "below") {
                // Everything below the hero sits on a solid background, like the design's scrolled view.
                Column(
                    Modifier
                        .fillMaxWidth()
                        .background(Brush.verticalGradient(listOf(Color.Transparent, TvColors.Background), endY = 160f))
                        .background(TvColors.Background.copy(alpha = 0.92f))
                        .padding(top = 32.dp, bottom = 48.dp),
                    verticalArrangement = Arrangement.spacedBy(28.dp),
                ) {
                    if (state.suggestions.isNotEmpty()) {
                        TvRow("You might also like") {
                            items(state.suggestions, key = { it.id }) { s ->
                                TvPosterCard(s, onClick = { navigator.openMovie(s.id) }, focusKey = "details-similar-$movieId-${s.id}")
                            }
                        }
                    }
                }
            }
        }
    }

    }

    if (picker) VersionPicker(movie, onPick = { picker = false; play(it) }, onDismiss = { picker = false })
}

/** Choose a quality; each version shows size and how healthy the swarm is. */
@Composable
private fun VersionPicker(movie: Movie, onPick: (Torrent) -> Unit, onDismiss: () -> Unit) {
    val first = remember { FocusRequester() }
    Dialog(onDismissRequest = onDismiss) {
        Column(
            Modifier
                .width(560.dp)
                .background(TvColors.Surface, RoundedCornerShape(28.dp))
                .padding(28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text("Choose a version", style = TvType.Title.copy(fontSize = 26.sp), color = Color.White)
            Text(
                "Plays while it streams; only a few minutes ahead are kept on the TV.",
                style = TvType.Small,
                color = TvColors.TextDim,
            )
            val sorted = movie.torrents.sortedWith(
                // Versions nobody is seeding can't play, so they go last.
                compareByDescending<Torrent> { it.seeds > 0 }.thenByDescending { qualityRank(it.quality) }.thenByDescending { it.seeds },
            )
            sorted.forEachIndexed { i, t ->
                TvFocusCard(
                    onClick = { onPick(t) },
                    focusedScale = 1.03f,
                    modifier = Modifier.fillMaxWidth().then(if (i == 0) Modifier.focusRequester(first) else Modifier),
                ) { focused ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .background(if (focused) Color.White else TvColors.Glass)
                            .padding(horizontal = 20.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        val fg = if (focused) TvColors.OnFocus else Color.White
                        Text(t.quality, color = fg, fontSize = 22.sp, fontWeight = FontWeight.Black, modifier = Modifier.width(110.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                listOf(t.type.uppercase(), t.videoCodec, t.size).filter { it.isNotBlank() }.joinToString("  ·  "),
                                color = fg,
                                style = TvType.Label,
                            )
                        }
                        val health = when {
                            t.seeds >= 50 -> Color(0xFF4CAF50)
                            t.seeds >= 10 -> Color(0xFFFFC107)
                            else -> Color(0xFFF44336)
                        }
                        Text("●", color = health, fontSize = 14.sp)
                        Text(" ${t.seeds} seeds", color = fg, style = TvType.Small)
                    }
                }
            }
        }
    }
    LaunchedEffect(Unit) {
        first.requestFocusWhenReady()
    }
}

private fun qualityRank(q: String) = when (q) {
    "2160p" -> 4; "1080p" -> 3; "3D" -> 2; "720p" -> 1; else -> 0
}

@OptIn(ExperimentalFoundationApi::class)
private val MinimalScroll = object : BringIntoViewSpec {
    override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float): Float = when {
        offset >= 0 && offset + size <= containerSize -> 0f
        offset < 0 || size > containerSize -> offset
        else -> offset + size - containerSize
    }
}
