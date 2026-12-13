package com.ravi7mech.yify.stream

import android.content.Context
import android.system.Os
import android.util.Log
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.libtorrent4j.AddTorrentParams
import org.libtorrent4j.AlertListener
import org.libtorrent4j.Priority
import org.libtorrent4j.SessionManager
import org.libtorrent4j.SessionParams
import org.libtorrent4j.SettingsPack
import org.libtorrent4j.Sha1Hash
import org.libtorrent4j.TorrentFlags
import org.libtorrent4j.TorrentHandle
import org.libtorrent4j.TorrentInfo
import org.libtorrent4j.Vectors
import org.libtorrent4j.alerts.Alert
import org.libtorrent4j.alerts.AlertType
import org.libtorrent4j.alerts.SaveResumeDataAlert
import org.libtorrent4j.alerts.TorrentAlert
import org.libtorrent4j.swig.bitfield
import org.libtorrent4j.swig.error_code
import org.libtorrent4j.swig.int_bitfield_map
import org.libtorrent4j.swig.settings_pack
import org.libtorrent4j.swig.torrent_info
import org.libtorrent4j.swig.libtorrent
import java.io.File
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap

/** Progress reported while a magnet link is being resolved into a playable [TorrentStream]. */
sealed interface OpenProgress {
    data object Starting : OpenProgress
    data class FetchingMetadata(val peers: Int) : OpenProgress
}

/**
 * Owns the libtorrent session used for in-app streaming. The session starts lazily on the first
 * stream and stops again when the last one is closed, so DHT/peer traffic never runs in the
 * background while nothing is playing.
 *
 * Downloaded data is kept in `files/streams/<info-hash>/` so a stream can be resumed later. On close
 * libtorrent's resume data (including the torrent metadata) is written next to it, which lets a
 * resumed stream start without fetching metadata from peers or re-hashing what's already on disk.
 *
 * With [lowStorage] (TV), each stream keeps only a sliding window of the movie on disk (see
 * [StorageWindow]), nothing is uploaded to other peers, and the movie data is deleted on close; only the
 * small resume file (torrent metadata) is kept so reopening is quick.
 */
class TorrentEngine(context: Context, private val lowStorage: Boolean = false) {

    private val root = File(context.filesDir, "streams")
    private val session = SessionManager(false)
    private val lock = Any()
    /** Streams that are open or still opening; the session stops when this drops to zero. */
    private var users = 0
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val pendingResume = ConcurrentHashMap<String, CompletableDeferred<ByteArray?>>()
    /** The player and the background downloader can use the same torrent at once; it is shared and ref-counted. */
    private val hashLocks = ConcurrentHashMap<String, Mutex>()
    private val opened = HashMap<String, TorrentStream>()
    private val refs = HashMap<String, Int>()

    init {
        // Streams used to live in the cache and be deleted on close (pre-library builds).
        File(context.cacheDir, "stream").deleteRecursively()
        session.addListener(object : AlertListener {
            override fun types() = intArrayOf(AlertType.SAVE_RESUME_DATA.swig(), AlertType.SAVE_RESUME_DATA_FAILED.swig())

            override fun alert(alert: Alert<*>) {
                val hash = (alert as? TorrentAlert<*>)?.handle()?.infoHash()?.toHex() ?: return
                val bytes = (alert as? SaveResumeDataAlert)?.let { runCatching { AddTorrentParams.writeResumeDataBuf(it.params()) }.getOrNull() }
                pendingResume.remove(hash)?.complete(bytes)
            }
        })
    }

    fun dataDir(hash: String) = File(root, hash)
    private fun resumeFile(hash: String) = File(root, "$hash.resume")

    /**
     * Bytes actually stored for a stream. Partially downloaded files are sparse (their length is the
     * full movie size), so count allocated blocks instead of [File.length].
     */
    fun diskUsage(hash: String): Long = dataDir(hash).walkBottomUp().filter { it.isFile }.sumOf { file ->
        runCatching { Os.stat(file.path).st_blocks * 512 }.getOrDefault(file.length())
    }

    /** Info-hashes that have data on disk. */
    fun storedHashes(): Set<String> = root.listFiles().orEmpty().map { it.name.substringBefore('.') }.toSet()

    /** Deletes a stream's data. Must not be called while it is open. */
    fun delete(hash: String) {
        dataDir(hash).deleteRecursively()
        resumeFile(hash).delete()
    }

