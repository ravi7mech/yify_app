package com.ravi7mech.yify.ui.tv

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import kotlinx.coroutines.flow.map
import androidx.compose.material.icons.rounded.Title
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Bookmarks
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.SingletonImageLoader
import com.ravi7mech.yify.BuildConfig
import com.ravi7mech.yify.YifyApp
import com.ravi7mech.yify.stream.StreamItem
import com.ravi7mech.yify.stream.TorrentEngine
import com.ravi7mech.yify.ui.components.PosterImage
import com.ravi7mech.yify.ui.navigation.PlayerRoute
import com.ravi7mech.yify.ui.player.formatDuration
import kotlinx.coroutines.launch

/** "Yours": continue watching (the stream library) and the movies you added with "+". */
@Composable
fun TvYoursScreen(navigator: TvNavigator) {
    val context = LocalContext.current
    val container = remember { (context.applicationContext as YifyApp).container }
    val streams by container.streamLibrary.items.collectAsStateWithLifecycle()
    val saved by container.movieRepository.saved.collectAsStateWithLifecycle(initialValue = emptyList())
    val scope = rememberCoroutineScope()
    var removing by remember { mutableStateOf<StreamItem?>(null) }

    if (streams.isEmpty() && saved.isEmpty()) {
        TvEmpty(Icons.Rounded.Bookmarks, "Nothing here yet", "Movies you watch or add with + show up here.")
        return
    }
    LazyColumn(
        contentPadding = PaddingValues(top = 16.dp, bottom = 48.dp),
        verticalArrangement = Arrangement.spacedBy(28.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        if (streams.isNotEmpty()) item(key = "continue") {
            TvRow("Continue watching") {
                items(streams, key = { it.entity.hash }) { item ->
                    ContinueCard(
                        item = item,
                        onClick = { navigator.play(container.streamLibrary.routeFor(item.entity, fromStart = item.finished)) },
                        onLongClick = { removing = item },
                    )
                }
            }
            Text(
                "Hold OK on a movie to remove it",
                style = TvType.Small,
                color = TvColors.TextFaint,
                modifier = Modifier.padding(start = TvGutter),
            )
        }
        if (saved.isNotEmpty()) item(key = "saved") {
            TvRow("My list") {
                items(saved, key = { it.id }) { movie ->
                    TvPosterCard(movie, onClick = { navigator.openMovie(movie.id) }, focusKey = "yours-saved-${movie.id}")
                }
            }
        }
    }

    removing?.let { item ->
        TvConfirmDialog(
            title = "Remove “${item.entity.title}”?",
            message = "It will be removed from Continue watching.",
            confirm = "Remove",
            onConfirm = {
                scope.launch { container.streamLibrary.delete(item.entity.hash) }
                removing = null
            },
            onDismiss = { removing = null },
        )
    }
}

@Composable
private fun ContinueCard(item: StreamItem, onClick: () -> Unit, onLongClick: () -> Unit) {
    val e = item.entity
    Column(Modifier.width(150.dp)) {
        TvFocusCard(
            onClick = onClick,
            onLongClick = onLongClick,
            focusKey = "yours-stream-${e.hash}",
            modifier = Modifier.fillMaxWidth().aspectRatio(2f / 3f),
        ) {
            Box(Modifier.fillMaxSize().background(TvColors.Surface)) {
                if (e.poster.isNotBlank()) PosterImage(e.poster, contentDescription = e.title, modifier = Modifier.fillMaxSize())
                Box(
                    Modifier.align(Alignment.BottomStart).fillMaxWidth().height(6.dp).background(Color.White.copy(alpha = 0.25f)),
                ) {
                    Box(Modifier.fillMaxWidth(item.watchedFraction).height(6.dp).background(TvColors.Accent))
                }
            }
        }
        Text(e.title, style = TvType.Label, color = TvColors.TextDim, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 10.dp))
        Text(
            when {
                item.finished -> "Watched"
                e.durationMs > 0 -> "${formatDuration(e.durationMs - e.positionMs)} left"
                else -> "Not started"
            },
            style = TvType.Small,
            color = TvColors.TextFaint,
        )
    }
}

