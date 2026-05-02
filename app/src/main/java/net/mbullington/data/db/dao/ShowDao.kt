package net.mbullington.data.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow
import net.mbullington.data.db.entity.ShowEntity

@Dao
interface ShowDao {

    @Query("SELECT * FROM shows ORDER BY title ASC")
    fun getAllShows(): Flow<List<ShowEntity>>

    @Query("""
        SELECT sh.* FROM shows sh
        WHERE EXISTS (
            SELECT 1 FROM seasons s
            INNER JOIN episodes e ON e.seasonUri = s.uri
            WHERE s.showUri = sh.uri
        )
        ORDER BY sh.title ASC
    """)
    fun getAllShowsWithContent(): Flow<List<ShowEntity>>

    @Query("SELECT * FROM shows WHERE uri = :uri")
    suspend fun getByUri(uri: String): ShowEntity?

    @Query("SELECT * FROM shows WHERE uri = :uri")
    fun getByUriFlow(uri: String): Flow<ShowEntity?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(show: ShowEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(shows: List<ShowEntity>)

    @Query("DELETE FROM shows WHERE uri = :uri")
    suspend fun delete(uri: String)

    @Query("DELETE FROM shows WHERE uri NOT IN (:activeUris)")
    suspend fun deleteStale(activeUris: List<String>)

    @Query("DELETE FROM shows")
    suspend fun deleteAll()

    @Query("SELECT COUNT(*) FROM shows")
    suspend fun getCount(): Int
}