    private fun acquire(): Unit = synchronized(lock) {
        users++
        if (session.isRunning) return
        root.mkdirs()
        val pack = SettingsPack()
            .connectionsLimit(if (lowStorage) 60 else 200)
            .activeDownloads(4)
            .activeSeeds(0)
        val params = SessionParams(pack)
        if (lowStorage) {
            // Never upload: pieces deleted to save space must not be served to peers. Plain file I/O
            // instead of memory-mapping keeps RAM use low on TVs (and works on 32-bit).
            pack.setInteger(settings_pack.int_types.unchoke_slots_limit.swigValue(), 0)
            pack.setInteger(settings_pack.int_types.num_optimistic_unchoke_slots.swigValue(), 0)
            params.settings = pack
            params.setPosixDiskIO()
            // Movie data left behind by a crash; nothing is open yet.
            root.listFiles().orEmpty().filter { it.isDirectory }.forEach { it.deleteRecursively() }
        }
        session.start(params)
    }

    /** Whether [hash] is currently open (being played or downloaded). */
    fun isOpen(hash: String): Boolean = synchronized(lock) { hash in opened }

    suspend fun open(magnet: String, onProgress: (OpenProgress) -> Unit): TorrentStream = withContext(Dispatchers.IO) {
        val hash = infoHashHex(magnet) ?: throw IOException("Invalid magnet link")
        onProgress(OpenProgress.Starting)
        acquire()
        try {
            hashLocks.getOrPut(hash) { Mutex() }.withLock {
                val existing = synchronized(lock) {
                    opened[hash]?.also { refs[hash] = refs.getValue(hash) + 1 }
                }
                existing?.copyForNewUser() ?: openTorrent(magnet, hash, onProgress).also { stream ->
                    synchronized(lock) {
                        opened[hash] = stream
                        refs[hash] = 1
                    }
                }
            }
        } catch (e: Throwable) {
            withContext(NonCancellable) { releaseUser() }
            throw e
        }
    }

    private suspend fun openTorrent(magnet: String, hash: String, onProgress: (OpenProgress) -> Unit): TorrentStream = coroutineScope {
        val dir = dataDir(hash).apply { mkdirs() }

        var handle: TorrentHandle? = addFromResumeData(hash, dir)
        // Nothing is downloaded until we pick the video file once metadata arrives.
        if (handle == null) session.download(magnet, dir, TorrentFlags.DEFAULT_DONT_DOWNLOAD)

        try {
        val started = System.currentTimeMillis()
        while (true) {
            ensureActive()
            val h = handle ?: session.find(Sha1Hash.parseHex(hash))?.takeIf { it.isValid }
            handle = h
            if (h != null) {
                val status = h.status()
                if (status.hasMetadata()) break
                onProgress(OpenProgress.FetchingMetadata(status.numPeers()))
            }
            if (System.currentTimeMillis() - started > METADATA_TIMEOUT_MS) {
                throw IOException("Couldn't reach any peers for this torrent. Try a version with more seeds.")
            }
            delay(300)
        }

        val h = handle!!
        // torrentFile() points into the session's copy, which is freed when the torrent is removed or
        // re-added (low-storage restore); keep our own copy so the stream never reads freed memory.
        val info = h.torrentFile()?.let { TorrentInfo(torrent_info(it.swig())) }
            ?: throw IOException("Torrent metadata unavailable")
        val files = info.files()
        val indices = 0 until files.numFiles()
        val video = indices
            .filter { files.fileName(it).substringAfterLast('.').lowercase() in VIDEO_EXTENSIONS }
            .maxByOrNull { files.fileSize(it) }
            ?: throw IOException("This torrent doesn't contain a playable video file")
        val subtitles = indices.filter { files.fileName(it).substringAfterLast('.').lowercase() in SUBTITLE_EXTENSIONS }

        // Subtitles are tiny, so fetch them first; everything else that isn't the movie is skipped.
        val priorities = Array(files.numFiles()) { i ->
            when (i) {
                video -> Priority.DEFAULT
                in subtitles -> Priority.TOP_PRIORITY
                else -> Priority.IGNORE
            }
        }
        h.prioritizeFiles(priorities)
        h.setFlags(TorrentFlags.SEQUENTIAL_DOWNLOAD)
        h.resume()

        val window = if (lowStorage) storageWindow(dir, priorities) else null
        val stream = TorrentStream(SharedTorrent(h), info, video, subtitles, dir, hash, window)
        stream.prefetchContainerEdges()
        Log.i(TAG, "Streaming ${files.fileName(video)} (${files.fileSize(video)} bytes, ${info.numPieces()} pieces)")
        stream
        } catch (e: Throwable) {
            // Cancelled (user left) or failed before the stream was handed out. Any data stays on
            // disk; StreamLibrary removes folders that never became a library entry.
            withContext(NonCancellable) {
                (handle ?: session.find(Sha1Hash.parseHex(hash)))?.let { detach(it, hash) }
            }
            throw e
        }
    }

