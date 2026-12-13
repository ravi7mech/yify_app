package com.ravi7mech.yify.ui.details

import com.ravi7mech.yify.ui.components.focusGlow
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.DownloadForOffline
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.runtime.rememberCoroutineScope
import com.ravi7mech.yify.ui.navigation.PlayerRoute
import kotlinx.coroutines.launch
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ravi7mech.yify.YifyApp
import com.ravi7mech.yify.data.remote.Movie
import com.ravi7mech.yify.data.remote.Torrent
import com.ravi7mech.yify.ui.player.formatDuration
import com.ravi7mech.yify.ui.streams.rememberStreamLater
import com.ravi7mech.yify.util.Links
import com.ravi7mech.yify.util.copyToClipboard
import com.ravi7mech.yify.util.openExternal
import com.ravi7mech.yify.util.openInBrowser
import com.ravi7mech.yify.util.shareText

/** State of the "Stream later" (background download) button for one version. */
private sealed interface LaterState {
    data object None : LaterState
    data object Queued : LaterState
    data object WaitingForWifi : LaterState
    data class Downloading(val progress: Float) : LaterState
    data object Failed : LaterState
    data object Done : LaterState
}

fun Movie.playerRoute(torrent: Torrent) = PlayerRoute(
    magnet = Links.magnet(this, torrent),
    title = title,
    subtitle = listOf(torrent.quality, torrent.type.uppercase(), torrent.size).filter { it.isNotBlank() }.joinToString(" • "),
    imdbCode = imdbCode,
    poster = mediumCoverImage,
    movieId = id,
)

