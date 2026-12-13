package com.ravi7mech.yify.stream

import com.ravi7mech.yify.data.local.StreamDao
import com.ravi7mech.yify.data.local.StreamEntity
import com.ravi7mech.yify.ui.navigation.PlayerRoute
import android.content.Context
import com.ravi7mech.yify.data.SettingsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json

/** Live state of a background ("Stream later") download. */
data class DownloadProgress(val stats: StreamStats?, val connecting: Boolean)

/** A library entry plus how much space its data currently takes on disk. */
data class StreamItem(val entity: StreamEntity, val diskBytes: Long) {
    val downloadComplete: Boolean get() = entity.fileSize > 0 && entity.downloadedBytes >= entity.fileSize
    val watchedFraction: Float
        get() = if (entity.durationMs > 0) (entity.positionMs.toFloat() / entity.durationMs).coerceIn(0f, 1f) else 0f
    val downloadedFraction: Float
        get() = if (entity.fileSize > 0) (entity.downloadedBytes.toFloat() / entity.fileSize).coerceIn(0f, 1f) else 0f
    val finished: Boolean get() = entity.durationMs > 0 && entity.positionMs >= entity.durationMs - FINISHED_MARGIN_MS

    companion object {
        /** Within the last two minutes (end credits) counts as watched. */
        const val FINISHED_MARGIN_MS = 120_000L
    }
}

/**
 * Local record of everything streamed: where playback stopped, how much has been downloaded and
 * watched, and the subtitle in use. The torrent data itself is owned by [TorrentEngine].
 */
class StreamLibrary(
    private val context: Context,
    private val dao: StreamDao,
    private val engine: TorrentEngine,
    private val json: Json,
    settings: SettingsRepository,
    network: NetworkMonitor,
) {

    /** Writes outlive the player's ViewModel, so the final position is saved even after it's cleared. */
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val items: StateFlow<List<StreamItem>> = dao.observeAll()
        .map { list -> list.map { StreamItem(it, engine.diskUsage(it.hash)) } }
        .flowOn(Dispatchers.IO)
        .stateIn(scope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Hash → progress of downloads the background service is working on right now. */
    val liveDownloads = MutableStateFlow<Map<String, DownloadProgress>>(emptyMap())

    /** Hash → error of background downloads that failed; they aren't retried until [download] is called again. */
    val downloadErrors = MutableStateFlow<Map<String, String>>(emptyMap())

    /** False while "Wi-Fi only" is on and the device is on a metered (mobile) network. */
    val downloadsAllowed: StateFlow<Boolean> = combine(settings.settings.map { it.downloadWifiOnly }, network.unmetered) { wifiOnly, unmetered ->
        !wifiOnly || unmetered
    }.stateIn(scope, SharingStarted.Eagerly, true)

    /** Info-hash → entry, for "Resume" badges on the download sheet. */
    val byHash: Flow<Map<String, StreamEntity>> = dao.observeAll().map { list -> list.associateBy { it.hash } }

    init {
        // Drop data for torrents that were opened but never made it into the library (failed / cancelled).
        scope.launch {
            val known = dao.hashes().toSet()
            engine.storedHashes().filter { it !in known }.forEach(engine::delete)
        }
    }

    suspend fun get(hash: String): StreamEntity? = dao.get(hash)

    /** Creates or refreshes the entry once a stream has opened; returns the stored state. */
    suspend fun onOpened(route: PlayerRoute, stream: TorrentStream): StreamEntity = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val existing = dao.get(stream.hash)
        val entity = (existing ?: StreamEntity(
            hash = stream.hash,
            magnet = route.magnet,
            title = route.title,
            details = route.subtitle,
            imdbCode = route.imdbCode,
            poster = route.poster,
            movieId = route.movieId,
            fileName = stream.fileName,
            fileSize = stream.fileSize,
            createdAt = now,
            updatedAt = now,
        )).copy(fileName = stream.fileName, fileSize = stream.fileSize, updatedAt = now)
        dao.upsert(entity)
        entity
    }

    /**
     * "Stream later": adds the stream (if new) and has [DownloadService] fetch the whole movie in the
     * background. [approxSize] is the advertised size, used until the torrent metadata is known.
     */
    suspend fun download(route: PlayerRoute, approxSize: Long) = withContext(Dispatchers.IO) {
        val hash = TorrentEngine.infoHashHex(route.magnet) ?: return@withContext
        val existing = dao.get(hash)
        if (existing == null) {
            val now = System.currentTimeMillis()
            dao.upsert(
                StreamEntity(
                    hash = hash,
                    magnet = route.magnet,
                    title = route.title,
                    details = route.subtitle,
                    imdbCode = route.imdbCode,
                    poster = route.poster,
                    movieId = route.movieId,
                    fileName = "",
                    fileSize = approxSize,
                    offline = true,
                    createdAt = now,
                    updatedAt = now,
                ),
            )
        } else {
            dao.setOffline(hash, true)
        }
        downloadErrors.update { it - hash }
        DownloadService.start(context)
    }

    /** Stops a background download; what's already downloaded is kept for streaming. */
    suspend fun cancelDownload(hash: String) = dao.setOffline(hash, false)

    suspend fun nextPendingDownload(): StreamEntity? =
        dao.pendingDownloads().firstOrNull { it.hash !in downloadErrors.value }

    suspend fun pendingCount(): Int = dao.pendingDownloads().count { it.hash !in downloadErrors.value }

    suspend fun hasPendingDownloads(): Boolean = nextPendingDownload() != null

    fun observe(hash: String): Flow<StreamEntity?> = dao.observe(hash)

    suspend fun saveDownload(hash: String, stream: TorrentStream, downloadedBytes: Long) =
        dao.updateDownload(hash, downloadedBytes, stream.fileName, stream.fileSize)

    fun saveProgress(hash: String, positionMs: Long, durationMs: Long, downloadedBytes: Long, watchedDeltaMs: Long) {
        scope.launch {
            dao.updateProgress(hash, positionMs, durationMs, downloadedBytes, watchedDeltaMs, System.currentTimeMillis())
        }
    }

    fun saveSubtitle(hash: String, track: SubtitleTrack?) {
        scope.launch { dao.updateSubtitle(hash, track?.let { json.encodeToString(SubtitleTrack.serializer(), it) }) }
    }

    fun subtitleOf(entity: StreamEntity): SubtitleTrack? =
        entity.subtitleJson?.let { runCatching { json.decodeFromString(SubtitleTrack.serializer(), it) }.getOrNull() }

    /** Removes the entry and frees its storage. */
    suspend fun delete(hash: String) = withContext(Dispatchers.IO) {
        dao.delete(hash)
        // A background download notices the entry is gone and stops; wait for it to let go of the files.
        withTimeoutOrNull(10_000) { while (engine.isOpen(hash)) delay(100) }
        engine.delete(hash)
        downloadErrors.update { it - hash }
    }

    fun routeFor(entity: StreamEntity, fromStart: Boolean = false) = PlayerRoute(
        magnet = entity.magnet,
        title = entity.title,
        subtitle = entity.details,
        imdbCode = entity.imdbCode,
        poster = entity.poster,
        movieId = entity.movieId,
        fromStart = fromStart,
    )
}
