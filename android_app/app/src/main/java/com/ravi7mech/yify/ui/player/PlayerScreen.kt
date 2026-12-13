package com.ravi7mech.yify.ui.player

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.MutableInteractionSource
import com.ravi7mech.yify.ui.components.rememberIsTv
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.FocusRequester
import android.app.Activity
import android.content.pm.ActivityInfo
import android.graphics.Color as AndroidColor
import android.view.View
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ClosedCaption
import androidx.compose.material.icons.rounded.ClosedCaptionDisabled
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.ThumbUp
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.CaptionStyleCompat
import androidx.media3.ui.PlayerView
import androidx.media3.ui.SubtitleView
import com.ravi7mech.yify.stream.StreamStats
import com.ravi7mech.yify.stream.SubtitleTrack
import com.ravi7mech.yify.ui.appViewModel
import com.ravi7mech.yify.ui.navigation.PlayerRoute
import java.util.Locale
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.Crop
import androidx.compose.material.icons.rounded.FitScreen
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.graphics.vector.ImageVector
import com.ravi7mech.yify.YifyApp
import com.ravi7mech.yify.data.VideoScale
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

@androidx.annotation.OptIn(UnstableApi::class)
@Composable
fun PlayerScreen(route: PlayerRoute, onBack: () -> Unit) {
    val context = LocalContext.current
    val settingsRepo = remember { (context.applicationContext as YifyApp).container.settingsRepository }
    val videoScale by settingsRepo.settings.map { it.videoScale }.collectAsStateWithLifecycle(VideoScale.FIT)
    val scope = rememberCoroutineScope()
    var scaleHint by remember { mutableStateOf<VideoScale?>(null) }
    val vm = appViewModel(key = "player-${route.magnet.hashCode()}") {
        PlayerViewModel(it.appContext, it.torrentEngine, it.subtitleRepository, it.streamLibrary, route)
    }
    val state by vm.state.collectAsStateWithLifecycle()
    var controlsVisible by remember { mutableStateOf(true) }
    var showSubtitles by remember { mutableStateOf(false) }
    val tv = rememberIsTv()
    // Remote control: focus moves between the player's controls and the top bar (see RemotePlayerView).
    val topBarFocus = remember { FocusRequester() }
    var topBarFocused by remember { mutableStateOf(false) }
    var playerView by remember { mutableStateOf<RemotePlayerView?>(null) }
    var seekPreview by remember { mutableStateOf<Pair<Long, Long>?>(null) }
    val focusPlayer = { playerView?.let { it.post { it.focusControls() } } }
    val snackbar = remember { SnackbarHostState() }

    FullscreenLandscape()
    InterceptRemoteKeys { playerView }
    PauseWhenStopped(vm)

    LaunchedEffect(state.message) {
        state.message?.let {
            snackbar.showSnackbar(it)
            vm.messageShown()
        }
    }

    val ready = state.phase == StreamPhase.Ready

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                RemotePlayerView(ctx).apply {
                    playerView = this
                    onExitUp = { runCatching { topBarFocus.requestFocus() }.getOrDefault(false) }
                    onSeekPreview = { target, delta -> seekPreview = target?.let { it to delta } }
                    player = vm.player
                    // Remote control: the player view takes D-pad / media keys (OK shows the controls).
                    isFocusable = true
                    isFocusableInTouchMode = true
                    post { requestFocus() }
                    useController = true
                    keepScreenOn = true
                    resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                    setShowBuffering(PlayerView.SHOW_BUFFERING_NEVER)
                    setShowSubtitleButton(false)
                    setShowNextButton(false)
                    setShowPreviousButton(false)
                    setShowShuffleButton(false)
                    setBackgroundColor(AndroidColor.BLACK)
                    setControllerVisibilityListener(
                        PlayerView.ControllerVisibilityListener { visibility ->
                            controlsVisible = visibility == View.VISIBLE
                            // Hiding the controls drops focus from the hidden button; take it back so the
                            // next remote key shows the controls again instead of going nowhere. Not while
                            // the top bar has focus, or it would be pulled away from subtitles/picture size.
                            if (visibility != View.VISIBLE) post { if (!hasFocus() && !topBarFocused) requestFocus() }
                        },
                    )
                    subtitleView?.setStyle(
                        CaptionStyleCompat(
                            AndroidColor.WHITE,
                            AndroidColor.argb(0x66, 0, 0, 0),
                            AndroidColor.TRANSPARENT,
                            CaptionStyleCompat.EDGE_TYPE_DROP_SHADOW,
                            AndroidColor.BLACK,
                            null,
                        ),
                    )
                }
            },
            update = { view ->
                view.resizeMode = when (videoScale) {
                    VideoScale.FIT -> AspectRatioFrameLayout.RESIZE_MODE_FIT
                    VideoScale.CROP -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                    VideoScale.STRETCH -> AspectRatioFrameLayout.RESIZE_MODE_FILL
                }
                view.useController = ready && state.started
                view.subtitleView?.setFractionalTextSize(SubtitleView.DEFAULT_TEXT_SIZE_FRACTION * state.subtitles.sizeScale)
            },
        )

        if (!ready || !state.started) {
            StatusOverlay(
                phase = state.phase,
                stats = state.stats,
                title = route.title,
                onRetry = vm::retry,
                onBack = onBack,
                modifier = Modifier.align(Alignment.Center),
            )
        } else if (state.buffering) {
            // Mid-playback rebuffer: keep it small and clear of the player's centre controls.
            BufferingPill(state.stats, Modifier.align(Alignment.TopCenter).padding(top = 72.dp))
        }

        AnimatedVisibility(
            visible = controlsVisible || !ready || topBarFocused,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.TopCenter),
        ) {
            TopBar(
                entryFocus = topBarFocus,
                modifier = Modifier
                    .onFocusChanged { topBarFocused = it.hasFocus }
                    .onPreviewKeyEvent { event ->
                        // Down (or the remote's back key) returns to the playback controls.
                        val down = event.key == Key.DirectionDown || event.key == Key.Back
                        if (down && event.type == KeyEventType.KeyDown) {
                            focusPlayer()
                            true
                        } else {
                            false
                        }
                    },
                showProgress = !tv,
                title = route.title,
                subtitle = route.subtitle,
                stats = state.stats,
                subtitlesOn = state.subtitles.selectedId != null,
                videoScale = videoScale,
                onScale = {
                    val next = videoScale.next()
                    scope.launch { settingsRepo.setVideoScale(next) }
                    scaleHint = next
                },
                subtitlesEnabled = ready,
                onBack = onBack,
                onSubtitles = {
                    vm.searchOnlineSubtitles()
                    showSubtitles = true
                },
            )
        }

        LaunchedEffect(scaleHint) {
            if (scaleHint != null) {
                delay(1200)
                scaleHint = null
            }
        }
        AnimatedVisibility(
            visible = scaleHint != null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.TopCenter).padding(top = 88.dp),
        ) {
            val hint = scaleHint ?: VideoScale.FIT
            Row(
                Modifier.background(Color.Black.copy(alpha = 0.7f), RoundedCornerShape(20.dp)).padding(horizontal = 20.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(hint.icon, null, tint = Color.White)
                Text(hint.label, color = Color.White, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(start = 10.dp))
            }
        }

        SeekPreview(seekPreview, vm.player.duration, Modifier.align(Alignment.Center).padding(bottom = 170.dp))

        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).padding(bottom = 96.dp)) {
            Snackbar(it, shape = RoundedCornerShape(16.dp))
        }
    }

    if (showSubtitles) {
        SubtitleSheet(
            state = state.subtitles,
            canSearchOnline = vm.canSearchOnline,
            onSelect = vm::selectSubtitle,
            onRetryOnline = { vm.searchOnlineSubtitles(force = true) },
            onPickFile = vm::addLocalSubtitle,
            onSize = vm::setSubtitleSize,
            onDismiss = {
                showSubtitles = false
                focusPlayer()
            },
        )
    }
}

