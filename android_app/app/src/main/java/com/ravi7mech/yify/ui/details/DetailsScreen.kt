package com.ravi7mech.yify.ui.details

import com.ravi7mech.yify.ui.components.focusGlow
import com.ravi7mech.yify.ui.components.TvInitialFocus
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.FocusRequester
import com.ravi7mech.yify.YifyApp
import com.ravi7mech.yify.ui.components.headerGradient
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsBottomHeight
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RateReview
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material.icons.rounded.Theaters
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconToggleButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.ravi7mech.yify.data.remote.Cast
import com.ravi7mech.yify.data.remote.Movie
import com.ravi7mech.yify.ui.appViewModel
import com.ravi7mech.yify.ui.components.ErrorState
import com.ravi7mech.yify.ui.components.MoviePosterCard
import com.ravi7mech.yify.ui.components.PosterImage
import com.ravi7mech.yify.ui.components.ShimmerBox
import com.ravi7mech.yify.ui.components.StatusBarIcons
import com.ravi7mech.yify.ui.components.posterKey
import com.ravi7mech.yify.ui.components.sharedPoster
import com.ravi7mech.yify.ui.navigation.PlayerRoute
import com.ravi7mech.yify.ui.theme.ImdbYellow
import com.ravi7mech.yify.ui.theme.StarYellow
import com.ravi7mech.yify.util.Links
import com.ravi7mech.yify.util.openExternal
import com.ravi7mech.yify.util.openInBrowser
import com.ravi7mech.yify.util.shareText
import kotlinx.coroutines.launch
import java.text.NumberFormat
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DetailsScreen(
    movieId: Int,
    sharedKey: String?,
    onBack: () -> Unit,
    onMovieClick: (Movie, String) -> Unit,
    onPlay: (PlayerRoute) -> Unit,
) {
    val vm = appViewModel(key = "details-$movieId") { DetailsViewModel(it.movieRepository, movieId) }
    val state by vm.state.collectAsStateWithLifecycle()
    val saved by vm.isSaved.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    var showTorrents by rememberSaveable { mutableStateOf(false) }
    var showSubtitles by rememberSaveable { mutableStateOf(false) }
    var viewerIndex by rememberSaveable { mutableIntStateOf(-1) }
    val showMessage: (String) -> Unit = { msg -> scope.launch { snackbar.showSnackbar(msg) } }

    val collapsed by remember { derivedStateOf { listState.firstVisibleItemIndex > 0 } }
    val movie = state.movie
    val watchFocus = remember { FocusRequester() }
    TvInitialFocus(watchFocus, ready = movie != null)
    StatusBarIcons(overImage = !collapsed && movie != null)

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        contentWindowInsets = WindowInsets(0),
    ) { _ ->
        Box(Modifier.fillMaxSize()) {
            when {
                movie == null && state.error != null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    ErrorState(state.error!!, onRetry = vm::load)
                }
                movie == null -> Box(Modifier.fillMaxSize()) {
                    ShimmerBox(Modifier.fillMaxWidth().height(320.dp), RoundedCornerShape(0.dp))
                }
                else -> LazyColumn(state = listState, modifier = Modifier.fillMaxSize()) {
                    item(key = "header") { Header(movie, sharedKey) }
                    if (state.loadingDetails) {
                        item { LinearProgressIndicator(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 4.dp)) }
                    }
                    item(key = "actions") {
                        Actions(
                            movie = movie,
                            watchFocus = watchFocus,
                            saved = saved,
                            onDownload = {
                                if (movie.torrents.isEmpty()) showMessage("No downloads available yet")
                                else showTorrents = true
                            },
                            onTrailer = {
                                if (movie.ytTrailerCode.isBlank()) showMessage("No trailer available")
                                else if (!context.openExternal(Links.youtube(movie.ytTrailerCode))) {
                                    context.openInBrowser(Links.youtube(movie.ytTrailerCode))
                                }
                            },
                            onToggleSave = {
                                vm.toggleSaved()
                                showMessage(if (saved) "Removed from Saved" else "Added to Saved")
                            },
                        )
                    }
                    item(key = "stats") { Stats(movie) }
                    if (movie.description.isNotBlank()) {
                        item(key = "story") { Storyline(movie.description) }
                    }
                    if (movie.screenshots.isNotEmpty()) {
                        item(key = "shots") { Screenshots(movie, onOpen = { viewerIndex = it }) }
                    }
                    if (movie.cast.isNotEmpty()) {
                        item(key = "cast") { CastRow(movie.cast, onClick = { context.openInBrowser(Links.imdbPerson(it.imdbCode)) }) }
                    }
                    item(key = "links") {
                        LinksCard(
                            onImdb = { context.openInBrowser(Links.imdbTitle(movie.imdbCode)) },
                            onReviews = { context.openInBrowser(Links.imdbReviews(movie.imdbCode)) },
                            onYts = { context.openInBrowser(movie.url) },
                            onSubtitles = { showSubtitles = true },
                        )
                    }
                    if (state.suggestions.isNotEmpty()) {
                        item(key = "similar") { Similar(state.suggestions, onMovieClick) }
                    }
                    item { Spacer(Modifier.windowInsetsBottomHeight(WindowInsets.navigationBars).height(24.dp)) }
                }
            }

            TopOverlay(
                // The list scrolls under this bar, so D-pad "down" wouldn't find it on its own.
                modifier = Modifier.focusProperties { down = watchFocus },
                title = movie?.title.orEmpty(),
                collapsed = collapsed,
                onBack = onBack,
                onShare = movie?.let {
                    { context.shareText(it.displayTitle, "${it.displayTitle} — ★ ${it.rating}\n${it.url}") }
                },
            )
        }
    }

    if (showTorrents && movie != null) {
        TorrentSheet(
            movie,
            onDismiss = { showTorrents = false },
            onMessage = showMessage,
            onStream = { torrent ->
                showTorrents = false
                onPlay(movie.playerRoute(torrent))
            },
        )
    }
    if (showSubtitles && movie != null) {
        SubtitleSheet(movie, onDismiss = { showSubtitles = false })
    }
    if (viewerIndex >= 0 && movie != null) {
        ScreenshotViewer(movie.screenshots.map { it.second }, viewerIndex, onDismiss = { viewerIndex = -1 })
    }
}

