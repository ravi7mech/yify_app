package com.ravi7mech.yify.data.local

import androidx.room.AutoMigration
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "saved_movies")
data class SavedMovieEntity(
    @PrimaryKey val id: Int,
    val title: String,
    val year: Int,
    val rating: Double,
    val poster: String,
    /** Full movie payload, so saved movies open instantly and work offline. */
    val json: String,
    val savedAt: Long,
)

@Dao
interface SavedMovieDao {
    @Query("SELECT * FROM saved_movies ORDER BY savedAt DESC")
    fun observeAll(): Flow<List<SavedMovieEntity>>

    @Query("SELECT EXISTS(SELECT 1 FROM saved_movies WHERE id = :id)")
    fun observeIsSaved(id: Int): Flow<Boolean>

    @Query("SELECT * FROM saved_movies WHERE id = :id")
    suspend fun get(id: Int): SavedMovieEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: SavedMovieEntity)

    @Query("DELETE FROM saved_movies WHERE id = :id")
    suspend fun delete(id: Int)
}

@Database(
    entities = [SavedMovieEntity::class, StreamEntity::class],
    version = 3,
    exportSchema = true,
    autoMigrations = [AutoMigration(from = 1, to = 2), AutoMigration(from = 2, to = 3)],
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun savedMovieDao(): SavedMovieDao
    abstract fun streamDao(): StreamDao
}