/** Lets [RemotePlayerView] see D-pad keys before Media3's controller does (see [RemotePlayerView.interceptKey]). */
@Composable
private fun InterceptRemoteKeys(view: () -> RemotePlayerView?) {
    val activity = LocalContext.current as? com.ravi7mech.yify.MainActivity ?: return
    DisposableEffect(activity) {
        val listener: (android.view.KeyEvent) -> Boolean = { event -> view()?.interceptKey(event) ?: false }
        activity.keyInterceptor = listener
        onDispose { if (activity.keyInterceptor === listener) activity.keyInterceptor = null }
    }
}

@Composable
private fun FullscreenLandscape() {
    val activity = LocalContext.current as? Activity ?: return
    DisposableEffect(activity) {
        val original = activity.requestedOrientation
        val insets = WindowCompat.getInsetsController(activity.window, activity.window.decorView)
        activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        insets.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        insets.hide(WindowInsetsCompat.Type.systemBars())
        onDispose {
            activity.requestedOrientation = original
            insets.show(WindowInsetsCompat.Type.systemBars())
        }
    }
}

@Composable
private fun PauseWhenStopped(vm: PlayerViewModel) {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) vm.player.pause()
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
}

@Composable
private fun TopBar(
    modifier: Modifier,
    entryFocus: FocusRequester,
    showProgress: Boolean,
    title: String,
    subtitle: String,
    stats: StreamStats?,
    subtitlesOn: Boolean,
    videoScale: VideoScale,
    onScale: () -> Unit,
    subtitlesEnabled: Boolean,
    onBack: () -> Unit,
    onSubtitles: () -> Unit,
) {
    Row(
        modifier
            .fillMaxWidth()
            .background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.75f), Color.Transparent)))
            .padding(horizontal = 8.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BarButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back", tint = it) }
        Column(Modifier.weight(1f).padding(start = 4.dp)) {
            Text(title, color = Color.White, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val info = listOfNotNull(
                subtitle.takeIf { it.isNotBlank() },
                stats?.let { "${it.peers} peers" },
                stats?.let { "${formatRate(it.downloadRate)}" },
                // In TV mode pieces are deleted behind playback, so a "% downloaded" would be misleading.
                stats?.takeIf { showProgress }?.let { "${(it.progress * 100).toInt()}% downloaded" },
            ).joinToString("  •  ")
            if (info.isNotEmpty()) {
                Text(info, color = Color.White.copy(alpha = 0.75f), style = MaterialTheme.typography.labelMedium, maxLines = 1)
            }
        }
        // Remote focus enters the bar here.
        BarButton(onClick = onScale, modifier = Modifier.focusRequester(entryFocus)) {
            Icon(videoScale.icon, "Picture size: ${videoScale.label}", tint = it)
        }
        BarButton(onClick = onSubtitles, enabled = subtitlesEnabled) {
            Icon(
                if (subtitlesOn) Icons.Rounded.ClosedCaption else Icons.Rounded.ClosedCaptionDisabled,
                "Subtitles",
                tint = if (subtitlesEnabled) it else it.copy(alpha = 0.4f),
            )
        }
    }
}