@Composable
private fun TopOverlay(modifier: Modifier, title: String, collapsed: Boolean, onBack: () -> Unit, onShare: (() -> Unit)?) {
    val barColor = MaterialTheme.colorScheme.surfaceContainer
    Row(
        modifier
            .fillMaxWidth()
            .background(if (collapsed) barColor else Color.Transparent)
            .windowInsetsPadding(WindowInsets.statusBars)
            .height(64.dp)
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val buttonColors = IconButtonDefaults.filledIconButtonColors(
            containerColor = if (collapsed) Color.Transparent else Color.Black.copy(alpha = 0.4f),
            contentColor = if (collapsed) MaterialTheme.colorScheme.onSurface else Color.White,
        )
        androidx.compose.material3.FilledIconButton(onClick = onBack, colors = buttonColors) {
            Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back")
        }
        AnimatedVisibility(collapsed, enter = fadeIn(), exit = fadeOut(), modifier = Modifier.weight(1f)) {
            Text(
                title,
                style = MaterialTheme.typography.titleLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 8.dp),
            )
        }
        if (!collapsed) Spacer(Modifier.weight(1f))
        if (onShare != null) {
            androidx.compose.material3.FilledIconButton(onClick = onShare, colors = buttonColors) {
                Icon(Icons.Rounded.Share, "Share")
            }
        }
    }
}

