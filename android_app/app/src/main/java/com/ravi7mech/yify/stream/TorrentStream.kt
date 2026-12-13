package com.ravi7mech.yify.stream

import org.libtorrent4j.Priority
import org.libtorrent4j.TorrentHandle
import org.libtorrent4j.TorrentInfo
import java.io.File
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import java.io.InterruptedIOException

data class StreamStats(
    val peers: Int,
    val downloadRate: Long,
    /** Fraction of the video file downloaded so far, 0..1. */
    val progress: Float,
    val downloadedBytes: Long,
)

/**
 * Disk limit for a stream on low-storage devices: only pieces within [behindBytes] before and
 * [aheadBytes] after the read position are downloaded and kept; pieces that fall out of that window
 * are deleted from the file. [restore] re-adds the torrent so evicted pieces can be fetched again.
 */
internal class StorageWindow(val aheadBytes: Long, val behindBytes: Long, val restore: (TorrentStream) -> TorrentHandle)

/** Torrent state shared by every user of one torrent (see [TorrentStream.copyForNewUser]). */
internal class SharedTorrent(@Volatile var handle: TorrentHandle) {
    /** Pieces libtorrent believes it has but whose data was deleted to save space. */
    val evicted: MutableSet<Int> = ConcurrentHashMap.newKeySet()
    @Volatile var windowStart = -1
    @Volatile var storageFull = false
}