@Composable
private fun StatusOverlay(
    phase: StreamPhase,
    stats: StreamStats?,
    title: String,
    onRetry: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier
            .widthIn(max = 420.dp)
            .padding(24.dp)
            .background(Color.Black.copy(alpha = 0.55f), RoundedCornerShape(24.dp))
            .padding(horizontal = 28.dp, vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (phase is StreamPhase.Failed) {
            Icon(Icons.Rounded.ErrorOutline, null, tint = Color(0xFFFF8A80), modifier = Modifier.size(40.dp))
            Text("Can't play $title", color = Color.White, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 12.dp))
            Text(phase.message, color = Color.White.copy(alpha = 0.75f), style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 6.dp))
            Row(Modifier.padding(top = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedButton(onClick = onBack) { Text("Back", color = Color.White) }
                Button(onClick = onRetry) {
                    Icon(Icons.Rounded.Refresh, null, Modifier.size(18.dp))
                    Text("Retry", Modifier.padding(start = 6.dp))
                }
            }
            return@Column
        }
        CircularProgressIndicator(color = Color.White, strokeWidth = 3.dp, modifier = Modifier.size(40.dp))
        val (headline, detail) = when (phase) {
            StreamPhase.Starting -> "Starting torrent engine" to "Connecting to trackers and DHT…"
            is StreamPhase.FindingPeers -> "Fetching torrent info" to
                if (phase.peers == 0) "Looking for peers…" else "${phase.peers} peers connected"
            else -> "Buffering" to (stats?.let { "${formatRate(it.downloadRate)}  •  ${it.peers} peers" } ?: "Waiting for data…")
        }
        Text(headline, color = Color.White, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 16.dp))
        Text(detail, color = Color.White.copy(alpha = 0.75f), style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 4.dp))
    }
}