@Composable
private fun Header(movie: Movie, sharedKey: String?) {
    Box(Modifier.fillMaxWidth()) {
        PosterImage(
            url = movie.backdrop,
            contentDescription = null,
            modifier = Modifier.fillMaxWidth().height(320.dp),
        )
        Box(Modifier.fillMaxWidth().height(320.dp).headerGradient(fadeStart = 0.7f))
        Row(
            Modifier.padding(start = 20.dp, end = 20.dp, top = 200.dp),
            verticalAlignment = Alignment.Bottom,
        ) {
            Surface(shape = RoundedCornerShape(14.dp), shadowElevation = 12.dp) {
                PosterImage(
                    url = movie.poster,
                    contentDescription = movie.title,
                    modifier = Modifier
                        .width(124.dp)
                        .aspectRatio(2f / 3f)
                        .sharedPoster(sharedKey)
                        .clip(RoundedCornerShape(14.dp)),
                )
            }
            Column(Modifier.padding(start = 16.dp).weight(1f)) {
                Text(movie.title, style = MaterialTheme.typography.headlineSmall, maxLines = 3, overflow = TextOverflow.Ellipsis)
                Text(
                    listOfNotNull(
                        movie.year.takeIf { it > 0 }?.toString(),
                        movie.runtimeText,
                        movie.mpaRating.takeIf { it.isNotBlank() },
                    ).joinToString(" • "),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp),
                )
                if (movie.rating > 0) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 8.dp)) {
                        Icon(Icons.Rounded.Star, null, tint = StarYellow, modifier = Modifier.size(22.dp))
                        Text(
                            String.format(Locale.US, "%.1f", movie.rating),
                            style = MaterialTheme.typography.titleLarge,
                            modifier = Modifier.padding(start = 4.dp),
                        )
                        Text("/10", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Surface(
                            color = ImdbYellow,
                            contentColor = Color.Black,
                            shape = RoundedCornerShape(4.dp),
                            modifier = Modifier.padding(start = 8.dp),
                        ) {
                            Text("IMDb", fontWeight = FontWeight.Black, style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp))
                        }
                    }
                }
                if (movie.rtRating != null && movie.rtRating > 0) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 8.dp)) {
                        Icon(Icons.Rounded.RateReview, null, tint = Color(0xFFF73815), modifier = Modifier.size(22.dp))
                        Text(
                            String.format(Locale.US, "%.0f", (movie.rtRating * 10)),
                            style = MaterialTheme.typography.titleLarge,
                            modifier = Modifier.padding(start = 4.dp),
                        )
                        Text("%", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Surface(
                            color = Color(0xFFF73815),
                            contentColor = Color.White,
                            shape = RoundedCornerShape(4.dp),
                            modifier = Modifier.padding(start = 8.dp),
                        ) {
                            Text("RT", fontWeight = FontWeight.Black, style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp))
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Actions(movie: Movie, watchFocus: FocusRequester, saved: Boolean, onDownload: () -> Unit, onTrailer: () -> Unit, onToggleSave: () -> Unit) {
    Column(Modifier.padding(horizontal = 20.dp, vertical = 16.dp)) {
        if (movie.genres.isNotEmpty()) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(bottom = 12.dp)) {
                movie.genres.forEach { AssistChip(onClick = {}, label = { Text(it) }, shape = CircleShape) }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Button(
                onClick = onDownload,
                modifier = Modifier.weight(1f).height(52.dp).focusRequester(watchFocus).focusGlow(CircleShape),
                contentPadding = ButtonDefaults.ButtonWithIconContentPadding,
            ) {
                val tv = LocalContext.current.let { remember { (it.applicationContext as YifyApp).container.isTv } }
                Icon(if (tv) Icons.Rounded.PlayArrow else Icons.Rounded.Download, null)
                Text(if (tv) "Watch" else "Download", Modifier.padding(start = 8.dp))
            }
            FilledTonalButton(
                onClick = onTrailer,
                modifier = Modifier.weight(1f).height(52.dp).focusGlow(CircleShape),
                enabled = movie.ytTrailerCode.isNotBlank(),
                contentPadding = ButtonDefaults.ButtonWithIconContentPadding,
            ) {
                Icon(Icons.Rounded.PlayArrow, null)
                Text("Trailer", Modifier.padding(start = 8.dp))
            }
            FilledIconToggleButton(
                checked = saved,
                onCheckedChange = { onToggleSave() },
                modifier = Modifier.size(52.dp).focusGlow(CircleShape),
            ) {
                Icon(if (saved) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder, if (saved) "Remove from saved" else "Save")
            }
        }
        if (movie.torrents.isNotEmpty()) {
            Text(
                "Available in " + movie.torrents.map { it.quality }.distinct().joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 8.dp),
            )
        }
    }
}