    /** Splits the free space (minus a reserve for the system) into the stream's look-ahead and look-behind. */
    private fun storageWindow(dir: File, filePriorities: Array<Priority>): StorageWindow {
        val free = dir.usableSpace
        val budget = (free - STORAGE_RESERVE_BYTES).coerceAtMost(MAX_WINDOW_BYTES)
        if (budget < MIN_WINDOW_BYTES) {
            throw IOException(
                "Not enough free storage to stream: about ${(STORAGE_RESERVE_BYTES + MIN_WINDOW_BYTES) shr 20} MB is needed, " +
                    "${free shr 20} MB is free",
            )
        }
        Log.i(TAG, "Low-storage streaming with a ${budget shr 20} MB window (${free shr 20} MB free)")
        return StorageWindow(
            aheadBytes = budget * 4 / 5,
            behindBytes = budget / 5,
            restore = { stream -> restoreEvicted(stream, filePriorities) },
        )
    }

    /**
     * Re-adds a torrent with the evicted pieces marked as missing, so libtorrent downloads them again.
     * Called from the player's loader thread after seeking back into data that was deleted.
     */
    private fun restoreEvicted(stream: TorrentStream, filePriorities: Array<Priority>): TorrentHandle = runBlocking(Dispatchers.IO) {
        val old = stream.handle
        val bytes = saveResumeData(old, stream.hash) ?: throw IOException("Couldn't restart the stream")
        session.remove(old)
        val ec = error_code()
        val params = libtorrent.read_resume_data_ex(Vectors.bytes2byte_vector(bytes), ec)
        if (ec.value() != 0) throw IOException(ec.message())
        val have = params.get_have_pieces()
        val verified = params.get_verified_pieces()
        for (piece in stream.evictedPieces) {
            if (piece < have.size()) have.clear_bit(piece)
            if (piece < verified.size()) verified.clear_bit(piece)
        }
        params.set_have_pieces(have)
        params.set_verified_pieces(verified)
        params.save_path = stream.dir.absolutePath
        val ec2 = error_code()
        val swigHandle = session.swig().add_torrent(params, ec2)
        if (ec2.value() != 0 || !swigHandle.is_valid) throw IOException(ec2.message())
        TorrentHandle(swigHandle).apply {
            prioritizeFiles(filePriorities)
            setFlags(TorrentFlags.SEQUENTIAL_DOWNLOAD)
            resume()
        }.also { Log.i(TAG, "Re-added ${stream.hash} to fetch ${stream.evictedPieces.size} evicted pieces again") }
    }

    /** Re-adds a previously streamed torrent from its saved resume data; null if there is none. */
    private fun addFromResumeData(hash: String, dir: File): TorrentHandle? {
        val file = resumeFile(hash).takeIf { it.isFile } ?: return null
        return runCatching {
            val ec = error_code()
            val params = libtorrent.read_resume_data_ex(Vectors.bytes2byte_vector(file.readBytes()), ec)
            check(ec.value() == 0) { ec.message() }
            params.save_path = dir.absolutePath
            val ec2 = error_code()
            val h = session.swig().add_torrent(params, ec2)
            check(ec2.value() == 0 && h.is_valid) { ec2.message() }
            TorrentHandle(h)
        }.onFailure { Log.w(TAG, "Ignoring unusable resume data for $hash", it) }.getOrNull()
    }

    /** Fire-and-forget [close] for callers whose own scope is already gone (e.g. ViewModel.onCleared). */
    fun release(stream: TorrentStream) {
        scope.launch { close(stream) }
    }

