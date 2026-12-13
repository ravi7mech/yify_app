package com.ravi7mech.yify.data.local

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

/** One streamed torrent in the local library, keyed by its info-hash. */
@Entity(tableName = "streams")
data class StreamEntity(
    @PrimaryKey val hash: String,
    val magnet: String,
    val title: String,
    /** Version details shown under the title, e.g. "1080p • WEB • 1.9 GB". */
    val details: String,
    val imdbCode: String,
    val poster: String,
    val movieId: Int,
    val fileName: String,
    val fileSize: Long,
    val positionMs: Long = 0,
    val durationMs: Long = 0,
    val downloadedBytes: Long = 0,
    /** Total time spent actually playing this stream, across sessions. */
    val watchedMs: Long = 0,
    /** Last selected subtitle as JSON ([com.ravi7mech.yify.stream.SubtitleTrack]), null when off. */
    val subtitleJson: String? = null,
    /** "Stream later": keep downloading the whole movie in the background so it plays offline. */
    @ColumnInfo(defaultValue = "0") val offline: Boolean = false,
    val createdAt: Long,
    val updatedAt: Long,
)

@Dao
interface StreamDao {
    @Query("SELECT * FROM streams ORDER BY updatedAt DESC")
    fun observeAll(): Flow<List<StreamEntity>>

    @Query("SELECT * FROM streams WHERE hash = :hash")
    suspend fun get(hash: String): StreamEntity?

    @Query("SELECT hash FROM streams")
    suspend fun hashes(): List<String>

    @Query("SELECT * FROM streams WHERE hash = :hash")
    fun observe(hash: String): Flow<StreamEntity?>

    /** Oldest first, so downloads run in the order they were queued. */
    @Query("SELECT * FROM streams WHERE offline = 1 AND (fileSize = 0 OR downloadedBytes < fileSize) ORDER BY createdAt")
    suspend fun pendingDownloads(): List<StreamEntity>

    @Query("UPDATE streams SET offline = :offline WHERE hash = :hash")
    suspend fun setOffline(hash: String, offline: Boolean)

    @Query("UPDATE streams SET downloadedBytes = :downloadedBytes, fileName = :fileName, fileSize = :fileSize WHERE hash = :hash")
    suspend fun updateDownload(hash: String, downloadedBytes: Long, fileName: String, fileSize: Long)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: StreamEntity)

    @Query(
        """UPDATE streams SET positionMs = :positionMs, durationMs = :durationMs,
           downloadedBytes = :downloadedBytes, watchedMs = watchedMs + :watchedDeltaMs, updatedAt = :now
           WHERE hash = :hash""",
    )
    suspend fun updateProgress(hash: String, positionMs: Long, durationMs: Long, downloadedBytes: Long, watchedDeltaMs: Long, now: Long)

    @Query("UPDATE streams SET subtitleJson = :json WHERE hash = :hash")
    suspend fun updateSubtitle(hash: String, json: String?)

    @Query("DELETE FROM streams WHERE hash = :hash")
    suspend fun delete(hash: String)
}
