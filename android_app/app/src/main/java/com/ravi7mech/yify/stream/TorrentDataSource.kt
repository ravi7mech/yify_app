package com.ravi7mech.yify.stream

import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.PlaybackException
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.BaseDataSource
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSourceException
import androidx.media3.datasource.DataSpec
import java.io.RandomAccessFile

/**
 * Media3 [DataSource] that serves the video file straight from the torrent's save path,
 * blocking each read until the piece it needs has been downloaded.
 */
@OptIn(UnstableApi::class)
class TorrentDataSource(private val stream: TorrentStream) : BaseDataSource(/* isNetwork = */ true) {

    private var uri: Uri? = null
    private var file: RandomAccessFile? = null
    private var position = 0L
    private var remaining = 0L
    private var opened = false

    override fun open(dataSpec: DataSpec): Long {
        uri = dataSpec.uri
        transferInitializing(dataSpec)
        if (dataSpec.position > stream.fileSize) {
            throw DataSourceException(PlaybackException.ERROR_CODE_IO_READ_POSITION_OUT_OF_RANGE)
        }
        position = dataSpec.position
        remaining = if (dataSpec.length != C.LENGTH_UNSET.toLong()) dataSpec.length else stream.fileSize - position
        stream.focus(position)
        opened = true
        transferStarted(dataSpec)
        return remaining
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        if (length == 0) return 0
        if (remaining == 0L) return C.RESULT_END_OF_INPUT

        val piece = stream.pieceAt(position)
        stream.focus(position)
        if (!stream.have(piece)) stream.await(piece)

        val toRead = minOf(length.toLong(), remaining, stream.bytesLeftInPiece(position)).toInt()
        val raf = file ?: RandomAccessFile(stream.file, "r").also { file = it }
        raf.seek(position)
        val read = raf.read(buffer, offset, toRead)
        if (read < 0) return C.RESULT_END_OF_INPUT
        position += read
        remaining -= read
        bytesTransferred(read)
        return read
    }

    override fun getUri(): Uri? = uri

    override fun close() {
        uri = null
        file?.close()
        file = null
        if (opened) {
            opened = false
            transferEnded()
        }
    }

    class Factory(private val stream: TorrentStream) : DataSource.Factory {
        override fun createDataSource(): DataSource = TorrentDataSource(stream)
    }

    companion object {
        const val SCHEME = "torrent"
    }
}
