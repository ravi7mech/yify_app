package com.ravi7mech.yify.ui.player

import android.content.Context
import android.net.Uri
import androidx.annotation.OptIn
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import com.ravi7mech.yify.DeviceProfile
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import com.ravi7mech.yify.stream.LoadedSubtitle
import com.ravi7mech.yify.stream.OpenProgress
import com.ravi7mech.yify.stream.StreamItem
import com.ravi7mech.yify.stream.StreamLibrary
import com.ravi7mech.yify.stream.StreamStats
import com.ravi7mech.yify.stream.SubtitleRepository
import com.ravi7mech.yify.stream.SubtitleTrack
import com.ravi7mech.yify.stream.TorrentDataSource
import com.ravi7mech.yify.stream.TorrentEngine
import com.ravi7mech.yify.stream.TorrentStream
import com.ravi7mech.yify.ui.navigation.PlayerRoute
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

sealed interface StreamPhase {
    data object Starting : StreamPhase
    data class FindingPeers(val peers: Int) : StreamPhase
    data object Ready : StreamPhase
    data class Failed(val message: String) : StreamPhase
}

data class SubtitleUiState(
    val inTorrent: List<SubtitleTrack> = emptyList(),
    val online: List<SubtitleTrack> = emptyList(),
    val onlineLoading: Boolean = false,
    val onlineError: String? = null,
    val local: List<SubtitleTrack> = emptyList(),
    val selectedId: String? = null,
    val loadingId: String? = null,
    val sizeScale: Float = 1f,
)

data class PlayerUiState(
    val phase: StreamPhase = StreamPhase.Starting,
    val buffering: Boolean = true,
    /** False until the first video frame is shown; the full status card is used until then. */
    val started: Boolean = false,
    val stats: StreamStats? = null,
    val fileName: String = "",
    val subtitles: SubtitleUiState = SubtitleUiState(),
    val message: String? = null,
)

