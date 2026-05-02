package net.mbullington.data.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow
import net.mbullington.data.db.entity.MovieEntity

@Dao
interface MovieDao {

    @Query("SELECT * FROM movies ORDER BY title ASC")
    fun getAllMovies(): Flow<List<MovieEntity>>

    @Query("SELECT * FROM movies WHERE resumePositionMs > 0 AND NOT watched ORDER BY lastPlayedAt DESC LIMIT :limit")
    fun getContinueWatching(limit: Int = 10): Flow<List<MovieEntity>>

    @Query("SELECT * FROM movies WHERE uri = :uri")
    suspend fun getByUri(uri: String): MovieEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(movie: MovieEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(movies: List<MovieEntity>)

    @Query("UPDATE movies SET resumePositionMs = :positionMs, lastPlayedAt = :timestamp WHERE uri = :uri")
    suspend fun updatePlaybackPosition(uri: String, positionMs: Long, timestamp: Long = System.currentTimeMillis())

    @Query("UPDATE movies SET watched = :watched, resumePositionMs = 0, lastPlayedAt = :timestamp WHERE uri = :uri")
    suspend fun setWatched(uri: String, watched: Boolean, timestamp: Long = System.currentTimeMillis())

    @Query("DELETE FROM movies WHERE uri = :uri")
    suspend fun delete(uri: String)

    @Query("DELETE FROM movies WHERE uri NOT IN (:activeUris)")
    suspend fun deleteStale(activeUris: List<String>)

    @Query("DELETE FROM movies")
    suspend fun deleteAll()

    @Query("SELECT COUNT(*) FROM movies")
    suspend fun getCount(): Int
}