    /**
     * Releases [stream]. The torrent is stopped (keeping its data for later) once nobody else is using it,
     * and the session shuts down when nothing at all is open.
     */
    suspend fun close(stream: TorrentStream) = withContext(Dispatchers.IO + NonCancellable) {
        if (stream.closed) return@withContext
        stream.closed = true
        hashLocks.getOrPut(stream.hash) { Mutex() }.withLock {
            val last = synchronized(lock) {
                val left = refs.getValue(stream.hash) - 1
                refs[stream.hash] = left
                left <= 0
            }
            if (last) {
                // Still reported as open until the resume data is written, so delete() can't race it.
                detach(stream.handle, stream.hash)
                synchronized(lock) {
                    refs.remove(stream.hash)
                    opened.remove(stream.hash)
                }
            }
        }
        releaseUser()
    }

    /**
     * Saves resume data, then removes the torrent from the session. Normally the files are kept for
     * later; in low-storage mode they are deleted and only the torrent metadata is kept.
     */
    private suspend fun detach(handle: TorrentHandle, hash: String) {
        if (!handle.isValid) return
        if (handle.status().hasMetadata()) {
            saveResumeData(handle, hash)?.let { bytes ->
                resumeFile(hash).writeBytes(if (lowStorage) withoutPieces(bytes) ?: return@let else bytes)
            }
        }
        runCatching { session.remove(handle) }
        if (lowStorage) dataDir(hash).deleteRecursively()
    }

    private suspend fun saveResumeData(handle: TorrentHandle, hash: String): ByteArray? {
        val result = CompletableDeferred<ByteArray?>()
        pendingResume[hash] = result
        runCatching { handle.pause(); handle.saveResumeData(TorrentHandle.SAVE_INFO_DICT) }
            .onFailure { pendingResume.remove(hash); result.complete(null) }
        return withTimeoutOrNull(5_000) { result.await() }.also { pendingResume.remove(hash) }
    }

    /** Resume data with every piece marked as missing (the data itself is about to be deleted). */
    private fun withoutPieces(bytes: ByteArray): ByteArray? = runCatching {
        val ec = error_code()
        val params = libtorrent.read_resume_data_ex(Vectors.bytes2byte_vector(bytes), ec)
        check(ec.value() == 0) { ec.message() }
        params.set_have_pieces(bitfield())
        params.set_verified_pieces(bitfield())
        params.set_unfinished_pieces(int_bitfield_map())
        Vectors.byte_vector2bytes(libtorrent.write_resume_data_buf_ex(params))
    }.onFailure { Log.w(TAG, "Couldn't strip resume data", it) }.getOrNull()

    private fun releaseUser(): Unit = synchronized(lock) {
        users--
        if (users <= 0 && session.isRunning) session.stop()
    }

    companion object {
        private const val TAG = "TorrentEngine"
        private const val METADATA_TIMEOUT_MS = 90_000L
        /** Low-storage mode leaves this much free for the system and other apps. */
        private const val STORAGE_RESERVE_BYTES = 120L shl 20
        private const val MIN_WINDOW_BYTES = 40L shl 20
        private const val MAX_WINDOW_BYTES = 300L shl 20
        private val VIDEO_EXTENSIONS = setOf("mp4", "m4v", "mkv", "webm", "mov", "avi")
        val SUBTITLE_EXTENSIONS = setOf("srt", "vtt", "ass", "ssa")

        private val BTIH = Regex("xt=urn:btih:([^&]+)", RegexOption.IGNORE_CASE)

        /** Returns the 40-char hex info-hash for a magnet link (hex or base32 form). */
        fun infoHashHex(magnet: String): String? {
            val raw = BTIH.find(magnet)?.groupValues?.get(1) ?: return null
            return when (raw.length) {
                40 -> raw.lowercase().takeIf { s -> s.all { it in '0'..'9' || it in 'a'..'f' } }
                32 -> base32ToHex(raw.uppercase())
                else -> null
            }
        }

        private fun base32ToHex(s: String): String? {
            val alphabet = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567"
            var buffer = 0L
            var bits = 0
            val out = StringBuilder()
            for (c in s) {
                val v = alphabet.indexOf(c).takeIf { it >= 0 } ?: return null
                buffer = (buffer shl 5) or v.toLong()
                bits += 5
                if (bits >= 8) {
                    bits -= 8
                    out.append("%02x".format(((buffer shr bits) and 0xFF).toInt()))
                }
            }
            return out.toString().takeIf { it.length == 40 }
        }
    }
}
