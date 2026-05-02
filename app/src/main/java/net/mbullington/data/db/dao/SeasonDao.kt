package net.mbullington.data.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow
import net.mbullington.data.db.entity.SeasonEntity

@Dao
interface SeasonDao {

    @Query("SELECT * FROM seasons WHERE showUri = :showUri ORDER BY seasonNumber ASC")
    fun getSeasonsForShow(showUri: String): Flow<List<SeasonEntity>>

    @Query("SELECT * FROM seasons WHERE uri = :uri")
    suspend fun getByUri(uri: String): SeasonEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(season: SeasonEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(seasons: List<SeasonEntity>)

    @Query("DELETE FROM seasons WHERE uri = :uri")
    suspend fun delete(uri: String)

    @Query("DELETE FROM seasons WHERE uri NOT IN (:activeUris)")
    suspend fun deleteStale(activeUris: List<String>)

    @Query("DELETE FROM seasons")
    suspend fun deleteAll()
}
