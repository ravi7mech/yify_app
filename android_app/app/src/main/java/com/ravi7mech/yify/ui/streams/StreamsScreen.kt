package com.ravi7mech.yify.ui.streams

import android.text.format.DateUtils
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.DownloadForOffline
import androidx.compose.material.icons.rounded.Downloading
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.Switch
import androidx.compose.ui.graphics.Color
import kotlinx.coroutines.flow.map
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.runtime.saveable.rememberSaveable
import com.ravi7mech.yify.stream.DownloadProgress
import android.text.format.Formatter
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.SmartDisplay
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ravi7mech.yify.YifyApp
import com.ravi7mech.yify.stream.StreamItem
import com.ravi7mech.yify.ui.components.MessageState
import com.ravi7mech.yify.ui.components.focusGlow
import com.ravi7mech.yify.ui.components.PosterImage
import com.ravi7mech.yify.ui.components.StatusBarIcons
import com.ravi7mech.yify.ui.navigation.PlayerRoute
import com.ravi7mech.yify.ui.player.formatDuration
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StreamsScreen(onPlay: (PlayerRoute) -> Unit) {
    val context = LocalContext.current
    val library = remember { (context.applicationContext as YifyApp).container.streamLibrary }
    val items by library.items.collectAsStateWithLifecycle()
    val live by library.liveDownloads.collectAsStateWithLifecycle()
    val errors by library.downloadErrors.collectAsStateWithLifecycle()
    var offlineOnly by rememberSaveable { mutableStateOf(false) }
    val allowed by library.downloadsAllowed.collectAsStateWithLifecycle()
    val settingsRepo = remember { (context.applicationContext as YifyApp).container.settingsRepository }
    // On TV nothing is downloaded or kept: the tab is just "continue watching".
    val tv = remember { (context.applicationContext as YifyApp).container.isTv }
    val wifiOnly by settingsRepo.settings.map { it.downloadWifiOnly }.collectAsStateWithLifecycle(true)
    val scope = rememberCoroutineScope()
    var confirmDelete by remember { mutableStateOf<StreamItem?>(null) }
    StatusBarIcons()
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        contentWindowInsets = WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal),
        topBar = { LargeTopAppBar(title = { Text("Streams") }, scrollBehavior = scrollBehavior) },
    ) { padding ->
        if (items.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                MessageState(
                    icon = Icons.Rounded.SmartDisplay,
                    title = "Nothing streamed yet",
                    message = "Movies you stream show up here, so you can pick up right where you left off.",
                )
            }
            return@Scaffold
        }
        LazyColumn(
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = padding.calculateTopPadding() + 4.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            item(key = "summary") { Summary(items, showStorage = !tv) }
            if (!tv) item(key = "filters") {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = !offlineOnly, onClick = { offlineOnly = false }, label = { Text("All") })
                    FilterChip(
                        selected = offlineOnly,
                        onClick = { offlineOnly = true },
                        label = { Text("Downloads") },
                        leadingIcon = { Icon(Icons.Rounded.DownloadForOffline, null, Modifier.size(FilterChipDefaults.IconSize)) },
                    )
                }
            }
            if (!tv) item(key = "wifi") {
                WifiOnlyRow(
                    enabled = wifiOnly,
                    waiting = !allowed && items.any { it.entity.offline && !it.downloadComplete },
                    onChange = { scope.launch { settingsRepo.setDownloadWifiOnly(it) } },
                )
            }
            val shown = if (offlineOnly) items.filter { it.entity.offline || it.downloadComplete } else items
            if (shown.isEmpty()) {
                item(key = "none") {
                    Text(
                        "Tap “Stream later” on a movie to download it for offline viewing.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(8.dp),
                    )
                }
            }
            items(shown, key = { it.entity.hash }) { item ->
                val hash = item.entity.hash
                StreamCard(
                    item = item,
                    download = live[hash],
                    downloadError = errors[hash],
                    waitingForWifi = !allowed,
                    tv = tv,
                    onDownload = { scope.launch { library.download(library.routeFor(item.entity), item.entity.fileSize) } },
                    onCancelDownload = { scope.launch { library.cancelDownload(hash) } },
                    onResume = { onPlay(library.routeFor(item.entity, fromStart = item.finished)) },
                    onRestart = { onPlay(library.routeFor(item.entity, fromStart = true)) },
                    onDelete = { confirmDelete = item },
                    modifier = Modifier.animateItem(),
                )
            }
        }
    }

    confirmDelete?.let { item ->
        AlertDialog(
            onDismissRequest = { confirmDelete = null },
            icon = { Icon(Icons.Rounded.DeleteOutline, null) },
            title = { Text("Remove “${item.entity.title}”?") },
            text = {
                Text(
                    if (item.diskBytes > 0) {
                        "Your watch progress will be forgotten and " +
                            "${Formatter.formatShortFileSize(context, item.diskBytes)} of downloaded data will be freed."
                    } else {
                        "Your watch progress will be forgotten."
                    },
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    scope.launch { library.delete(item.entity.hash) }
                    confirmDelete = null
                }) { Text("Remove") }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = null }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun Summary(items: List<StreamItem>, showStorage: Boolean) {
    val context = LocalContext.current
    val watched = items.sumOf { it.entity.watchedMs }
    val disk = items.sumOf { it.diskBytes }
    Row(Modifier.fillMaxWidth().padding(bottom = 4.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Stat("Streams", items.size.toString(), Modifier.weight(1f))
        Stat("Time watched", formatWatched(watched), Modifier.weight(1f))
        if (showStorage) Stat("On device", Formatter.formatShortFileSize(context, disk), Modifier.weight(1f))
    }
}

@Composable
private fun Stat(label: String, value: String, modifier: Modifier = Modifier) {
    Surface(modifier, shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surfaceContainer) {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
            Text(value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, maxLines = 1)
            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun StreamCard(
    item: StreamItem,
    download: DownloadProgress?,
    downloadError: String?,
    waitingForWifi: Boolean,
    tv: Boolean,
    onDownload: () -> Unit,
    onCancelDownload: () -> Unit,
    onResume: () -> Unit,
    onRestart: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val e = item.entity
    var menu by remember { mutableStateOf(false) }
    Card(
        modifier = modifier.fillMaxWidth().focusGlow(RoundedCornerShape(24.dp)).clickable(onClick = onResume),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    ) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.width(76.dp).aspectRatio(2f / 3f).clip(RoundedCornerShape(14.dp)),
                contentAlignment = Alignment.Center,
            ) {
                if (e.poster.isNotBlank()) {
                    PosterImage(e.poster, contentDescription = null, modifier = Modifier.fillMaxSize())
                } else {
                    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surfaceContainerHighest) {
                        Icon(Icons.Rounded.Movie, null, Modifier.padding(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
                Text(e.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(
                    listOf(e.details, lastPlayed(e.updatedAt)).filter { it.isNotBlank() }.joinToString("  •  "),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(Modifier.padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (item.finished) {
                        Icon(Icons.Rounded.CheckCircle, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                        Text("Watched", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(start = 4.dp))
                    } else {
                        Text(
                            if (e.durationMs > 0) "${formatDuration(e.positionMs)} / ${formatDuration(e.durationMs)}" else "Not started",
                            style = MaterialTheme.typography.labelLarge,
                        )
                        if (e.durationMs > 0) {
                            Text(
                                "  ${formatDuration(e.durationMs - e.positionMs)} left",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
                LinearProgressIndicator(
                    progress = { item.watchedFraction },
                    modifier = Modifier.fillMaxWidth().padding(top = 6.dp).height(6.dp).clip(RoundedCornerShape(3.dp)),
                    trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                    drawStopIndicator = {},
                    gapSize = 0.dp,
                )
                if (!tv) DownloadStatus(item, download, downloadError, waitingForWifi)
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                FilledIconButton(onClick = onResume) {
                    Icon(if (item.finished) Icons.Rounded.Replay else Icons.Rounded.PlayArrow, if (item.finished) "Watch again" else "Resume")
                }
                Box {
                    IconButton(onClick = { menu = true }) { Icon(Icons.Rounded.MoreVert, "More") }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        when {
                            tv || item.downloadComplete -> Unit
                            e.offline && downloadError == null -> DropdownMenuItem(
                                text = { Text("Stop download") },
                                leadingIcon = { Icon(Icons.Rounded.Close, null) },
                                onClick = { menu = false; onCancelDownload() },
                            )
                            else -> DropdownMenuItem(
                                text = { Text(if (downloadError != null) "Retry download" else "Download for offline") },
                                leadingIcon = { Icon(Icons.Rounded.DownloadForOffline, null) },
                                onClick = { menu = false; onDownload() },
                            )
                        }
                        DropdownMenuItem(
                            text = { Text("Play from start") },
                            leadingIcon = { Icon(Icons.Rounded.Replay, null) },
                            onClick = { menu = false; onRestart() },
                        )
                        DropdownMenuItem(
                            text = { Text("Remove") },
                            leadingIcon = { Icon(Icons.Rounded.DeleteOutline, null) },
                            onClick = { menu = false; onDelete() },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun WifiOnlyRow(enabled: Boolean, waiting: Boolean, onChange: (Boolean) -> Unit) {
    Surface(shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surfaceContainer) {
        ListItem(
            headlineContent = { Text("Download over Wi-Fi only") },
            supportingContent = {
                Text(
                    when {
                        waiting -> "On mobile data — Stream later downloads are paused until you're on Wi-Fi"
                        enabled -> "Stream later downloads pause on mobile data. Streaming now isn't affected"
                        else -> "Stream later downloads also use mobile data"
                    },
                    color = if (waiting) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            },
            leadingContent = { Icon(if (waiting) Icons.Rounded.WifiOff else Icons.Rounded.Wifi, null) },
            trailingContent = { Switch(checked = enabled, onCheckedChange = onChange) },
            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
            modifier = Modifier.clickable { onChange(!enabled) },
        )
    }
}

@Composable
private fun DownloadStatus(item: StreamItem, download: DownloadProgress?, error: String?, waitingForWifi: Boolean) {
    val context = LocalContext.current
    val e = item.entity
    val size = Formatter.formatShortFileSize(context, e.fileSize)
    val onDevice = Formatter.formatShortFileSize(context, item.diskBytes)
    // Size is unknown until the torrent's metadata has been fetched.
    val sofar = if (e.fileSize > 0) "  •  ${(item.downloadedFraction * 100).toInt()}% of $size" else ""
    val (icon, text, color) = when {
        item.downloadComplete -> Triple(Icons.Rounded.DownloadDone, "Available offline  •  $onDevice", MaterialTheme.colorScheme.primary)
        error != null && e.offline -> Triple(Icons.Rounded.ErrorOutline, "Download failed: $error", MaterialTheme.colorScheme.error)
        download != null -> {
            val stats = download.stats
            val line = if (stats == null) {
                "Connecting to peers…"
            } else {
                "Downloading ${(stats.progress * 100).toInt()}% of $size  •  " +
                    "${Formatter.formatShortFileSize(context, stats.downloadRate)}/s  •  ${stats.peers} peers"
            }
            Triple(Icons.Rounded.Downloading, line, MaterialTheme.colorScheme.tertiary)
        }
        e.offline && waitingForWifi -> Triple(Icons.Rounded.WifiOff, "Waiting for Wi-Fi$sofar", MaterialTheme.colorScheme.onSurfaceVariant)
        e.offline -> Triple(Icons.Rounded.Schedule, "Queued for download$sofar", MaterialTheme.colorScheme.onSurfaceVariant)
        else -> Triple(null, "Downloaded ${(item.downloadedFraction * 100).toInt()}% of $size  •  $onDevice on device", MaterialTheme.colorScheme.onSurfaceVariant)
    }
    Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        if (icon != null) Icon(icon, null, Modifier.size(14.dp).padding(end = 2.dp), tint = color)
        Text(
            text,
            style = MaterialTheme.typography.labelSmall,
            color = color,
            modifier = Modifier.padding(start = if (icon != null) 4.dp else 0.dp),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
    if (download?.stats != null && !item.downloadComplete) {
        LinearProgressIndicator(
            progress = { download.stats.progress },
            modifier = Modifier.fillMaxWidth().padding(top = 4.dp).height(3.dp),
            color = MaterialTheme.colorScheme.tertiary,
            trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
            drawStopIndicator = {},
            gapSize = 0.dp,
        )
    }
}

private fun lastPlayed(at: Long): String =
    if (System.currentTimeMillis() - at < DateUtils.MINUTE_IN_MILLIS) "Just now"
    else DateUtils.getRelativeTimeSpanString(at, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS).toString()

private fun formatWatched(ms: Long): String {
    val minutes = ms / 60_000
    return if (minutes >= 60) "${minutes / 60}h ${minutes % 60}m" else "${minutes}m"
}
