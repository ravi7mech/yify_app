package com.ravi7mech.yify.ui.details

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
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.ravi7mech.yify.data.remote.Movie
import com.ravi7mech.yify.data.remote.Torrent
import com.ravi7mech.yify.util.Links
import com.ravi7mech.yify.util.copyToClipboard
import com.ravi7mech.yify.util.openExternal
import com.ravi7mech.yify.util.openInBrowser
import com.ravi7mech.yify.util.shareText

private fun qualityRank(q: String) = when (q) {
    "2160p" -> 4; "1080p" -> 3; "3D" -> 2; "720p" -> 1; else -> 0
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TorrentSheet(
    movie: Movie,
    onDismiss: () -> Unit,
    onMessage: (String) -> Unit,
) {
    val context = LocalContext.current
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
            LazyColumn(
                contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                items(movie.torrents.sortedByDescending { qualityRank(it.quality) }) { torrent ->
                    val magnet = Links.magnet(movie, torrent)
                    TorrentCard(
                        torrent = torrent,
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
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FilledTonalButton(onClick = onMagnet, contentPadding = ButtonDefaults.ButtonWithIconContentPadding) {
                    Icon(Icons.Rounded.Link, null, Modifier.size(ButtonDefaults.IconSize))
                    Text("Magnet", Modifier.padding(start = 6.dp))
                }
                OutlinedButton(onClick = onTorrentFile, contentPadding = ButtonDefaults.ButtonWithIconContentPadding) {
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