@Composable
fun TvSettingsScreen(navigator: TvNavigator) {
    val context = LocalContext.current
    val container = remember { (context.applicationContext as YifyApp).container }
    val scope = rememberCoroutineScope()
    var magnet by rememberSaveable { mutableStateOf(false) }
    var tmdb by rememberSaveable { mutableStateOf(false) }
    val tmdbKey by container.settingsRepository.settings.map { it.tmdbKey }.collectAsStateWithLifecycle("")
    val toast: (String) -> Unit = { Toast.makeText(context, it, Toast.LENGTH_SHORT).show() }

    LazyColumn(
        contentPadding = PaddingValues(start = 220.dp, end = 220.dp, top = 16.dp, bottom = 48.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        item { SettingRow(Icons.Rounded.PlayCircle, "Stream a magnet link", "Play any torrent you have the rights to share") { magnet = true } }
        item {
            SettingRow(Icons.Rounded.History, "Clear search history", null) {
                scope.launch { container.settingsRepository.clearRecentSearches() }
                toast("Search history cleared")
            }
        }
        item {
            SettingRow(Icons.Rounded.DeleteSweep, "Clear image cache", "Frees the storage used by posters") {
                SingletonImageLoader.get(context).let { it.memoryCache?.clear(); it.diskCache?.clear() }
                toast("Image cache cleared")
            }
        }
        item {
            SettingRow(
                Icons.Rounded.Title,
                "Movie title logos",
                if (tmdbKey.isBlank()) "Off: add a free TMDB API key to show each film's poster title" else "On (TMDB key set)",
            ) { tmdb = true }
        }
        item { SettingRow(Icons.Rounded.Cloud, "Movie source", container.mirrorInterceptor.activeMirror, onClick = null) }
        item { SettingRow(Icons.Rounded.Info, "YIFY Browser for TV", "Version ${BuildConfig.VERSION_NAME}", onClick = null) }
        item {
            Text(
                "Streams only keep a few minutes ahead on the TV and nothing is saved afterwards. " +
                    "Your IP is visible to peers while streaming. This app only browses the public YTS API; " +
                    "please respect the copyright laws of your country.",
                style = TvType.Small,
                color = TvColors.TextFaint,
                modifier = Modifier.padding(top = 12.dp, start = 8.dp),
            )
        }
    }

    if (magnet) MagnetDialog(onDismiss = { magnet = false }, onPlay = { magnet = false; navigator.play(it) })
    if (tmdb) {
        TmdbKeyDialog(
            current = tmdbKey,
            onSave = { key ->
                tmdb = false
                scope.launch { container.settingsRepository.setTmdbKey(key) }
                toast(if (key.isBlank()) "Title logos off" else "Title logos on")
            },
            onDismiss = { tmdb = false },
        )
    }
}

/** TMDB key entry: a v3 API key or a v4 read access token, from themoviedb.org → Settings → API. */
@Composable
private fun TmdbKeyDialog(current: String, onSave: (String) -> Unit, onDismiss: () -> Unit) {
    var text by rememberSaveable { mutableStateOf(current) }
    val field = remember { FocusRequester() }
    Dialog(onDismissRequest = onDismiss) {
        Column(
            Modifier.width(620.dp).background(TvColors.Surface, RoundedCornerShape(28.dp)).padding(28.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            Text("Movie title logos", style = TvType.Title.copy(fontSize = 26.sp), color = Color.White)
            Text(
                "Shows each film's title artwork, as on its poster, on the home screen and movie pages. " +
                    "Get a free API key at themoviedb.org → Settings → API. Without one, titles use a poster-style font.",
                style = TvType.Small,
                color = TvColors.TextDim,
            )
            Box(
                Modifier.fillMaxWidth().height(56.dp).background(TvColors.Glass, RoundedCornerShape(16.dp)).padding(horizontal = 18.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                if (text.isEmpty()) Text("TMDB API key", color = TvColors.TextFaint, fontSize = 17.sp)
                BasicTextField(
                    value = text,
                    onValueChange = { text = it.trim() },
                    singleLine = true,
                    textStyle = TvType.Body.copy(color = Color.White, fontSize = 17.sp),
                    cursorBrush = SolidColor(Color.White),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { onSave(text) }),
                    modifier = Modifier.fillMaxWidth().focusRequester(field),
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.align(Alignment.End)) {
                if (current.isNotBlank()) TvPillButton("Remove", onClick = { onSave("") })
                TvPillButton("Cancel", onClick = onDismiss)
                TvPillButton("Save", enabled = text.isNotBlank(), onClick = { onSave(text) })
            }
        }
    }
    LaunchedEffect(Unit) {
        field.requestFocusWhenReady()
    }
}

@Composable
private fun SettingRow(icon: ImageVector, title: String, subtitle: String?, onClick: (() -> Unit)?) {
    TvFocusCard(
        onClick = onClick ?: {},
        focusedScale = 1.02f,
        focusKey = "settings-$title",
        modifier = Modifier.fillMaxWidth(),
    ) { focused ->
        val fg = if (focused) TvColors.OnFocus else Color.White
        Row(
            Modifier
                .fillMaxWidth()
                .background(if (focused) Color.White else TvColors.Surface)
                .padding(horizontal = 24.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(icon, null, tint = fg)
            Column(Modifier.weight(1f).padding(start = 18.dp)) {
                Text(title, style = TvType.Label.copy(fontSize = 18.sp), color = fg)
                if (subtitle != null) Text(subtitle, style = TvType.Small, color = fg.copy(alpha = 0.7f))
            }
            if (onClick != null) Icon(Icons.AutoMirrored.Rounded.ArrowForward, null, tint = fg.copy(alpha = 0.6f))
        }
    }
}

@Composable
private fun MagnetDialog(onDismiss: () -> Unit, onPlay: (PlayerRoute) -> Unit) {
    var text by rememberSaveable { mutableStateOf("") }
    val valid = TorrentEngine.infoHashHex(text.trim()) != null
    val field = remember { FocusRequester() }
    fun play() {
        val link = text.trim()
        val name = Regex("[?&]dn=([^&]+)").find(link)?.groupValues?.get(1)
            ?.let { runCatching { java.net.URLDecoder.decode(it, "UTF-8") }.getOrNull() }
        onPlay(PlayerRoute(magnet = link, title = name ?: "Magnet link"))
    }
    Dialog(onDismissRequest = onDismiss) {
        Column(
            Modifier.width(620.dp).background(TvColors.Surface, RoundedCornerShape(28.dp)).padding(28.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            Text("Stream a magnet link", style = TvType.Title.copy(fontSize = 26.sp), color = Color.White)
            Box(
                Modifier.fillMaxWidth().height(56.dp).background(TvColors.Glass, RoundedCornerShape(16.dp)).padding(horizontal = 18.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                if (text.isEmpty()) Text("magnet:?xt=urn:btih:…", color = TvColors.TextFaint, fontSize = 17.sp)
                BasicTextField(
                    value = text,
                    onValueChange = { text = it },
                    singleLine = true,
                    textStyle = TvType.Body.copy(color = Color.White, fontSize = 17.sp),
                    cursorBrush = SolidColor(Color.White),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                    keyboardActions = KeyboardActions(onGo = { if (valid) play() }),
                    modifier = Modifier.fillMaxWidth().focusRequester(field),
                )
            }
            if (text.isNotBlank() && !valid) Text("Not a valid magnet link", style = TvType.Small, color = Color(0xFFFF8A80))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.align(Alignment.End)) {
                TvPillButton("Cancel", onClick = onDismiss)
                TvPillButton("Play", icon = Icons.Rounded.PlayCircle, enabled = valid, onClick = { play() })
            }
        }
    }
    LaunchedEffect(Unit) {
        field.requestFocusWhenReady()
    }
}

@Composable
fun TvConfirmDialog(title: String, message: String, confirm: String, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    val cancel = remember { FocusRequester() }
    Dialog(onDismissRequest = onDismiss) {
        Column(
            Modifier.ignoreHeldOk().width(520.dp).background(TvColors.Surface, RoundedCornerShape(28.dp)).padding(28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(title, style = TvType.Title.copy(fontSize = 24.sp), color = Color.White)
            Text(message, style = TvType.Body, color = TvColors.TextDim)
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.align(Alignment.End).padding(top = 8.dp)) {
                TvPillButton("Cancel", onClick = onDismiss, modifier = Modifier.focusRequester(cancel))
                TvPillButton(confirm, onClick = onConfirm)
            }
        }
    }
    LaunchedEffect(Unit) {
        cancel.requestFocusWhenReady()
    }
}