private fun qualityRank(q: String) = when (q) {
    "2160p" -> 4; "1080p" -> 3; "3D" -> 2; "720p" -> 1; else -> 0
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TorrentSheet(
    movie: Movie,
    onDismiss: () -> Unit,
    onMessage: (String) -> Unit,
    onStream: (Torrent) -> Unit,
) {
    val context = LocalContext.current
    val container = (context.applicationContext as YifyApp).container
    val library = container.streamLibrary
    val tv = container.isTv
    val streamed by library.byHash.collectAsStateWithLifecycle(initialValue = emptyMap())
    val live by library.liveDownloads.collectAsStateWithLifecycle()
    val errors by library.downloadErrors.collectAsStateWithLifecycle()
    val allowed by library.downloadsAllowed.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val streamLater = rememberStreamLater(onMessage)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(Modifier.navigationBarsPadding()) {
            Text(
                "Choose a version",
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(horizontal = 24.dp),
            )
            Text(
                movie.displayTitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 4.dp),
            )
            Text(
                if (tv) {
                    "Plays while it downloads; only a few minutes ahead are kept on the TV, and nothing is saved " +
                        "afterwards. Your IP is visible to peers, like any torrent client."
                } else {
                    "Stream now plays while it downloads. Stream later downloads the whole movie in the background " +
                        "so you can watch it anytime, even offline. Like any torrent client, your IP is visible " +
                        "to peers and pieces are shared while downloading."
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 24.dp),
            )
            LazyColumn(
                contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                items(movie.torrents.sortedByDescending { qualityRank(it.quality) }) { torrent ->
                    val magnet = Links.magnet(movie, torrent)
                    val hash = torrent.hash.lowercase()
                    val entry = streamed[hash]
                    val later = when {
                        entry != null && entry.fileSize > 0 && entry.downloadedBytes >= entry.fileSize -> LaterState.Done
                        entry?.offline != true -> LaterState.None
                        hash in errors -> LaterState.Failed
                        hash in live -> LaterState.Downloading(
                            live.getValue(hash).stats?.progress
                                ?: if (entry.fileSize > 0) entry.downloadedBytes.toFloat() / entry.fileSize else 0f,
                        )
                        else -> if (allowed) LaterState.Queued else LaterState.WaitingForWifi
                    }
                    TorrentCard(
                        torrent = torrent,
                        resumeAt = entry?.takeIf { it.positionMs > 10_000 }?.positionMs,
                        later = later,
                        tv = tv,
                        onStream = { onStream(torrent) },
                        onLater = {
                            when (later) {
                                LaterState.None, LaterState.Failed -> streamLater(movie.playerRoute(torrent), torrent.sizeBytes)
                                LaterState.Queued, LaterState.WaitingForWifi, is LaterState.Downloading -> {
                                    scope.launch { library.cancelDownload(hash) }
                                    onMessage("Download stopped — what's downloaded is kept")
                                }
                                LaterState.Done -> Unit
                            }
                        },
                        onMagnet = {
                            if (!context.openExternal(magnet)) {
                                context.copyToClipboard("Magnet link", magnet)
                                onMessage("No torrent app found — magnet link copied")
                            }
                        },
                        onTorrentFile = { context.openInBrowser(torrent.url) },
                        onCopy = {
                            context.copyToClipboard("Magnet link", magnet)
                            onMessage("Magnet link copied")
                        },
                        onShare = {
                            context.shareText(
                                movie.displayTitle,
                                "${movie.displayTitle} • ${torrent.quality} ${torrent.type} • ${torrent.size}\n$magnet",
                            )
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun TorrentCard(
    torrent: Torrent,
    resumeAt: Long?,
    later: LaterState,
    tv: Boolean,
    onStream: () -> Unit,
    onLater: () -> Unit,
    onMagnet: () -> Unit,
    onTorrentFile: () -> Unit,
    onCopy: () -> Unit,
    onShare: () -> Unit,
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
        shape = RoundedCornerShape(20.dp),
    ) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    shape = RoundedCornerShape(10.dp),
                ) {
                    Text(
                        torrent.quality,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Black,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    )
                }
                Column(Modifier.weight(1f).padding(start = 12.dp)) {
                    Text(
                        listOf(torrent.type.uppercase(), torrent.videoCodec, torrent.audioChannels.takeIf { it.isNotBlank() }?.let { "$it ch" })
                            .filter { !it.isNullOrBlank() }.joinToString(" • "),
                        style = MaterialTheme.typography.labelLarge,
                    )
                    Text(torrent.size, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                SeedHealth(torrent.seeds, torrent.peers)
            }
            Row(
                Modifier.fillMaxWidth().padding(top = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Button(onClick = onStream, modifier = Modifier.weight(1f).focusGlow(CircleShape), contentPadding = ButtonDefaults.ButtonWithIconContentPadding) {
                    Icon(Icons.Rounded.PlayArrow, null, Modifier.size(ButtonDefaults.IconSize))
                    val label = when {
                        resumeAt != null -> "Resume ${formatDuration(resumeAt)}"
                        later == LaterState.Done || tv -> "Play"
                        else -> "Stream now"
                    }
                    Text(label, Modifier.padding(start = 6.dp), maxLines = 1)
                }
                if (tv) return@Row
                val (icon, label) = when (later) {
                    LaterState.None -> Icons.Rounded.DownloadForOffline to "Stream later"
                    LaterState.Queued -> Icons.Rounded.Close to "Queued"
                    LaterState.WaitingForWifi -> Icons.Rounded.WifiOff to "Waiting for Wi-Fi"
                    is LaterState.Downloading -> Icons.Rounded.Close to "Downloading ${(later.progress * 100).toInt()}%"
                    LaterState.Failed -> Icons.Rounded.Refresh to "Retry download"
                    LaterState.Done -> Icons.Rounded.DownloadDone to "Downloaded"
                }
                FilledTonalButton(
                    onClick = onLater,
                    enabled = later != LaterState.Done,
                    modifier = Modifier.weight(1f).focusGlow(CircleShape),
                    contentPadding = ButtonDefaults.ButtonWithIconContentPadding,
                ) {
                    Icon(icon, null, Modifier.size(ButtonDefaults.IconSize))
                    Text(label, Modifier.padding(start = 6.dp), maxLines = 1)
                }
            }
            if (later is LaterState.Downloading) {
                LinearProgressIndicator(
                    progress = { later.progress },
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                )
            }
            // Torrent apps, files and sharing don't apply on a TV.
            if (!tv) Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = onMagnet, contentPadding = ButtonDefaults.TextButtonWithIconContentPadding) {
                    Icon(Icons.Rounded.Link, null, Modifier.size(ButtonDefaults.IconSize))
                    Text("Magnet", Modifier.padding(start = 6.dp))
                }
                TextButton(onClick = onTorrentFile, contentPadding = ButtonDefaults.TextButtonWithIconContentPadding) {
                    Icon(Icons.Rounded.Download, null, Modifier.size(ButtonDefaults.IconSize))
                    Text(".torrent", Modifier.padding(start = 6.dp))
                }
                Box(Modifier.weight(1f))
                IconButton(onClick = onCopy) { Icon(Icons.Rounded.ContentCopy, "Copy magnet") }
                IconButton(onClick = onShare) { Icon(Icons.Rounded.Share, "Share") }
            }
        }
    }
}

@Composable
private fun SeedHealth(seeds: Int, peers: Int) {
    val color = when {
        seeds >= 50 -> Color(0xFF4CAF50)
        seeds >= 10 -> Color(0xFFFFC107)
        else -> Color(0xFFF44336)
    }
    Column(horizontalAlignment = Alignment.End) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(8.dp).clip(CircleShape).background(color))
            Text("$seeds seeds", style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(start = 6.dp))
        }
        Text("$peers peers", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