/** A single video file inside a torrent that is being downloaded in playback order. */
class TorrentStream internal constructor(
    private val shared: SharedTorrent,
    private val info: TorrentInfo,
    val fileIndex: Int,
    val subtitleIndices: List<Int>,
    val dir: File,
    val hash: String,
    private val storage: StorageWindow?,
) {
    val handle: TorrentHandle get() = shared.handle
    internal val evictedPieces: Set<Int> get() = shared.evicted
    private val files = info.files()
    private val pieceLength = info.pieceLength().toLong()
    private val fileOffset = files.fileOffset(fileIndex)
    private val firstPiece = files.pieceIndexAtFile(fileIndex)
    private val lastPiece = files.lastPieceIndexAtFile(fileIndex)
    private val window = (READAHEAD_BYTES / pieceLength).toInt().coerceIn(4, 64)

    val fileName: String = files.fileName(fileIndex)
    val fileSize: Long = files.fileSize(fileIndex)
    val file: File = File(dir, files.filePath(fileIndex))

    @Volatile internal var closed = false

    /** Another view of the same torrent with its own read focus and closed state. */
    internal fun copyForNewUser() = TorrentStream(shared, info, fileIndex, subtitleIndices, dir, hash, storage)
    @Volatile private var focusedPiece = -1

    fun subtitleName(index: Int): String = files.fileName(index)
    fun subtitleFile(index: Int): File = File(dir, files.filePath(index))
    fun isFileComplete(index: Int): Boolean = runCatching {
        handle.fileProgress(TorrentHandle.PIECE_GRANULARITY)[index] >= files.fileSize(index)
    }.getOrDefault(false)

    internal fun pieceAt(position: Long) = ((fileOffset + position) / pieceLength).toInt().coerceIn(firstPiece, lastPiece)

    /** Bytes from [position] to the end of the piece that contains it (capped at end of file). */
    internal fun bytesLeftInPiece(position: Long): Long {
        val pieceEnd = (pieceAt(position) + 1) * pieceLength - fileOffset
        return minOf(pieceEnd, fileSize) - position
    }

    internal fun have(piece: Int) = piece !in shared.evicted && handle.havePiece(piece)

    /** Asks libtorrent to fetch the pieces right after [position] first, nearest ones most urgently. */
    internal fun focus(position: Long) {
        val first = pieceAt(position)
        if (first == focusedPiece) return
        focusedPiece = first
        if (storage != null) slideWindow(first)
        val handle = handle
        handle.clearPieceDeadlines()
        val last = minOf(lastPiece, first + window)
        for ((i, piece) in (first..last).withIndex()) {
            if (!handle.havePiece(piece)) handle.setPieceDeadline(piece, 200 + i * 250)
        }
    }

    /** Blocks the (player loader) thread until [piece] is downloaded and verified. */
    internal fun await(piece: Int) {
        if (storage != null && piece in shared.evicted) {
            // Seeking back into data that was deleted: let libtorrent know so it downloads it again.
            synchronized(shared) {
                if (piece in shared.evicted) {
                    shared.handle = storage.restore(this)
                    shared.evicted.clear()
                    shared.windowStart = -1
                }
            }
            focusedPiece = -1
            focus((piece.toLong() * pieceLength - fileOffset).coerceAtLeast(0))
        }
        while (!handle.havePiece(piece)) {
            if (closed) throw InterruptedIOException("Stream closed")
            if (shared.storageFull) throw IOException("Not enough free storage on this device to keep streaming")
            try {
                Thread.sleep(50)
            } catch (e: InterruptedException) {
                Thread.currentThread().interrupt()
                throw InterruptedIOException("Read cancelled")
            }
        }
    }

    private val edgePieces: Set<Int> =
        listOf(firstPiece, firstPiece + 1, lastPiece - 1, lastPiece).filter { it in firstPiece..lastPiece }.toSet()

    /**
     * Low-storage mode: only download pieces near [readPiece] and delete pieces that have fallen out
     * of the window. Runs on the player's loader thread whenever the read position changes piece.
     */
    private fun slideWindow(readPiece: Int) {
        val window = storage ?: return
        // The whole movie fits in the budget: nothing needs to be limited or deleted.
        if (fileSize <= window.aheadBytes + window.behindBytes) return
        val behind = (window.behindBytes / pieceLength).toInt().coerceAtLeast(2)
        val ahead = (window.aheadBytes / pieceLength).toInt().coerceAtLeast(4)
        val step = (ahead / 8).coerceAtLeast(1)
        synchronized(shared) {
            val start = shared.windowStart
            if (start >= 0 && readPiece in start until start + step) return
            shared.windowStart = readPiece
            val lo = (readPiece - behind).coerceAtLeast(firstPiece)
            val hi = (readPiece + ahead).coerceAtMost(lastPiece)
            val handle = shared.handle
            val subtitlePieces = subtitleIndices.flatMap { files.pieceIndexAtFile(it)..files.lastPieceIndexAtFile(it) }.toSet()
            val priorities = Array(info.numPieces()) { p ->
                when {
                    p in subtitlePieces -> Priority.TOP_PRIORITY
                    p in edgePieces || p in lo..hi -> Priority.DEFAULT
                    else -> Priority.IGNORE
                }
            }
            if (shared.storageFull) priorities.fill(Priority.IGNORE)
            handle.prioritizePieces(priorities)

            // Delete finished pieces outside the window (only the part that belongs to the video file).
            val ranges = mutableListOf<LongRange>()
            val dropped = mutableListOf<Int>()
            for (p in firstPiece..lastPiece) {
                if (p in lo..hi || p in edgePieces || p in shared.evicted || !handle.havePiece(p)) continue
                val start = maxOf(p * pieceLength, fileOffset) - fileOffset
                val end = minOf((p + 1) * pieceLength, fileOffset + fileSize) - fileOffset
                if (end <= start) continue
                val last = ranges.lastOrNull()
                if (last != null && last.last + 1 == start) ranges[ranges.size - 1] = last.first until end else ranges += start until end
                dropped += p
            }
            if (SparseFiles.punchHoles(file, ranges)) {
                shared.evicted += dropped
            } else if (dir.usableSpace < MIN_FREE_BYTES) {
                // No hole punching on this filesystem: stop before the disk fills up instead.
                shared.storageFull = true
            }
        }
    }

    /** Video containers keep their index at the start (and for some MP4/MKV files, the end). */
    internal fun prefetchContainerEdges() {
        listOf(firstPiece, firstPiece + 1, lastPiece - 1, lastPiece)
            .filter { it in firstPiece..lastPiece }
            .distinct()
            .forEachIndexed { i, piece -> handle.setPieceDeadline(piece, 100 + i * 100) }
    }

    fun isComplete(): Boolean = isFileComplete(fileIndex)

    fun stats(): StreamStats {
        val status = handle.status()
        val done = runCatching { handle.fileProgress(TorrentHandle.PIECE_GRANULARITY)[fileIndex] }.getOrDefault(0L)
        return StreamStats(
            peers = status.numPeers(),
            downloadRate = status.downloadPayloadRate().toLong(),
            progress = if (fileSize > 0) (done.toFloat() / fileSize).coerceIn(0f, 1f) else 0f,
            downloadedBytes = done,
        )
    }

    private companion object {
        const val READAHEAD_BYTES = 24L * 1024 * 1024
        const val MIN_FREE_BYTES = 48L * 1024 * 1024
    }
}