@Composable
private fun BufferingPill(stats: StreamStats?, modifier: Modifier = Modifier) {
    Row(
        modifier
            .background(Color.Black.copy(alpha = 0.7f), RoundedCornerShape(50))
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
        Text(
            "Buffering" + (stats?.let { "  •  ${formatRate(it.downloadRate)}  •  ${it.peers} peers" } ?: ""),
            color = Color.White,
            style = MaterialTheme.typography.labelLarge,
            modifier = Modifier.padding(start = 10.dp),
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SubtitleSheet(
    state: SubtitleUiState,
    canSearchOnline: Boolean,
    onSelect: (SubtitleTrack?) -> Unit,
    onRetryOnline: () -> Unit,
    onPickFile: (android.net.Uri) -> Unit,
    onSize: (Float) -> Unit,
    onDismiss: () -> Unit,
) {
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let(onPickFile)
    }
    // Online results are grouped by language; only the best few per language are shown until expanded.
    val expanded = remember { mutableStateMapOf<String, Boolean>() }

    MaterialTheme(colorScheme = darkColorScheme()) {
        ModalBottomSheet(
            onDismissRequest = onDismiss,
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        ) {
            LazyColumn(Modifier.navigationBarsPadding(), contentPadding = PaddingValues(bottom = 16.dp)) {
                item {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("Subtitles", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                        listOf(0.8f to "S", 1f to "M", 1.3f to "L").forEach { (scale, label) ->
                            FilterChip(
                                selected = state.sizeScale == scale,
                                onClick = { onSize(scale) },
                                label = { Text(label) },
                                modifier = Modifier.padding(start = 6.dp),
                            )
                        }
                    }
                }
                item {
                    TrackRow(
                        icon = { Icon(Icons.Rounded.ClosedCaptionDisabled, null) },
                        title = "Off",
                        supporting = null,
                        selected = state.selectedId == null,
                        loading = false,
                        onClick = { onSelect(null) },
                    )
                }
                item {
                    TrackRow(
                        icon = { Icon(Icons.Rounded.FolderOpen, null) },
                        title = "Load from device…",
                        supporting = ".srt, .vtt or .ass file",
                        selected = false,
                        loading = false,
                        onClick = { picker.launch(arrayOf("*/*")) },
                    )
                }
                val localAndTorrent = state.local + state.inTorrent
                if (localAndTorrent.isNotEmpty()) {
                    item { Header("In this torrent & on device") }
                    items(localAndTorrent, key = { it.id }) { track ->
                        TrackRow(
                            icon = { Icon(if (track.source is SubtitleTrack.Source.Local) Icons.Rounded.FolderOpen else Icons.Rounded.Inventory2, null) },
                            title = track.language,
                            supporting = track.title,
                            selected = state.selectedId == track.id,
                            loading = state.loadingId == track.id,
                            onClick = { onSelect(track) },
                        )
                    }
                }
                if (canSearchOnline) {
                    item { Header("YIFY Subtitles") }
                    when {
                        state.onlineLoading -> item {
                            Row(Modifier.fillMaxWidth().padding(24.dp), horizontalArrangement = Arrangement.Center) {
                                CircularProgressIndicator(Modifier.size(28.dp), strokeWidth = 3.dp)
                            }
                        }
                        state.onlineError != null -> item {
                            Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(state.onlineError, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                                TextButton(onClick = onRetryOnline) { Text("Retry") }
                            }
                        }
                        state.online.isEmpty() -> item {
                            Text("No subtitles found for this movie", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp))
                        }
                        else -> {
                            state.online.groupBy { it.language }.forEach { (language, tracks) ->
                                val showAll = expanded[language] == true
                                val visible = if (showAll) tracks else tracks.take(2)
                                items(visible, key = { it.id }) { track ->
                                    TrackRow(
                                        icon = { Icon(Icons.Rounded.CloudDownload, null) },
                                        title = language,
                                        supporting = track.title,
                                        selected = state.selectedId == track.id,
                                        loading = state.loadingId == track.id,
                                        rating = track.rating,
                                        onClick = { onSelect(track) },
                                    )
                                }
                                if (tracks.size > visible.size) {
                                    item(key = "more-$language") {
                                        TextButton(onClick = { expanded[language] = true }, modifier = Modifier.padding(start = 64.dp)) {
                                            Text("${tracks.size - visible.size} more in $language")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Header(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 24.dp, top = 16.dp, bottom = 4.dp),
    )
}

@Composable
private fun TrackRow(
    icon: @Composable () -> Unit,
    title: String,
    supporting: String?,
    selected: Boolean,
    loading: Boolean,
    onClick: () -> Unit,
    rating: Int? = null,
) {
    ListItem(
        headlineContent = { Text(title, fontWeight = if (selected) FontWeight.Bold else null) },
        supportingContent = supporting?.takeIf { it.isNotBlank() }?.let { { Text(it, maxLines = 1, overflow = TextOverflow.Ellipsis) } },
        leadingContent = icon,
        trailingContent = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (rating != null && rating != 0) {
                    Icon(Icons.Rounded.ThumbUp, null, Modifier.size(14.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("$rating", style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(start = 4.dp, end = 8.dp))
                }
                when {
                    loading -> CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                    selected -> Icon(Icons.Rounded.Check, "Selected", tint = MaterialTheme.colorScheme.primary)
                    else -> Spacer(Modifier.size(24.dp))
                }
            }
        },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        modifier = Modifier.clickable(onClick = onClick),
    )
}

private fun formatRate(bytesPerSecond: Long) = "${formatBytes(bytesPerSecond)}/s"

/** Remote seek in progress: how far it jumps and where it lands (the seek happens when the keys stop). */
@Composable
private fun SeekPreview(preview: Pair<Long, Long>?, durationMs: Long, modifier: Modifier = Modifier) {
    var last by remember { mutableStateOf(0L to 0L) }
    if (preview != null) last = preview
    AnimatedVisibility(visible = preview != null, enter = fadeIn(), exit = fadeOut(), modifier = modifier) {
        val (target, delta) = last
        Column(
            Modifier
                .background(Color.Black.copy(alpha = 0.72f), RoundedCornerShape(24.dp))
                .padding(horizontal = 28.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            val sign = if (delta < 0) "−" else "+"
            Text(
                "$sign${formatDuration(kotlin.math.abs(delta))}",
                color = Color(0xFF6AC045),
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
            )
            Text(
                if (durationMs > 0) "${formatDuration(target)} / ${formatDuration(durationMs)}" else formatDuration(target),
                color = Color.White.copy(alpha = 0.85f),
                style = MaterialTheme.typography.titleMedium,
            )
        }
    }
}

private fun formatBytes(bytes: Long): String = when {
    bytes >= 1L shl 30 -> String.format(Locale.US, "%.1f GB", bytes / (1L shl 30).toDouble())
    bytes >= 1L shl 20 -> String.format(Locale.US, "%.1f MB", bytes / (1L shl 20).toDouble())
    bytes >= 1L shl 10 -> String.format(Locale.US, "%.0f KB", bytes / (1L shl 10).toDouble())
    else -> "$bytes B"
}

private val VideoScale.icon: ImageVector
    get() = when (this) {
        VideoScale.FIT -> Icons.Rounded.FitScreen
        VideoScale.CROP -> Icons.Rounded.Crop
        VideoScale.STRETCH -> Icons.Rounded.AspectRatio
    }

/** Player top-bar button: a solid white circle when focused by the remote, so it's visible across a room. */
@Composable
private fun BarButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable (tint: Color) -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    IconButton(
        onClick = onClick,
        enabled = enabled,
        interactionSource = interaction,
        modifier = modifier.background(if (focused) Color.White else Color.Transparent, CircleShape),
    ) { content(if (focused) Color.Black else Color.White) }
}