@Composable
private fun Stats(movie: Movie) {
    val nf = remember { NumberFormat.getIntegerInstance() }
    val items = listOfNotNull(
        movie.likeCount.takeIf { it > 0 }?.let { Triple(Icons.Rounded.Favorite, nf.format(it), "Likes") },
        movie.downloadCount.takeIf { it > 0 }?.let { Triple(Icons.Rounded.Download, nf.format(it), "Downloads") },
        movie.language.takeIf { it.isNotBlank() }?.let { Triple(Icons.Rounded.Language, languageName(it), "Language") },
    )
    if (items.isEmpty()) return
    Card(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        shape = RoundedCornerShape(20.dp),
    ) {
        Row(Modifier.fillMaxWidth().padding(vertical = 14.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
            items.forEach { (icon, value, label) ->
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(icon, null, tint = MaterialTheme.colorScheme.primary)
                    Text(value, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 4.dp))
                    Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

private fun languageName(code: String): String =
    Locale.forLanguageTag(code).getDisplayLanguage(Locale.getDefault()).ifBlank { code.uppercase() }

@Composable
private fun SectionTitle(text: String) {
    Text(text, style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 24.dp, bottom = 12.dp))
}

@Composable
private fun Storyline(text: String) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    SectionTitle("Storyline")
    Column(
        Modifier
            .padding(horizontal = 20.dp)
            .animateContentSize()
            .clickable { expanded = !expanded },
    ) {
        Text(
            text,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = if (expanded) Int.MAX_VALUE else 4,
            overflow = TextOverflow.Ellipsis,
        )
        if (text.length > 220) {
            Text(
                if (expanded) "Show less" else "Read more",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(top = 6.dp),
            )
        }
    }
}

@Composable
private fun Screenshots(movie: Movie, onOpen: (Int) -> Unit) {
    SectionTitle("Screenshots")
    LazyRow(contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        itemsIndexed(movie.screenshots) { index, (medium, _) ->
            PosterImage(
                url = medium,
                contentDescription = "Screenshot ${index + 1}",
                modifier = Modifier
                    .width(260.dp)
                    .aspectRatio(16f / 9f)
                    .clip(RoundedCornerShape(16.dp))
                    .clickable { onOpen(index) },
            )
        }
    }
}

@Composable
private fun CastRow(cast: List<Cast>, onClick: (Cast) -> Unit) {
    SectionTitle("Cast")
    LazyRow(contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        items(cast) { person ->
            Column(
                Modifier.width(84.dp).clip(RoundedCornerShape(12.dp)).clickable { onClick(person) },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    Modifier.size(76.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceContainerHighest),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Rounded.Person, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(36.dp))
                    if (!person.imageUrl.isNullOrBlank()) {
                        AsyncImage(
                            model = person.imageUrl,
                            contentDescription = person.name,
                            contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }
                Text(
                    person.name,
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    modifier = Modifier.padding(top = 8.dp),
                )
                Text(
                    person.characterName,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun LinksCard(onImdb: () -> Unit, onReviews: () -> Unit, onYts: () -> Unit, onSubtitles: () -> Unit) {
    SectionTitle("More")
    Card(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        shape = RoundedCornerShape(20.dp),
    ) {
        LinkRow(Icons.Rounded.Subtitles, "Subtitles", "Find subtitles for this movie", onSubtitles)
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
        LinkRow(Icons.Rounded.Theaters, "IMDb", "Full credits, trivia and more", onImdb)
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
        LinkRow(Icons.Rounded.RateReview, "Reviews", "Read user reviews on IMDb", onReviews)
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
        LinkRow(Icons.Rounded.Language, "YTS page", "Open this movie on the website", onYts)
    }
}

@Composable
private fun LinkRow(icon: ImageVector, title: String, subtitle: String, onClick: () -> Unit) {
    ListItem(
        headlineContent = { Text(title) },
        supportingContent = { Text(subtitle) },
        leadingContent = { Icon(icon, null, tint = MaterialTheme.colorScheme.primary) },
        trailingContent = { Icon(Icons.AutoMirrored.Rounded.OpenInNew, null, Modifier.size(18.dp)) },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        modifier = Modifier.clickable(onClick = onClick),
    )
}

@Composable
private fun Similar(movies: List<Movie>, onMovieClick: (Movie, String) -> Unit) {
    SectionTitle("You may also like")
    LazyRow(contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        items(movies, key = { it.id }) { m ->
            val key = posterKey("similar", m.id)
            MoviePosterCard(m, key, onClick = { onMovieClick(m, key) }, width = 120.dp)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SubtitleSheet(movie: Movie, onDismiss: () -> Unit) {
    val context = LocalContext.current
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.padding(bottom = 24.dp).windowInsetsPadding(WindowInsets.navigationBars)) {
            Text("Subtitles", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp))
            listOf(
                Triple("YIFY Subtitles", "Subtitles matched to YTS releases", Links.yifySubtitles(movie.imdbCode)),
                Triple("YTS Subs", "Alternate YIFY subtitle mirror", Links.ytsSubs(movie.imdbCode)),
                Triple("OpenSubtitles", "Largest multilingual subtitle library", Links.openSubtitles(movie.imdbCode)),
            ).forEach { (title, sub, url) ->
                LinkRow(Icons.Rounded.Subtitles, title, sub) {
                    onDismiss()
                    context.openInBrowser(url)
                }
            }
        }
    }
}

@Composable
private fun ScreenshotViewer(urls: List<String>, start: Int, onDismiss: () -> Unit) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        val pager = rememberPagerState(initialPage = start) { urls.size }
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            HorizontalPager(state = pager, modifier = Modifier.fillMaxSize()) { page ->
                AsyncImage(
                    model = urls[page],
                    contentDescription = "Screenshot ${page + 1}",
                    contentScale = androidx.compose.ui.layout.ContentScale.Fit,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            IconButton(
                onClick = onDismiss,
                modifier = Modifier.align(Alignment.TopEnd).windowInsetsPadding(WindowInsets.statusBars).padding(8.dp),
            ) { Icon(Icons.Rounded.Close, "Close", tint = Color.White) }
            Text(
                "${pager.currentPage + 1} / ${urls.size}",
                color = Color.White,
                modifier = Modifier.align(Alignment.BottomCenter).windowInsetsPadding(WindowInsets.navigationBars).padding(16.dp),
            )
        }
    }
}