@OptIn(UnstableApi::class)
class PlayerViewModel(
    context: Context,
    private val engine: TorrentEngine,
    private val subtitleRepo: SubtitleRepository,
    private val library: StreamLibrary,
    private val route: PlayerRoute,
) : ViewModel() {

    private val _state = MutableStateFlow(PlayerUiState())
    val state: StateFlow<PlayerUiState> = _state.asStateFlow()

    val player: ExoPlayer = ExoPlayer.Builder(context).apply {
        // Even 10 s steps for the skip buttons, matching the remote's left/right.
        setSeekBackIncrementMs(10_000)
        setSeekForwardIncrementMs(10_000)
        if (DeviceProfile.isTv(context)) {
            // TVs have little RAM: cap the in-memory buffer (the torrent itself buffers further ahead on disk).
            setLoadControl(
                DefaultLoadControl.Builder()
                    .setBufferDurationsMs(15_000, 30_000, 2_500, 5_000)
                    .setTargetBufferBytes(24 * 1024 * 1024)
                    .setPrioritizeTimeOverSizeThresholds(false)
                    .build(),
            )
        }
    }.build()

    private val appContext = context.applicationContext
    private var stream: TorrentStream? = null
    private var mediaSourceFactory: DefaultMediaSourceFactory? = null
    private var baseItem: MediaItem? = null
    private var openJob: Job? = null
    private var statsJob: Job? = null
    private var onlineSearched = false
    private val loaded = mutableMapOf<String, LoadedSubtitle>()
    /** Subtitle id to auto-select once the player exposes its text track. */
    private var pendingSubtitleId: String? = null
    /** Library progress: playing time not yet written, and when it was last written. */
    private var unsavedWatchMs = 0L
    private var lastSaveAt = 0L

    init {
        player.addListener(object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                _state.update { it.copy(buffering = playbackState == Player.STATE_BUFFERING) }
            }

            override fun onPlayerError(error: PlaybackException) {
                _state.update { it.copy(phase = StreamPhase.Failed(error.message ?: "Playback failed (${error.errorCodeName})")) }
            }

            override fun onRenderedFirstFrame() {
                _state.update { it.copy(started = true) }
            }

            override fun onTracksChanged(tracks: Tracks) = applyPendingSubtitle(tracks)

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                if (!isPlaying) saveProgress()
            }
        })
        open()
    }

    fun retry() {
        _state.update { it.copy(phase = StreamPhase.Starting, started = false) }
        val old = stream
        stream = null
        if (old != null) engine.release(old)
        open()
    }

    private fun open() {
        openJob?.cancel()
        openJob = viewModelScope.launch {
            val s = try {
                engine.open(route.magnet) { progress ->
                    _state.update {
                        it.copy(
                            phase = when (progress) {
                                OpenProgress.Starting -> StreamPhase.Starting
                                is OpenProgress.FetchingMetadata -> StreamPhase.FindingPeers(progress.peers)
                            },
                        )
                    }
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(phase = StreamPhase.Failed(e.message ?: "Couldn't start the stream")) }
                return@launch
            }
            stream = s
            val entry = library.onOpened(route, s)
            mediaSourceFactory = DefaultMediaSourceFactory(DefaultDataSource.Factory(appContext, TorrentDataSource.Factory(s)))
            baseItem = MediaItem.Builder()
                .setUri(Uri.Builder().scheme(TorrentDataSource.SCHEME).authority("stream").appendPath(s.fileName).build())
                .build()
            _state.update {
                it.copy(
                    phase = StreamPhase.Ready,
                    fileName = s.fileName,
                    subtitles = it.subtitles.copy(inTorrent = subtitleRepo.inTorrent(s)),
                )
            }
            val resumeAt = entry.positionMs.takeIf {
                !route.fromStart && it > 10_000 &&
                    (entry.durationMs <= 0 || it < entry.durationMs - StreamItem.FINISHED_MARGIN_MS)
            } ?: 0L
            setMedia(startPositionMs = resumeAt)
            player.playWhenReady = true
            if (resumeAt > 0) message("Resuming from ${formatDuration(resumeAt)}")
            startStats(s)
            library.subtitleOf(entry)?.let { track ->
                if (track.source is SubtitleTrack.Source.Local) {
                    _state.update { it.copy(subtitles = it.subtitles.copy(local = it.subtitles.local + track)) }
                }
                selectSubtitle(track, announce = false)
            }
        }
    }

    /** Writes position, download progress and newly watched time to the stream library. */
    private fun saveProgress() {
        val s = stream ?: return
        val duration = player.duration.takeIf { it != C.TIME_UNSET && it > 0 } ?: 0L
        // Before the first frame the position is just the (resume) start point; don't overwrite with 0.
        if (!_state.value.started) return
        val downloaded = _state.value.stats?.downloadedBytes ?: 0L
        library.saveProgress(s.hash, player.currentPosition, duration, downloaded, unsavedWatchMs)
        unsavedWatchMs = 0
        lastSaveAt = System.currentTimeMillis()
    }

    private fun setMedia(startPositionMs: Long) {
        val factory = mediaSourceFactory ?: return
        val base = baseItem ?: return
        val selected = _state.value.subtitles.selectedId?.let { loaded[it] }
        val item = base.buildUpon()
            .setSubtitleConfigurations(
                listOfNotNull(selected).map { sub ->
                    MediaItem.SubtitleConfiguration.Builder(Uri.fromFile(sub.file))
                        .setId(sub.track.id)
                        .setMimeType(sub.mimeType)
                        .setLanguage(sub.track.languageCode)
                        .setLabel(sub.track.language)
                        .setSelectionFlags(C.SELECTION_FLAG_DEFAULT)
                        .build()
                },
            )
            .build()
        player.setMediaSource(factory.createMediaSource(item), startPositionMs)
        player.prepare()
    }

    private fun startStats(s: TorrentStream) {
        statsJob?.cancel()
        statsJob = viewModelScope.launch {
            var tick = System.currentTimeMillis()
            while (isActive && stream === s) {
                val stats = withContext(Dispatchers.IO) { runCatching { s.stats() }.getOrNull() }
                _state.update { it.copy(stats = stats) }
                delay(1000)
                val now = System.currentTimeMillis()
                if (player.isPlaying) unsavedWatchMs += now - tick
                tick = now
                if (now - lastSaveAt >= SAVE_INTERVAL_MS) saveProgress()
            }
        }
    }

    // region Subtitles

    fun searchOnlineSubtitles(force: Boolean = false) {
        if (route.imdbCode.isBlank() || (onlineSearched && !force)) return
        onlineSearched = true
        _state.update { it.copy(subtitles = it.subtitles.copy(onlineLoading = true, onlineError = null)) }
        viewModelScope.launch {
            val result = runCatching { subtitleRepo.searchOnline(route.imdbCode) }
            _state.update {
                it.copy(
                    subtitles = it.subtitles.copy(
                        onlineLoading = false,
                        online = result.getOrDefault(it.subtitles.online),
                        onlineError = result.exceptionOrNull()?.let { e -> e.message ?: "Couldn't load subtitles" },
                    ),
                )
            }
        }
    }

    val canSearchOnline: Boolean get() = route.imdbCode.isNotBlank()

    fun addLocalSubtitle(uri: Uri) {
        val track = runCatching { subtitleRepo.local(uri) }.getOrElse {
            message("Couldn't open that file")
            return
        }
        // Keep access to the file so the subtitle can be restored when this stream is resumed.
        runCatching {
            appContext.contentResolver.takePersistableUriPermission(uri, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        _state.update { it.copy(subtitles = it.subtitles.copy(local = it.subtitles.local + track)) }
        selectSubtitle(track)
    }

    fun selectSubtitle(track: SubtitleTrack?, announce: Boolean = true) {
        if (track == null) {
            stream?.let { library.saveSubtitle(it.hash, null) }
            pendingSubtitleId = null
            _state.update { it.copy(subtitles = it.subtitles.copy(selectedId = null, loadingId = null)) }
            player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
                .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
                .build()
            return
        }
        _state.update { it.copy(subtitles = it.subtitles.copy(loadingId = track.id)) }
        viewModelScope.launch {
            val sub = loaded[track.id] ?: runCatching { subtitleRepo.load(track, stream) }
                .onFailure { e ->
                    _state.update { it.copy(subtitles = it.subtitles.copy(loadingId = null)) }
                    message(e.message ?: "Couldn't load subtitle")
                }
                .getOrNull() ?: return@launch
            loaded[track.id] = sub
            _state.update { it.copy(subtitles = it.subtitles.copy(selectedId = track.id, loadingId = null)) }
            stream?.let { library.saveSubtitle(it.hash, track) }
            pendingSubtitleId = track.id
            player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
                .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                .build()
            // Sideloaded subtitles are part of the MediaItem, so re-prepare at the current position.
            val wasPlaying = player.playWhenReady
            setMedia(startPositionMs = player.currentPosition)
            player.playWhenReady = wasPlaying
            if (announce) message("Subtitles: ${track.language}")
        }
    }

    private fun applyPendingSubtitle(tracks: Tracks) {
        val id = pendingSubtitleId ?: return
        for (group in tracks.groups) {
            if (group.type != C.TRACK_TYPE_TEXT) continue
            for (i in 0 until group.length) {
                // Merged media periods prefix format ids with "<index>:".
                if (group.getTrackFormat(i).id?.endsWith(id) == true) {
                    player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
                        .setOverrideForType(TrackSelectionOverride(group.mediaTrackGroup, i))
                        .build()
                    pendingSubtitleId = null
                    return
                }
            }
        }
    }

    fun setSubtitleSize(scale: Float) {
        _state.update { it.copy(subtitles = it.subtitles.copy(sizeScale = scale)) }
    }

    // endregion

    fun message(text: String) = _state.update { it.copy(message = text) }

    fun messageShown() = _state.update { it.copy(message = null) }

    override fun onCleared() {
        saveProgress()
        player.release()
        openJob?.cancel()
        stream?.let(engine::release)
        stream = null
    }
}

private const val SAVE_INTERVAL_MS = 5_000L

internal fun formatDuration(ms: Long): String {
    val total = ms / 1000
    val h = total / 3600
    val m = (total % 3600) / 60
    val sec = total % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, sec) else "%d:%02d".format(m, sec)
}
